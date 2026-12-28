package ch.opumlabs.opumbrowser.web

import android.content.Context
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.down.ChecksumText
import ch.opumlabs.opumbrowser.down.DownCheck
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.readUpTo
import org.json.JSONArray
import org.json.JSONObject

/**
 * The checksums a page publishes for its files: read from the page when the download window opens, waiting here until the
 * download starts ([take]). Nothing leaves the phone for this; only a checksum file the page itself links to is loaded,
 * from the same site, when the download is complete ([load]).
 */
object PageChecksums {
    private const val MAX_WAITING = 20
    private const val MAX_FILE = 1_000_000

    /** By the download's address, oldest first. */
    private val waiting = LinkedHashMap<String, DownCheck>()

    /** Looks on [page] for checksums of the file at [url]; [disposition] is the server's Content-Disposition. Main thread. */
    fun look(page: WebNestView, url: String?, disposition: String?) {
        val address = page.url
        if (url == null || !URLUtil.isNetworkUrl(url) || !URLUtil.isNetworkUrl(address) || address == null) return
        val names = ChecksumText.namesOf(url, FileNames.dispositionFileName(disposition))
        page.evaluateJavascript(FIND_JS) { raw ->
            val check = try { read(raw, names, address, url) } catch (e: org.json.JSONException) {
                AppLog.skipped("PageChecksums.look", e)
                null
            }
            synchronized(waiting) {
                waiting.remove(url)
                if (check != null) waiting[url] = check
                if (waiting.size > MAX_WAITING) waiting.remove(waiting.keys.first())
            }
        }
    }

    /** What the script found, sorted out; null when there is nothing to compare with. */
    internal fun read(raw: String?, names: List<String>, page: String, url: String): DownCheck? {
        if (raw.isNullOrEmpty() || raw == "null") return null
        val json = JSONObject(JSONArray("[$raw]").optString(0).ifEmpty { return null })
        val check = DownCheck()
        json.optJSONArray("sums")?.let { list ->
            check.add((0 until list.length()).mapNotNull { index ->
                val entry = list.getJSONArray(index)
                ChecksumText.fromPage(entry.optString(0), (1 until entry.length()).map { entry.optString(it) }, names)
            })
        }
        val links = json.optJSONArray("files")
        check.names = names
        if (links != null && names.isNotEmpty()) check.files = ChecksumText.files((0 until links.length()).map { links.optString(it) }, names, listOf(page, url))
        return check.takeIf { it.hasAny() || it.files.isNotEmpty() }
    }

    /** The checksums found for the download at [url], once. */
    fun take(url: String?): DownCheck? = synchronized(waiting) { waiting.remove(url ?: return null) }

    /** Blocking: the text of the checksum file at [address], or null. */
    fun load(context: Context?, address: String, page: String?): String? {
        val conn = StreamUtil.openHttpConnection(5_000, 5_000, context, address, page, false) ?: return null
        return try {
            if (conn.responseCode != 200) null else conn.inputStream.use { String(it.readUpTo(MAX_FILE), Charsets.UTF_8) }
        } catch (e: java.io.IOException) {
            AppLog.skipped("PageChecksums.load", e)
            null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Every number on the page that has the length of a checksum, with the text around it: its line, and the largest box
     * around it that holds no other of this length (a table row, a list entry), with the names of the files linked there.
     * Also those behind copy buttons. And the links that look like checksum files.
     */
    private const val FIND_JS = """(function(){
var out={sums:[],files:[]},b=document.body;if(!b)return JSON.stringify(out);
var H='(?:[0-9a-f]{128}|[0-9a-f]{64}|[0-9a-f]{40}|[0-9a-f]{32})';
function all(t){return (t.match(new RegExp('(^|[^0-9a-z])'+H+'(?![0-9a-z])','gi'))||[]).map(function(x){return x.replace(/^[^0-9a-f]/i,'').toLowerCase();});}
var A='[value],[title],[data-clipboard-text],[data-copy]';
function attrs(e){return (e.getAttribute('value')||'')+' '+(e.getAttribute('title')||'')+' '+(e.getAttribute('data-clipboard-text')||'')+' '+(e.getAttribute('data-copy')||'');}
function file(a){try{return decodeURIComponent(a.pathname.split('/').pop());}catch(x){return '';}}
function whole(e){var t=e.textContent,i,l=e.querySelectorAll(A);t+=' '+attrs(e);for(i=0;i<l.length&&i<60;i++)t+=' '+attrs(l[i]);return t;}
function box(e,h){var best='';while(e&&e!==b&&e!==document.documentElement){if(e.textContent.length>600)break;var t=whole(e),n=all(t),i;for(i=0;i<n.length;i++)if(n[i].length===h.length&&n[i]!==h)return best;
var l=e.querySelectorAll('a[href]');for(i=0;i<l.length&&i<20;i++)t+=' \n '+file(l[i]);if(e.tagName==='A')t+=' \n '+file(e);best=t.slice(0,1500);e=e.parentElement;}return best;}
function put(h,line,near){if(out.sums.length>=200)return;if(h.length<64&&!/md-?5|sha-?1|checksum|hash/i.test(line+near)&&!/^\s*\S+\s+\*?\S+\.\S+\s*$/.test(line))return;out.sums.push([h,line.slice(0,600),near]);}
try{
var text=(b.innerText||'').slice(0,2000000),seen=0;
if(all(text).length){
text.split('\n').forEach(function(l){if(l.length>=32&&seen<200)all(l).forEach(function(h){seen++;put(h,l,'');});});
var w=document.createTreeWalker(b,NodeFilter.SHOW_TEXT),n,c=0;
while((n=w.nextNode())&&c<200){if(n.data.length<32||!n.parentElement||/^(SCRIPT|STYLE|NOSCRIPT|TEMPLATE)$/.test(n.parentElement.tagName))continue;var f=all(n.data);if(f.length===1){c++;put(f[0],'',box(n.parentElement,f[0]));}}
}
var e=b.querySelectorAll(A);for(var i=0;i<e.length&&i<3000;i++){var g=all(attrs(e[i]));if(g.length&&g.every(function(x){return x===g[0];}))put(g[0],'',box(e[i],g[0]));}
var k=document.links;for(var j=0;j<k.length&&j<5000&&out.files.length<100;j++)if(/(sha-?(1|256|512)|md5|checksum)/i.test(file(k[j])))out.files.push(k[j].href);
}catch(x){}
return JSON.stringify(out);})()"""
}
