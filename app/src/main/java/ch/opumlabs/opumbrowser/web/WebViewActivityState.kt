
package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.async.running
import ch.opumlabs.opumbrowser.main.SpeechEngine
import android.net.Uri
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebHmgLoad
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.content.Intent
import android.animation.ValueAnimator
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.db.book.DbTabState.StateItem
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import ch.opumlabs.opumbrowser.web.WebGridDialog
import ch.opumlabs.opumbrowser.web.WebNestFrame.PageItem
import android.view.GestureDetector
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabOverview
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg
import ch.opumlabs.opumbrowser.dialog.DialogQuickEdit
import ch.opumlabs.opumbrowser.dialog.DialogMenuList
import ch.opumlabs.opumbrowser.wview.WebFltView
import ch.opumlabs.opumbrowser.dialog.DialogTabEdit
import ch.opumlabs.opumbrowser.main.MainFilterSvc
import ch.opumlabs.opumbrowser.main.MainScriptSvc
import ch.opumlabs.opumbrowser.quick.QuickNews
import ch.opumlabs.opumbrowser.script.ScriptCache
import ch.opumlabs.opumbrowser.main.MainTransNews
import ch.opumlabs.opumbrowser.dialog.DialogUpdateScript
import ch.opumlabs.opumbrowser.view.MyTouchFrame
import ch.opumlabs.opumbrowser.dialog.DialogDownFont
import ch.opumlabs.opumbrowser.wview.WebTtsView
import ch.opumlabs.opumbrowser.dialog.DialogSetUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.PopItem
import ch.opumlabs.opumbrowser.dialog.DialogSetRate
import ch.opumlabs.opumbrowser.ui.browser.ScrollNavi
import ch.opumlabs.opumbrowser.dialog.DialogSetDark
import ch.opumlabs.opumbrowser.view.MyGesNoti
import ch.opumlabs.opumbrowser.dialog.DialogBlockImage
import ch.opumlabs.opumbrowser.dialog.DialogSetUseTts
import ch.opumlabs.opumbrowser.dialog.DialogWebBookEdit
import android.webkit.WebChromeClient.FileChooserParams
import ch.opumlabs.opumbrowser.wview.WebAreaMenu
import ch.opumlabs.opumbrowser.wview.WebAreaView
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.behavior.MyBehaviorTop
import ch.opumlabs.opumbrowser.dialog.DialogViewRead
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import android.print.PrintDocumentAdapter
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl
import ch.opumlabs.opumbrowser.dialog.DialogViewSrc
import ch.opumlabs.opumbrowser.dialog.DialogGuideArea
import ch.opumlabs.opumbrowser.dialog.DialogSetPrivacy
import ch.opumlabs.opumbrowser.dialog.DialogDownBlob
import ch.opumlabs.opumbrowser.dialog.DialogSetCookie
import ch.opumlabs.opumbrowser.dialog.DialogSetScrFil
import android.webkit.JsResult
import ch.opumlabs.opumbrowser.dialog.DialogWebCerti
import android.webkit.PermissionRequest
import android.webkit.GeolocationPermissions
import ch.opumlabs.opumbrowser.view.GlideRequests
import android.graphics.Bitmap
import android.print.PrintJob
import android.view.ActionMode
import android.view.View
import java.io.File
import java.util.ArrayList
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
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebEmgLoad
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.web.WebLoadView
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.dialog.DialogSeekBright
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem
import ch.opumlabs.opumbrowser.dialog.DialogTransLang
import ch.opumlabs.opumbrowser.dialog.DialogWebSelect
import ch.opumlabs.opumbrowser.dialog.DialogTransMsg
import ch.opumlabs.opumbrowser.dialog.DialogMenuMain
import ch.opumlabs.opumbrowser.dialog.DialogViewTrans
import ch.opumlabs.opumbrowser.pull.MyPullView
import ch.opumlabs.opumbrowser.wview.WebUpView
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg
import ch.opumlabs.opumbrowser.dialog.DialogLoadEmg
import ch.opumlabs.opumbrowser.wview.WebDownView
import ch.opumlabs.opumbrowser.dialog.DialogLoadHmg
import ch.opumlabs.opumbrowser.view.MyEngineMenu
import ch.opumlabs.opumbrowser.dialog.DialogVideoMenu
import ch.opumlabs.opumbrowser.dialog.DialogVideoList
import ch.opumlabs.opumbrowser.dialog.DialogTabMenu
import ch.opumlabs.opumbrowser.dialog.DialogPreview
import ch.opumlabs.opumbrowser.dialog.DialogOpenType
import ch.opumlabs.opumbrowser.dialog.DialogPreImage
import ch.opumlabs.opumbrowser.dialog.DialogPopupMenu
import ch.opumlabs.opumbrowser.help.KeyHelper
import ch.opumlabs.opumbrowser.dialog.DialogNewsMenu
import ch.opumlabs.opumbrowser.dialog.DialogWebView
import ch.opumlabs.opumbrowser.web.WebTabBarSubView
import ch.opumlabs.opumbrowser.dialog.DialogSeekWebText
import ch.opumlabs.opumbrowser.dialog.DialogNewsLocale
import ch.opumlabs.opumbrowser.dialog.DialogAllowPopup
import ch.opumlabs.opumbrowser.dialog.DialogSetFull
import ch.opumlabs.opumbrowser.dialog.DialogNewsSearch
import ch.opumlabs.opumbrowser.dialog.DialogBlockLink
import ch.opumlabs.opumbrowser.ui.browser.BarScroll
import ch.opumlabs.opumbrowser.wview.WebMoveText
import ch.opumlabs.opumbrowser.wview.WebAreaText
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock
import ch.opumlabs.opumbrowser.view.MyBarFrame
import ch.opumlabs.opumbrowser.dialog.DialogSetJava
import ch.opumlabs.opumbrowser.dialog.DialogSetTmem
import ch.opumlabs.opumbrowser.dialog.DialogEditShort
import ch.opumlabs.opumbrowser.dialog.DialogUrlLink
import ch.opumlabs.opumbrowser.behavior.MyBehaviorBot
import ch.opumlabs.opumbrowser.dialog.DialogSetDown
import ch.opumlabs.opumbrowser.dialog.DialogEditArea
import ch.opumlabs.opumbrowser.dialog.DialogPrompt
import ch.opumlabs.opumbrowser.dialog.DialogEditAuth
import ch.opumlabs.opumbrowser.view.MyEditAuto
import ch.opumlabs.opumbrowser.dialog.DialogPermission
import ch.opumlabs.opumbrowser.dialog.DialogCapture
import ch.opumlabs.opumbrowser.dialog.DialogDownPage
import ch.opumlabs.opumbrowser.dialog.DialogPrintPage
import ch.opumlabs.opumbrowser.dialog.DialogSetTrans
import ch.opumlabs.opumbrowser.dialog.DialogPassInfo
import ch.opumlabs.opumbrowser.main.UrlUtil

