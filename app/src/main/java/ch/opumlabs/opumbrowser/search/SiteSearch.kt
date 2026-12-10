package ch.opumlabs.opumbrowser.search

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.WebData
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * "Search on this site" (2026-12-06): finds the open site's own search so the search panel can offer it next to
 * "Find in page". The site's OpenSearch description (`<link rel="search">`, the standard browsers use to add a site's
 * search) comes first, else a GET form on the page with a search field. A search is a [template] with `%s` where the
 * words go, like the custom search engines.
 *
 * It is looked for only when the address edit starts on a site, once per site and app run; the answer (also "none") is
 * kept in memory only. The parsing parts are plain Kotlin (unit tested); [detect] needs the page.
 */
object SiteSearch {
    /**
     * OpenSearch optional fields: as a query parameter, and anywhere (built once). Every brace is escaped: Android's
     * regex engine (ICU) refuses a bare `}` that the JVM accepts, so the unit tests passed while the app crashed
     * (2026-12-10, found by the monkey run once these were built at start).
     */
    private val OPTIONAL_PARAM = Regex("""[?&][^?&=#]+=\{[^\}]*\?\}""")
    private val OPTIONAL_FIELD = Regex("""\{[^\}]*\?\}""")

    /** A site's search: [template] holds `%s` once; [label] is its host (without "www."), shown in the row. */
    class Found(val template: String, val label: String)

    /** Per host: the search found, or [NONE]. */
    private val cache = ConcurrentHashMap<String, Found>()
    private val running = ConcurrentHashMap.newKeySet<String>()
    private val NONE = Found("", "")

    /** The search already found for the site of [pageUrl]; null when there is none or it was not looked for yet. */
    fun cached(pageUrl: String?): Found? {
        val host = hostOf(pageUrl) ?: return null
        return cache[host]?.takeIf { it !== NONE }
    }

    /**
     * Looks for the search of the page shown in [web] (at [pageUrl]) unless it is known; [done] gets the answer on the
     * main thread (not called when it was already known or is being looked for).
     */
    fun detect(context: Context?, web: WebView?, pageUrl: String?, done: (Found?) -> Unit) {
        val host = hostOf(pageUrl) ?: return
        if (web == null || pageUrl == null || cache.containsKey(host) || !running.add(host)) return
        val main = Handler(Looper.getMainLooper())
        try {
            web.evaluateJavascript(DETECT_JS) { raw ->
                val json = try { JSONObject(decodeJsString(raw) ?: "{}") } catch (_: Exception) { JSONObject() }
                val osd = json.optString("osd").takeIf { it.startsWith("http") }
                val formTemplate = fromForm(json.optJSONObject("form"))
                val work = Runnable {
                    val template = osd?.let { fetchOpenSearch(context, it) }?.takeIf { accept(it, pageUrl) }
                        ?: formTemplate?.takeIf { accept(it, pageUrl) }
                    val found = template?.let { t -> labelOf(t)?.let { Found(t, it) } }
                    cache[host] = found ?: NONE
                    running.remove(host)
                    main.post { done(found) }
                }
                if (osd == null) work.run() else if (!Background.run(context, work)) running.remove(host)
            }
        } catch (e: Exception) {
            running.remove(host)
            AppLog.skipped("SiteSearch.detect", e)
        }
    }

    /** Blocking: the search template of the OpenSearch description at [url], or null. */
    private fun fetchOpenSearch(context: Context?, url: String): String? = try {
        val agent = try { WebData.defaultUserAgent(context) } catch (_: Exception) { "Mozilla/5.0" }
        val res = Jsoup.connect(url).userAgent(agent).ignoreContentType(true).timeout(8_000)
            .maxBodySize(256 * 1024).followRedirects(true).execute()
        fromOpenSearchXml(res.body(), res.url().toString())
    } catch (_: Exception) {
        null
    }

    /** The address that searches [query] with [template] (the words URL-encoded where `%s` is). */
    fun searchUrl(template: String, query: String): String {
        val words = try { URLEncoder.encode(query.trim(), "UTF-8") } catch (_: Exception) { query.trim() }
        return template.replace("%s", words)
    }

    /**
     * [template] in the form the custom search engines store: an address ending in `%s` becomes the part before it
     * (the words are added at the end); one with `%s` elsewhere stays, unless it holds another `%` (the engines fill
     * that form with `String.format`, which another `%` would break): then null, it can't be stored.
     */
    fun engineTemplate(template: String): String? = when {
        template.endsWith("%s") && template.indexOf("%s") == template.length - 2 -> template.dropLast(2)
        template.replace("%s", "").contains('%') -> null
        else -> template
    }

    /** The search address of an OpenSearch description ([xml], read from [base]), or null. */
    fun fromOpenSearchXml(xml: String?, base: String): String? {
        if (xml.isNullOrEmpty()) return null
        val doc = try { Jsoup.parse(xml, base, Parser.xmlParser()) } catch (_: Exception) { return null }
        val url = doc.select("Url").firstOrNull { el ->
            el.attr("type").trim().equals("text/html", true) && el.attr("method").let { it.isEmpty() || it.equals("get", true) }
        } ?: return null
        val raw = url.attr("template").trim()
        if (!raw.contains("{searchTerms}")) return null
        val absolute = resolve(base, raw) ?: return null
        return fillOpenSearch(absolute)
    }

