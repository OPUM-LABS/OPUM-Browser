package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.ui.browser.BarFace
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import ch.opumlabs.opumbrowser.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.ui.state.AppState

import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.view.MyBarView.BarListener
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * The address editor row of the browser (what `MyAddrView` was): engine icon, the `MyEditAuto` text field, clear / copy /
 * delete icons and the configurable extra buttons, on a rounded field over the bar colour. Compose now. The activity's
 * fields and calls stay: [engineIcon]..[deleteIcon] are the four icons as [AddrIcon] state, [useExtraIds] sets the extra buttons, [applyColors] / [applyExtraTint] apply the
 * bar colours, [showExtras] shows or hides the extras, [setListener] gets their taps. The text field is still the real
 * `MyEditAuto` (hosted in an `AndroidView`): the activity wires its listeners, IME flags and autocomplete directly.
 * (`MyAddrView` stays for the address-button settings dialog, which previews a bar with its own icon views.)
 */
class EditorBar(context: Context) : ComposeOverlay(context) {
    val engineIcon = AddrIcon(this)
    val leftIcon = AddrIcon(this)
    val rightIcon = AddrIcon(this)
    val deleteIcon = AddrIcon(this)

    /** True when the bar is at the top of the screen (the separator line is drawn at the bottom then). */
    var editing: Boolean = false

    private var edit: MyEditAuto? = null
    private var listener: BarListener? = null
    private var extraIds by mutableStateOf<IntArray?>(null)
    private var extrasShown by mutableStateOf(true)
    private var extraTint by mutableIntStateOf(0)
    private var extraAlpha by androidx.compose.runtime.mutableFloatStateOf(1f)
    private var background by mutableIntStateOf(0)
    private var field by mutableIntStateOf(0)
    private var line by mutableIntStateOf(0)

    init {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setPage({ AppState.darkUi }) { Bar() }
    }

    /** The text field to host; call once before the bar is shown. */
    fun setEdit(field: MyEditAuto) { edit = field }

    fun setListener(barListener: BarListener?) { listener = barListener }

    /** Sets the configurable extra buttons (ids 0..2 are shown; others are hidden). */
    fun useExtraIds(ids: IntArray?) { extraIds = ids }

    /** Bar colours: [barColor] bar colour setting, [lineColor] accent, [transparent] the bar is transparent over the page, [newEditing] bar at the top. */
    fun applyColors(barColor: Int, lineColor: Int, transparent: Boolean, newEditing: Boolean, pill: Int = 0, tone: Int = 0) {
        // the address bar's own tone ([tone], see-through with glass and the transparency slider) and pill ([pill]), so
        // typing keeps the bar's look instead of a solid bar with a pill of the same white (owner, 2026-12-11)
        background = if (tone != 0) tone else if (transparent) 0 else if (barColor == 0) -1 else if (barColor == 1) 0xFF000000.toInt() else barColor
        field = if (pill != 0) pill else BarFace.pillColorFor(barColor, lineColor, false)
        line = if (!transparent && barColor == 0) 0x81E0E0E0.toInt() else 0
        editing = newEditing
    }

    /** Extra-button icon set, alpha and press colour for the bar colour [newExtraTint]. */
    fun applyExtraTint(newExtraTint: Int, tint: Int) {
        extraTint = newExtraTint
        extraAlpha = BarFace.pressScale(newExtraTint)
    }

    /** [shown]: the text is empty, so the extras (paste helpers) show; otherwise they hide. */
    fun showExtras(shown: Boolean) { extrasShown = shown }

    /** Releases the bar (the activity is going away). */
    fun release() {
        listener = null
        (edit?.parent as? ViewGroup)?.removeView(edit)
        edit = null
        engineIcon.release(); leftIcon.release(); rightIcon.release(); deleteIcon.release()
    }

    @Composable
    private fun px(value: Int): Dp = with(LocalDensity.current) { value.toDp() }

    @Composable
    private fun Slot(icon: AddrIcon, label: Int) {
        if (!icon.visible) return
        val text = stringResource(label)
        Box(
            Modifier.width(px(MainApp.dp48)).height(px(MainApp.dp48)).alpha(icon.alpha).clickable { icon.performClick() }
                .semantics { contentDescription = text; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = icon.bitmap
            // the engine's site icon, round like everywhere else ([ch.opumlabs.opumbrowser.ui.components.EngineLogo])
            if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.size(24.dp).clip(CircleShape))
            else if (icon.res != 0) {
                // The engine icons (magnifier logos, colour dots) exist only in the dark #212121 ink: on a dark bar (the
                // "_dark" icon set, extraTint != 0) tint them the light ink of the other bar icons (2026-11-22).
                val light = icon === engineIcon && extraTint != 0
                Image(painterResource(icon.res), null, colorFilter = if (light) ColorFilter.tint(Color(0xFFF1F1F1)) else null)
            }
        }
    }

    @Composable
    private fun Bar() {
        val rowHeight = px(MainApp.dp48)
        val editor = edit
        Box(Modifier.fillMaxSize().background(Color(background))) {
            Box(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = px(MainApp.dp4)).height(rowHeight - px(MainApp.dp8) * 2)
                // a full pill, like the address bar (2026-11-25)
                .background(Color(field), RoundedCornerShape(50)))
            if (line != 0) {
                Box(
                    Modifier.fillMaxWidth().height(px(MainApp.dp1)).background(Color(line))
                        .align(if (editing) Alignment.BottomCenter else Alignment.TopCenter),
                )
            }
            Row(Modifier.fillMaxWidth().height(rowHeight).align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                Slot(engineIcon, R.string.search_engine)
                if (editor != null) {
                    AndroidView(
                        factory = { _ ->
                            (editor.parent as? ViewGroup)?.removeView(editor)
                            editor
                        },
                        modifier = Modifier.weight(1f).height(rowHeight),
                    )
                } else Box(Modifier.weight(1f))
                Slot(leftIcon, R.string.clear_list)
                Slot(rightIcon, android.R.string.copy)
                Slot(deleteIcon, R.string.delete)
                val ids = extraIds
                if (ids != null && extrasShown) {
                    for (index in ids.indices) {
                        val id = ids[index]
                        if (id < 1 || id >= 3) continue // 0, the removed "https:// / www." menu
                        Box(
                            Modifier.width(px(MainApp.dp48)).height(rowHeight).alpha(extraAlpha)
                                .clickable { listener?.onItemClick(id, this@EditorBar, false) },
                            contentAlignment = Alignment.Center,
                        ) { Image(painterResource(ColorUtil.themeColorAt(id, extraTint)), null) }
                    }
                }
            }
        }
    }
}
