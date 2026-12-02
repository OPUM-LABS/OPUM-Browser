package ch.opumlabs.opumbrowser.script

import org.json.JSONObject

class WebViewXmlHttpResponse(var json: JSONObject?) {
    var readyState: Int = 0
    var responseHeaders: String? = null
    var responseText: String? = null
    var status: Int = 0
    var statusText: String? = null
    var finalUrl: String? = null
    var lengthComputable: Boolean = false
    var loaded: Long = 0
    var total: Long = 0

    fun toJson(): String {
        val json = JSONObject()
        try {
            json.put("readyState", readyState)
            json.put("responseHeaders", responseHeaders)
            json.put("responseText", responseText)
            json.put("status", status)
            json.put("statusText", statusText)
            json.put("finalUrl", finalUrl)
            json.put("lengthComputable", lengthComputable)
            json.put("loaded", loaded)
            json.put("total", total)
            this.json?.let { contextJson ->
                json.put("context", contextJson)
            }
        } catch (_: Exception) {
            return ""
        }
        try {
            return JSONObject.quote(json.toString())
        } catch (_: Exception) {
            return ""
        }
    }
}
