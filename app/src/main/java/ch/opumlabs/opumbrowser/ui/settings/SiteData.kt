package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.database.Cursor
import android.webkit.WebStorage
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookPms
import ch.opumlabs.opumbrowser.dialog.DialogPermission
import ch.opumlabs.opumbrowser.ui.lists.SiteEntry
import ch.opumlabs.opumbrowser.ui.lists.SiteListStore
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * What the browser keeps per site, for Site settings (2026-11-20): permission decisions (`DbBookPms`, keyed by the
 * page host as `UrlUtil.hostOfUrl` gives it, "www." included), the ad / pop-up allow lists and the JavaScript blacklist ([SiteListStore] 19 / 21 / 27,
 * entries are hosts or page addresses) and the web storage WebView reports per origin. Database calls block: use them
 * off the main thread.
 */
object SiteData {
    /** Permission kinds in display order: `DbBookPms` bit to label. */
    val permissionKinds: List<Pair<Int, Int>> = listOf(
        DialogPermission.LOCATION to ch.opumlabs.opumbrowser.R.string.location,
        DialogPermission.CAMERA to ch.opumlabs.opumbrowser.R.string.camera,
        DialogPermission.MIC to ch.opumlabs.opumbrowser.R.string.perm_mic,
        DialogPermission.PROTECTED to ch.opumlabs.opumbrowser.R.string.perm_protected,
    )

    const val ADS = 19
    const val POPS = 21
    const val JS = 27

    /** A site's permission bits. */
    data class Perms(val allow: Int, val block: Int)

