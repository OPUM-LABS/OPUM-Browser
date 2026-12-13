package ch.opumlabs.opumbrowser.view

import androidx.compose.ui.graphics.toArgb
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.view.PopMenuItem

/**
 * The app's small anchored menus (rotation, speed, tab and quick menus, …): a list of [PopMenuItem]s with an optional
 * icon ([PopMenuItem.iconRes]), the label ([PopMenuItem.titleRes] string resource or [PopMenuItem.title] text), a check
 * mark ([PopMenuItem.isChecked]), a switch ([PopMenuItem.isChecked] with [PopMenuItem.isShown]) or a radio button in
 * front ([PopMenuItem.isRadio], one choice of several), and dimmed disabled
 * rows ([PopMenuItem.isDisabled]). Compose since 2026-11-16 (Material 3 surface in an anchored [PopupWindow]); the
 * constructor, [MyPopupListener] and the [MyPopupWrap] contract are unchanged:
 * - a row tap calls [MyPopupListener.onItem]; when it returns true the menu closes;
 * - [dismissNow] releases the menu and tells the listener ([MyPopupListener.onClose]), [dismiss] closes it; tapping
 *   outside or Back closes it too;
 * - [isChecked] tells whether the row with an id is checked; [menuKind] = 3 opens it at the anchor's end;
 * - `view` is the window the menu belongs to and `dark` the dark flag.
 */