/** Video on the page: full screen, picture-in-picture, playback speed, background play and the video download button. */
class WebVideoState {
    /** Entering full-screen video (one job). */
    var videoEnterJob: kotlinx.coroutines.Job? = null
    val videoEnterBusy: Boolean get() = videoEnterJob.running
    /** Leaving full-screen video (one job). */
    var videoExitJob: kotlinx.coroutines.Job? = null
    val videoExitBusy: Boolean get() = videoExitJob.running
    var videoCheckUrl: String? = null
    var rateRetryPending: Boolean = false
    var videoDialogOpen: Boolean = false
    /** Media controls' "PiP mode" on YouTube put the page into full screen: the full-screen video goes into PiP once ready. */
    var pipOnFull: Boolean = false
    var backPlayOn: Boolean = false
    var isVideoPage: Boolean = false
    var isVideoHost: Boolean = false
    var videoRateOff: Boolean = false
    var videoMode: VideoSource = VideoSource.PAGE
    var videoJsonIndex: Int = 0
    var lastYouSpeedSave: Boolean = false
    var videoExitDark: Boolean = false
    var videoDownCount: Int = 0
    var videoDownFound: Boolean = false
    /** Injecting the video speed script (one per turn). */
    var videoRateInjectJob: kotlinx.coroutines.Job? = null
    val videoRateInjectBusy: Boolean get() = videoRateInjectJob.running
    var rateScriptUrl: String? = null
}

/** The browser activity's translate state (moved out of `WebViewActivity`). */
class WebTranslateState {
    /** The translate settings sheet was opened from the translate menu. */
    var transDialogFromMenu: Boolean = false
    /** Where the page's translation stands; changed only by the functions below, with [transReady]. */
    var transState: TranslateState = TranslateState.IDLE
        private set

    /** The language was found and the page can be translated right away (only with [TranslateState.DETECTED]). */
    var transReady: Boolean = false
        private set

    /** Nothing known yet (new page, or translation turned off). */
    fun reset() {
        transState = TranslateState.IDLE
        transReady = false
    }

    /** The site refused the translate script. */
    fun blocked() {
        transState = TranslateState.BLOCKED
        transReady = false
    }

    /** The page script is finding the language. */
    fun detecting() {
        transState = TranslateState.DETECTING
    }

    /** The language was found; [ready]: the page can be translated right away. */
    fun detected(ready: Boolean) {
        transState = TranslateState.DETECTED
        transReady = ready
    }
    var actionModeMenuClickText: String? = null
    var langCheckTries: Int = 0
    /** The page's language-check script runs (until it reports back). */
    var langCheckRunning: Boolean = false
    var pageInTransLang: Boolean = false
    var transActive: Boolean = false
    var autoTransPending: Boolean = false
    var transLangCode: String? = null
    var transText: String? = null
    var transResult: String? = null
    /** Class prefix of Google's translate banner divs on this page ("-": none), hidden by the translate script. */
    var transBannerClass: String? = null
    var transRequested: Boolean = false
    var transCheckedUrl: String? = null
    var transFloatButton: View? = null
    var lastTransLang: String? = null
    var transMsgPending: Boolean = false
}

/** The browser activity's speech state (moved out of `WebViewActivity`). */
class WebSpeechState {
    /** The text-to-speech engine, made on first use (WebViewActivity.speech). */
    var engine: SpeechEngine? = null
    /** The page's read-aloud is speaking or the engine was shut down: new page speech is ignored. */
    var pageSpeechBlocked: Boolean = false
    var ttsPanelShown: Boolean = false
    /** The page's language (from the language check): read-aloud speaks it when no language is set. */
    var ttsLang: String? = null
    var ttsButton: WebTtsView? = null
    var ttsSpeaking: Boolean = false
}

/** The browser activity's tabs state (moved out of `WebViewActivity`). */
class WebTabsState {
    /** Selecting a tab (pause the old page, then reload the tab views). */
    var selectTabJob: kotlinx.coroutines.Job? = null
    val selectTabBusy: Boolean get() = selectTabJob.running
    /** The next closed tab offers no Undo: set when the Back button closes a tab (BrowserSettings.tabRestore on). */
    var noTabUndo: Boolean = false
    var currentFrame: WebNestFrame? = null
    var composeOverview: ComposeTabOverview? = null
    /** Group (id, name, colour) the next added tab joins: set by "New tab" in a group of the tab overview, used once. */
    var nextTabGroup: Triple<Long, String?, Int>? = null
    /** The open tabs of the current mode; replaced as a whole with [replaceTabs] (or the activity's `setTabList`). */
    var tabItems: ArrayList<WebTabItem?>? = null
        private set

    /** Puts [tabs] in place of the tab list (null: none loaded). */
    fun replaceTabs(tabs: ArrayList<WebTabItem?>?) {
        tabItems = tabs
    }
    var tabUndoSnackbarFrame: WebNestFrame? = null
    var tabSwipeState: Int = 0
    var swipePrevFrame: WebNestFrame? = null
    var touchDownX: Float = 0f
    var swipeNextFrame: WebNestFrame? = null
    var tabSwipeForward: Boolean = false
    var pendingDeskMode: Boolean = false
    var setUrlDialog: DialogSetUrl? = null
    /** The tab bar's list is being updated (until its change listener reports). */
    var tabBarUpdating: Boolean = false
    /** The browser is restarting or finishing (no tab pictures, no gestures). */
    var restarting: Boolean = false
    var tabDragMoved: Boolean = false
    var tabMenuDragFrom: Int = 0
    /** The "last page" notice was shown: the next back goes on (closes the tab or leaves); any page change clears it. */
    var lastPageNoticeShown: Boolean = false
    var layoutRtl: Boolean = false
    var tabDragging: Boolean = false
    /** Going back (one job: page history, kept page, notice or closing the tab). */
    var goBackPageJob: kotlinx.coroutines.Job? = null
    val goBackPageBusy: Boolean get() = goBackPageJob.running
    var dragTabIndex: Int = 0
    /** Going forward (page history or the next kept page). */
    var startGoForwardJob: kotlinx.coroutines.Job? = null
    val startGoForwardBusy: Boolean get() = startGoForwardJob.running
    /** The current touch started on the tab bar (a fling up / down there runs the tab bar's swipe action). */
    var touchOnTabBar: Boolean = false
    var swipeFrame: WebNestFrame? = null
    var touchTabIndex: Int = 0
    /** Creating the back tab (page set up step by step, the tab limit applied, then opened). */
    var createBackTabJob: kotlinx.coroutines.Job? = null
    val createBackTabBusy: Boolean get() = createBackTabJob.running
    var pageSwipeState: Int = 0
    /** Rebuilding the tab views (a second request waits for the running one). */
    var reloadTabViewsJob: kotlinx.coroutines.Job? = null
    /** The running tab switch from the tab bar ([switchToTab]). */
    var switchToTabJob: kotlinx.coroutines.Job? = null
    val switchToTabBusy: Boolean get() = switchToTabJob.running
    var redrawTabIndex: Int = 0
    /** Closing the current tab and the browser (Exit). */
    var exitAppJob: kotlinx.coroutines.Job? = null
    val exitAppBusy: Boolean get() = exitAppJob.running
    /** Closing a tab swiped away (step by step, then reload or a fresh tab). */
    var finishTabAnimJob: kotlinx.coroutines.Job? = null
    val finishTabAnimBusy: Boolean get() = finishTabAnimJob.running
    var jsResult: JsResult? = null
    var tabSwipeActive: Boolean = false
    var gestureDetector: GestureDetector? = null
    var barsLock: BarsLock = BarsLock.NONE
    var tabUndoSnackbar: MySnackbar? = null
    var nextPageAnim: Boolean = false
    var addTabAnim: Boolean = false
    var animFromStartPage: Boolean = false
    var addTabPending: Boolean = false
    var tabUsageOrder: MutableList<Long>? = null
    var addTabFromIntent: Boolean = false
    var tabOverviewAnim: Boolean = false
    var swipeTabFrame: WebNestFrame? = null
    var tabOverviewFast: Boolean = false
    var swipeNextTabFrame: WebNestFrame? = null
    var tabBarView: ComposeTabBar? = null
    var tabBarHeight: Int = 0
    var tabBar: WebTabBar? = null
    var tabBarSubView: WebTabBarSubView? = null
    /** The tab previews, while open (TabBarPreviews). */
    var tabBarPreviews: TabBarPreviews? = null
    var tabDragStart: Int = 0
    var animPage: WebNestView? = null
    var pageSwipeForward: Boolean = false
    /** Adding a tab (one job; a second add meanwhile is dropped and told so). */
    var addTabImplJob: kotlinx.coroutines.Job? = null
    val addTabImplBusy: Boolean get() = addTabImplJob.running
    var pendingTabUrl: String? = null
}

