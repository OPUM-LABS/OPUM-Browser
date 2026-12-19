package ch.opumlabs.opumbrowser.web

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.viewer.WebPdfActivity
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * A PDF of a web page, shown in the app's own viewer ([WebPdfActivity], 2026-12-19): WebView cannot show PDF files, and
 * "Preview" handed the address to another app (Google Drive), without the site's login. The file is loaded with the
 * site's cookies into the app's cache, each into a folder of its own, and goes when the viewer closes.
 */
object WebPdf {
    const val EXTRA_URL = "EXTRA_URL"
    const val EXTRA_REFERER = "EXTRA_REFERER"
    const val EXTRA_NAME = "EXTRA_NAME"
    /** In the viewer's answer: the address is a web page (a login, a file's page), to be shown as one. */
    const val EXTRA_PAGE = "EXTRA_PAGE"

    private const val FOLDER = "web-pdf"
    private const val MAX_REDIRECTS = 10
    private const val DAY = 24 * 60 * 60 * 1000L

    /**
     * Until then (uptime) a PDF the browser gets goes to the download window: the loader was just given a web page where
     * WebView may get the PDF (a check only browsers pass), and the two would hand it to each other without end.
     */
    internal var pageUntil = 0L
    internal const val PAGE_WAIT = 30_000L

    /** The address in the viewer now: a link for a new tab reports its file twice (the link, then the server's answer). */
    internal var shown: String? = null

    /** What [load] got: the [file], or none; [page] when the server answered with a web page instead. */
    class Loaded(val file: File?, val page: Boolean = false)

    fun intent(context: Context, url: String, referer: String?, name: String?): Intent =
        Intent(context, WebPdfActivity::class.java).putExtra(EXTRA_URL, url).putExtra(EXTRA_REFERER, referer).putExtra(EXTRA_NAME, name)

    /**
     * Whether a file a page opened ([url], with the server's [disposition] and [mime]) is a PDF to show right away. A
     * server that sends it as an attachment means it to be downloaded, so the download window opens, as in Chrome.
     */
    fun opens(url: String?, disposition: String?, mime: String?): Boolean {
        if (url.isNullOrEmpty() || !(url.startsWith("https://") || url.startsWith("http://"))) return false
        if (disposition?.trimStart()?.startsWith("attachment", ignoreCase = true) == true) return false
        val type = mime?.substringBefore(';')?.trim()?.lowercase()
        return type == "application/pdf" || type == "application/x-pdf" ||
            (type == "application/octet-stream" && url.substringBefore('#').substringBefore('?').endsWith(".pdf", ignoreCase = true))
    }

    /** The first bytes of a PDF: its mark stands within the first 1024 bytes (a login page or an error has none). */
    fun isPdf(head: ByteArray, count: Int): Boolean =
        String(head, 0, count.coerceIn(0, minOf(1024, head.size)), Charsets.ISO_8859_1).contains("%PDF-")

