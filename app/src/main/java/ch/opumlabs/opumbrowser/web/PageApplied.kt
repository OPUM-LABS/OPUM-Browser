package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebNestView

/**
 * The settings this page was set up with, so a change can be applied only where it differs. Held by [WebNestView.applied].
 */
class PageApplied(private val view: WebNestView) {
    var darkUiState: Boolean = AppState.darkUi
    var darkWebState: Boolean = AppState.darkWeb
    var themeImgState: Boolean = BrowserSettings.themeImg.value
    var imgBrightState: Int = BrowserSettings.imgBright.value
    var darkModeState: Boolean = false
    var darkHomeState: Boolean = false
    var startPageState: Boolean = false
    var webScaleState: Int = ZtwoSettings.webScale.value
    var agentTypeState: Int = ZtwoSettings.agentType.value
    var hideImageState: Boolean = ZoneSettings.hideImage.value
    var preRasterState: Boolean = ZoneSettings.preRaster.value
    var textSizeState: Int = ZoneSettings.textSize.value
    var scrollPosState: Int = ZoneSettings.scrollPos.value
    var fontPathState: String? = ZoneSettings.fontPath.value
    var fontBoldState: Boolean = ZoneSettings.fontBold.value
    var cookieState: Int = 0
    var blockAmpState: Boolean = PdfSettings.blockAmp.value
    var enableJsState: Boolean = BrowserSettings.enableJs.value
    var addPageState: Boolean = ZtwoSettings.addPage.value


}
