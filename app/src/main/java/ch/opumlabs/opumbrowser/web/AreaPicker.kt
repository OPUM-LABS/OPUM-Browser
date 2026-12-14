package ch.opumlabs.opumbrowser.web

import android.app.Activity
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookUser
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.dialog.DialogEditArea
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.ui.browser.AreaBar
import ch.opumlabs.opumbrowser.web.filter.UboFilter
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.math.hypot

/** What the page script has marked: the rule ([css]) and how many parts it fits, see `assets/js/area.js`. */
class AreaMark(
    val css: String, val attrs: List<String>, val count: Int, val alike: Int, val similar: Boolean,
    val smaller: Boolean, val larger: Boolean,
) {
    companion object {
        /** [value] as `evaluateJavascript` gives it: a JSON string that holds JSON; null when nothing is marked. */
        fun of(value: String?): AreaMark? = try {
            val json = JSONObject(JSONTokener(value.orEmpty()).nextValue() as String)
            val list = json.optJSONArray("attrs") ?: JSONArray()
            AreaMark(
                json.getString("css"), List(list.length()) { list.getString(it) }, json.getInt("count"), json.getInt("alike"),
                json.getBoolean("similar"), json.getBoolean("smaller"), json.getBoolean("larger"),
            ).takeIf { it.css.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Picks parts of a page with the finger (2026-12-14, replaces the small icon toolbar and its scripts): a tap marks a part,
 * the [bar] at the bottom makes the mark smaller or larger and hides it at once, with undo; what is hidden becomes a user
 * filter rule of the site. With [onWatch] it only hands over the marked part ("Watch this page").
 *
 * Used by the browser ([WebViewActivity.startAreaPicker]) and the web sheet. [page] and [address] are asked each time.
 */
class AreaPicker(
    private val activity: Activity,
    private val page: () -> WebNestView?,
    private val address: () -> Pair<String?, String?>,
    private val onWatch: ((String) -> Unit)?,
    private val onClose: () -> Unit,
) {
    private class Hidden(val key: Int, val id: Long)

    val watching: Boolean get() = onWatch != null
    var mark by mutableStateOf<AreaMark?>(null)
        private set
    /** Hidden in this round, newest last (for undo). */
    private var hidden by mutableStateOf<List<Hidden>>(emptyList())
    val canUndo: Boolean get() = hidden.isNotEmpty()
    /** The Web Filter is off here: the rule is kept, but the part comes back with the next load. */
    var filterOff by mutableStateOf(false)
        private set
    val bar = AreaBar(activity, this)
    private var details: DialogEditArea? = null
    private var count = 0
    private var alive = true
    private val context: Context = activity.applicationContext

    /** Starts on the page; [pressed]: at the place ([x], [y], in the page) of a long press. */
    @android.annotation.SuppressLint("ClickableViewAccessibility") // picks a part under the finger: there is no click to perform
    fun start(pressed: Boolean, x: Float = 0f, y: Float = 0f) {
        val view = page() ?: return
        view.evaluateJavascript(JsAssets.text("area") + if (watching) ";window.sbPick.exact();" else "", null)
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var still = false
        view.setOnTouchListener { touched, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = event.x; downY = event.y; still = true }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> still = false
                MotionEvent.ACTION_MOVE -> if (hypot(event.x - downX, event.y - downY) > slop) still = false
                MotionEvent.ACTION_UP -> if (still) pick(event.x / touched.width, event.y / touched.height)
            }
            false
        }
        if (!pressed) return
        view.evaluateJavascript("window.sbPick.pressed()") { value ->
            val found = AreaMark.of(value)
            if (found != null) mark = found else if (view.width > 0 && view.height > 0) pick(x / view.width, y / view.height)
        }
    }

    /** Ends: the marks go, what was hidden stays hidden. */
    fun stop() {
        if (!alive) return
        alive = false
        closeDetails()
        page()?.let {
            it.setOnTouchListener(null)
            it.evaluateJavascript("if(window.sbPick)window.sbPick.stop();", null)
        }
    }

    private fun run(call: String) {
        page()?.evaluateJavascript("window.sbPick?window.sbPick.$call:null") { if (alive) mark = AreaMark.of(it) }
    }

    private fun pick(x: Float, y: Float) = run("pick($x,$y)")

    fun larger() = run("larger()")

    fun smaller() = run("smaller()")

    fun similar(on: Boolean) = run("alike($on)")

    fun close() = onClose()

    /** The bar's main button: hides the marked part, or hands it to the watch sheet. */
    fun apply() {
        val css = mark?.css ?: return
        val watch = onWatch
        if (watch != null) watch(css) else hide(css)
    }

    private fun hide(css: String) {
        val (url, host) = address()
        val site = UrlUtil.stripHostPrefix(host)
        if (site.isNullOrEmpty()) return
        val key = ++count
        mark = null
        page()?.evaluateJavascript("window.sbPick.hide($key,${JSONObject.quote(css)})", null)
        filterOff = !BrowserSettings.adsBlock.value || DataBookAds.instance(context).hasSiteOf(url, host)
        Background.run(context) {
            val id = addRule(context, site, css)
            if (id != 0L) activity.runOnUiThread { hidden = hidden + Hidden(key, id) }
        }
    }

    /** Shows the part hidden last again and forgets its rule. */
    fun undo() {
        val last = hidden.lastOrNull() ?: return
        hidden = hidden.dropLast(1)
        page()?.evaluateJavascript("window.sbPick.unhide(${last.key})", null)
        Background.run(context) { removeRule(context, last.id) }
    }

    /** The rule behind the mark, to edit it by hand; the page shows what it fits while it changes. */
    fun openDetails() {
        val now = mark ?: return
        if (details != null) return
        val (_, host) = address()
        details = DialogEditArea(
            activity, UrlUtil.stripHostPrefix(host).orEmpty(), now.css, now.attrs,
            onChange = { run("show(${JSONObject.quote(it)})") }, onHide = { hide(it) },
        ).also { it.setOnDismissListener { details = null } }
    }

    fun closeDetails() {
        details?.dismiss()
        details = null
    }

    /** The details are open (the browser shows no second sheet then). */
    val detailsOpen: Boolean get() = details != null

    companion object {
        /** Saves "[site]##[css]" as a user filter rule and returns its id, 0 when it failed. In the background. */
        fun addRule(context: Context, site: String, css: String): Long {
            val rule = DbBookUser.saveRule(context, 0L, site, "$site##$css") ?: return 0L
            DataBookUser.instance(context).putItem(rule)
            DataBookFilter.instance(context).putItem(DbBookFilter.addPathItem(context, "sb_user_filter_path", "sb_user_filter_path"))
            UboFilter.onListsChanged(context)
            return rule.id
        }

        fun removeRule(context: Context, id: Long) {
            try {
                DbUtil.deleteById(DbBookUser.get(context).writableDatabase, "DbBookUser_table", id)
                DataBookUser.instance(context).removeId(id)
                UboFilter.onListsChanged(context)
            } catch (e: Exception) {
                AppLog.skipped("AreaPicker.removeRule", e)
            }
        }
    }
}
