package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.view.View
import android.widget.PopupWindow
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.isKoreanLocale
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.web.WebSearch
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The search-engine menu under the address editor's engine icon: the built-in engines that are switched on (in the order
 * the settings use), then the custom ones with their saved icon or colour dot. Compose now, in an anchored
 * [PopupWindow]; constructor, [MyEngineListener] and the [MyPopupWrap] contract are as before: [dismissNow] releases the menu and
 * tells the listener (the activity forgets the menu and goes back to normal), [dismiss] closes it; picking an engine reports
 * `b(index, colour, url template)` (built-in engines have index < 100, custom ones 100 + id) and then closes.
 * [view] was the window the old popup covered and [dark] the bar's colour flag; neither is needed for the Material popup.
 */
class MyEngineMenu(
    mainActivity: MainActivity?,
    view: View?,
    anchorView: View?,
    dark: Boolean,
    myEngineListener: MyEngineListener?,
) : MyPopupWrap() {
    interface MyEngineListener {
        fun onClose()
        fun onPick(engine: Int, color: Int, url: String?)
    }

    /** The popup's content view: a [ComposeOverlay] so the popup window gets its own Compose owners. */
    private class Content(context: android.content.Context) : ComposeOverlay(context) {
        fun set(content: @androidx.compose.runtime.Composable () -> Unit) = setPage({ AppState.darkUi }, content)
    }

    private class Entry(val index: Int, val name: String?, val nameRes: Int, val iconRes: Int, val icon: ImageBitmap?)

    private var activity: MainActivity? = mainActivity
    private var listener: MyEngineListener? = myEngineListener
    private var popup: PopupWindow? = null
    private var closing = false

    init {
        val host = mainActivity
        val anchor = anchorView
        if (host == null || anchor == null) {
            dismissNow()
        } else {
            // The menu takes the focus, which closes the keyboard and moves a bottom address bar down. Close it first
            // and wait for the bar to settle, so the menu opens at the bar's final place, not in mid-screen.
            val keyboard = androidx.core.view.ViewCompat.getRootWindowInsets(anchor)
                ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
            if (keyboard) {
                val imm = host.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.hideSoftInputFromWindow(anchor.windowToken, 0)
            }
            Background.run(host) {
                val entries = loadEntries(host)
                anchor.post { if (keyboard) whenSettled(anchor) { show(host, anchor, entries) } else show(host, anchor, entries) }
            }
        }
    }

    /** Runs [then] once the keyboard is gone and [anchor] has stayed put for a frame or two (at most about a second). */
    private fun whenSettled(anchor: View, then: () -> Unit) {
        val last = IntArray(2) { Int.MIN_VALUE }
        var steady = 0
        var tries = 0
        val check = object : Runnable {
            override fun run() {
                if (activity == null) return
                val spot = IntArray(2)
                anchor.getLocationInWindow(spot)
                val imeGone = androidx.core.view.ViewCompat.getRootWindowInsets(anchor)
                    ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) != true
                steady = if (imeGone && spot[1] == last[1]) steady + 1 else 0
                last[0] = spot[0]; last[1] = spot[1]
                if (steady >= 2 || ++tries > 30) then() else anchor.postDelayed(this, 32)
            }
        }
        anchor.postDelayed(check, 32)
    }

    /** Built-in (enabled) engines in the settings order, then custom engines with their icon. Off the main thread. */
    private fun loadEntries(host: MainActivity): List<Entry> {
        val list = ArrayList<Entry>()
        try {
            val reordered = isKoreanLocale()
            val enabled = MainUtil.zoneFlags()
            for (k in 0 until MainConst.engineNames.size) {
                val engine = if (reordered) MainConst.engineOrderKo[k] else k
                if (engine >= 0 && engine < enabled.size && enabled[engine]) {
                    list.add(Entry(engine, null, MainConst.engineNames[engine], MainConst.engineIcons[engine], null))
                }
            }
            val custom = DbBookSearch.engines(host)
            if (custom != null) {
                for (entry in custom) {
                    val sch = entry ?: continue
                    var res = 0
                    var bitmap: Bitmap? = null
                    if (sch.color != 0) {
                        res = DbBookSearch.iconRes(sch.color)
                    } else {
                        var icon = DbBookSearch.cachedIcon(sch.engineUrl)
                        if (!ImageUtil.isBitmapOk(icon)) {
                            icon = DbBookSearch.iconById(host, sch.id)
                            if (ImageUtil.isBitmapOk(icon)) DbBookSearch.cacheEngineIcon(sch.engineUrl, icon)
                        }
                        if (ImageUtil.isBitmapOk(icon)) bitmap = icon else res = DbBookSearch.iconRes(-65536)
                    }
                    list.add(Entry(sch.id.toInt() + 100, sch.name, 0, res, bitmap?.asImageBitmap()))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("MyEngineMenu.loadEntries", e)
        }
        return list
    }

    private fun show(host: MainActivity, anchor: View, entries: List<Entry>) {
        if (activity == null) return
        try {
            // An address bar in the lower half (bottom bar, single bar) opens the menu upwards: below it there is no room,
            // and the popup can't be measured before it is composed, so it fills the space above the bar with the menu at
            // its foot. The list is mirrored then, like the suggestions, so the first engine sits next to the bar.
            val spot = IntArray(2)
            anchor.getLocationInWindow(spot)
            val upward = spot[1] + anchor.height / 2 > anchor.rootView.height / 2
            val shown = if (upward) entries.reversed() else entries
            val content = Content(host)
            content.set {
                val menu = @androidx.compose.runtime.Composable {
                    Surface(
                        shape = RoundedCornerShape(12.dp), tonalElevation = 3.dp, shadowElevation = 8.dp,
                        modifier = Modifier.padding(8.dp),
                    ) {
                        val scroll = rememberScrollState()
                        if (upward) androidx.compose.runtime.LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
                        androidx.compose.foundation.layout.Column(
                            Modifier.widthIn(min = 200.dp, max = 300.dp).heightIn(max = 420.dp).verticalScroll(scroll),
                        ) {
                            for (entry in shown) {
                                Row(
                                    Modifier.fillMaxWidth().clickable { pick(entry.index) }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (entry.icon != null) {
                                        Image(entry.icon, contentDescription = null, modifier = Modifier.size(24.dp))
                                    } else if (entry.index < 10) {
                                        // the glyph (dark ink only) tinted for the menu until the site icon is there
                                        ch.opumlabs.opumbrowser.ui.components.EngineLogo(entry.index, 24.dp) {
                                            androidx.compose.material3.Icon(painterResource(entry.iconRes), contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else if (entry.iconRes != 0) {
                                        Image(painterResource(entry.iconRes), contentDescription = null, modifier = Modifier.size(24.dp))
                                    }
                                    Text(
                                        entry.name ?: stringResource(entry.nameRes), style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (upward) {
                    // the empty part above the menu belongs to the popup: a tap there closes it like a tap outside
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxSize().clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) { dismiss() },
                        contentAlignment = Alignment.BottomStart,
                    ) { menu() }
                } else {
                    menu()
                }
            }
            val wrap = android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            val window = PopupWindow(content, wrap, if (upward) spot[1] else wrap, true)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
            window.setOnDismissListener { dismissNow() }
            popup = window
            if (upward) {
                window.isClippingEnabled = false
                window.showAtLocation(anchor, android.view.Gravity.TOP or android.view.Gravity.START, spot[0], 0)
            } else {
                window.showAsDropDown(anchor, 0, 0)
            }
        } catch (_: Exception) {
            dismissNow()
        }
    }

    private fun pick(index: Int) {
        listener?.let { listenerNow ->
            if (index < 100) {
                listenerNow.onPick(index, 0, null)
            } else {
                val item = WebSearch.instance().engineById((index - 100).toLong())
                if (item != null) listenerNow.onPick(index, item.color, item.engineUrl) else listenerNow.onPick(4, 0, null)
            }
        }
        dismiss()
    }

    /** Releases the menu and tells the listener, once. */
    override fun dismissNow() {
        val host = activity
        activity = null
        if (host == null) return
        val window = popup
        popup = null
        try { window?.dismiss() } catch (_: Exception) {}
        val listenerNow = listener
        listener = null
        listenerNow?.onClose()
    }

    /** Closes the menu (the old one animated out first). */
    override fun dismiss() {
        if (closing) return
        closing = true
        dismissNow()
    }
}