/** The browser activity's quick state (moved out of `WebViewActivity`). */
class WebQuickState {
    /** The favourites editor or a folder's pop-up over the browser, opened from the search panel. */
    var favourites: ch.opumlabs.opumbrowser.start.FavouritesOverlay? = null
    /** The quick-add sheet is open. */
    var quickAddDialogOpen: Boolean = false
    /** Running a start-page quick action. */
    var quickActionJob: kotlinx.coroutines.Job? = null
    val quickActionBusy: Boolean get() = quickActionJob.running
    var editingAddress: Boolean = false
    var tabBarRefreshed: Boolean = false
    var sdkVersionChecked: Boolean = false
    /** The running load of the address-bar suggestions. */
    var searchJob: kotlinx.coroutines.Job? = null
    /** The search panel over the page while the address is edited (search panel rewrite). */
    var searchPanel: ch.opumlabs.opumbrowser.search.SearchPanel? = null
}

/** The browser activity's downloads state (moved out of `WebViewActivity`). */
class WebDownloadsState {
    /** The video menu's close animation runs. */
    var videoMenuClosing: Boolean = false
    var blobLength: Long = 0
    var eventReceiverItem: Intent? = null
    var eventReceiverText: String? = null
    var pendingDownloadUrl: String? = null
    var pendingDownloadDisposition: String? = null
    var pendingDownloadMime: String? = null
    var pendingDownloadLength: Long = 0
    var pendingDownloadUseCurrent: Boolean = false
    /** Opening the download settings sheet. */
    var requestSetDownDialogJob: kotlinx.coroutines.Job? = null
    val requestSetDownDialogBusy: Boolean get() = requestSetDownDialogJob.running
    /** Running a download action. */
    var runDownActionJob: kotlinx.coroutines.Job? = null
    val runDownActionBusy: Boolean get() = runDownActionJob.running
}

/** The browser activity's bars state (moved out of `WebViewActivity`). */
class WebBarsState {
    var findBarMargin: Int = 0
    var addressEditAfterAdd: Boolean = false
    var bottomDownIcon: ch.opumlabs.opumbrowser.ui.browser.BarIndicator? = null
    var siteFixMode: Int = 0
    var pageItem: PageItem? = null
    var animPageIndex: Int = 0
    var restoreDeskMode: Boolean = false
    var touchFrame: MyTouchFrame? = null
    var touchStartX: Float = 0f
    var touchStartY: Float = 0f
    var barAddressSource: String? = null
    var barAddressCached: String? = null
    var topBarView: MyBarView? = null
    var bottomBarView: MyBarView? = null
    var resetIcons: Boolean = false
    var barTouchDown: Boolean = false
    var editorBar: ch.opumlabs.opumbrowser.view.EditorBar? = null
    var overScrollMoves: Int = 0
    var scrolledMoves: Int = 0
    var addrLeftIcon: ch.opumlabs.opumbrowser.view.AddrIcon? = null
    var barTouchDecided: Boolean = false
    var addrRightIcon: ch.opumlabs.opumbrowser.view.AddrIcon? = null
    var barLayoutMode: Int = 0
    var editorBarColor: Int = 0
    var editorBarDark: Boolean = false
    /** Opening a video in the player. */
    var playVideoInPlayerJob: kotlinx.coroutines.Job? = null
    val playVideoInPlayerBusy: Boolean get() = playVideoInPlayerJob.running
    var scriptAlreadyInstalled: Boolean = false
    /** Applying the system bar mode in steps (mode, show / hide, then the window height). */
    var applySystemBarsJob: kotlinx.coroutines.Job? = null
    var handModeBar: ch.opumlabs.opumbrowser.ui.browser.HandModeBar? = null
    var topBarColor: Int = 0
    var bottomBarColor: Int = 0
    var windowBgColor: Int = 0
    var windowBgMode: Int = 0
    var windowBgKey: Int = 0
    /** A window background update waiting or running. */
    var postWindowBackgroundUpdateJob: kotlinx.coroutines.Job? = null
    val postWindowBackgroundUpdateBusy: Boolean get() = postWindowBackgroundUpdateJob.running
    /** Another window background update was asked for while one ran ([postWindowBackgroundUpdate]). */
    var windowBackgroundAgain = false
    var themeColor: Int = 0
    var appBlockSnackbar: MySnackbar? = null
    var showStatusBar: Boolean = false
    /** A bar update waiting for its turn (gestureEnd). */
    var barUpdateJob: kotlinx.coroutines.Job? = null
    val barUpdateBusy: Boolean get() = barUpdateJob.running
    /** Showing or hiding the system bars (layout, padding, then the app bar). */
    var setSystemBarsHiddenJob: kotlinx.coroutines.Job? = null
    var keyboardOpen: Boolean = false
    /** The keyboard's height over the page (0: closed), set by the inset listener. */
    var keyboardHeight: Int = 0
    var keyboardHiding: Boolean = false
    var keyboardInset: Int = 0
    var keyboardBottomMargin: Int = 0
    var topDownIcon: ch.opumlabs.opumbrowser.ui.browser.BarIndicator? = null
    var downIconColor: Int = 0
    var barItemView: View? = null
    var keyHelper: KeyHelper? = null
    /** The bar scroll-hide state (was the coordinator's `AppBarLayout`); read by the page view. */
    var barScroll: BarScroll? = null
    /** Bar layouts 1 / 2: the page sits below the top bar and follows it while it slides (see `pushBars`). */
    var pageFollowsTopBar = false
    /** The bars slid away for the opening tab overview; they slide back when it closes. */
    var awayForOverview = false
    var topBarFrame: MyBarFrame? = null
    var bottomBarFrame: MyBarFrame? = null
    var behaviorBot: MyBehaviorBot? = null
    var engineIcon: ch.opumlabs.opumbrowser.view.AddrIcon? = null
    var deleteIcon: ch.opumlabs.opumbrowser.view.AddrIcon? = null
    var editorBarReady: Boolean = false
    var showNavBar: Boolean = false
    var windowBgLandscape: Boolean = false
    var windowBgBitmap: Bitmap? = null
    /** The system bar settings changed: re-check the window height once it is watched (watchWindowHeight). */
    var barsRelayoutPending: Boolean = false
    var windowHeightWatched: Boolean = false
    var contentTop: Int = 0
    /** The keyboard animation of the quick search is running. */
    var imeAnimating: Boolean = false
    var imeAnimationSet: Boolean = false
}