class MyPopupMenu(
    mainActivity: android.app.Activity?,
    view: View?,
    anchorAt: View?,
    menuItems: List<PopMenuItem>?,
    dark: Boolean,
    myPopupListener: MyPopupListener?
) : MyPopupWrap() {
    interface MyPopupListener {
        fun onClose()
        fun onItem(view: View?, id: Int): Boolean
    }

    /** Placement: 3 = at the anchor's end (others: the default drop-down). */
    var menuKind: Int = 0
    /** Speech-bubble outline with a tail pointing at the anchor (the address menu; set right after construction, the
     *  menu opens on the next frame). Not for [menuKind] 3. */
    var bubble: Boolean = false
    /** The part of the anchor the menu belongs to, in the anchor's pixels: the bubble opens centred on it (the grip of a
     *  split's divider, drawn by the page area). Null: the whole anchor, from its left edge. */
    var anchorPart: android.graphics.Rect? = null
    private val TAIL_DP = 14

    private class Content(context: android.content.Context) : ComposeOverlay(context) {
        fun set(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) = setPage({ dark }, content)
    }

    private var activity: android.app.Activity? = mainActivity
    private var anchor: View? = anchorAt
    private val items: List<PopMenuItem> = menuItems ?: emptyList()
    private val dark = dark
    private var listener: MyPopupListener? = myPopupListener
    private var popup: PopupWindow? = null
    private var closing = false

    init {
        val host = mainActivity
        val a = anchorAt
        if (host == null || a == null) {
            dismissNow()
        } else {
            // the old menu opened on the next frame, after the caller set [menuKind]
            a.post { show(host, a) }
        }
    }

    private fun show(host: android.app.Activity, anchorView: View) {
        if (activity == null) return
        try {
            val withIcons = items.any { it.iconRes != 0 }
            // Open above the anchor when it sits in the lower half of the screen (bars at the bottom). PopupWindow only
            // flips by itself when it knows the height, which a Compose menu does not have before it is drawn, so the
            // address menu opened downward and was cut off below the bottom bar (2026-11-20).
            val density = host.resources.displayMetrics.density
            val tailDp = if (bubble && menuKind != 3) TAIL_DP else 0
            val menuPx = ((minOf(items.size * 52, 480) + 16 + tailDp) * density).toInt()
            val where = IntArray(2)
            anchorView.getLocationOnScreen(where)
            val screenH = host.resources.displayMetrics.heightPixels
            val part = anchorPart
            val partTop = where[1] + (part?.top ?: 0)
            val partBottom = where[1] + (part?.bottom ?: anchorView.height)
            val up = (partTop + partBottom) / 2 > screenH / 2 && partBottom + menuPx > screenH
            // speech bubble: the tail points at the anchor's middle (the popup starts at the anchor's left edge and the
            // surface 8 dp further in); the tip reaches to 2 dp from the anchor
            val widthPx = menuWidth(host).value * density
            val tailX = if (part != null) widthPx / 2 else anchorView.width / 2f - 8 * density
            val gap = if (tailDp != 0) (6 * density).toInt() else 0
            val content = Content(host)
            content.set(dark) {
                val shape = if (tailDp != 0) BubbleShape(12.dp, tailDp.dp, tailX, tailOnTop = !up) else RoundedCornerShape(12.dp)
                // glass look ([ch.opumlabs.opumbrowser.main.Glass]): a little see-through with a light edge and a softer
                // shadow (a full shadow would show through as a dark cloud); no blur behind such a small menu
                val glass = ch.opumlabs.opumbrowser.main.Glass.on()
                val tone = MaterialTheme.colorScheme.surfaceContainer
                Surface(
                    shape = shape, tonalElevation = 3.dp, shadowElevation = if (glass) 2.dp else 8.dp,
                    color = if (glass) tone.copy(alpha = ch.opumlabs.opumbrowser.main.Glass.menuOpacity(ch.opumlabs.opumbrowser.pref.store.EditorSettings.topAlpha.value)) else MaterialTheme.colorScheme.surface,
                    // a see-through colour is not a theme colour, so the text colour is not found by itself
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = if (glass) androidx.compose.foundation.BorderStroke(1.dp, Color(ch.opumlabs.opumbrowser.main.Glass.edgeFor(tone.toArgb()))) else null,
                    modifier = Modifier.padding(8.dp),
                ) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.padding(top = if (tailDp != 0 && !up) tailDp.dp else 0.dp, bottom = if (tailDp != 0 && up) tailDp.dp else 0.dp)
                            .width(menuWidth(host)).heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                    ) {
                        for (item in items) Row(item, withIcons)
                    }
                }
            }
            val window = PopupWindow(content, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(0))
            window.setOnDismissListener { dismissNow() }
            popup = window
            val yOff = if (up) partTop - where[1] - anchorView.height - menuPx + gap else partBottom - where[1] - anchorView.height - gap
            val xOff = if (part != null) (part.exactCenterX() - widthPx / 2 - 8 * density).toInt() else 0
            if (menuKind == 3) {
                window.showAsDropDown(anchorView, 0, yOff, Gravity.END)
            } else {
                window.showAsDropDown(anchorView, xOff, yOff, if (part != null) Gravity.TOP or Gravity.LEFT else Gravity.TOP or Gravity.START)
            }
        } catch (_: Exception) {
            dismissNow()
        }
    }

    /** Rounded box with a triangular tail on its top or bottom edge at [tailX] px (kept clear of the corners). */
    private class BubbleShape(
        private val radius: androidx.compose.ui.unit.Dp,
        private val tail: androidx.compose.ui.unit.Dp,
        private val tailX: Float,
        private val tailOnTop: Boolean,
    ) : androidx.compose.ui.graphics.Shape {
        override fun createOutline(
            size: androidx.compose.ui.geometry.Size,
            layoutDirection: androidx.compose.ui.unit.LayoutDirection,
            density: androidx.compose.ui.unit.Density,
        ): androidx.compose.ui.graphics.Outline {
            val r = with(density) { radius.toPx() }
            val t = with(density) { tail.toPx() }
            val top = if (tailOnTop) t else 0f
            val bottom = if (tailOnTop) size.height else size.height - t
            val half = t * 1.2f
            val cx = tailX.coerceIn(r + half, (size.width - r - half).coerceAtLeast(r + half))
            val box = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, top, size.width, bottom, androidx.compose.ui.geometry.CornerRadius(r)))
            }
            val tip = androidx.compose.ui.graphics.Path().apply {
                if (tailOnTop) {
                    moveTo(cx - half, top + 1f); lineTo(cx, 0f); lineTo(cx + half, top + 1f)
                } else {
                    moveTo(cx - half, bottom - 1f); lineTo(cx, size.height); lineTo(cx + half, bottom - 1f)
                }
                close()
            }
            return androidx.compose.ui.graphics.Outline.Generic(
                androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Union, box, tip)
            )
        }
    }

    /** 196 dp, or wider (up to 300 dp) for long labels; each row counts its icon and switch (a label with both wrapped). */
    private fun menuWidth(host: android.app.Activity): androidx.compose.ui.unit.Dp {
        val withIcons = items.any { it.iconRes != 0 }
        var wanted = 0
        for (item in items) {
            val s = if (item.titleRes != 0) host.getString(item.titleRes) else item.title
            // about 9 dp per character at the menu text size, the row's padding, and its icon / switch / check
            val row = 9 * (s?.length ?: 0) + 64 + (if (withIcons || item.isRadio) 40 else 0) + (if (item.isShown) 64 else if (item.isChecked && !item.isRadio) 32 else 0)
            if (row > wanted) wanted = row
        }
        return wanted.coerceIn(196, 300).dp
    }

    @androidx.compose.runtime.Composable
    private fun Row(item: PopMenuItem, withIcons: Boolean) {
        val enabled = !item.isDisabled
        Row(
            Modifier.fillMaxWidth().height(52.dp).alpha(if (enabled) 1f else 0.2f)
                .then(if (enabled) Modifier.clickable { pick(item.id) } else Modifier)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.isRadio) {
                androidx.compose.material3.RadioButton(selected = item.isChecked, onClick = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
            } else if (item.iconRes != 0) {
                Icon(painterResource(item.iconRes), contentDescription = null, tint = if (item.iconTinted) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
            } else if (withIcons) {
                Spacer(Modifier.width(40.dp))
            }
            Text(
                if (item.titleRes != 0) stringResource(item.titleRes) else item.title ?: "",
                style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.isShown) {
                Switch(checked = item.isChecked, onCheckedChange = null, modifier = Modifier.padding(start = 8.dp))
            } else if (item.isChecked && !item.isRadio) {
                Icon(painterResource(R.drawable.outline_check_black_24), contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp).size(24.dp))
            }
        }
    }

    private fun pick(id: Int) {
        val l = listener ?: return
        if (l.onItem(anchor, id)) dismiss()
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
        anchor = null
        listenerNow?.onClose()
    }

    /** Closes the menu. */
    override fun dismiss() {
        if (closing) return
        closing = true
        dismissNow()
    }

    /** Whether the row with [id] is checked. */
    fun isChecked(id: Int): Boolean = items.firstOrNull { it.id == id }?.isChecked ?: false

}

