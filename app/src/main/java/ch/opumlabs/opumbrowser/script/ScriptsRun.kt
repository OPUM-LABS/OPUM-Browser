package ch.opumlabs.opumbrowser.script

import java.util.concurrent.ConcurrentHashMap

/**
 * The userscripts put into one page, each with the site it was put in on (2026-12-10, code review). The bridge's
 * userscript calls (stored values, resources, requests, new tabs, clipboard) carry a guard value that is written into
 * the page's own JavaScript, so a hostile page could copy it; with this a call only works for a script that really
 * runs on the page's current site, so such a page cannot read what a script stored for another site.
 * The bridge asks from its own thread, the page is set up on the main thread.
 */
class ScriptsRun {
    @Volatile
    private var site: String? = null
    private val ran = ConcurrentHashMap<String, String>()

    /** The page now shows [host] (each time userscripts are put in, also when none match). */
    fun pageAt(host: String?) {
        site = host.orEmpty()
    }

    /** The script [name] / [namespace] was put into the page on [host]. */
    fun ran(name: String?, namespace: String?, host: String?) {
        ran[key(name, namespace)] = host.orEmpty()
    }

    /** Whether the script may use its calls: it was put into this page on the site the page shows now. */
    fun mayUse(name: String?, namespace: String?): Boolean {
        if (name.isNullOrEmpty()) return false
        val now = site ?: return false
        return ran[key(name, namespace)] == now
    }

    private fun key(name: String?, namespace: String?) = name.orEmpty() + '\u0000' + namespace.orEmpty()
}