/** The browser activity's floating state (moved out of `WebViewActivity`). */
class WebFloatingState {
    var lockButton: WebFltView? = null
    var upButtonHidden: Boolean = false
    var translateButton: WebFltView? = null
    var popupMenu: MyPopupMenu? = null
    var zoomButton: WebFltView? = null
    var userButton1: WebFltView? = null
    var userButton2: WebFltView? = null
    var userButton3: WebFltView? = null
    var fullscreenButton: WebFltView? = null
    var floatingShown: Boolean = false
    var rssButton: WebFltView? = null
    var rightScrollNavi: ScrollNavi? = null
    var overlays: ch.opumlabs.opumbrowser.ui.browser.OverlayStack? = null
    var gestureHint: MyGesNoti? = null
    /** The "Fill login" bar shown on a login page ([LoginFillBar]), or null. */
    var loginFillBar: android.view.View? = null
    /** The page the address fill bar was offered on (once per page, AddressFill). */
    var addrOfferedUrl: String? = null
    /** The floating button size the buttons were drawn with (FloatSettings.fltSize). */
    var savedSize: Int = ch.opumlabs.opumbrowser.pref.store.FloatSettings.fltSize.value
    var upButton: WebUpView? = null
    /** The scroll stick ([PageStick]), while it is on. */
    var stick: ch.opumlabs.opumbrowser.ui.browser.StickView? = null
    var imageButton: WebDownView? = null
    var sideButton: IconButton? = null
    var leftScrollNavi: ScrollNavi? = null
    var moveHint: WebMoveText? = null
    var scrollBar: MyScrollBar? = null
    var scrollBarSide: Int = 0
    /** Showing the move hint while a button is dragged. */
    var moveHintJob: kotlinx.coroutines.Job? = null
    val moveHintBusy: Boolean get() = moveHintJob.running
    var moveHintX: Int = 0
    var moveHintY: Int = 0
}