    /**
     * Loads [url] into the cache; no file when it fails, is no PDF or [stopped] turns true. [progress] gets the bytes so far
     * and the whole size (0 = unknown). Redirects are followed here, so each address gets the cookies of its own site only.
     */
    fun load(context: Context, url: String, referer: String?, name: String?, stopped: () -> Boolean, progress: (Long, Long) -> Unit): Loaded {
        sweep(context)
        var address = url
        var folder: File? = null
        try {
            for (hop in 0..MAX_REDIRECTS) {
                val connection = StreamUtil.openHttpConnection(0, 0, context, address, referer, false) ?: return Loaded(null)
                try {
                    connection.instanceFollowRedirects = false
                    val code = connection.responseCode
                    if (code in 301..303 || code == 307 || code == 308) {
                        address = URL(URL(address), connection.getHeaderField("Location") ?: return Loaded(null)).toString()
                        if (!URLUtil.isNetworkUrl(address)) return Loaded(null)
                        continue
                    }
                    val html = connection.contentType?.trimStart()?.startsWith("text/html", ignoreCase = true) == true
                    if (code != HttpURLConnection.HTTP_OK) return Loaded(null, page = html)
                    val dir = File(File(context.cacheDir, FOLDER), java.util.UUID.randomUUID().toString())
                    folder = dir
                    if (!dir.mkdirs()) return Loaded(null)
                    val file = File(dir, fileName(name, address, connection.getHeaderField("Content-Disposition")))
                    if (read(connection, file, stopped, progress)) {
                        folder = null
                        return Loaded(file)
                    }
                    return Loaded(null, page = html)
                } finally {
                    connection.disconnect()
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebPdf.load", e)
        } finally {
            folder?.let { FileNames.deleteRecursive(it) }
        }
        return Loaded(null)
    }

    private fun read(connection: HttpURLConnection, file: File, stopped: () -> Boolean, progress: (Long, Long) -> Unit): Boolean {
        val total = connection.contentLengthLong
        var done = 0L
        connection.inputStream.use { input ->
            file.outputStream().use { output ->
                // the first 1024 bytes tell whether it is a PDF
                val head = StreamUtil.readUpTo(input, 1024)
                if (!isPdf(head, head.size)) return false
                output.write(head)
                done = head.size.toLong()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (stopped()) return false
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    progress(done, total.coerceAtLeast(0))
                }
            }
        }
        return total <= 0 || done == total
    }

    /** The file's name: [given] by the download window, else the server's or the address' one; always ending in .pdf. */
    private fun fileName(given: String?, url: String, disposition: String?): String {
        val name = given?.takeIf { it.isNotBlank() } ?: FileNames.guessDownloadName(url, disposition, "application/pdf", true)
        val safe = name?.replace('/', '-')?.trim()?.takeIf { it.isNotEmpty() && it != "." && it != ".." } ?: "document"
        val base = if (safe.endsWith(".pdf", ignoreCase = true)) safe.dropLast(4) else safe
        // a file name has room for 255 bytes, some letters take four
        return base.take(60).ifBlank { "document" } + ".pdf"
    }

    /** Deletes a loaded file with its folder. */
    fun delete(file: File) {
        file.parentFile?.takeIf { it.parentFile?.name == FOLDER }?.let { FileNames.deleteRecursive(it) }
    }

    /** Deletes what an ended process or a shared file left behind, after a day. */
    fun sweep(context: Context) {
        val old = System.currentTimeMillis() - DAY
        File(context.cacheDir, FOLDER).listFiles()?.forEach { if (it.lastModified() < old) FileNames.deleteRecursive(it) }
    }
}

/** Shows the PDF at [url] in the app's viewer; from there it can be downloaded ([pdfViewerResult]). */
fun WebViewActivity.openWebPdf(url: String, referer: String?, name: String? = null) {
    if (WebPdf.shown == url) return
    WebPdf.shown = url
    launchExternalForResult(WebPdf.intent(this, url, referer, name), RequestCode.WEB_PDF)
}

/**
 * The viewer's answer: the address is a web page after all, which opens here; or the PDF could not be shown and the user
 * chose Download: the download window, as for any other file.
 */
fun WebViewActivity.pdfViewerResult(intent: Intent?) {
    val url = intent?.getStringExtra(WebPdf.EXTRA_URL)?.takeIf { it.isNotEmpty() } ?: return
    if (intent.getBooleanExtra(WebPdf.EXTRA_PAGE, false)) {
        WebPdf.pageUntil = SystemClock.uptimeMillis() + WebPdf.PAGE_WAIT
        openInCurrentPage(url, null)
    } else openDownloadDialog(url, null, "application/pdf", 0L, 2, null)
}

/** A file the page opened by itself (a link, a redirect): a PDF is shown right away when chosen so, all else is downloaded. */
internal fun WebViewActivity.openPageFile(url: String?, disposition: String?, mime: String?, length: Long) {
    val show = ZoneSettings.pdfOpen.value && WebPdf.opens(url, disposition, mime) && SystemClock.uptimeMillis() > WebPdf.pageUntil
    if (url != null && show) openWebPdf(url, resolvePageLink(url))
    else startUrlDownload(url, disposition, mime, length)
}

/** A link to a ".pdf" address, taken before it loads: shown right away when chosen so, else the download window. */
internal fun WebViewActivity.openPdfLink(url: String?, referer: String?) {
    if (url != null && ZoneSettings.pdfOpen.value && UrlUtil.isPdfUrl(url)) {
        pageState.popupTitle = null
        openWebPdf(url, if (referer.isNullOrEmpty()) resolvePageLink(url) else referer)
    } else {
        openDownloadDialog(url, null, "application/pdf", 0L, 2, null)
    }
}