    /** All saved permission decisions, by host. */
    fun permissions(context: Context): Map<String, Perms> {
        val result = HashMap<String, Perms>()
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(
                DbBookPms.get(context).writableDatabase, "DbBookPms_table", arrayOf("_path", "_allow", "_block"), null, null, null,
            )
            while (cursor != null && cursor.moveToNext()) {
                val host = cursor.getString(0) ?: continue
                val p = Perms(cursor.getInt(1), cursor.getInt(2))
                if ((p.allow or p.block) != 0) result[host] = p
            }
        } catch (e: Exception) {
            AppLog.skipped("SiteData.permissions", e)
        }
        cursor?.close()
        return result
    }

    /** Sets one permission of [host]: 0 ask (forget), 1 allowed, 2 blocked. Removes the row when nothing is left. */
    fun setPermission(context: Context, host: String, bit: Int, state: Int) {
        val db = DbBookPms.get(context).writableDatabase
        val old = permissions(context)[host] ?: Perms(0, 0)
        val allow = if (state == 1) old.allow or bit else old.allow and bit.inv()
        val block = if (state == 2) old.block or bit else old.block and bit.inv()
        if ((allow or block) == 0) {
            DbUtil.deleteWhere(db, "DbBookPms_table", "_path=?", arrayOf(host))
            return
        }
        val values = android.content.ContentValues()
        values.put("_path", host)
        values.put("_allow", allow)
        values.put("_block", block)
        values.put("_time", System.currentTimeMillis())
        if (DbUtil.existsWhere(db, "DbBookPms_table", null, "_path=?", arrayOf(host)) == 1) {
            DbUtil.updateWhere(db, "DbBookPms_table", values, "_path=?", arrayOf(host))
        } else {
            DbUtil.insert(db, "DbBookPms_table", values)
        }
    }

    /** The host an allow-list entry stands for (entries are hosts or page addresses). */
    fun entryHost(path: String): String =
        (if (path.contains("://")) UrlUtil.hostOfUrl(path, true) else path)?.lowercase() ?: path

    /** Entries of list [code] (19 ads, 21 pop-ups, 27 JavaScript) by host. */
    fun listHosts(context: Context, code: Int): Map<String, List<SiteEntry>> =
        SiteListStore(context, code).load().groupBy { entryHost(it.path) }

    /** Puts [host] on list [code] ([on]) or removes every entry of it. */
    fun setListed(context: Context, code: Int, host: String, on: Boolean) {
        val store = SiteListStore(context, code)
        val existing = store.load()
        if (on) {
            if (existing.none { entryHost(it.path) == host }) store.add(host, existing)
        } else {
            store.delete(existing.filter { entryHost(it.path) == host })
        }
    }

    /** Storage WebView keeps per site (bytes, by host); [done] runs on the main thread. */
    fun storage(done: (Map<String, Long>) -> Unit) {
        try {
            val storage = ch.opumlabs.opumbrowser.web.WebProfiles.webStorage() ?: return done(emptyMap())
            storage.getOrigins { origins ->
                val result = HashMap<String, Long>()
                for ((key, value) in (origins ?: emptyMap<Any?, Any?>())) {
                    val origin = (value as? WebStorage.Origin)?.origin ?: key?.toString() ?: continue
                    val host = UrlUtil.hostOfUrl("$origin/", true)?.lowercase() ?: continue
                    result[host] = (result[host] ?: 0L) + ((value as? WebStorage.Origin)?.usage ?: 0L)
                }
                done(result)
            }
        } catch (_: Exception) {
            done(emptyMap())
        }
    }

    /**
     * Deletes the cookies and web storage of [host] (both schemes, also the host with / without "www."). Call on the
     * main thread. There is no way to list a site's cookies by path, so the cookies of the start path go at once; with
     * [context], the paths of the site's pages in the browsing history are read in the background afterwards and the
     * cookies set for those paths (e.g. "Path=/account") are expired too, back on the main thread.
     */
    fun clearData(host: String, context: Context? = null) {
        val manager = ch.opumlabs.opumbrowser.web.WebProfiles.cookieManager() ?: return
        val hosts = listOf(host, if (host.startsWith("www.")) host.removePrefix("www.") else "www.$host")
        for (h in hosts) {
            expireCookies(manager, h, "/")
            for (scheme in listOf("https", "http")) {
                try { ch.opumlabs.opumbrowser.web.WebProfiles.webStorage()?.deleteOrigin("$scheme://$h") } catch (e: Exception) { AppLog.skipped("SiteData.clearData", e) }
            }
        }
        manager.flush()
        val appContext = context?.applicationContext ?: return
        Thread {
            val paths = knownPaths(appContext, hosts)
            if (paths.isEmpty()) return@Thread
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                try {
                    for (h in hosts) for (p in paths) expireCookies(manager, h, p)
                    manager.flush()
                } catch (e: Exception) {
                    AppLog.skipped("SiteData.clearData paths", e)
                }
            }
        }.start()
    }

    /**
     * Expires every cookie [manager] gives for [path] on [h] (both schemes), with that path, also on the parent
     * domains. WebView refuses "__Secure-" / "__Host-" names without Secure, and "__Host-" with a Domain.
     */
    private fun expireCookies(manager: android.webkit.CookieManager, h: String, path: String) {
        val domains = ArrayList<String>()
        var d = h
        while (d.count { it == '.' } >= 1) { domains.add(d); d = d.substringAfter('.') }
        for (scheme in listOf("https", "http")) {
            val url = "$scheme://$h$path"
            val cookies = try { manager.getCookie(url) } catch (_: Exception) { null } ?: continue
            val secure = if (scheme == "https") "; Secure" else ""
            for (part in cookies.split(';')) {
                val name = part.substringBefore('=').trim()
                if (name.isEmpty()) continue
                manager.setCookie(url, "$name=; Max-Age=0; Path=$path$secure")
                if (name.startsWith("__Host-")) continue
                for (dom in domains) manager.setCookie(url, "$name=; Max-Age=0; Path=$path; Domain=$dom$secure")
            }
        }
    }

    /**
     * The cookie paths below "/" of the pages of [hosts] in the browsing history (newest 300 pages, at most 200 paths):
     * every folder that leads to a page and the page itself, each with and without its last "/", as
     * `deleteSiteCookies` in WebViewActivityPageChecks builds them. Blocks: call off the main thread.
     */
    private fun knownPaths(context: Context, hosts: List<String>): Set<String> {
        val paths = LinkedHashSet<String>()
        val patterns = hosts.flatMap { h -> listOf("https://$h/%", "http://$h/%") }
        var cursor: Cursor? = null
        try {
            cursor = ch.opumlabs.opumbrowser.db.book.DbBookHistory.get(context).readableDatabase.query(
                "DbBookHistory_table", arrayOf("_path"), patterns.joinToString(" OR ") { "_path LIKE ?" },
                patterns.toTypedArray(), null, null, "_time DESC", "300",
            )
            while (cursor.moveToNext() && paths.size < 200) {
                val url = cursor.getString(0) ?: continue
                val uri = try { android.net.Uri.parse(url) } catch (_: Exception) { null } ?: continue
                // LIKE also lets "_" in the host stand for any letter: only this site's pages
                if (uri.host?.lowercase() !in hosts) continue
                val path = uri.path ?: continue
                var at = path.indexOf('/', 1)
                while (at > 0) { addCookiePath(paths, path.substring(0, at)); at = path.indexOf('/', at + 1) }
                if (path.length > 1) addCookiePath(paths, path)
            }
        } catch (e: Exception) {
            AppLog.skipped("SiteData.knownPaths", e)
        }
        cursor?.close()
        paths.remove("/")
        return paths
    }

    /** Adds [path] with and without its last "/" (a cookie's path may be stored either way). */
    private fun addCookiePath(paths: MutableSet<String>, path: String) {
        paths.add(path.trimEnd('/').ifEmpty { "/" })
        paths.add(if (path.endsWith('/')) path else "$path/")
    }

    /** "Clear and reset" (call [clearData] on the main thread first, with a context for the cookies of sub-paths): permissions and the site's entries on the ad / pop-up / JavaScript lists. */
    fun clearAndReset(context: Context, host: String) {
        DbUtil.deleteWhere(DbBookPms.get(context).writableDatabase, "DbBookPms_table", "_path=?", arrayOf(host))
        for (code in intArrayOf(ADS, POPS, JS)) setListed(context, code, host, false)
    }
}