/** Row model of [MyPopupMenu] and of the menus that build item lists for it (was nested in `MyPopupAdapter`). */
class PopMenuItem {
    constructor() : super()

    var id: Int = 0
    var iconRes: Int = 0
    /** The icon takes the menu's colour (one drawable for light and dark); else it is drawn in its own colours. */
    var iconTinted: Boolean = false
    var titleRes: Int = 0
    var title: String? = null
    var isChecked: Boolean = false
    var isShown: Boolean = false
    var isDisabled: Boolean = false
    /** One choice of several: a radio button in front, selected when [isChecked]. */
    var isRadio: Boolean = false

    constructor(id: Int, titleRes: Int) {
        this.id = id
        this.titleRes = titleRes
    }

    constructor(id: Int, title: String?) {
        this.id = id
        this.title = title
    }

    constructor(id: Int, titleRes: Int, checked: Boolean) {
        this.id = id
        this.titleRes = titleRes
        this.isChecked = checked
    }

    constructor(title: String?, checked: Boolean, id: Int) {
        this.id = id
        this.title = title
        this.isChecked = checked
    }

    constructor(id: Int, iconRes: Int, title: String?) {
        this.id = id
        this.iconRes = iconRes
        this.title = title
    }
}

/** What the activity can close or update while a popup menu is open (was `view/MyPopupWrap.kt`). */
open class MyPopupWrap {
    open fun dismissNow() {
    }

    open fun dismiss() {
    }
}
