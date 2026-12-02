package ch.opumlabs.opumbrowser.ui.browser

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.cancelChildren
import android.app.Dialog
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import ch.opumlabs.opumbrowser.ui.theme.OpumDimens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import ch.opumlabs.opumbrowser.ui.theme.OpumTheme

/**
 * Base of the browser's small bottom dialogs once they are Compose. It is a plain `android.app.Dialog` (so the old call
 * sites keep working: constructor with the activity, `setOnDismissListener`, `setOnCancelListener`, `dismiss()`), with a
 * translucent full-screen window that holds one `ComposeView`: a scrim (tap = close, like the system back key) and a
 * Material 3 sheet at the bottom. The window root gets its own [ComposeOwners], so it needs nothing from the legacy
 * activity. [isOpen] answers "is it open" for the activity's "a dialog is up" checks. Subclasses call [setSheet] in `init`
 * and then [show]; the old dialogs showed themselves when built, so the ported ones do too.
 */
open class ComposeBottomDialog(context: Context?) : Dialog(context!!, android.R.style.Theme_Translucent_NoTitleBar) {
    private val owners = ComposeOwners()

    /** Background work of the dialog ([ch.opumlabs.opumbrowser.async.offMain]); closing the dialog cancels it. */
    protected val taskScope = ownerScope()

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(context, runnable)
    }

    /** A dialog gets its window when it is built; a missing one would be a programming error. */
    private fun decorView(): android.view.View = window!!.decorView

    init {
        window?.let {
            it.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            it.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            it.setDimAmount(0f)
            @Suppress("DEPRECATION") it.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            it.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            WindowCompat.setDecorFitsSystemWindows(it, false)
            @Suppress("DEPRECATION") it.setStatusBarColor(AndroidColor.TRANSPARENT)
            @Suppress("DEPRECATION") it.setNavigationBarColor(AndroidColor.TRANSPARENT)
            it.isNavigationBarContrastEnforced = false
            // still needed below Android 15 (from 15 on the bars are always transparent)
            @Suppress("DEPRECATION") it.setStatusBarContrastEnforced(false)
        }
    }

    /** Set by [setSheet] / [setCard]: those follow a back swipe ([DialogBackPreview]); [setScreen] layouts do not. */
    private var previewOn = false
    private val backPreview = DialogBackPreview(this) { previewOn && backCloses() && canCancelFromScrim() }

    /**
     * Whether back closes this dialog now (the predictive-back preview plays then). Dialogs whose back first steps
     * inside them (closes a menu, goes up a level) answer false while it does.
     */
    protected open fun backCloses(): Boolean = true

    override fun onStart() {
        super.onStart()
        backPreview.register()
        applyBlur(animate = true)
    }

    /** The glass look's blur of the page behind is on (Compose state: the scrim and the sheet follow it). */
    private val blurState = androidx.compose.runtime.mutableStateOf(false)

    /**
     * The glass look ([ch.opumlabs.opumbrowser.main.Glass], 2026-12-02): the page behind a sheet or card is softly
     * blurred (Android's window blur; a phone can switch it off, e.g. in battery saver, and then only the scrim shows).
     * Not for sheets without a shade ([noDim], [scrimAlpha] 0) or full-window layouts ([setScreen]).
     */
    private fun applyBlur(animate: Boolean) {
        val w = window ?: return
        val want = previewOn && !noDim && scrimAlpha > 0f && ch.opumlabs.opumbrowser.main.Glass.on() &&
            try { w.windowManager.isCrossWindowBlurEnabled } catch (_: Throwable) { false }
        if (want == blurState.value) return
        blurState.value = want
        val full = (BLUR_DP * context.resources.displayMetrics.density).toInt()
        if (!want) {
            w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            return
        }
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        if (!animate) {
            w.attributes = w.attributes.apply { blurBehindRadius = full }
            return
        }
        // the blur grows in as the sheet comes up
        android.animation.ValueAnimator.ofInt(0, full).apply {
            duration = 220
            addUpdateListener { anim ->
                if (isShowing && blurState.value) w.attributes = w.attributes.apply { blurBehindRadius = anim.animatedValue as Int }
            }
            start()
        }
    }

    override fun onStop() {
        backPreview.unregister()
        super.onStop()
    }

    private val noDimState = androidx.compose.runtime.mutableStateOf(false)

    /**
     * No grey shade behind the sheet: set by the sheets that open over a full-screen video (download, video list), so
     * the video stays fully visible. Tapping beside the sheet still closes it. Compose state, so it also applies when
     * set after [show].
     */
    var noDim: Boolean
        get() = noDimState.value
        set(value) {
            noDimState.value = value
            if (isShowing) applyBlur(animate = false)
        }

    /** True while the dialog is open. */
    fun isOpen(): Boolean = isShowing

    /** True while the dialog is open. */
    fun isShownNow(): Boolean = isShowing

    /** Sets what the sheet shows; [content] is laid out in a column inside the sheet. */
    protected fun setSheet(content: @androidx.compose.runtime.Composable ColumnScope.() -> Unit) {
        previewOn = true
        val view = ComposeView(context)
        view.setContent {
            @Suppress("UNUSED_VARIABLE") val tick = themeTick.intValue
            OpumTheme(darkTheme = AppState.darkUi) {
                val none = remember { MutableInteractionSource() }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (noDim) 0f else scrimAlpha * backPreview.scrimFactor() * (if (blurState.value) BLUR_SCRIM else 1f)))
                        .clickable(interactionSource = none, indication = null) { dismissFromScrim() }
                        // a tall sheet stops below the status bar (the scrim still covers it)
                        .statusBarsPadding().padding(top = 32.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    // 2026-11-20: every sheet has the drag handle; dragging it down closes the
                    // sheet (like the scrim), a short drag springs back
                    val scope = rememberCoroutineScope()
                    val drag = remember { Animatable(0f) }
                    val closeAt = with(LocalDensity.current) { 96.dp.toPx() }
                    // the cap must come before fillMaxWidth: the other way round the full width is fixed first and the
                    // cap never applies (sheets ran 2560 px wide on tablets)
                    Surface(
                        Modifier.widthIn(max = 640.dp).fillMaxWidth()
                            .backSheet(backPreview)
                            .offset { IntOffset(0, drag.value.roundToInt()) }
                            .clickable(interactionSource = none, indication = null) { },
                        shape = RoundedCornerShape(topStart = OpumDimens.sheetCorner, topEnd = OpumDimens.sheetCorner),
                        // glass look: the blurred page shows a little through the sheet
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (blurState.value) GLASS_SHEET else 1f),
                        // a see-through colour is no theme colour, so the text colour must be given (else it is black)
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(Modifier.navigationBarsPadding().imePadding()) {
                            SheetHandle(
                                Modifier.draggable(
                                    orientation = Orientation.Vertical,
                                    state = rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                                    onDragStopped = {
                                        if (drag.value > closeAt && canCancelFromScrim()) cancel()
                                        else scope.launch { drag.animateTo(0f) }
                                    },
                                ),
                            )
                            content()
                        }
                    }
                }
            }
        }
        // owners first: a dialog that is already showing attaches the view right away
        owners.install(decorView())
        setContentView(view)
        owners.onStart()
        owners.onResume()
    }

    /**
     * A centred card instead of a sheet (2026-11-20): for short destructive questions ("Delete all?"), which the plan
     * keeps in the middle of the screen. Same scrim and window as [setSheet]; [content] is laid out in a column.
     */
    protected fun setCard(content: @androidx.compose.runtime.Composable ColumnScope.() -> Unit) {
        previewOn = true
        val view = ComposeView(context)
        view.setContent {
            @Suppress("UNUSED_VARIABLE") val tick = themeTick.intValue
            OpumTheme(darkTheme = AppState.darkUi) {
                val none = remember { MutableInteractionSource() }
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (noDim) 0f else scrimAlpha * backPreview.scrimFactor() * (if (blurState.value) BLUR_SCRIM else 1f)))
                        .clickable(interactionSource = none, indication = null) { dismissFromScrim() }
                        .systemBarsPadding().imePadding().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        Modifier.widthIn(min = 280.dp, max = 400.dp).backCard(backPreview).clickable(interactionSource = none, indication = null) { },
                        shape = RoundedCornerShape(OpumDimens.sheetCorner),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (blurState.value) GLASS_SHEET else 1f),
                        // a see-through colour is no theme colour, so the text colour must be given (else it is black)
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(Modifier.padding(top = 24.dp, bottom = 8.dp)) { content() }
                    }
                }
            }
        }
        // owners first: a dialog that is already showing attaches the view right away
        owners.install(decorView())
        setContentView(view)
        owners.onStart()
        owners.onResume()
    }

    /**
     * Like [setSheet], but [content] gets the whole window (no scrim, no sheet): for dialogs that draw their own layout,
     * such as the floating link preview ([ch.opumlabs.opumbrowser.dialog.DialogWebView], 2026-11-20).
     */
    protected fun setScreen(content: @androidx.compose.runtime.Composable () -> Unit) {
        val view = ComposeView(context)
        view.setContent {
            @Suppress("UNUSED_VARIABLE") val tick = themeTick.intValue
            OpumTheme(darkTheme = AppState.darkUi) { content() }
        }
        // owners first: a dialog that is already showing attaches the view right away
        owners.install(decorView())
        setContentView(view)
        owners.onStart()
        owners.onResume()
    }

    /** Closes the dialog the way a tap on the scrim does (respecting [canCancelFromScrim]). */
    protected fun cancelFromOutside() = dismissFromScrim()

    private val themeTick = androidx.compose.runtime.mutableIntStateOf(0)

    /** Redraws the sheet with the current app theme (`AppState.darkUi`), for sheets that switch the theme while open. */
    protected fun refreshTheme() { themeTick.intValue++ }

    private companion object {
        /** The glass look: blur of the page behind (dp), the scrim's share under it, the sheet's opacity on it. */
        const val BLUR_DP = 24
        const val BLUR_SCRIM = 0.55f
        const val GLASS_SHEET = 0.86f
    }

    /** How dark the scrim behind the sheet is; the screen-filter editor wants none so the page shows its real colours. */
    protected open val scrimAlpha: Float get() = 0.32f

    /** Subclasses return false while they are busy (the old dialogs blocked touches then). */
    protected open fun canCancelFromScrim(): Boolean = true

    private fun dismissFromScrim() { if (canCancelFromScrim()) cancel() }

    override fun dismiss() {
        val wasShowing = isShowing
        taskScope.coroutineContext.cancelChildren()
        super.dismiss()
        if (wasShowing) owners.onDestroy()
    }
}