/** The browser's open dialogs, menus and snackbars and what they work on (and, for now, the app context and page body). */
class WebDialogsState {
    var openTypeId: Long = 0
    var quickEditDialog: DialogQuickEdit? = null
    var openTypeUrl: String? = null
    var menuListDialog: DialogMenuList? = null
    var showOpenTypeDialogText: String? = null
    var tabEditDialog: DialogTabEdit? = null
    /** Voice search waiting for its turn. */
    var menuItemJob: kotlinx.coroutines.Job? = null
    val menuItemBusy: Boolean get() = menuItemJob.running
    var addressMenuText: String? = null
    var lockMenu: MyPopupMenu? = null
    var menuItemCode: Int = 0
    var menuItemView: View? = null
    var scriptInstallDialog: DialogSetMsg? = null
    var updateScriptDialog: DialogUpdateScript? = null
    var extraStart: Boolean = false
    var tabBarScrollIndex: Int = 0
    var gridDialog: WebGridDialog? = null
    var setupStarted: Boolean = false
    var siteDialog: WebSiteDialog? = null
    /** Opening a quick-access folder. */
    var previewDialogUrl: String? = null
    var viewsCreated: Boolean = false
    var transCtrlMenu: MyPopupMenu? = null
    var setupDone: Boolean = false
    var downFontDialog: DialogDownFont? = null
    var downloadPageUrl: String? = null
    var quickSettingsMenu: MyPopupMenu? = null
    var setRateDialog: DialogSetRate? = null
    var setDarkDialog: DialogSetDark? = null
    var quickSubMenu: MyPopupMenu? = null
    var blockImageDialog: DialogBlockImage? = null
    var pathsResetDialog: DialogConfirm? = null
    var setUseTtsDialog: DialogSetUseTts? = null
    var bookEditDialog: DialogWebBookEdit? = null
    var mainMenuItemDismissUrl: String? = null
    var actionMode: ActionMode? = null
    /** The bookmark editor is being opened (bars tinted first when needed). */
    var bookmarkEditOpening: Boolean = false
    var topBehavior: MyBehaviorTop? = null
    var swipePage: WebNestView? = null
    var viewReadDialog: DialogViewRead? = null
    var hasNewIntent: Boolean = false
    var viewSrcDialog: DialogViewSrc? = null
    /** Closing the tabs over the tab limit (saved in the background). */
    var applyTabLimitJob: kotlinx.coroutines.Job? = null
    val applyTabLimitBusy: Boolean get() = applyTabLimitJob.running
    /** Block-area help: how to pick an area (opened from the area toolbar). */
    var areaPickGuideDialog: DialogGuideArea? = null
    /** Block-area help: how to grow / shrink the pick (the pick guide's help button). */
    var areaResizeGuideDialog: DialogGuideArea? = null
    var setPrivacyDialog: DialogSetPrivacy? = null
    var downBlobDialog: DialogDownBlob? = null
    var popupBlockSnackbar: MySnackbar? = null
    var setCookieDialog: DialogSetCookie? = null
    var setScrFilDialog: DialogSetScrFil? = null
    var certDialog: DialogWebCerti? = null
    var restartGuideDialog: DialogConfirm? = null
    var quickItemIsLink: Boolean = false
    var restartNoticeDialog: DialogSetMsg? = null
    /** Opening the close-tabs dialog (no second one until the next turn). */
    var showDeleteTabsDialogJob: kotlinx.coroutines.Job? = null
    val showDeleteTabsDialogBusy: Boolean get() = showDeleteTabsDialogJob.running
    var deskModeBefore: Boolean = false
    /** The browser was just created: the locked start-up setup still has to run. */
    var setupAfterCreate: Boolean = false
    /** Switching secret mode (the browser restarts). */
    var secretModeSwitching: Boolean = false
    var useCurrentTab: Boolean = false
    var loadDialogKind: Int = 0
    var openInOtherAppPostText: String? = null
    /** The page is on a site that has its own app (links may go to it). */
    var nativeAppHostPage: Boolean = false
    var pendingLinkUrl: String? = null
    /** The last touch was a gesture (pinch, top zone): the pending menu action is skipped once. */
    var touchWasGesture: Boolean = false
    /** The link preview ([previewDialog]) was opened from a link, not from the download sheet. */
    var previewDialogFromLink: Boolean = false
    var scriptInstallUrl: String? = null
    var vkvListListenerList: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>? = null
    var quickDeleteDialog: DialogDeleteItem? = null
    var transLangDialog: DialogTransLang? = null
    var webSelectDialog: DialogWebSelect? = null
    var clearRecentDialog: DialogSetMsg? = null
    var transMsgDialog: DialogTransMsg? = null
    var menuMainDialog: DialogMenuMain? = null
    var viewTransDialog: DialogViewTrans? = null
    var deleteItemDialog: DialogDeleteItem? = null
    var mainMenuAnchor: View? = null
    var tabGroupDeleteDialog: DialogDeleteItem? = null
    var mainMenuActionDone: Boolean = false
    var menuJustClosed: Boolean = false
    /** The main menu's close animation runs. */
    var mainMenuClosing: Boolean = false
    var quickMenuJustClosed: Boolean = false
    var mainMenuItems: IntArray? = null
    var mainMenuItems2: IntArray? = null
    var loadImgDialog: DialogLoadImg? = null
    var loadEmgDialog: DialogLoadEmg? = null
    var loadHmgDialog: DialogLoadHmg? = null
    var addressMenu: MyPopupMenu? = null
    var engineMenu: MyEngineMenu? = null
    var videoMenuDialog: DialogVideoMenu? = null
    var videoListDialog: DialogVideoList? = null
    var tabMenuDialog: DialogTabMenu? = null
    var previewDialog: DialogPreview? = null
    var tabBarItemMenu: MyPopupMenu? = null
    var openTypeDialog: DialogOpenType? = null
    var preImageDialog: DialogPreImage? = null
    var popupMenuDialog: DialogPopupMenu? = null
    var newsMenuDialog: DialogNewsMenu? = null
    var webViewDialog: DialogWebView? = null
    var seekBrightDialog: DialogSeekBright? = null
    var seekWebTextDialog: DialogSeekWebText? = null
    var newsLocaleDialog: DialogNewsLocale? = null
    var allowPopupDialog: DialogAllowPopup? = null
    var setFullDialog: DialogSetFull? = null
    var newsSearchDialog: DialogNewsSearch? = null
    var blockLinkDialog: DialogBlockLink? = null
    var darkConfirmDialog: DialogConfirm? = null
    var setAdblockDialog: DialogSetAdblock? = null
    var bookmarksDialog: WebBookmarksDialog? = null
    var setJavaDialog: DialogSetJava? = null
    var historyDialog: WebHistoryDialog? = null
    var setTmemDialog: DialogSetTmem? = null
    var editShortDialog: DialogEditShort? = null
    var areaToolbarOn: Boolean = false
    var urlLinkDialog: DialogUrlLink? = null
    var downGuideDialog: DialogConfirm? = null
    var setDownDialog: DialogSetDown? = null
    var editAreaDialog: DialogEditArea? = null
    var jsMessageDialog: DialogSetMsg? = null
    var snackbar: MySnackbar? = null
    var promptDialog: DialogPrompt? = null
    var editAuthDialog: DialogEditAuth? = null
    var editAuto: MyEditAuto? = null
    var permissionDialog: DialogPermission? = null
    var captureDialog: DialogCapture? = null
    var downPageDialog: DialogDownPage? = null
    var printPageDialog: DialogPrintPage? = null
    var setTransDialog: DialogSetTrans? = null
    var passInfoDialog: DialogPassInfo? = null
    var downUrlDialog: DialogDownUrl? = null
}