    /** `{searchTerms}` → `%s`, the other OpenSearch fields filled with their defaults or (optional ones) dropped. */
    private fun fillOpenSearch(template: String): String? {
        var t = template.replace("{searchTerms}", "%s")
        // optional fields ("{name?}") in the query: their parameter goes
        t = t.replace(OPTIONAL_PARAM) { m -> if (m.value.startsWith("?")) "?" else "" }
            .replace("?&", "?").removeSuffix("?")
        t = t.replace(OPTIONAL_FIELD, "")
        val defaults = mapOf(
            "inputEncoding" to "UTF-8", "outputEncoding" to "UTF-8", "language" to "*",
            "count" to "20", "startIndex" to "1", "startPage" to "1",
        )
        for ((name, value) in defaults) t = t.replace("{$name}", value)
        if (t.contains('{') || t.contains('}')) return null
        return t.takeIf { it.split("%s").size == 2 && isWeb(it) }
    }

    /**
     * The search address of a GET form the page script found: `{"action": absolute address, "field": name of the search
     * field, "hidden": [[name, value], ...]}`. The form's address loses its query (a GET form replaces it), the hidden
     * fields come first and the search field last, so the words usually end the address.
     */
    fun fromForm(form: JSONObject?): String? {
        if (form == null) return null
        val action = form.optString("action").substringBefore('#').substringBefore('?')
        val field = form.optString("field")
        if (!isWeb(action) || field.isEmpty()) return null
        val parts = ArrayList<String>()
        val hidden = form.optJSONArray("hidden")
        if (hidden != null) {
            for (i in 0 until hidden.length()) {
                val pair = hidden.optJSONArray(i) ?: continue
                val name = pair.optString(0)
                if (name.isEmpty() || name == field) continue
                parts.add(encode(name) + "=" + encode(pair.optString(1)))
            }
        }
        parts.add(encode(field) + "=%s")
        return action + "?" + parts.joinToString("&")
    }

    /** A search on another host is taken only over https (sites often search on a service's host); on the same host, either. */
    fun accept(template: String, pageUrl: String): Boolean {
        if (!isWeb(template)) return false
        val searchHost = hostOf(template) ?: return false
        return template.startsWith("https://", true) || searchHost == hostOf(pageUrl)
    }

    /** The host of [url] without "www.", lower case; null when there is none. */
    fun hostOf(url: String?): String? {
        if (url.isNullOrEmpty() || !isWeb(url)) return null
        return try {
            URI(url.replace("%s", "x").replace(" ", "%20")).host?.lowercase(Locale.US)?.removePrefix("www.")?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun labelOf(template: String): String? = hostOf(template)

    private fun isWeb(url: String) = url.startsWith("https://", true) || url.startsWith("http://", true)

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

    private fun resolve(base: String, ref: String): String? = try {
        // the braces of the OpenSearch fields are not allowed in a URI: kept out while resolving
        val safe = ref.replace("{", "%7B").replace("}", "%7D")
        URI(base).resolve(safe).toString().replace("%7B", "{").replace("%7D", "}")
    } catch (_: Exception) {
        null
    }

    /** `evaluateJavascript` hands back a JSON string literal: its text, or null. */
    private fun decodeJsString(raw: String?): String? {
        if (raw.isNullOrEmpty() || raw == "null") return null
        return try { org.json.JSONArray("[$raw]").optString(0) } catch (_: Exception) { null }
    }

    /**
     * The page script: the OpenSearch link, or the first GET form with a search field (type "search", a usual search
     * name, inside role="search", or a label or placeholder saying search) that is no login form.
     */
    private const val DETECT_JS = """(function(){
var r={osd:'',form:null};
try{var l=document.querySelector('link[rel~="search" i][type="application/opensearchdescription+xml" i]');if(l&&l.href)r.osd=l.href;}catch(e){}
try{
var names=/^(q|query|s|search|keyword|keywords|term|terms|search_query|searchterm|searchtext|text|k|w|wd)$/i;
var words=/search|such|recherche|busca|cerca|zoek|szuk|поиск|搜索|検索|검색/i;
var best=null,score=0;
var list=document.querySelectorAll('input');
for(var i=0;i<list.length&&i<400;i++){
var el=list[i],f=el.form;if(!f||!el.name||el.disabled)continue;
var t=(el.type||'text').toLowerCase();if(t!=='search'&&t!=='text')continue;
if((f.method||'get').toLowerCase()!=='get')continue;
if(f.querySelector('input[type=password]'))continue;
var s=0;if(t==='search')s+=4;if(names.test(el.name))s+=3;if(el.closest('[role=search]')||f.getAttribute('role')==='search')s+=3;
if(words.test((el.placeholder||'')+' '+(el.getAttribute('aria-label')||'')+' '+(f.className||'')+' '+(f.id||'')+' '+(f.action||'')))s+=2;
if(s>score){score=s;best=el;}
}
if(best&&score>=3){
var f=best.form,h=[];var hs=f.querySelectorAll('input[type=hidden][name]');
for(var j=0;j<hs.length&&j<10;j++){if((hs[j].value||'').length<=200)h.push([hs[j].name,hs[j].value||'']);}
r.form={action:f.action||location.href,field:best.name,hidden:h};
}
}catch(e){}
return JSON.stringify(r);
})()"""
}
