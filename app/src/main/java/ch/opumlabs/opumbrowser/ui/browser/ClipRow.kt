package ch.opumlabs.opumbrowser.ui.browser

import ch.opumlabs.opumbrowser.main.Background
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.UrlExtract.hasKnownScheme
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The "Copied text" row of the address editor (QuickSearch), Compose since 2026-11-17 (was `view/MyClipView`).
 * The logic is the old one: tapping the row opens the clipboard text ([MyClipListener.onOpenText]), the arrow fills the editor
 * with it ([MyClipListener.onFillText], a space added when it is not a URL), the eye shows a 100-character preview instead of
 * "Copied text"; the clipboard is read in the background. Fields and calls keep their old names for QuickSearch:
 * [darkColor] dark-page flag, [roundOn] round corners allowed, [reversedOrder] reversed (bar at the bottom), [clipListener]
 * listener.
 */
class ClipRow(context: Context) : ComposeOverlay(context) {
    interface MyClipListener {
        fun onOpenText(clipText: String?)

        fun onFillText(clipText: String?)
    }

    var appContext: Context? = context
    var darkColor: Boolean = false
    var roundOn: Boolean = false
    var reversedOrder: Boolean = false
    var clipListener: MyClipListener? = null
    var clipText: String? = null
    var subText: String? = null

    private var built by mutableStateOf(false)
    private var busy = false
    private var loading = false
    private var rounded = false

    private var preview by mutableStateOf(false)
    private var previewText by mutableStateOf<String?>(null)
    private var dark by mutableStateOf(false)
    private var reversed by mutableStateOf(false)
    private var label by mutableStateOf(true)

    init {
        setPage({ dark }) { Content() }
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        if (!built) return
        CopiedTextRow(
            text = if (!label) "" else if (preview) (previewText ?: "") else stringResource(R.string.copied_text),
            preview = preview, reversed = reversed, onOpen = { open() }, onTogglePreview = { togglePreview() }, onFill = { fill() },
            modifier = Modifier.fillMaxSize(),
        )
    }

    private fun readClip() {
        clipText = FileNames.clipboardText(appContext)
        clipSub()
    }

    private fun clipSub() {
        var clipTextNow = clipText
        subText = clipTextNow
        if (clipTextNow == null) return
        if (clipTextNow.length > 100) clipTextNow = clipTextNow.substring(0, 100)
        if (!clipTextNow.isNullOrEmpty()) {
            clipTextNow = clipTextNow.replace(" ", " ").replace("-", "‑").replace("/", "⁄")
                .replace("[\\f\\n\\r\\t\\x0B]".toRegex(), "")
        }
        subText = clipTextNow
    }

    /** Row tap. */
    private fun open() {
        if (clipListener == null || busy) return
        busy = true
        run {
            if (clipText.isNullOrEmpty()) readClip()
            post {
                if (clipText.isNullOrEmpty()) showToast(appContext, R.string.empty) else clipListener?.onOpenText(clipText)
                busy = false
            }
        }
    }

    /** Arrow. */
    private fun fill() {
        if (clipListener == null || busy) return
        busy = true
        run {
            if (clipText.isNullOrEmpty()) readClip()
            post {
                val clipTextNow = clipText
                if (clipTextNow.isNullOrEmpty()) {
                    showToast(appContext, R.string.empty)
                } else {
                    clipListener?.onFillText(if (!hasKnownScheme(clipTextNow)) "$clipTextNow " else clipTextNow)
                }
                busy = false
            }
        }
    }

    /** Eye. */
    private fun togglePreview() {
        if (loading) return
        preview = !preview
        if (!preview) return
        if (!clipText.isNullOrEmpty()) {
            previewText = subText
            return
        }
        loading = true
        run {
            readClip()
            post {
                if (preview) previewText = subText
                loading = false
            }
        }
    }

    private fun run(task: Runnable) {
        Background.run(appContext, task)
    }

    /** Hides the preview again. */
    fun hidePreview() {
        preview = false
    }

    /** Builds the row once. */
    fun build() {
        if (built) return
        built = true
        if (roundOn) applyRound()
        setColor(darkColor)
    }

    /** New clipboard text [str] (or read it); refreshes the preview when shown. */
    fun fillText(newText: String?) {
        if (loading || !built) return
        loading = true
        if (newText.isNullOrEmpty()) {
            readClip()
        } else {
            clipText = newText
            clipSub()
        }
        if (!preview) {
            loading = false
        } else {
            post {
                if (preview) previewText = subText
                loading = false
            }
        }
    }

    /** Rounded corners when the quick list is in its rounded style (ZtriSettings.qckSchType.value == 1). */
    fun applyRound() {
        val on = ZtriSettings.qckSchType.value == 1
        if (rounded == on) return
        rounded = on
        if (!on) {
            clipToOutline = false
        } else {
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, MainApp.dp16.toFloat())
                }
            }
            clipToOutline = true
        }
    }

    /** Shows ([clipShown]) or hides the row; [onStartPage] dark-page flag, [newReversedOrder] reversed. */
    fun applyState(clipShown: Boolean, onStartPage: Boolean, newReversedOrder: Boolean) {
        if (!built) return
        preview = false
        if (!clipShown) {
            label = false
            visibility = View.GONE
            return
        }
        reversedOrder = newReversedOrder
        setColor(onStartPage)
        if (roundOn) applyRound()
        label = true
        visibility = View.VISIBLE
    }

    fun setColor(darkFlag: Boolean) {
        darkColor = darkFlag
        dark = ColorUtil.isDarkPage(darkFlag)
        reversed = reversedOrder
    }

}

/**
 * The "Copied text" row: the copy icon, [text] (the label or the preview), the eye ([preview] shown or not) and the
 * fill arrow (down-left when [reversed], the bar below). Used by [ClipRow] and the search panel.
 */
@androidx.compose.runtime.Composable
internal fun CopiedTextRow(
    text: String,
    preview: Boolean,
    reversed: Boolean,
    onOpen: () -> Unit,
    onTogglePreview: () -> Unit,
    onFill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowHeight = with(LocalDensity.current) { MainApp.dp48.toDp() }
    Row(
        modifier.clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(rowHeight).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.outline_content_copy_black_20), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = text,
            fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        IconButton(onClick = onTogglePreview) {
            Icon(
                painterResource(if (preview) R.drawable.outline_visibility_off_black_20 else R.drawable.outline_visibility_black_20),
                null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onFill) {
            Icon(
                painterResource(if (reversed) R.drawable.outline_south_west_black_20 else R.drawable.outline_north_west_black_20),
                null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