/** The browser activity's page state (moved out of `WebViewActivity`). */
class WebPageState {
    /** Opening a link as the tab's next page (one job, ten main-thread turns). */
    var openInNextPageJob: kotlinx.coroutines.Job? = null
    val openInNextPageBusy: Boolean get() = openInNextPageJob.running
    var frameShownHandled: Boolean = false
    var pageBottomMargin: Int = 0
    var pageFollowsSet: Boolean = false
    var pageViewListenerText: String? = null
    var pullMode: Int = 0
    var barOffset: Int = 0
    var imageOpenUrl: String? = null
    var imageOpenReferer: String? = null
    var jsBridgePage: WebNestView? = null
    /** A browser restart was asked for (secret mode switch). */
    var browserRestartRequested: Boolean = false
    var textZoomPending: Boolean = false
    var textZoomNudged: Boolean = false
    var themeOnStart: Boolean = false
    var pinchActive: Boolean = false
    var popupTitle: String? = null
    /** The download sheet opens for a blob the page handed over. */
    var downloadFromBlob: Boolean = false
    var urlChanged: Boolean = false
    var videoDownListenerText: String? = null
    var hostChanged: Boolean = false
    var externalDownload: Boolean = false
    /** The browser was created and its first tab is not set up yet. */
    var startupPending: Boolean = false
    var videoHostEntered: Boolean = false
    var videoJsonResultList: ArrayList<ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem?>? = null
    var useAppKeypad: Boolean = false
    /** Created from a saved state: the start page reload loads the saved page instead. */
    var savedPageLoadPending: Boolean = false
    var fromMenu: Boolean = false
    var addressPathSource: String? = null
    var addressPathCached: String? = null
    var pushBars: Runnable? = null
    /** finish() was called by the browser itself: onDestroy then ends the process. */
    var finishRequested: Boolean = false
    var valueCallback: ValueCallback<Array<Uri>>? = null
    var fileChooserParams: FileChooserParams? = null
    /** Address editing has started (keeps a second start out until it ends). */
    var addressEditStarted: Boolean = false
    var readDialogOpen: Boolean = false
    var backPageClientPage: WebNestView? = null
    var backFinishedPage: WebNestView? = null
    /** Rebuilding all tab frames (no second rebuild until the next turn). */
    var rebuildTabsJob: kotlinx.coroutines.Job? = null
    val rebuildTabsBusy: Boolean get() = rebuildTabsJob.running
    var backHiddenPage: WebNestView? = null
    /** A scroll-stop check is posted on the scroll bar. */
    var scrollStopPending: Boolean = false
    var permissionBlock: Int = 0
    /** A pop-up window asked for by the page is being created. */
    var popupWindowPending: Boolean = false
    var permissionRequest: PermissionRequest? = null
    var permissionOrigin: String? = null
    var canGoBackCache: Int = 0
    /** The location request shown in the permission dialog. */
    var dialogGeoCallback: GeolocationPermissions.Callback? = null
    var canGoForwardCache: Int = 0
    var popupPage: WebNestView? = null
    var pendingPage: WebNestView? = null
    var popupLoadState: Int = 0
    var runLinkActionListenerText: String? = null
    var pendingPermissionAllow: Int = 0
    var popupUrl: String? = null
    var permissionHost: String? = null
    /** The open permission request was answered with "Allow this time": granted but not saved (WvaSavePermissionTask). */
    var permissionOnce: Boolean = false
    var stateItem: StateItem? = null
    var popupHost: String? = null
    /** Checking the shown frame's pages in the background. */
    var pageFrameListenerJob: kotlinx.coroutines.Job? = null
    val pageFrameListenerBusy: Boolean get() = pageFrameListenerJob.running
    var sitePermissionAllow: Int = 0
    var popupPending: Boolean = false
    var pageTopMargin: Int = 0
    /** The site permissions to block, saved with [sitePermissionAllow] for [permissionHost]. */
    var saveBlockMask: Int = 0
    var hasRealPage: Boolean = false
    var progressBar: MyProgressBar? = null
    var savedThemeImg: Boolean = false
    var lastLoadUrl: String? = null
    /** Start-up loading of the site lists, then the start page reload (cancelled by pause / close). */
    var addPullViewJob: kotlinx.coroutines.Job? = null
    val addPullViewBusy: Boolean get() = addPullViewJob.running
    var videoPageUrl: String? = null
    /** Restoring the page width after a zoom change (100 ms later). */
    var pageClientJob: kotlinx.coroutines.Job? = null
    val pageClientBusy: Boolean get() = pageClientJob.running
    var pageScale: Float = 0f
    var lastScale: Float = 0f
    var segmentsFound: Boolean = false
    var segmentLengths: ArrayList<Int>? = null
    var segmentSplits: MutableList<Int>? = null
    var segmentExts: MutableList<String>? = null
    var restoredPageUrl: String? = null
    var downloadItems: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>? = null
    var adsDialogUrl: String? = null
    var colorsForStart: Boolean = false
    var adsAllowed: Boolean = false
    var pendingPageUrl: String? = null
    /** The browser is being sent to the background. */
    var sendingToBackground: Boolean = false
    var siteFixModeNow: Int = 0
    var linkActionUrl: String? = null
    var pullViewAdded: Boolean = false
    var siteFixMainFrame: Boolean = false
    var pageProgress: Int = 0
    var videoCheckStarted: Boolean = false
    var lastVideoCheckPage: String? = null
    var fullscreenButtonMode: Int = 0
    var barsTinted: Boolean = false
    /** The current page's address; setting it also sets [pageHost], so the two always belong together. */
    var pageUrl: String? = null
        set(value) {
            field = value
            pageHost = ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl(value, true)
        }

    /** The host of [pageUrl] (without "www."), for the per-site checks. */
    var pageHost: String? = null
        private set

    /** The page is on YouTube; follows [pageHost] (2026-12-09: a stored flag went stale when the app was reopened by an intent). */
    val onYouTube: Boolean get() = ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost(pageHost)
    var pageTitle: String? = null
    var passwordCheckDone: Boolean = false
    var blobPageUrl: String? = null
    var pullView: MyPullView? = null
    var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    var fileChooserCallback2: ValueCallback<Array<Uri>>? = null
    var fileChooserCallback3: ValueCallback<Array<Uri>>? = null
    var cameraUri: Uri? = null
    var deskModeStart: Boolean = false
    var coverView: LoadCover? = null
    var loadView: WebLoadView? = null
    var coverScrollY: Int = 0
    var coverTime: Long = 0
    var webBody: MyWebBody? = null
    /** Rebuilding a page whose web view was removed (one job). */
    var pageFrameJob: kotlinx.coroutines.Job? = null
    val pageFrameBusy: Boolean get() = pageFrameJob.running
    var freshLoad: Boolean = false
    var startPageSetupDone: Boolean = false
    /** Building the start page at start-up (not counted behind the splash screen). */
    var startPageSetupJob: kotlinx.coroutines.Job? = null
    val startPageSetupBusy: Boolean get() = startPageSetupJob.running
    var popupResultUrl: String? = null
    var popupTabUrl: String? = null
    var fakeTsMisses: Int = 0
}

/** The browser activity's misc state (moved out of `WebViewActivity`). */
class WebMiscState {
    /** Opening the text viewer. */
    var openTextViewerJob: kotlinx.coroutines.Job? = null
    val openTextViewerBusy: Boolean get() = openTextViewerJob.running
    var eventReceiver: BrowserEventReceiver? = null
    var filterService: MainFilterSvc? = null
    var scriptService: MainScriptSvc? = null
    var scriptCacheTime: Long = 0
    var scriptCacheUrl: String? = null
    var overrideUrl: String? = null
    /** A highlight to scroll to once its page has loaded (from the highlights list), -1 for none. */
    var highlightFocus: Long = -1L
    var scriptCache: ScriptCache? = null
    var hintsDismissed: Boolean = false
    /** Acting on the preview's Open with. */
    var previewDialogListenerJob: kotlinx.coroutines.Job? = null
    val previewDialogListenerBusy: Boolean get() = previewDialogListenerJob.running
    /** An app restart was asked for (until the restart with the tab runs). */
    var appRestartRequested: Boolean = false
    /** The tip on screen (ui/tips), if any. */
    var tipView: ch.opumlabs.opumbrowser.ui.browser.TipOverlay? = null
    /** Opening a link in another app. */
    var openIntentUrlJob: kotlinx.coroutines.Job? = null
    val openIntentUrlBusy: Boolean get() = openIntentUrlJob.running
    var lastLandscape: Boolean = false
    /** The browser was just created: the first resume knows it. */
    var resumeAfterCreate: Boolean = false
    var webClean: WebClean? = null
    var themeLight: Int = 0
    /** The comic page being checked is on hitomi.la (its own navigation bar selector in the detect script). */
    var comicHitomiPage: Boolean = false
    /** Opening the image preview. */
    var requestImagePreviewJob: kotlinx.coroutines.Job? = null
    val requestImagePreviewBusy: Boolean get() = requestImagePreviewJob.running
    var hmgLoad: WebHmgLoad? = null
    var dataCachesDirty: Boolean = false
    var glide: GlideRequests? = null
    var exitOnBackArmed: Boolean = false
    var darkSettingsChanged: Boolean = false
    /** One of the app's own screens is being started: the browsable-link check is skipped. */
    var launchingOwnActivity: Boolean = false
    var leavingByIntent: Boolean = false
    var emgLoad: WebEmgLoad? = null
}


