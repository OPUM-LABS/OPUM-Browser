package ch.opumlabs.opumbrowser.script

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.util.Base64
import android.webkit.WebView
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.io.UnsupportedEncodingException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.net.LocalNet

class WebViewXmlHttpRequest(context: Context?, webView: WebView?, detailsJson: String?) {
    var appContext: Context? = null
    var targetWeb: WebView? = null
    var requestUrl: String? = null
    var requestMethod: String? = null
    var contextJson: JSONObject? = null
    var headersJson: JSONObject? = null
    var uploadJson: JSONObject? = null
    var bodyData: String? = null
    var onLoadFn: String? = null
    var onErrorFn: String? = null
    var onProgressFn: String? = null
    var onStateFn: String? = null
    var mimeTypeOverride: String? = null
    var authUser: String? = null
    var authPassword: String? = null
    var onTimeoutFn: String? = null
    var timeoutMs: Int = 0
    var synchronous: Boolean = false
    /** The host of the page the script runs on: a script on a local page may reach the local network ([reachable]). */
    var pageHost: String? = null

    /**
     * Whether a userscript may send this request (2026-12-10, code review): http(s) only, and not to the phone itself or
     * the local network unless the script's own page is there too. The bridge's guard is a value written into the
     * page's own JavaScript, so a hostile page could get hold of it; this keeps such a page away from a router's or a
     * NAS's pages. (Script requests carry no browser cookies.)
     */
    private fun reachable(url: URL): Boolean = Companion.reachable(url, pageHost)

    private fun sendNowNow() {
        sendNow()
    }

