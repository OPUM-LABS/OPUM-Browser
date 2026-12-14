package ch.opumlabs.opumbrowser.web

import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.Exception

/* Tips and guides over the page: the gesture guide, the translate tip, page tips and the move hint. */

fun WebViewActivity.showMoveHint(view: View?) {
    if (view == null || isClosing || floatingState.moveHintBusy) {
        return
    }
    floatingState.moveHintX = view.x.toInt()
    floatingState.moveHintY = view.y.toInt()
    floatingState.moveHintJob = startJob {
        nextTurn()
        addMoveHint()
    }
}

/**
 * The first edge swipe: the gesture still runs, and the edge-swipe tip says that it can be changed (2026-11-20; it
 * used to block the swipe and show a green card).
 */
fun WebViewActivity.showGestureGuide() {
    if (!ReadSettings.guideGesture.value) return
    ReadSettings.edit(appContext) { set(ReadSettings.guideGesture, false) }
    val tip = ch.opumlabs.opumbrowser.ui.tips.TipManager.forEvent(ch.opumlabs.opumbrowser.ui.tips.Tip.EDGE_SWIPE) ?: return
    // it answers what the user just did: it takes the place of a tip that is still open
    // (a moment later: the swipe may close a tab, and its "Undelete" message comes first; showTip waits for it)
    miscState.tipView?.close()
    mainHandler?.postDelayed({ showTip(tip) }, 1500)
}

/** Posted once per app start at most, so the many bar updates do not queue it again. */
private var translateTipPosted = false

/**
 * The translate icon is in the address bar: the first time, the translate tip says what it does (2026-11-26; a red
 * dot sat on the icon before, until the translator was opened from it).
 */
fun WebViewActivity.showTranslateTip() {
    if (translateTipPosted) return
    val tip = ch.opumlabs.opumbrowser.ui.tips.TipManager.forEvent(ch.opumlabs.opumbrowser.ui.tips.Tip.TRANSLATE) ?: return
    translateTipPosted = true
    mainHandler?.postDelayed({ showTip(tip) }, 1500)
}

/**
 * Shows [tip] above the bottom bar (one at a time, not over dialogs or the setup wizard). While a message bar (undo,
 * pop-up blocked, …) or the bar of "Block area" is at the bottom it waits for it to go, up to 20 s, instead of stacking on it.
 */
fun WebViewActivity.showTip(tip: ch.opumlabs.opumbrowser.ui.tips.Tip, attempt: Int = 0) {
    val overlays = floatingState.overlays ?: return
    val context = appContext ?: return
    if (pageState.webBody == null || isClosing) return
    if (miscState.tipView != null && tip.ambient) return
    // an event tip (it answers something the user did) waits for a message bar, an open tip or a dialog to go
    val busy = dialogsState.snackbar != null || tabsState.tabUndoSnackbar != null ||
        dialogsState.popupBlockSnackbar != null || barsState.appBlockSnackbar != null ||
        miscState.tipView != null || areaState.areaPicker != null || isAnyDialogOpen()
    if (busy) {
        if (attempt < 20) mainHandler?.postDelayed({ showTip(tip, attempt + 1) }, 1000)
        return
    }
    if (!ch.opumlabs.opumbrowser.ui.tips.TipManager.enabled()) return
    val rate = tip == ch.opumlabs.opumbrowser.ui.tips.Tip.RATE
    val view = ch.opumlabs.opumbrowser.ui.browser.TipOverlay(
        this, tip,
        onAction = when {
            !rate -> { { openTipAction(tip) } }
            ch.opumlabs.opumbrowser.main.AppIntents.installedFromPlay(context) -> { { ch.opumlabs.opumbrowser.main.AppIntents.rateApp(this) } }
            else -> null
        },
        onGone = { v ->
            overlays.removeView(v)
            if (miscState.tipView === v) miscState.tipView = null
        },
        onAction2 = if (rate) { { ch.opumlabs.opumbrowser.main.AppIntents.shareApp(this) } } else null,
    )
    val params = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, WRAP_CONTENT)
    params.anchor = ch.opumlabs.opumbrowser.ui.browser.OverlayParams.BOTTOM_BAR
    params.anchorGravity = 48
    params.gravity = Gravity.TOP
    overlays.addCoordView(view, params)
    miscState.tipView = view
    ch.opumlabs.opumbrowser.ui.tips.TipManager.shown(context, tip)
}

/** The tip's action button: the matching settings page. */
fun WebViewActivity.openTipAction(tip: ch.opumlabs.opumbrowser.ui.tips.Tip) {
    if (tip == ch.opumlabs.opumbrowser.ui.tips.Tip.DISCOVER) {
        // as the settings are opened: it tells what was changed there
        launchExternalForResult(
            android.content.Intent(this, ch.opumlabs.opumbrowser.ui.settings.DiscoverSettingsActivity::class.java)
                .putExtra("EXTRA_PATH", WebViewActivity.checkedPageUrl(currentPageUrl(false))),
            ch.opumlabs.opumbrowser.main.RequestCode.MAIN_SETTINGS,
        )
        return
    }
    val target = when (tip) {
        ch.opumlabs.opumbrowser.ui.tips.Tip.EDGE_SWIPE -> android.content.Intent(this, ch.opumlabs.opumbrowser.ui.settings.GestureSettingsActivity::class.java)
            .putExtra("EXTRA_NOTI", true).putExtra("EXTRA_INDEX", 1)
        ch.opumlabs.opumbrowser.ui.tips.Tip.CUSTOMIZE -> android.content.Intent(this, ch.opumlabs.opumbrowser.ui.settings.LayoutSettingsActivity::class.java)
        else -> return
    }
    try { startActivity(target) } catch (e: Exception) { AppLog.skipped("WebViewActivityTips.openTipAction", e) }
}

/** When the app was first installed (read once per app start; the rate tip waits two weeks). */
private var installedAt = 0L

private fun WebViewActivity.daysInstalled(): Long {
    if (installedAt == 0L) {
        installedAt = try {
            packageManager.getPackageInfo(packageName, 0).firstInstallTime
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityTips.daysInstalled", e)
            System.currentTimeMillis()
        }
    }
    return (System.currentTimeMillis() - installedAt) / 86_400_000L
}

/** A page finished loading: maybe an ambient tip (ui/tips), a moment later. */
fun WebViewActivity.maybeShowPageTip() {
    if (onStartPage) return
    val tip = ch.opumlabs.opumbrowser.ui.tips.TipManager.onPageLoaded(pageState.pageUrl, tabsState.tabItems?.size ?: 0, daysInstalled()) ?: return
    mainHandler?.postDelayed({ showTip(tip) }, 1500)
}

fun WebViewActivity.hideMoveHint() {
    floatingState.moveHint?.hideSoon()
}