/** Passwords to save or show, site locks and the permissions a page asked for. */
class WebSecurityState {
    /** This page's login form was already checked for a password to save (or a site lock). */
    var loginFormChecked: Boolean = false
    /** The login about to be offered has a saved name with another password ("Update password?"). */
    var infoPassUpdate: Boolean = false
    var lockCheckedUrl: String? = null
    var siteLockList: ArrayList<ch.opumlabs.opumbrowser.main.MainItem.ChildItem?>? = null
    var savePassHost: String? = null
    var savePassUser: String? = null
    var savePassWord: String? = null
    var infoPassHost: String? = null
    var savePassUrl: String? = null
    var infoPassUser: String? = null
    var passInfoListenerText: String? = null
    var infoPassWord: String? = null
    var infoPassUrl: String? = null
    var lockCheckedHost: String? = null
    /** The page's site lock check is waiting for the page script's answer. */
    var siteLockCheckPending: Boolean = false
}

/** Settings as they were when the browser last applied them, to see what changed when it comes back from the settings. */
class WebSavedSettings {
    var savedZtwor: Boolean = false
    var savedSecretLocked: Boolean = false
    var savedRecentLimit: Int = 0
    var savedDarkHome: Boolean = false
    var savedSecretx: Boolean = false
    var savedUpAlpha: Int = 0
    var savedEditorq: Int = 0
    var savedWebLand: Int = 0
    var savedTabLimit: Int = 0
    /** Closing tabs left unused for the set number of days, after the settings changed. */
    var applySettingsChangeJob: kotlinx.coroutines.Job? = null
    val applySettingsChangeBusy: Boolean get() = applySettingsChangeJob.running
    var savedBotItems: String? = null
    var savedBotLongs: String? = null
    /** The bars' button groups when Settings opened (a change rebuilds both bars). */
    var savedGroups: String? = null
    var savedFloatj: Int = 0
    var savedTabClose: Boolean = false
    var savedFloats: Int = 0
    var savedMidItems: String? = null
    var savedZoneGestureOff: Boolean = false
    var savedNewsPick: String? = null
    var savedDarkStart: Boolean = false
    var savedNewsArgb: Int = 0
    var savedDarkWeb: Boolean = false
    var savedImgBright: Int = 0
    var savedRecentSecret: Boolean = false
    var savedNavColor: Int = 0
    var savedShowStatus: Boolean = false
    var savedYouUnmute: Boolean = false
    var savedShowNavi: Boolean = false
    var savedAddrType: Int = 0
    var savedScrollPos: Int = 0
    var savedBarAlphas: Int = 0
    var savedShowUpPos: Int = 0
    var savedAddPage: Boolean = false
    var savedHideImage: Boolean = false
    var savedDownPos: Int = 0
    var savedZoneO_Q4: Boolean = false
    var savedShowFull: Boolean = false
    var savedShowDown: Boolean = false
    var savedIconArgb: Int = 0
    var savedYouRate: Boolean = false
    var savedBlockSsl: Boolean = false
    var savedZoneO_a5: Int = 0
    var savedWebLand2: Int = 0
    var savedHandTop: Int = 0
    var savedTopItems: String? = null
    var savedTransMode: Int = 0
    var savedTopToBottom: Boolean = false
    var savedBarsSide: Boolean = true
    var savedTransPage: Boolean = false
    var savedTransHide: Boolean = false
    var savedFixTop: Boolean = false
    var savedFixBot: Boolean = false
    var savedTrnsArgb: Int = 0
    var savedTopBarSize: Int = 0
    var savedZoomIcon: Boolean = false
    var savedBottomBarHeight: Int = 0
    var savedZoomArgb: Int = 0
    var savedTabBar: Int = 0
    var savedTabAccent: Boolean = false
    var savedFlt2Icon: Int = 0
    var savedTabColor: Int = 0
    var savedFlt3Icon: Int = 0
    var savedTabWidth: Int = 0
    var savedFlt2Argb: Int = 0
    var savedTabHeight: Int = 0
    var savedFlt3Argb: Int = 0
    var savedTabBarHeight: Int = 0
    var savedThemeHead: Int = 0
    var savedBarSwipes: String? = null
    var savedThemeColor: Int = 0
    var savedAddrItems: String? = null
    var savedNewsUse: Boolean = false
    var savedMenuItems: String? = null
    var savedNewsUrl: String? = null
    var savedNewsLang: Int = 0
    var savedAppRotation: Int = 0
    var savedNewsTitle: Boolean = false
    var savedCustomZones: Boolean = false
    var savedNewsIcon: Boolean = false
}

/** What the page scripts reported through the JavaScript bridge: media, SNS and comic finds, blobs, playback. */
class WebBridgeState {
    var instaAppId: String? = null
    var backPlaySrc: String? = null
    var backPlayIsPaused: Boolean = false
    var snsUrl: String? = null
    var youTubeUrl: String? = null
    /** The page's long-press parse script ran for this touch (cleared when the next touch starts). */
    var longParseDone: Boolean = false
    var imageUrl: String? = null
    var faceJson: String? = null
    var faceKind: Int = 0
    var fansHtml: String? = null
    var fansPoster: String? = null
    var fansMode: Int = 0
    var imageResults: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>? = null
    var fansVideoUrl: String? = null
    var speechText: String? = null
    var downloadFromBridge: Boolean = false
    var addedPlaySrc: String? = null
    var backPlayPaused: Boolean = false
    var backPlayAudio: Boolean = false
    var lastSnsUrl: String? = null
    var pausedSrc: String? = null
    var videoPaused: Boolean = false
    var pageBarColor: Int = 0
    var blobUrl: String? = null
    var blobDisposition: String? = null
    var blobMime: String? = null
    var instaIdLoaded: Boolean = false
    var vidDetKind: Int = 0
    var vidDe2Url: String? = null
    var vidDe2Poster: String? = null
    var vidDe3Text: String? = null
    var vidDe3Kind: Int = 0
    var hamTagClass: String? = null
    var pstMatch: String? = null
    var pstPoster: String? = null
    var pstPoster2: String? = null
    var phPstPoster: String? = null
    var phPstPoster2: String? = null
    var phPstMatch: String? = null
    var comicMode: Int = 0
    var loadHtml: String? = null
    var vidHasVideo: Boolean = false
    var snsFixUrl: String? = null
    var vidPaused: Boolean = false
    var videoQualitiesFound: Boolean = false
    var vidDuration: String? = null
    var lastHamTag: String? = null
    /** The site fix scripts for social sites were applied to this page. */
    var snsFixApplied: Boolean = false
    /** Background play keeps only the audio (the page asked for audio-only playback). */
    var backPlayAudioOnly: Boolean = false
}

