package ch.opumlabs.opumbrowser.web.filter

import android.content.Context
import android.net.Uri
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * What the web filter did on the page each WebView shows, for the Web Filter dialog (`DialogSetAdblock`), like the
 * popup of the uBlock Origin extension: requests checked / blocked per domain and tracking parameters removed. A page's
 * numbers start with its main-frame request (`WebClean.intercept`); requests of later in-page navigations add to them.
 * Also keeps the number of requests blocked since install or the last [reset] (`AlbumSettings.uboBlockedTotal`, saved now and then) and
 * today (`uboBlockedToday`, for the "Trackers blocked" home tile).
 * Only what passes the filter is counted: nothing while the Ad blocker is off or the site is allowed.
 */
object PageStats {
    class Domain(val host: String, val requests: Int, val blocked: Int)

    /** A copy of one page's numbers. */
    class Snapshot(
        val pageUrl: String?,
        val requests: Int,
        val blocked: Int,
        val paramsRemoved: Int,
        /** Domains by blocked count, then request count. */
        val domains: List<Domain>,
    )

    private class Counter {
        var requests = 0
        var blocked = 0
    }

    private class Page(val url: String?) {
        var requests = 0
        var blocked = 0
        var paramsRemoved = 0
        val domains = LinkedHashMap<String, Counter>()
    }

    private val pages = WeakHashMap<Any, Page>()

    /** Clean URL → parameters removed, for the page load that follows a stripped address. */
    private val pendingParams = ConcurrentHashMap<String, Int>()

    private val total = AtomicLong(-1L)
    private val unsaved = AtomicLong()
    /** The day [today] counts ([java.time.LocalDate.toEpochDay]); −1 until read from the settings. */
    private var day = -1L
    private var today = 0L
    /** The last days' numbers, read with [loadTotal]. */
    private var week: WeekCounts? = null

    /** A main-frame request for [url] in [view]: the page's numbers start again (counting [url] itself). */
    @JvmStatic
    fun startPage(view: Any?, url: String?) {
        if (view == null) return
        val page = Page(url)
        if (url != null) page.paramsRemoved = pendingParams.remove(url) ?: 0
        if (pendingParams.size > 32) pendingParams.clear()
        synchronized(pages) { pages[view] = page }
    }

    /** One request of [view]'s page, [blocked] or not. */
    @JvmStatic
    fun note(context: Context?, view: Any?, url: String?, blocked: Boolean) {
        if (view == null || url == null) return
        val host = UrlUtil.hostOfUrl(url, false)
        if (host.isNullOrEmpty()) return
        synchronized(pages) {
            val page = pages[view] ?: Page(null).also { pages[view] = it }
            page.requests++
            val domain = page.domains.getOrPut(host) { Counter() }
            domain.requests++
            if (blocked) {
                page.blocked++
                domain.blocked++
            }
        }
        if (blocked) addTotal(context)
    }

    /** [original] was replaced by [clean] (tracking parameters removed): counted for the page that loads [clean]. */
    @JvmStatic
    fun noteCleaned(original: String?, clean: String?) {
        if (original == null || clean == null) return
        val removed = paramCount(original) - paramCount(clean)
        if (removed > 0) {
            pendingParams[clean] = removed
            loadTotal()
            synchronized(this) { week?.add(java.time.LocalDate.now().toEpochDay(), cleaned = removed.toLong()) }
            unsaved.incrementAndGet()
        }
    }

    /** Query parameters in [url]. */
    @JvmStatic
    fun paramCount(url: String): Int = try {
        Uri.parse(url).queryParameterNames.size
    } catch (_: Exception) {
        0
    }

    /** [view]'s page numbers, or null when nothing was counted for it. */
    @JvmStatic
    fun snapshot(view: Any?): Snapshot? {
        if (view == null) return null
        synchronized(pages) {
            val page = pages[view] ?: return null
            val domains = page.domains.map { Domain(it.key, it.value.requests, it.value.blocked) }
                .sortedWith(compareByDescending<Domain> { it.blocked }.thenByDescending { it.requests })
            return Snapshot(page.url, page.requests, page.blocked, page.paramsRemoved, domains)
        }
    }

    /** Requests blocked since install. */
    @JvmStatic
    fun totalBlocked(context: Context?): Long {
        loadTotal()
        save(context)
        return total.get().coerceAtLeast(0L)
    }

    /** Requests blocked today (local time). */
    @JvmStatic
    fun blockedToday(context: Context?): Long {
        loadTotal()
        save(context)
        synchronized(this) {
            rollDay()
            return today
        }
    }

    /** The [count] days up to today: requests blocked and tracking parameters removed, oldest first. */
    @JvmStatic
    fun lastDays(context: Context?, count: Int): List<WeekCounts.Day> {
        loadTotal()
        save(context)
        synchronized(this) {
            rollDay()
            return week?.last(count, day) ?: emptyList()
        }
    }

    /** Sets every kept number back to 0 (today, the week, the total); they count from now on. The open pages keep theirs. */
    fun reset(context: Context?) {
        loadTotal()
        total.set(0L)
        synchronized(this) {
            rollDay()
            today = 0L
            week = WeekCounts.parse(null)
        }
        unsaved.incrementAndGet()
        save(context)
        AlbumSettings.edit(context?.applicationContext) { set(AlbumSettings.uboResetTime, System.currentTimeMillis()) }
    }

    /** What the total counts from: "Blocked since install", or since the day of the last [reset]. */
    fun totalLabel(context: Context): String {
        val time = AlbumSettings.uboResetTime.value
        if (time <= 0L) return context.getString(R.string.ubo_sum_total)
        return context.getString(R.string.blocked_since, java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(time)))
    }

    private fun loadTotal() {
        if (total.get() < 0L) total.compareAndSet(-1L, AlbumSettings.uboBlockedTotal.value)
        synchronized(this) {
            if (day < 0L) {
                day = AlbumSettings.uboBlockedDay.value
                today = AlbumSettings.uboBlockedToday.value
            }
            if (week == null) {
                // a counted day from before the week was kept starts it
                week = WeekCounts.parse(AlbumSettings.uboWeek.value).also { if (!it.has(day) && today > 0L) it.add(day, blocked = today) }
            }
        }
    }

    /** A new day started since [today] was counted: it starts at 0. Call while holding the lock. */
    private fun rollDay() {
        val now = java.time.LocalDate.now().toEpochDay()
        if (day != now) {
            day = now
            today = 0L
        }
    }

    private fun addTotal(context: Context?) {
        loadTotal()
        total.incrementAndGet()
        synchronized(this) {
            rollDay()
            today++
            week?.add(day, blocked = 1L)
        }
        if (unsaved.incrementAndGet() >= 50) save(context)
    }

    private fun save(context: Context?) {
        if (unsaved.getAndSet(0) == 0L) return
        val app = context?.applicationContext
        // settings are written on the main thread (requests are counted on WebView's network threads)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val (d, t) = synchronized(this) { day to today }
            val w = synchronized(this) { week?.format() }
            AlbumSettings.edit(app) {
                set(AlbumSettings.uboBlockedTotal, total.get().coerceAtLeast(0L))
                if (w != null) set(AlbumSettings.uboWeek, w)
                if (d >= 0L) {
                    set(AlbumSettings.uboBlockedDay, d)
                    set(AlbumSettings.uboBlockedToday, t)
                }
            }
        }
    }
}
