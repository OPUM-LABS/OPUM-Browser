package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.async.running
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
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.web.WebViewActivity

/* Whether the browser is busy: the running jobs and open states that make it ignore a new action for now. */

/** The jobs that keep input out while a full-screen video is shown (frame, system bars, video in / out). */
private fun WebViewActivity.videoFrameJobs(): List<kotlinx.coroutines.Job?> = listOf(
    pageState.pageFrameJob, pageState.pageFrameListenerJob, barsState.setSystemBarsHiddenJob, barsState.applySystemBarsJob,
    videoState.videoEnterJob, videoState.videoExitJob,
)

/** The jobs that keep input out: start-up, tab and page navigation, bars and video changes. */
private fun WebViewActivity.inputBlockingJobs(): List<kotlinx.coroutines.Job?> = listOf(
    pageState.startPageSetupJob, savedSettings.applySettingsChangeJob, tabsState.goBackPageJob, tabsState.startGoForwardJob,
    pageState.openInNextPageJob, tabsState.addTabImplJob, tabsState.createBackTabJob, tabsState.reloadTabViewsJob,
    dialogsState.applyTabLimitJob, pageState.rebuildTabsJob, tabsState.switchToTabJob, tabsState.exitAppJob,
    tabsState.finishTabAnimJob, tabsState.selectTabJob, dialogsState.showDeleteTabsDialogJob, newsState.newsLoadPauseJob,
    videoState.videoRateInjectJob,
) + videoFrameJobs()