/** Saving and printing: the image or page being saved, blob downloads, print jobs. */
class WebCaptureState {
    /** The image preview was opened from a link (the viewer shows it as a pop-up). */
    var imagePreviewFromLink: Boolean = false
    var openImagePath: String? = null
    var openImageFile: File? = null
    var openImageBitmap: Bitmap? = null
    var openImageSaved: Boolean = false
    var openLoadedImageText: String? = null
    var openImageDownId: Long = 0
    /** Opening a found video or blob (player, app or download). */
    var downBlobJob: kotlinx.coroutines.Job? = null
    val downBlobBusy: Boolean get() = downBlobJob.running
    /** The open download dialog is for a download from a PHP script (index.php?…): a picked image opens from the page. */
    var downDialogIsPhp: Boolean = false
    var captureFreeMemory: Long = 0
    var downPageResultText: String? = null
    var uriItem: UriItem? = null
    var printAdapter: PrintDocumentAdapter? = null
    var printJob: PrintJob? = null
    var previewImageUrl: String? = null
    var previewReferer: String? = null
}

/** The touch gesture in progress, worked out by [WebTouchController]: its mode, the screen zone and the direction. */
class WebGestureState {
    /** Where the last touch on the page went down (screen y). */
    var touchDownY: Float = 0f
    var gestureMode: Int = 0
    var gestureZone: Int = 0
    var gestureDirection: Int = 0
    var edgeDirection: Int = 0
    var blockedTouchDownTime: Long = 0
    var pinchStartX: FloatArray? = null
    var pinchStartY: FloatArray? = null
    /** A two-finger swipe with an action of its own: run when the fingers lift (0: none). */
    var pinchAction: Int = 0
    /** A finger is on a swipe right now (video retries and volume-key scrolling wait). */
    var touchInProgress: Boolean = false
    var touchDownEdge: Int = 0
    var edgeGestureStarted: Boolean = false
    var edgeTouchSide: Int = 0
    var fromEdgeGesture: Boolean = false
    var lastScrollY: Float = 0f
    var lastMoveX: Float = 0f
    var lastMoveY: Float = 0f
    var backSwipeState: Int = 0
    var forwardSwipeState: Int = 0
    var edgeTouchActive: Boolean = false
    var edgeHint: Int = 0
}

/** A long press on the page: what was pressed and the link title pill shown for it. */
class WebLongPressState {
    /** Showing the link title pill after a long press. */
    var linkPillJob: kotlinx.coroutines.Job? = null
    val linkPillBusy: Boolean get() = linkPillJob.running
    var linkPillX: Int = 0
    var linkPillY: Int = 0
    var longPressLinkUrl: String? = null
    var longPressSrcUrl: String? = null
    var longPressTitle: String? = null
    /** This touch's long-press message was handled (cleared when the next touch starts). */
    var longPressMessageSeen: Boolean = false
    /** The long-pressed item was inspected on the page this touch (cleared when the next touch starts). */
    var longPressInspected: Boolean = false
    var longPressPending: Boolean = false
    /** This touch's long press was followed up (link sheet, menu); cleared when the next touch starts. */
    var longPressHandled: Boolean = false
    /** The follow-up of a long press waiting for its turn. */
    var longPressFollowUpJob: kotlinx.coroutines.Job? = null
    val longPressFollowUpBusy: Boolean get() = longPressFollowUpJob.running
    var popItem: PopItem? = null
    var linkTitlePill: WebAreaText? = null
    var longPressImage: String? = null
    /** The long-pressed item is a video rather than an image (from the page inspection). */
    var longPressIsVideo: Boolean = false
    var longPressVideo: String? = null
}

/** Area selection on the page: the area toolbar and the area menu. */
class WebAreaState {
    /** Showing the area menu after a long press. */
    var areaMenuJob: kotlinx.coroutines.Job? = null
    val areaMenuBusy: Boolean get() = areaMenuJob.running
    /** Adding the area toolbar (then placing it). */
    var areaToolbarJob: kotlinx.coroutines.Job? = null
    val areaToolbarBusy: Boolean get() = areaToolbarJob.running
    var areaMenu: WebAreaMenu? = null
    /** Turning on area selection on the page. */
    var areaSelectJob: kotlinx.coroutines.Job? = null
    val areaSelectBusy: Boolean get() = areaSelectJob.running
    var areaResultCallbackText: String? = null
    var areaToolbar: WebAreaView? = null
    /** The area toolbar picks the part of a page to watch (Watch this page), with the watch sheet's other choices. */
    var watchPick: PageWatchDraft? = null
    var areaMenuX: Int = 0
    var areaMenuY: Int = 0
}

/** One-hand mode: the page pulled down within thumb reach, and its enter / exit animations. */
class WebHandModeState {
    var handEnterAnim: ValueAnimator? = null
    var handExitAnim: ValueAnimator? = null
    var handEnterOffset: Int = 0
    /** Applying the hand-mode enter animation's end is posted. */
    var handEnterApplyPending: Boolean = false
    var handModeOffset: Int = 0
    /** Applying the hand-mode exit animation's end is posted. */
    var handExitApplyPending: Boolean = false
}

/** The news list on the start page: its items, translation, refresh and menu. */
class WebNewsState {
    var quickNews: QuickNews? = null
    var newsListType: Int = 0
    var transNews: MainTransNews? = null
    /** A pause after a news load starts (no second load for 200 ms; counts as busy). */
    var newsLoadPauseJob: kotlinx.coroutines.Job? = null
    var newsRefreshTask: Runnable? = null
    var newsMenuOpen: Boolean = false
}

/** A site's permission request (camera, microphone, location, protected media) and the answer to it. */
class WebPermissionState {
    var requestsCamera: Boolean = false
    var requestsMic: Boolean = false
    var requestsProtectedMedia: Boolean = false
    var requestsLocation: Boolean = false
    var grantCamera: Boolean = false
    var grantMic: Boolean = false
    var grantLocation: Boolean = false
    var offerCamera: Boolean = false
    var offerMic: Boolean = false
    var offerMidi: Boolean = false
    var offerLocation: Boolean = false
    var permissionAllow: Int = 0
    var permissionPageUrl: String? = null
    var showPermissionDialogText: String? = null
    var permissionRequest2: PermissionRequest? = null
    var geoOrigin: String? = null
    /** Location request waiting for the system permission prompt (with [geoOrigin]). */
    var promptGeoCallback: GeolocationPermissions.Callback? = null
    /** The block mask to save once the system permission prompt is answered. */
    var promptBlockMask: Int = 0
    /** Kinds blocked for the asking site (saved or switched off for all sites; DbBookPms bits): never granted. */
    var blockedKinds: Int = 0
    /** The site that asked: answers are saved for it, not for whatever page is open by then. */
    var askingHost: String? = null

    /**
     * Grants what the site asked for except the kinds blocked for it ([blockedKinds]): "Allow" for the microphone
     * does not also hand over a camera the user blocked. Nothing left → refused (2026-12-10).
     */
    fun grantAllowed(request: PermissionRequest?) {
        request ?: return
        val blocked = blockedKinds
        val allowed = request.resources.orEmpty().filter { r ->
            when (r) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> blocked and 2 == 0
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> blocked and 4 == 0
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> blocked and 16 == 0
                else -> false
            }
        }
        if (allowed.isEmpty()) request.deny() else request.grant(allowed.toTypedArray())
    }
}