    init {
        if (!detailsJson.isNullOrEmpty()) {
            this.appContext = context
            this.targetWeb = webView
            try {
                val details = JSONObject(detailsJson)
                val string = details.getString("url")
                this.requestUrl = string
                if (!string.isNullOrEmpty()) {
                    val requestMethod = details.getString("method")
                    this.requestMethod = requestMethod
                    if (!requestMethod.isNullOrEmpty()) {
                        this.contextJson = details.optJSONObject("context")
                        this.headersJson = details.optJSONObject("headers")
                        this.uploadJson = details.optJSONObject("upload")
                        this.bodyData = details.optString("data")
                        this.onLoadFn = details.optString("onload")
                        this.onErrorFn = details.optString("onerror")
                        this.onProgressFn = details.optString("onprogress")
                        this.onStateFn = details.optString("onreadystatechange")
                        this.mimeTypeOverride = details.optString("overrideMimeType")
                        this.authUser = details.optString("user")
                        this.authPassword = details.optString("password")
                        this.onTimeoutFn = details.optString("ontimeout")
                        this.timeoutMs = details.optInt("timeout")
                        this.synchronous = details.optBoolean("synchronous")
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewXmlHttpRequest.sendNowNow", e)
            }
        }
    }

    fun send(): WebViewXmlHttpResponse {
        if (synchronous) {
            return sendNow()
        }
        val webViewXmlHttpResponse = WebViewXmlHttpResponse(contextJson)
        val context = appContext ?: return webViewXmlHttpResponse
        Background.run(context, Runnable { sendNowNow() })
        return webViewXmlHttpResponse
    }

    /**
     * Performs the GM_xmlhttpRequest synchronously, reporting readyState 1-4 through onreadystatechange, download
     * progress through onprogress, then onload; failures go to onerror / ontimeout (upload.onerror when sending
     * the body fails). Any answered request ends in onload with its status and body (404 too, as in browsers); only
     * a request that got no answer goes to onerror.
     */
    fun sendNow(): WebViewXmlHttpResponse = try {
        sendOnce()
    } finally {
        forgetCallbacks()
    }

    /** Drops this call's numbered callbacks from the page once the request is over (see Script.buildScript). */
    private fun forgetCallbacks() {
        val names = listOf(onLoadFn, onErrorFn, onProgressFn, onStateFn, onTimeoutFn) +
            listOf("onabort", "onerror", "onload", "onprogress").map { uploadJson?.optString(it) }
        val js = names.filter { !it.isNullOrEmpty() && CALLBACK_NAME.matches(it) }
            .joinToString("") { "delete unsafeWindow.$it;" }
        if (js.isEmpty()) return
        // queued behind the callbacks themselves, so they still find their functions
        PageScripts.evalJs(targetWeb, "(function(){$js})();", true)
    }

    private fun sendOnce(): WebViewXmlHttpResponse {
        val mimeOverride = mimeTypeOverride
        val onState = onStateFn
        val resp = WebViewXmlHttpResponse(contextJson)
        if (requestUrl.isNullOrEmpty() || requestMethod.isNullOrEmpty()) {
            return resp
        }
        var url: URL?
        try {
            url = URL(requestUrl)
        } catch (_: Exception) {
            url = null
        }
        val onError = onErrorFn
        if (url == null || !reachable(url)) {
            callBack(resp, onError)
            return resp
        }
        var conn: HttpURLConnection? = null
        var out: OutputStream? = null
        var reader: UnicodeReader? = null
        var uploading = false
        try {
            // Redirects are followed here, not by HttpURLConnection, so every hop passes [reachable]: else a public
            // address could send the request on to the local network.
            var current: URL = url
            var method: String = requestMethod ?: "GET"
            var body = bodyBytes()
            var hops = 0
            while (true) {
                val c = current.openConnection() as HttpURLConnection
                conn = c
                c.instanceFollowRedirects = false
                if (hops == 0) {
                    resp.readyState = 1
                    callBack(resp, onState)
                }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Length", body.size.toString())
                }
                c.requestMethod = method
                if (headersJson != null) {
                    applyHeaders(c)
                }
                // the password only goes to the host it was given for
                if (!authUser.isNullOrEmpty() && !authPassword.isNullOrEmpty() && current.host.equals(url.host, true)) {
                    applyAuth(c)
                }
                if (!mimeOverride.isNullOrEmpty()) {
                    c.setRequestProperty("Content-Type", mimeOverride)
                }
                if (timeoutMs > 0) {
                    c.connectTimeout = timeoutMs
                    c.readTimeout = timeoutMs
                }
                c.connect()
                if (body != null) {
                    uploading = true
                    val stream = c.outputStream
                    out = stream
                    stream.write(body)
                    stream.flush()
                    stream.close()
                    out = null
                    if (hops == 0) callUploadLoad(resp)
                    uploading = false
                }
                val status = c.responseCode
                val location = if (status in 300..399 && status != 304) c.getHeaderField("Location") else null
                if (location.isNullOrEmpty()) break
                val next = try { URL(current, location) } catch (_: Exception) { null }
                c.disconnect()
                conn = null
                hops++
                if (next == null || hops > MAX_REDIRECTS || !reachable(next)) {
                    callBack(resp, onError)
                    return resp
                }
                // as browsers do: only 307 and 308 repeat the method and body
                if (status != 307 && status != 308) {
                    if (method != "HEAD") method = "GET"
                    body = null
                }
                current = next
            }
            val done = conn ?: return resp
            // read once already: the connection keeps it
            val status = done.responseCode
            resp.status = status
            resp.statusText = done.responseMessage
            resp.finalUrl = done.getURL().toString()
            resp.readyState = 2
            callBack(resp, onState)
            Companion.headerText(done)?.let { headers ->
                resp.responseHeaders = headers
            }
            val length = done.contentLength
            if (length > 0) {
                resp.lengthComputable = true
                resp.total = length.toLong()
            }
            resp.readyState = 3
            callBack(resp, onState)
            // an error answer's body is in the error stream (none at all for some, such as 204)
            val stream = if (status >= 400) done.errorStream else done.inputStream
            val chars = CharArray(4096)
            var sb: StringBuilder? = null
            var loaded = 0
            while (stream != null) {
                val r = reader ?: UnicodeReader(stream, Companion.charsetOf(done.contentType)).also { reader = it }
                val read = r.reader.read(chars, 0, 4096)
                if (read <= 0) break
                if (loaded > 0 && length > 0) {
                    resp.loaded = loaded.toLong()
                    callBack(resp, onProgressFn)
                }
                if (sb == null) {
                    sb = StringBuilder()
                }
                sb.append(chars, 0, read)
                loaded += read
            }
            reader?.close()
            reader = null
            done.disconnect()
            if (sb != null) {
                resp.responseText = sb.toString()
            }
            resp.readyState = 4
            callBack(resp, onState)
            callBack(resp, onLoadFn)
            conn = null
        } catch (_: SocketTimeoutException) {
            callBack(resp, onTimeoutFn)
        } catch (_: UnsupportedEncodingException) {
            callBack(resp, onError)
        } catch (_: IOException) {
            if (!uploading) {
                callBack(resp, onError)
            } else {
                val upload = uploadJson
                if (upload != null && upload.length() != 0) {
                    callBack(resp, upload.optString("onerror"))
                }
            }
        } catch (_: Exception) {
            callBack(resp, onError)
        }
        if (out != null) {
            try {
                out.close()
            } catch (_: Exception) {
            }
        }
        if (reader != null) {
            try {
                reader.close()
            } catch (_: Exception) {
            }
        }
        if (conn != null) {
            try {
                conn.disconnect()
            } catch (_: Exception) {
            }
        }
        return resp
    }

    fun callBack(webViewXmlHttpResponse: WebViewXmlHttpResponse, onError: String?) {
        val webView: WebView? = targetWeb
        if (onError.isNullOrEmpty() || webView == null) {
            return
        }
        PageScripts.evalJs(
            webView,
            "(function(){unsafeWindow.$onError(JSON.parse(${webViewXmlHttpResponse.toJson()}));})();",
            true
        )
    }

    fun callUploadLoad(webViewXmlHttpResponse: WebViewXmlHttpResponse) {
        val upload = uploadJson
        if (upload == null || upload.length() == 0) {
            return
        }
        callBack(webViewXmlHttpResponse, upload.optString("onload"))
    }

    fun bodyBytes(): ByteArray? {
        val bodyData = this.bodyData
        if (bodyData.isNullOrEmpty()) {
            return null
        }
        try {
            return bodyData.toByteArray(charset("UTF-8"))
        } catch (_: Exception) {
            return null
        }
    }

    fun applyAuth(httpURLConnection: HttpURLConnection) {
        try {
            val credentials = Base64.encodeToString(
                (authUser + ":" + authPassword).toByteArray(
                    charset("UTF-8")
                ), 0
            )
            val sb = StringBuilder("Basic ")
            sb.append(credentials)
            httpURLConnection.setRequestProperty("Authorization", sb.toString())
        } catch (e: Exception) {
            AppLog.skipped("WebViewXmlHttpRequest.applyAuth", e)
        }
    }

    fun applyHeaders(httpURLConnection: HttpURLConnection) {
        val headers = headersJson ?: return
        try {
            val itKeys = headers.keys()
            while (itKeys.hasNext()) {
                val next = itKeys.next()
                val valueText = headers.getString(next)
                if (!next.isNullOrEmpty() && !valueText.isNullOrEmpty()) {
                    httpURLConnection.setRequestProperty(next, valueText)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewXmlHttpRequest.applyHeaders", e)
        }
    }

    companion object {
        /** Redirect hops a script request follows before it counts as failed (the usual browser limit). */
        private const val MAX_REDIRECTS = 20

        /** A callback name Script.buildScript hands out; anything else is not put into page code. */
        private val CALLBACK_NAME = Regex("[A-Za-z0-9_]+")

        /** [reachable] for a request to [url] from a script on [pageHost]. */
        fun reachable(url: URL, pageHost: String?): Boolean {
            if (url.protocol != "http" && url.protocol != "https") return false
            val host = url.host?.takeIf { it.isNotEmpty() } ?: return false
            if (pageHost != null && (LocalNet.isLocalHost(pageHost) || pageHost.equals("localhost", true))) return true
            if (host.equals("localhost", true) || host.endsWith(".localhost", true) || LocalNet.isLocalName(host)) return false
            // a name nobody can look up cannot be connected to either
            val addresses = try { java.net.InetAddress.getAllByName(host) } catch (_: Exception) { return true }
            return addresses.none { it.isLoopbackAddress || it.isAnyLocalAddress || it.isMulticastAddress || LocalNet.isLocalAddress(it) }
        }

        /** The character set named in a `Content-Type` header, or null (UTF-8 then) when none or an unknown one. */
        fun charsetOf(contentType: String?): String? {
            val name = contentType?.split(';')?.drop(1)?.map { it.trim() }
                ?.firstOrNull { it.startsWith("charset=", true) }?.substring(8)?.trim('"', '\'', ' ')
                ?.takeIf { it.isNotEmpty() } ?: return null
            return try { name.takeIf { java.nio.charset.Charset.isSupported(it) } } catch (_: Exception) { null }
        }

        @JvmStatic
        fun headerText(httpURLConnection: HttpURLConnection): String? {
            try {
                val setEntrySet = httpURLConnection.headerFields.entries
                var sb: StringBuilder? = null
                for (entry in setEntrySet) {
                    val key = entry.key
                    val value: MutableList<String?>? = entry.value
                    if (!key.isNullOrEmpty() && !value.isNullOrEmpty()) {
                        if (sb == null) {
                            sb = StringBuilder()
                        }
                        if (sb.isNotEmpty()) sb.append("\r\n")
                        sb.append(key.lowercase())
                        sb.append(": ")
                        val size = value.size
                        if (size == 1) {
                            sb.append(value[0])
                        } else {
                            for (index in 0..<size) {
                                sb.append(value[index])
                                if (index != size - 1) {
                                    sb.append("; ")
                                }
                            }
                        }
                    }
                }
                if (sb != null) {
                    return sb.toString()
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewXmlHttpRequest.headerText", e)
            }
            return null
        }
    }
}