fun WebViewActivity.isBusy(): kotlin.Boolean {
    if (barsState.imeAnimating) {
        return true
    }
    videoFrame?.let { webVideoFrame ->
        return webVideoFrame.isBusy() || videoFrameJobs().any { it.running }
    }
    if (pageTabs.isFrameIdle() || isExiting || pageState.popupWindowPending || dialogsState.secretModeSwitching || inputBlockingJobs().any { it.running }) {
        return true
    }
    val dialogSetMsg = dialogsState.clearRecentDialog
    if (dialogSetMsg != null && dialogSetMsg.isShownNow()) {
        return true
    }
    val dialogDeleteItem = dialogsState.quickDeleteDialog
    if (dialogDeleteItem != null && dialogDeleteItem.isShownNow()) {
        return true
    }
    val dialogQuickEdit = dialogsState.quickEditDialog
    if (dialogQuickEdit != null && dialogQuickEdit.isShownNow()) {
        return true
    }
    val deleteItemDialog = this.dialogsState.deleteItemDialog
    if (deleteItemDialog != null && deleteItemDialog.isShownNow()) {
        return true
    }
    val tabGroupDeleteDialog = this.dialogsState.tabGroupDeleteDialog
    if (tabGroupDeleteDialog != null && tabGroupDeleteDialog.isShownNow()) {
        return true
    }
    val dialogTabEdit = dialogsState.tabEditDialog
    if (dialogTabEdit != null && dialogTabEdit.isShownNow()) {
        return true
    }
    val dialogSetRate = dialogsState.setRateDialog
    if (dialogSetRate != null && dialogSetRate.isShownNow()) {
        return true
    }
    val dialogTabMenu = dialogsState.tabMenuDialog
    if (dialogTabMenu != null && dialogTabMenu.isShownNow()) {
        return true
    }
    val dialogNewsLocale = dialogsState.newsLocaleDialog
    if (dialogNewsLocale != null && dialogNewsLocale.isShownNow()) {
        return true
    }
    val dialogNewsSearch = dialogsState.newsSearchDialog
    if (dialogNewsSearch != null && dialogNewsSearch.isShownNow()) {
        return true
    }
    val dialogConfirm = dialogsState.pathsResetDialog
    if (dialogConfirm != null && dialogConfirm.isShownNow()) {
        return true
    }
    val dialogWebBookEdit = dialogsState.bookEditDialog
    if (dialogWebBookEdit != null && dialogWebBookEdit.isShownNow()) {
        return true
    }
    val dialogWebBookList = dialogsState.bookmarksDialog
    if (dialogWebBookList != null && dialogWebBookList.hasPopup()) {
        return true
    }
    val dialogListBook = dialogsState.historyDialog
    if (dialogListBook != null && dialogListBook.hasPopup()) {
        return true
    }
    val dialogEditShort = dialogsState.editShortDialog
    if (dialogEditShort != null && dialogEditShort.isShownNow()) {
        return true
    }
    val dialogUrlLink = dialogsState.urlLinkDialog
    if (dialogUrlLink != null && dialogUrlLink.isShownNow()) {
        return true
    }
    val downGuideDialog = this.dialogsState.downGuideDialog
    if (downGuideDialog != null && downGuideDialog.isShownNow()) {
        return true
    }
    val dialogDownUrl = dialogsState.downUrlDialog
    if (dialogDownUrl != null && dialogDownUrl.isShownNow()) {
        return true
    }
    val dialogSetDown = dialogsState.setDownDialog
    if (dialogSetDown != null && dialogSetDown.isShownNow()) {
        return true
    }
    val dialogDownBlob = dialogsState.downBlobDialog
    if (dialogDownBlob != null && dialogDownBlob.isShownNow()) {
        return true
    }
    val dialogCapture = dialogsState.captureDialog
    if (dialogCapture != null && dialogCapture.isOpen()) {
        return true
    }
    val dialogDownPage = dialogsState.downPageDialog
    if (dialogDownPage != null && dialogDownPage.isShownNow()) {
        return true
    }
    val dialogPrintPage = dialogsState.printPageDialog
    if (dialogPrintPage != null && dialogPrintPage.isShownNow()) {
        return true
    }
    val dialogSetTrans = dialogsState.setTransDialog
    if (dialogSetTrans != null && dialogSetTrans.isShownNow()) {
        return true
    }
    val dialogTransLang = dialogsState.transLangDialog
    if (dialogTransLang != null && dialogTransLang.isShownNow()) {
        return true
    }
    val dialogTransMsg = dialogsState.transMsgDialog
    if (dialogTransMsg != null && dialogTransMsg.isShownNow()) {
        return true
    }
    val dialogViewTrans = dialogsState.viewTransDialog
    if (dialogViewTrans != null && dialogViewTrans.isShownNow()) {
        return true
    }
    val dialogSetUrl = tabsState.setUrlDialog
    if (dialogSetUrl != null && dialogSetUrl.isShownNow()) {
        return true
    }
    val dialogOpenType = dialogsState.openTypeDialog
    if (dialogOpenType != null && dialogOpenType.isShownNow()) {
        return true
    }
    val dialogPopupMenu = dialogsState.popupMenuDialog
    if (dialogPopupMenu != null && dialogPopupMenu.isShownNow()) {
        return true
    }
    val dialogWebView = dialogsState.webViewDialog
    if (dialogWebView != null && dialogWebView.isShownNow()) {
        return true
    }
    val dialogAllowPopup = dialogsState.allowPopupDialog
    if (dialogAllowPopup != null && dialogAllowPopup.isShownNow()) {
        return true
    }
    val dialogBlockLink = dialogsState.blockLinkDialog
    if (dialogBlockLink != null && dialogBlockLink.isShownNow()) {
        return true
    }
    val dialogBlockImage = dialogsState.blockImageDialog
    if (dialogBlockImage != null && dialogBlockImage.isShownNow()) {
        return true
    }
    val dialogGuideArea = dialogsState.areaPickGuideDialog
    if (dialogGuideArea != null && dialogGuideArea.isShownNow()) {
        return true
    }
    val resizeGuide = this.dialogsState.areaResizeGuideDialog
    if (resizeGuide != null && resizeGuide.isShownNow()) {
        return true
    }
    val dialogEditArea = dialogsState.editAreaDialog
    if (dialogEditArea != null && dialogEditArea.isShownNow()) {
        return true
    }
    val jsMessageDialog = this.dialogsState.jsMessageDialog
    if (jsMessageDialog != null && jsMessageDialog.isShownNow()) {
        return true
    }
    val dialogPrompt = dialogsState.promptDialog
    if (dialogPrompt != null && dialogPrompt.isShownNow()) {
        return true
    }
    val dialogEditAuth = dialogsState.editAuthDialog
    if (dialogEditAuth != null && dialogEditAuth.isShownNow()) {
        return true
    }
    val dialogPermission = dialogsState.permissionDialog
    if (dialogPermission != null && dialogPermission.isShownNow()) {
        return true
    }
    val dialogPassInfo = dialogsState.passInfoDialog
    if (dialogPassInfo != null && dialogPassInfo.isShownNow()) {
        return true
    }
    val dialogWebSelect = dialogsState.webSelectDialog
    if (dialogWebSelect != null && dialogWebSelect.isShownNow()) {
        return true
    }
    val dialogMenuMain = dialogsState.menuMainDialog
    if (dialogMenuMain != null && dialogMenuMain.isShownNow()) {
        return true
    }
    val dialogLoadImg = dialogsState.loadImgDialog
    if (dialogLoadImg != null && dialogLoadImg.isShownNow()) {
        return true
    }
    val dialogLoadEmg = dialogsState.loadEmgDialog
    if (dialogLoadEmg != null && dialogLoadEmg.isShownNow()) {
        return true
    }
    val dialogLoadHmg = dialogsState.loadHmgDialog
    if (dialogLoadHmg != null && dialogLoadHmg.isShownNow()) {
        return true
    }
    val webGridDialog = dialogsState.gridDialog
    if (webGridDialog != null && webGridDialog.hasPopup()) {
        return true
    }
    val siteDlg = dialogsState.siteDialog
    if (siteDlg != null && siteDlg.hasPopup()) {
        return true
    }
    val dialogVideoList = dialogsState.videoListDialog
    if (dialogVideoList != null && dialogVideoList.isShownNow()) {
        return true
    }
    val dialogDownFont = dialogsState.downFontDialog
    if (dialogDownFont != null && dialogDownFont.isShownNow()) {
        return true
    }
    val dialogPreview = dialogsState.previewDialog
    if (dialogPreview != null && dialogPreview.isShowingNow()) {
        return true
    }
    val dialogPreImage = dialogsState.preImageDialog
    if (dialogPreImage != null && dialogPreImage.isShownNow()) {
        return true
    }
    val dialogSeekBright = dialogsState.seekBrightDialog
    if (dialogSeekBright != null && dialogSeekBright.isShownNow()) {
        return true
    }
    val dialogSeekWebText = dialogsState.seekWebTextDialog
    if (dialogSeekWebText != null && dialogSeekWebText.isShownNow()) {
        return true
    }
    val dialogSetFull = dialogsState.setFullDialog
    if (dialogSetFull != null && dialogSetFull.isShownNow()) {
        return true
    }
    val dialogSetDark = dialogsState.setDarkDialog
    if (dialogSetDark != null && dialogSetDark.isShownNow()) {
        return true
    }
    val darkConfirmDialog = this.dialogsState.darkConfirmDialog
    if (darkConfirmDialog != null && darkConfirmDialog.isShownNow()) {
        return true
    }
    val dialogSetUseTts = dialogsState.setUseTtsDialog
    if (dialogSetUseTts != null && dialogSetUseTts.isShownNow()) {
        return true
    }
    val dialogSetAdblock = dialogsState.setAdblockDialog
    if (dialogSetAdblock != null && dialogSetAdblock.isShownNow()) {
        return true
    }
    val dialogSetJava = dialogsState.setJavaDialog
    if (dialogSetJava != null && dialogSetJava.isShownNow()) {
        return true
    }
    val dialogSetTmem = dialogsState.setTmemDialog
    if (dialogSetTmem != null && dialogSetTmem.isShownNow()) {
        return true
    }
    val dialogViewSrc = dialogsState.viewSrcDialog
    if (dialogViewSrc != null && dialogViewSrc.isOpen()) {
        return true
    }
    val dialogSetPrivacy = dialogsState.setPrivacyDialog
    if (dialogSetPrivacy != null && dialogSetPrivacy.isShownNow()) {
        return true
    }
    val dialogSetCookie = dialogsState.setCookieDialog
    if (dialogSetCookie != null && dialogSetCookie.isShownNow()) {
        return true
    }
    val dialogSetScrFil = dialogsState.setScrFilDialog
    if (dialogSetScrFil != null && dialogSetScrFil.isShownNow()) {
        return true
    }
    val dialogWebCerti = dialogsState.certDialog
    if (dialogWebCerti != null && dialogWebCerti.isShownNow()) {
        return true
    }
    val restartGuideDialog = dialogsState.restartGuideDialog
    if (restartGuideDialog != null && restartGuideDialog.isShownNow()) {
        return true
    }
    val restartNoticeDialog = dialogsState.restartNoticeDialog
    if (restartNoticeDialog != null && restartNoticeDialog.isShownNow()) {
        return true
    }
    val scriptInstallDialog = dialogsState.scriptInstallDialog
    if (scriptInstallDialog != null && scriptInstallDialog.isShownNow()) {
        return true
    }
    val dialogUpdateScript = dialogsState.updateScriptDialog
    return dialogUpdateScript != null && dialogUpdateScript.isShownNow()
}
