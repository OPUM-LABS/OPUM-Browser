package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.WebData.chromeVersion
import ch.opumlabs.opumbrowser.main.WebData.destroyWebView
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.PageScripts.evalLongPressJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransClassJs
import ch.opumlabs.opumbrowser.main.PageScripts.translateJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.PageScripts.translateWatchJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.WebData.setUserAgent
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.main.ScreenUtil.closeKeyboard
import ch.opumlabs.opumbrowser.main.TextFormat.trimSpaceSlash
import ch.opumlabs.opumbrowser.main.UrlExtract.hasKnownScheme
import ch.opumlabs.opumbrowser.main.UrlExtract.intentToUrl
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeShorts
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeIdOf
import ch.opumlabs.opumbrowser.main.StreamUtil.userFontResponse
import ch.opumlabs.opumbrowser.main.AppIntents.openIntentUri
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.ui.browser.DialogFrame
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.ui.browser.ScrollNavi
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import ch.opumlabs.opumbrowser.web.WebTransControl
import ch.opumlabs.opumbrowser.wview.WebUpView
import ch.opumlabs.opumbrowser.wview.WebUpView.UpViewListener
import java.net.URLDecoder
import kotlin.math.max
import android.os.Looper
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import ch.opumlabs.opumbrowser.web.deleteSiteCookies
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.web.setListener
import ch.opumlabs.opumbrowser.web.applyUserAgent
import ch.opumlabs.opumbrowser.web.setEnableJs
import ch.opumlabs.opumbrowser.web.setViewCookie
import ch.opumlabs.opumbrowser.web.setWebLoading
import ch.opumlabs.opumbrowser.web.applyJsBlock

/**
 * The in-app web sheet (pages opened from the browser: link preview, license, ad-filter / script pages, area blocking).
 * A tall sheet with the address field (Go loads it), Google-translate button (with its busy ring), refresh / stop,
 * the page, and Close / New URL / menu (translate automatically, open in browser / new tab / ..., block area).
 * The page itself is the old code: the `WebNestView` with its clients, the translate and block-area scripts and
 * controls, the scroll bar, the swipe-back / forward arrows, the go-to-top button and the progress line are the old
 * views inside one `AndroidView`; only the bars are Compose (on [ComposeBottomDialog]).
 * Same constructor, shows itself. [urlMode] 1 = image / popup menu, 2 = no menu button, 3 = license (fixed title, no New
 * URL), 4 = no New URL.
 */
@Suppress("deprecation")
class DialogWebView(
    mainActivity: android.app.Activity?,
    pageUrlParam: String?,
    referer: String?,
    external: Boolean,
    urlModeParam: Int,
    dialogWebListener: DialogWebListener?
) : ComposeBottomDialog(mainActivity) {
    /** Stand-in for the old refresh / stop image buttons (only their visibility mattered). */
    inner class Vis(init: Int) {
        var visibility by mutableIntStateOf(init)
    }

    /** Stand-in for the old busy ring over the translate button. */
    inner class Cover {
        var visibility by mutableIntStateOf(View.GONE)
        fun hide() { visibility = View.GONE }
        fun post(r: Runnable?): Boolean = r != null && mainHandler?.post(r) == true
    }

    /** Stand-in for the old address field. */
    inner class Edit {
        var text by mutableStateOf("")
        var focused = false
        fun setText(retry: CharSequence?) { text = retry?.toString() ?: "" }
        fun setText(res: Int) { text = appCtx?.getString(res) ?: "" }
        fun isFocused(): Boolean = focused
        fun clearFocus() { focusManager?.clearFocus() }
        fun str(): String = text
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    /** Page translation. */
    val trans = WebSheetTrans(this)
    var customView: View? = null
    var gestureDetect: GestureDetector? = null
    var pendingAction: Boolean = false
    var clickedOnce: Boolean = false
    /** Edge-swipe navigation state. */
    val swipe = WebSheetSwipe(this)
    var pendingJs: String? = null
    var upViewShown: Boolean = false
    var moreMenu: MyPopupMenu? = null
    var loadPending: Boolean = false
    /** Block-area selection. */
    val area = WebSheetArea(this)
    var loadCover: Cover? = Cover()
    var badgeView: View? = null
    var touchSlop: Int = 0
    var hostActivity: android.app.Activity? = null
    var appCtx: Context? = null
    var confirmPending: Boolean = false
    var webListener: DialogWebListener? = null
    var layoutRtl: Boolean = false
    var urlMode: Int = 0
    var sheetShown: Boolean = false
    var pageUrl: String? = null
    var pageHost: String? = null
    var scrollBase: Int = 0
    var referer: String? = null
    var scrollShift: Int = 0
    var prevUrl: String? = null
    var urlBlocked: Boolean = false
    var historyUrl: String? = null
    var cleanEngine: WebClean? = null
    var dialogFrame: DialogFrame? = null
    var firstLoad: Boolean = false
    var urlEdit: Edit? = Edit()
    var progressVis: Vis? = Vis(0)
    var stopVis: Vis? = Vis(8)
    var dismissed: Boolean = false
    var webFrameView: FrameLayout? = null
    var finishHandled: Boolean = false
    var page: WebNestView? = null
    var lastFinishedUrl: String? = null
    var progressBar: MyProgressBar? = null
    var progressValue: Int = 0
    var scrollBarView: MyScrollBar? = null
    var progressRunnable: Runnable? = null
    var upView: WebUpView? = null
    var scrollLocked: Boolean = false
    var naviLeft: ScrollNavi? = null
    var scrollRunnable: Runnable? = null
    var naviRight: ScrollNavi? = null

    private var focusManager: FocusManager? = null
    private var menuOpen by mutableStateOf(false)
    private var menuNoti by mutableStateOf(false)

    override val scrimAlpha: Float get() = 0.6f

    init {
        this.progressRunnable = setProgressTask()
        this.scrollRunnable = updatePosTask()
        this.hostActivity = mainActivity
        this.appCtx = context
        this.webListener = dialogWebListener
        this.urlMode = urlModeParam
        this.pageUrl = pageUrlParam
        this.referer = referer
        this.pageHost = hostOfUrl(pageUrlParam, true)
        if (external) {
            this.prevUrl = this.pageUrl
            this.urlBlocked = true
        }
        this.cleanEngine = MainApp.webClean(this.appCtx, false)
        this.layoutRtl = isRtl(this.appCtx)
        this.touchSlop = MainApp.dp80 / 2
        if (urlMode != 2 && urlMode != 3 && urlMode != 4) {
            this.confirmPending = ReadSettings.viewTrans.value
        }
        if (urlMode == 3) {
            urlEdit?.setText(AppR.string.show_license)
        } else {
            urlEdit?.setText(pageUrl)
        }
        menuNoti = ZtwoSettings.notiMenu.value
        buildViews()
        this.gestureDetect = GestureDetector(this.appCtx, NavForwardGestures())
        setScreen { Screen() }
        show()
        mainHandler?.post { attach() }
    }

    private val hasNewUrl: Boolean get() = urlMode != 3 && urlMode != 4
    private val hasMenu: Boolean get() = urlMode != 2 && urlMode != 3 && urlMode != 4

    /** Where the main address bar is (the preview's bar goes on the same side): measured once when the preview opens. */
    // lazy: this property comes after the init block that already draws the screen
    private val barOnTop: Boolean by lazy { ch.opumlabs.opumbrowser.ui.browser.previewBarOnTop() }

    /** The view the address menu points at (inside the bar's site name). */
    private var addressAnchor: View? = null
    private var addressMenu: MyPopupMenu? = null

    /** Lock in the bar: the security sheet of the previewed page (needs the browser activity). */
    private fun showSecurity() {
        val wa = hostActivity as? ch.opumlabs.opumbrowser.web.WebViewActivity ?: return
        ch.opumlabs.opumbrowser.dialog.SiteSecurityDialog(wa, page) { warned -> DialogWebCerti(wa, page, warned) }
    }

    /**
     * Long press on the site name: the address menu of the main bar (same items, icons and speech bubble), acting on
     * the previewed page (2026-11-20, owner).
     */
    private fun showAddressMenu() {
        val host = hostActivity as? ch.opumlabs.opumbrowser.main.MainActivity ?: return
        val anchor = addressAnchor ?: return
        val url = page?.url ?: pageUrl ?: return
        addressMenu?.dismissNow()
        val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUi
        fun icon(item: ch.opumlabs.opumbrowser.view.PopMenuItem, black: Int, darkRes: Int) = item.also { it.iconRes = if (dark) darkRes else black }
        val items = ArrayList<ch.opumlabs.opumbrowser.view.PopMenuItem>()
        items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(0, AppR.string.copy_url), AppR.drawable.outline_link_black_24, AppR.drawable.outline_link_dark_24))
        items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(1, AppR.string.share_url), AppR.drawable.outline_share_black_24, AppR.drawable.outline_share_dark_24))
        items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(2, AppR.string.paste_url), AppR.drawable.outline_content_paste_black_24, AppR.drawable.outline_content_paste_dark_24))
        items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(3, AppR.string.open_copied_url), AppR.drawable.outline_open_in_new_black_24, AppR.drawable.outline_open_in_new_dark_24))
        if (webListener != null) {
            items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(4, AppR.string.open_new_tab), AppR.drawable.outline_tab_new_right_black_24, AppR.drawable.outline_tab_new_right_dark_24))
            items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(5, AppR.string.open_with), AppR.drawable.outline_apps_black_24, AppR.drawable.outline_apps_dark_24))
        }
        val siteHost = try { android.net.Uri.parse(url).host } catch (_: Exception) { null }
        if (!siteHost.isNullOrEmpty()) {
            items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(6, host.getString(AppR.string.delete_cookie) + " (" + siteHost.removePrefix("www.") + ")"),
                AppR.drawable.outline_delete_sweep_black_24, AppR.drawable.outline_delete_sweep_dark_24))
        }
        if (url.startsWith("https://") && host is ch.opumlabs.opumbrowser.web.WebViewActivity) {
            items.add(icon(ch.opumlabs.opumbrowser.view.PopMenuItem(7, AppR.string.view_certi), AppR.drawable.outline_verified_user_black_24, AppR.drawable.outline_verified_user_dark_24))
        }
        val menu = MyPopupMenu(host, null, anchor, items, dark, object : MyPopupListener {
            override fun onClose() { addressMenu?.dismissNow(); addressMenu = null }
            override fun onItem(view: View?, id: Int): Boolean { addressAction(id, url); return true }
        })
        menu.bubble = true
        addressMenu = menu
    }

    private fun clipboardText(): String? = try {
        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
    } catch (_: Exception) { null }

    private fun addressAction(id: Int, url: String) {
        val title = page?.title
        when (id) {
            0 -> MainUtil.copyTextToast(context, AppR.string.copied_clipboard, "Copied URL", url)
            1 -> FileNames.shareText(hostActivity, url, title)
            2, 3 -> {
                // paste: into the address (to edit); open copied: load it here
                val clip = clipboardText()
                if (clip.isNullOrEmpty()) { showToast(context, AppR.string.empty); return }
                urlEdit?.text = clip
                if (id == 3) mainHandler?.post { updateUrlText() }
            }
            4 -> webListener?.onAction(3, url, title)
            5 -> webListener?.onAction(10, url, title)
            6 -> {
                val wa = hostActivity as? ch.opumlabs.opumbrowser.web.WebViewActivity
                val siteHost = try { android.net.Uri.parse(url).host } catch (_: Exception) { null } ?: return
                val done = Runnable { mainHandler?.post { showToast(context, AppR.string.deleted) } }
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DELETE_BROWSING_DATA)) {
                    try {
                        ch.opumlabs.opumbrowser.web.WebProfiles.webStorage()?.let { storage ->
                            androidx.webkit.WebStorageCompat.deleteBrowsingDataForSite(storage, siteHost, { it.run() }, done)
                            return
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("DialogWebView.addressAction", e)
                    }
                }
                if (wa != null) { with(wa) { deleteSiteCookies(url, siteHost) } }
                done.run()
            }
            7 -> (hostActivity as? ch.opumlabs.opumbrowser.web.WebViewActivity)?.let { DialogWebCerti(it, page) }
        }
    }

    /** The address as a site name ("heise.de"), or the text itself when it is no address (license title, empty). */
    private fun shortHost(text: String): String {
        val host = try { android.net.Uri.parse(text).host } catch (_: Exception) { null }
        return host?.removePrefix("www.")?.takeIf { it.isNotEmpty() } ?: text
    }

    /**
     * The link preview (reworked 2026-11-20, owner): a floating card with a gap to the screen edges and a dashed
     * outline, so it reads as temporary; one compact bar on the side where the main address bar is (top / bottom):
     * close, a "Preview" badge with the site name (tap it to edit the address), reload / stop, open as tab, and the
     * menu (translate and the rest). Dragging the bar down closes the preview.
     */
    @Composable
    private fun Screen() {
        focusManager = LocalFocusManager.current
        ch.opumlabs.opumbrowser.ui.browser.PreviewCard(
            barOnTop = barOnTop,
            onClosed = { dismiss() },
            onOutside = { cancelFromOutside() },
            bar = { PreviewBar() },
        ) {
            dialogFrame?.let { root ->
                AndroidView(factory = { root }, modifier = Modifier.fillMaxSize())
            }
        }
    }

    /** The preview's only bar (the card draws the drag handle): close · lock + site · reload / stop · open as tab · menu. */
    @Composable
    private fun PreviewBar() {
        var editing by androidx.compose.runtime.remember { mutableStateOf(false) }
        val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
        run {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { closeClick().onClick(null) }) {
                    Icon(painterResource(AppR.drawable.outline_close_black_24), stringResource(AppR.string.close))
                }
                val ed = urlEdit
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (editing && ed != null && urlMode != 3) {
                        BasicTextField(
                            value = ed.text,
                            onValueChange = { ed.text = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { editing = false; mainHandler?.post { updateUrlText() } }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged {
                                ed.focused = it.isFocused
                                if (!it.isFocused && editing) editing = false
                            },
                        )
                        androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
                    } else {
                        val text = ed?.text ?: ""
                        val secure = text.startsWith("https://")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (secure) {
                                // the lock: the site's security sheet, as on the main address bar
                                Icon(
                                    painterResource(AppR.drawable.outline_lock_black_24), stringResource(AppR.string.view_certi),
                                    Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable { showSecurity() }.padding(7.dp),
                                )
                            }
                            Box(
                                Modifier.weight(1f, fill = false)
                                    .combinedClickable(
                                        enabled = ed != null && urlMode != 3,
                                        onClick = { editing = true },
                                        onLongClick = { showAddressMenu() },
                                    ),
                            ) {
                                // anchor for the address menu (a View, like the main bar's)
                                AndroidView(factory = { c -> View(c).also { addressAnchor = it } }, modifier = Modifier.matchParentSize())
                                Text(
                                    if (text.isEmpty()) stringResource(AppR.string.web_edit_hint) else shortHost(text),
                                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    color = if (text.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(start = if (secure) 2.dp else 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                )
                            }
                        }
                    }
                    if (loadCover?.visibility == View.VISIBLE) {
                        // translating
                        Spinner(Modifier.size(18.dp).align(Alignment.CenterEnd))
                    }
                }
                if (progressVis?.visibility == View.VISIBLE) {
                    IconButton(onClick = { showStopClick().onClick(null) }) {
                        Icon(painterResource(AppR.drawable.outline_refresh_black_24), stringResource(AppR.string.refresh))
                    }
                }
                if (stopVis?.visibility == View.VISIBLE) {
                    IconButton(onClick = { syncProgressClick().onClick(null) }) {
                        Icon(painterResource(AppR.drawable.baseline_stop_black_24), stringResource(AppR.string.stop))
                    }
                }
                if (hasNewUrl) {
                    IconButton(onClick = { actionClick().onClick(null) }) {
                        Icon(painterResource(AppR.drawable.outline_tab_new_right_black_24), stringResource(AppR.string.new_url))
                    }
                }
                if (hasMenu || !sheetShown) {
                    Box(Modifier.onGloballyPositioned {
                        // the translate control opens at the menu button
                        val p = it.positionInWindow()
                        trans.transX = p.x; trans.transY = p.y; trans.transW = it.size.width; trans.transH = it.size.height
                    }) {
                        IconButton(onClick = { openMenu() }) {
                            BadgedBox(badge = { if (menuNoti) Badge() }) {
                                Icon(painterResource(AppR.drawable.outline_more_vert_black_24), stringResource(AppR.string.more_options))
                            }
                        }
                        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                            if (!sheetShown) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(AppR.string.translate)) },
                                    leadingIcon = { Icon(painterResource(AppR.drawable.outline_g_translate_black_24), null, Modifier.size(20.dp)) },
                                    onClick = { menuOpen = false; trans.onTranslate() },
                                )
                            }
                            if (hasMenu) for (item in menuItems()) {
                                // icons as in the link long-press menu (same actions)
                                val iconRes = when (item.first) {
                                    100 -> AppR.drawable.outline_translate_black_24
                                    101 -> AppR.drawable.outline_block_black_24
                                    6 -> if (SyncSettings.secretMode.value) AppR.drawable.outline_mood_black_24 else MainConst.linkMenuIconsBlack[6]
                                    else -> if (urlMode != 1 && item.first in MainConst.linkMenuIconsBlack.indices) MainConst.linkMenuIconsBlack[item.first] else 0
                                }
                                DropdownMenuItem(
                                    leadingIcon = if (iconRes != 0) { { Icon(painterResource(iconRes), null, Modifier.size(20.dp)) } } else null,
                                    text = { Text(stringResource(item.second)) },
                                    trailingIcon = if (item.third) {
                                        { Icon(painterResource(AppR.drawable.outline_check_black_24), null, Modifier.size(20.dp)) }
                                    } else null,
                                    onClick = { menuOpen = false; dismissNowStep().onItem(null, item.first) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /** Menu entries (id, label, checked). */
    private fun menuItems(): List<Triple<Int, Int, Boolean>> {
        if (urlMode == 1) {
            return listOf(
                Triple(0, AppR.string.only_image, false),
                Triple(1, AppR.string.image_list, false),
                Triple(2, AppR.string.pop_allow, false),
            )
        }
        val menuNames = MainConst.linkMenuNames
        return listOf(
            Triple(100, AppR.string.trans_auto, ReadSettings.viewTrans.value),
            Triple(2, menuNames[2], false),
            Triple(5, menuNames[5], false),
            Triple(6, if (SyncSettings.secretMode.value) AppR.string.normal_tab else menuNames[6], false),
            Triple(7, menuNames[7], false),
            Triple(8, menuNames[8], false),
            Triple(101, AppR.string.block_area, false),
        )
    }

    /** Menu button: clears the one-time dot, then opens the menu. */
    private fun openMenu() {
        if (ZtwoSettings.notiMenu.value) {
            ZtwoSettings.edit(appCtx) { set(ZtwoSettings.notiMenu, false) }
            menuNoti = false
        }
        if (hostActivity == null) return
        menuOpen = true
    }



    /** The old page area (everything below the address bar and above the buttons). */
    @android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
    private fun buildViews() {
        val context = appCtx ?: return
        val root = DialogFrame(context)
        val webFrame = FrameLayout(context)
        root.addView(webFrame, RelativeLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val badge = View(context)
        badge.setVisibility(View.GONE)
        val badgeLp = FrameLayout.LayoutParams(dpToPx(context, 130.0f).toInt(), dpToPx(context, 24.0f).toInt())
        badgeLp.gravity = Gravity.BOTTOM or Gravity.RIGHT
        webFrame.addView(badge, badgeLp)
        val progress = MyProgressBar(context)
        progress.fixedColor = true
        progress.showTrack = true
        progress.barHeightPx = dpToPx(context, 1.5f).toInt()
        progress.drawSkipped = true
        progress.setVisibility(View.GONE)
        root.addView(progress, RelativeLayout.LayoutParams(MATCH_PARENT, dpToPx(context, 2.0f).toInt()))
        val leftNavi = ScrollNavi(context)
        leftNavi.setVisibility(View.INVISIBLE)
        val nlLp = RelativeLayout.LayoutParams(MainApp.dp80, MATCH_PARENT)
        nlLp.addRule(RelativeLayout.ALIGN_PARENT_LEFT)
        root.addView(leftNavi, nlLp)
        val rightNavi = ScrollNavi(context)
        rightNavi.setVisibility(View.INVISIBLE)
        val nrLp = RelativeLayout.LayoutParams(MainApp.dp80, MATCH_PARENT)
        nrLp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
        root.addView(rightNavi, nrLp)
        val scrollBar = MyScrollBar(context)
        scrollBar.useCompact()
        scrollBar.topInset = 0
        scrollBar.bottomInset = maxOf(MainApp.dp56 - MainApp.dp48, 0)
        scrollBar.setVisibility(View.INVISIBLE)
        val sbLp = RelativeLayout.LayoutParams(dpToPx(context, 32.0f).toInt(), -1)
        sbLp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
        root.addView(scrollBar, sbLp)
        val anchor = View(context)
        anchor.isClickable = false
        root.addView(anchor, RelativeLayout.LayoutParams(1, 1))
        dialogFrame = root
        webFrameView = webFrame
        progressBar = progress
        naviLeft = leftNavi
        naviRight = rightNavi
        scrollBarView = scrollBar
        badgeView = badge
        trans.transAnchor = anchor
        // theme / listeners (old UpdateUpViewTask)
        if (AppState.darkUi) {
            progress.applyColors(0xC8FFFFFF.toInt(), 0xFF000000.toInt())
        } else {
            progress.applyColors(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false), MainConst.ICON_LIGHT)
        }
        webFrame.setBackgroundColor(if (AppState.darkWeb) 0xFF212121.toInt() else -1)
        leftNavi.setup(layoutRtl, true)
        rightNavi.setup(layoutRtl, false)
        if (ZoneSettings.scrollPos.value != 0) {
            scrollBar.setPreColor(if (AppState.darkUi) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt())
            if (ZoneSettings.scrollPos.value == 1) {
                sbLp.removeRule(11)
                sbLp.addRule(RelativeLayout.ALIGN_PARENT_LEFT)
                scrollBar.setPosLeft(true)
            }
            scrollBar.setListener(scrollToStep())
        }
    }

    fun hasDialogClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (hasDialog() || view == null || dialogFrame == null) {
                return@OnClickListener
            }
            trans.removeTransFrame()
            if (trans.menuTransControl == null) {
                trans.menuTransControl = WebTransControl(hostActivity ?: return@OnClickListener)
                customView = view
                mainHandler?.post(trans.showTransMenuTask())
            }
        }
    }

    internal inner class NavForwardGestures : SimpleOnGestureListener() {
        override fun onFling(down: MotionEvent?, move: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val dialogWebView = this@DialogWebView
            val layoutRtl = dialogWebView.layoutRtl
            if (dialogWebView.page == null) {
                return false
            }
            if (dialogWebView.swipe.swipeState == 0) {
                val swipeEdge = dialogWebView.swipe.swipeEdge
                if (swipeEdge == 1) {
                    if (velocityX > 600.0f) {
                        if (layoutRtl) {
                            dialogWebView.navForward()
                        } else {
                            dialogWebView.navBack()
                        }
                    }
                } else if (swipeEdge == 2 && velocityX < -600.0f) {
                    if (layoutRtl) {
                        dialogWebView.navBack()
                    } else {
                        dialogWebView.navForward()
                    }
                }
            }
            return super.onFling(down, move, velocityX, velocityY)
        }
    }

    private fun attach() {
        if (webFrameView != null) {
            val page = WebNestView(hostActivity)
            this.page = page
            // element hiding / scriptlets of the uBlock Origin-compatible engine, as in the browser tabs
            page.uboCosmetic = ch.opumlabs.opumbrowser.web.filter.UboCosmetic.attach(page)
            page.setVerticalScrollBarEnabled(ZoneSettings.scrollPos.value == 0)
            webFrameView?.addView(this.page, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            val handler = mainHandler ?: return
            handler.post(setupPageTask())
        }
    }

    private fun setupPageTask(): Runnable {
        fun openPageStep(): Runnable {
            fun openUrlTask(): Runnable {
                fun addBridgeStep(): Runnable {
                    fun openUrlStep(): Runnable {
                        @android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
                        fun placeBars() {
                            var rightMargin: Int = 0
                            val gravity: Int
                            val leftMargin: Int
                            if (page == null || this.upView != null || webFrameView == null) {
                                return
                            }
                            val upPos = ZoneSettings.showUpPos.value
                            if (upPos == 1) {
                                leftMargin = MainApp.dp4
                                gravity = Gravity.BOTTOM or Gravity.LEFT
                                rightMargin = 0
                            } else if (upPos == 2) {
                                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                                leftMargin = 0
                                rightMargin = 0
                            } else {
                                if (upPos != 3) {
                                    return
                                }
                                gravity = Gravity.BOTTOM or Gravity.RIGHT
                                rightMargin = MainApp.dp4
                                leftMargin = 0
                            }
                            val dp48Px = MainApp.dp48
                            val layoutParams = FrameLayout.LayoutParams(dp48Px, dp48Px)
                            layoutParams.bottomMargin = MainApp.dp8
                            layoutParams.gravity = gravity
                            layoutParams.leftMargin = leftMargin
                            layoutParams.rightMargin = rightMargin
                            try {
                                val webUpView = WebUpView(appCtx ?: throw IllegalStateException("no context"))
                                this.upView = webUpView
                                webUpView.setVisibility(View.GONE)
                                this.upView?.setBgColors(false)
                                val upView = this.upView
                                val upViewActions = upViewActions()
                                if (upView != null) {
                                    upView.longPressEnabled = false
                                    upView.listener = upViewActions
                                }
                                webFrameView?.addView(upView, layoutParams)
                            } catch (e: Exception) {
                                AppLog.skipped("DialogWebView.placeBars", e)
                            }
                        }
                        return Runnable {
                            this.page?.let { page ->
                                page.openUrl(pageUrl, referer)
                                setProgress(0)
                                if (!firstLoad) {
                                    firstLoad = true
                                }
                                if (ZoneSettings.showUpPos.value == 0) return@Runnable
                                val handler = mainHandler ?: return@Runnable
                                handler.post { placeBars() }
                            }
                        }
                    }
                    return Runnable {
                        this.page?.let { page ->
                            loadPending = true
                            page.addJavascriptInterface(
                                WebAppInterface(),
                                "android"
                            )
                            val handler = mainHandler
                            if (handler == null) {
                                return@Runnable
                            }
                            handler.post(openUrlStep())
                        }
                    }
                }
                return Runnable {
                    this.page?.let { page ->
                        page.setWebViewClient(LocalWebViewClient())
                        page.webChromeClient = LocalChromeClient()
                        page.setListener(pageListener())
                        page.setDownloadListener(PageDownloadListener())
                        val handler = mainHandler
                        if (handler == null) {
                            return@Runnable
                        }
                        handler.post(addBridgeStep())
                    }
                }
            }
            return Runnable {
                this.page?.let { page ->
                    setAlgorithmicDark(page.settings, AppState.darkWeb)
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post(openUrlTask())
                }
            }
        }
        return Runnable {
            this.page?.let { page ->
                val index = ZoneSettings.textSize.value
                if (index < 50 || index > 500) {
                    ZoneSettings.editLocal { set(ZoneSettings.textSize, 100) }
                }
                val settings = page.settings
                settings.textZoom = ZoneSettings.textSize.value
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.domStorageEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.databaseEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.allowFileAccess = true
                if (ZoneSettings.hideImage.value) {
                    settings.loadsImagesAutomatically = false
                }
                val deskMode = page.deskMode
                val context = appCtx
                if (deskMode) {
                    setUserAgent(settings, chromeVersion(context))
                } else {
                    page.applyUserAgent(context, ZtwoSettings.agentType.value, settings)
                }
                page.setEnableJs(BrowserSettings.enableJs.value)
                page.setViewCookie(appCtx)
                page.overScrollMode = 2
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(openPageStep())
            }
        }
    }

    private fun upViewActions(): UpViewListener {
        return object : UpViewListener {
            override fun onTap() {
                val webPage = this@DialogWebView.page
                if (webPage == null || webPage.coversPage()) {
                    return
                }
                val scrollAnim = ZtwoSettings.scrollAnim.value
                val page = this@DialogWebView.page
                if (scrollAnim) {
                    page?.pageUp(true)
                } else if ((page?.scrollY ?: 0) > 0) {
                    this@DialogWebView.page?.scrollTo(0, 0)
                }
            }

            override fun onHold() {
            }
        }
    }

    private fun pageListener(): WebViewListener {
        return object : WebViewListener {
            override fun onCrashAction(action: Int) {
            }

            override fun openAdvanced() {
            }

            override fun onProgress(progress: Int) {
                var offset = 0
                val starting = progress < 1
                updateUpView()
                val scrollBase = this@DialogWebView.scrollBase
                val view = badgeView
                val height = if (view != null && view.getVisibility() == View.VISIBLE) view.height else 0
                if (view != null && view.getVisibility() == View.VISIBLE && height != 0) {
                    val scrollShift = (progress - scrollBase) + this@DialogWebView.scrollShift
                    this@DialogWebView.scrollShift = scrollShift
                    if (scrollShift > height) {
                        this@DialogWebView.scrollShift = height
                        offset = height
                    } else if (scrollShift < 0) {
                        this@DialogWebView.scrollShift = 0
                    } else {
                        offset = scrollShift
                    }
                    badgeView?.setAlpha(1.0f - offset.toFloat() / height)
                    badgeView?.translationY = this@DialogWebView.scrollShift.toFloat()
                }
                this@DialogWebView.scrollBase = progress
                val runnable = scrollRunnable
                val scrollBarView = this@DialogWebView.scrollBarView
                if (scrollBarView == null || scrollLocked) {
                    return
                }
                scrollLocked = true
                scrollBarView.removeCallbacks(runnable)
                this@DialogWebView.scrollBarView?.post(runnable)
            }

            override fun canPull(): Boolean {
                return false
            }

            override fun onScrollStop() {
            }

            override fun onBlockCount(count: Int) {
            }

            override fun onPull(x: Float, y: Float, action: Int): Boolean {
                return false
            }

            override fun onPageCommit(pageUrl: String?) {
            }
        }
    }

    internal inner class PageDownloadListener : DownloadListener {
        override fun onDownloadStart(
            url: String?,
            userAgent: String?,
            contentDisposition: String?,
            mimeType: String?,
            contentLength: Long
        ) {
            webListener?.onDownload(url, contentDisposition, mimeType, contentLength)
        }
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val page = this.page
            if (page == null) {
                return@Runnable
            }
            loadPending = false
            page.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val page = this.page
            if (page == null) {
                return@Runnable
            }
            loadPending = true
            page.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun clearWebCache() {
        clearWebCache(page)
        finishHandled = false
    }

    private fun dismissTask(): Runnable {
        return Runnable {
            dismiss()
        }
    }

    private fun setProgressTask(): Runnable {
        return Runnable {
            setProgress(progressValue)
        }
    }

    private fun updatePosTask(): Runnable {
        return Runnable {
            scrollBarView?.updatePos(0, 0)
            scrollLocked = false
        }
    }

    private fun dismissNowStep(): MyPopupListener {
        return object : MyPopupListener {
            override fun onClose() {
                val moreMenu = this@DialogWebView.moreMenu ?: return
                moreMenu.dismissNow()
                this@DialogWebView.moreMenu = null
            }

            override fun onItem(view: View?, id: Int): Boolean {
                val dialogWebView = this@DialogWebView
                dialogWebView.webListener?.let { dialogWebListener ->
                    if (dialogWebView.urlMode == 1) {
                        if (id == 0) {
                            dialogWebListener.onShown()
                            return true
                        }
                        if (id == 1) {
                            dialogWebListener.onHidden()
                            return true
                        }
                        dialogWebListener.onClosed()
                        return true
                    }
                    if (id == 100) {
                        val viewTrans = !ReadSettings.viewTrans.value
                        ReadSettings.edit(dialogWebView.appCtx) { set(ReadSettings.viewTrans, viewTrans) }
                        if (ReadSettings.viewTrans.value) {
                            if (!dialogWebView.loadPending) {
                                showToast(dialogWebView.appCtx, AppR.string.http_warning)
                                return true
                            }
                            if (dialogWebView.trans.transState != TranslateState.DETECTING) {
                                dialogWebView.trans.stopTrans()
                                if (dialogWebView.trans.transState == TranslateState.DETECTED) {
                                    dialogWebView.area.confirmArea(false)
                                }
                                dialogWebView.trans.startTrans(dialogWebView.trans.transLang)
                                if (dialogWebView.trans.transState == TranslateState.DETECTED && dialogWebView.trans.transLang.isNullOrEmpty()) {
                                    showToast(dialogWebView.appCtx, AppR.string.select_lang)
                                    return true
                                }
                            }
                        }
                    } else {
                        if (id != 101) {
                            dialogWebListener.onAction(id, dialogWebView.pageUrl, dialogWebView.page?.title)
                            return true
                        }
                        if (dialogWebView.appCtx != null && dialogWebView.area.areaView == null && dialogWebView.webFrameView != null && !dialogWebView.pendingAction) {
                            dialogWebView.pendingAction = true
                            dialogWebView.area.areaTouched = false
                            dialogWebView.mainHandler?.post { dialogWebView.area.openAreaViewTask() }
                        }
                    }
                }
                return true
            }
        }
    }

    private fun showCover() {
        val loadCover = this.loadCover ?: return
        loadCover.visibility = View.VISIBLE
    }

    private fun hideCoverTask(): Runnable {
        return Runnable {
            val loadCover = this.loadCover
            if (loadCover == null) {
                return@Runnable
            }
            loadCover.visibility = View.GONE
            this.loadCover?.hide()
            this.loadCover = null
        }
    }

    fun evalJsTask(outer: DialogWebView, useScript: Boolean): Runnable {
        return Runnable {
            val dialogWebView = outer
            val script = if (useScript) translateWatchJs() else translateJs(dialogWebView.trans.transBannerClass)
            evalJs(dialogWebView.page, script, true)
        }
    }




    fun evalLongPressJsTask(outer: DialogWebView, script: String?): Runnable {
        return Runnable {
            evalLongPressJs(outer.page, script)
        }
    }




    private fun showStopClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (progressVis == null || page == null) return@OnClickListener
            val buttonImage = stopVis ?: return@OnClickListener
            if (buttonImage.visibility == View.VISIBLE) return@OnClickListener
            progressVis?.visibility = View.GONE
            stopVis?.visibility = View.VISIBLE
            updateUrlText()
        }
    }








    fun releaseTask() {
        area.areaView?.let { webAreaView ->
            webAreaView.release()
            webFrameView?.removeView(area.areaView)
            area.areaView = null
            this.page?.setOnTouchListener(null)
        }
    }



    private fun syncProgressClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val page = this.page
            if (page == null) {
                return@OnClickListener
            }
            setProgress(page.progress)
            this.page?.stopLoading()
        }
    }








    private fun scrollToStep(): MyScrollBar.ScrollBarListener {
        return object : MyScrollBar.ScrollBarListener {
            override fun scrollTo(position: Int) {
                val page = this@DialogWebView.page ?: return
                page.scrollTo(0, position)
            }

            override fun scrollPos(): Int {
                val page = this@DialogWebView.page ?: return 0
                return page.scrollTop
            }

            override fun onDragEnd() {
            }

            override fun scrollRange(): Int {
                val page = this@DialogWebView.page ?: return 0
                return page.scrollRange
            }

            override fun scrollExtent(): Int {
                val page = this@DialogWebView.page ?: return 0
                return page.scrollExtent
            }
        }
    }

    private fun closeClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            dismiss()
        }
    }

    private fun actionClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val dialogWebListener = webListener
            if (dialogWebListener == null) return@OnClickListener
            val webPage = this.page ?: return@OnClickListener
            if (urlMode != 1) {
                dialogWebListener.onAction(3, pageUrl, webPage.title)
                return@OnClickListener
            }
            if (clickedOnce) {
                return@OnClickListener
            }
            clickedOnce = true
            try {
                webFrameView?.removeView(webPage)
                val page = this.page
                this.page = null
                webListener?.onNewWindow(page, page?.url)
            } catch (e: Exception) {
                AppLog.skipped("DialogWebView.actionClick", e)
            }
            clickedOnce = false
        }
    }

    interface DialogWebListener {
        fun onAction(action: Int, url: String?, label: String?)

        fun onClosed()

        fun onDownload(url: String?, userAgent: String?, mimeType: String?, size: Long)

        fun onNewWindow(webNestView: WebNestView?, url: String?)

        fun onShown()

        fun onHidden()
    }

    private inner class LocalChromeClient : WebChromeClient() {
        /**
         * Watches page console errors: an uncaught "borderRadius" error means the area-select script broke (handled
         * once via AreaScriptTask); a refused Google Translate script/stylesheet (CSP) while translating
         * switches the translation to mode 2 and reloads it (E).
         */
        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
            val dialog = this@DialogWebView
            val message = if (consoleMessage == null) null else consoleMessage.message()
            if (dialog.area.areaView != null && !message.isNullOrEmpty() && message.startsWith("Uncaught")
                && message.indexOf("borderRadius", 8) != -1
            ) {
                if (dialog.area.areaView != null && !dialog.trans.transRunning) {
                    dialog.trans.transRunning = true
                    dialog.runInBackground(area.areaScriptTask())
                }
            } else if (dialog.confirmPending && !message.isNullOrEmpty()) {
                val at = message.indexOf("Refused to load the s")
                if (at != -1 && (message.startsWith(
                        "cript",
                        at + 21
                    ) || message.startsWith("tylesheet", at + 21))
                    && message.indexOf("https://translate.google", at + 27) != -1
                ) {
                    dialog.trans.transState = TranslateState.BLOCKED
                    dialog.trans.transOn = false
                    dialog.trans.transLang = null
                    dialog.trans.transPick = null
                    dialog.hideCover()
                }
            }
            return super.onConsoleMessage(consoleMessage)
        }

        override fun onJsAlert(
            webView: WebView?,
            url: String?,
            message: String?,
            result: JsResult?
        ): Boolean {
            if (result == null) {
                return false
            }
            val dialogWebView = this@DialogWebView
            if (dialogWebView.area.areaView != null) {
                result.cancel()
                return true
            }
            if (message.isNullOrEmpty() || !message.startsWith("sb:")) {
                return false
            }
            if (message == "sb:ads_preview") {
                val page = dialogWebView.page ?: return false
                dialogWebView.prevUrl = dialogWebView.pageUrl
                dialogWebView.urlBlocked = true
                page.prepareReload()
            } else if (message == "sb:ads_open") {
                val page = dialogWebView.page ?: return false
                dialogWebView.prevUrl = dialogWebView.pageUrl
                dialogWebView.urlBlocked = true
                page.prepareReload()
            } else {
                if (message != "sb:link_setting") return false
                val dialogWebListener = dialogWebView.webListener ?: return false
                dialogWebListener.onAction(11, dialogWebView.pageUrl, null)
            }
            result.confirm()
            return true
        }

        override fun onJsConfirm(
            webView: WebView?,
            url: String?,
            message: String?,
            result: JsResult?
        ): Boolean {
            if (result == null) {
                return false
            }
            if (this@DialogWebView.area.areaView == null) {
                return super.onJsConfirm(webView, url, message, result)
            }
            result.cancel()
            return true
        }

        override fun onJsPrompt(
            webView: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: JsPromptResult?
        ): Boolean {
            if (result == null) {
                return false
            }
            if (this@DialogWebView.area.areaView == null) {
                return super.onJsPrompt(webView, url, message, defaultValue, result)
            }
            result.cancel()
            return true
        }

        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            val dialogWebView = this@DialogWebView
            if (dialogWebView.page == null) {
                return
            }
            dialogWebView.setProgress(newProgress)
        }
    }

    private inner class WebAppInterface {

        @android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
        private fun pageReadyStep(): Runnable {
            return Runnable {
                val dialogWebView = this@DialogWebView
                if (dialogWebView.appCtx != null) {
                    dialogWebView.hideCover()
                    val view: View? = if (dialogWebView.dialogFrame != null) dialogWebView.badgeView else null
                    if (dialogWebView.dialogFrame != null && view != null) {
                        val layoutParams: FrameLayout.LayoutParams? = if (ZoneSettings.showUpPos.value == 3) (view.layoutParams as FrameLayout.LayoutParams?) else null
                        if (ZoneSettings.showUpPos.value == 3 && layoutParams != null) {
                            layoutParams.gravity = Gravity.BOTTOM or Gravity.LEFT
                        }
                        val badgeView = dialogWebView.badgeView
                        if (badgeView != null) {
                            if (AppState.darkUi) {
                                badgeView.setBackgroundResource(AppR.drawable.trans_logo_short_back_dark)
                            } else {
                                badgeView.setBackgroundResource(AppR.drawable.trans_logo_short_back_color)
                            }
                        }
                        if (dialogWebView.trans.transState != TranslateState.DETECTED || !dialogWebView.trans.transOn) {
                            dialogWebView.badgeView?.setVisibility(View.GONE)
                        } else if (dialogWebView.badgeView?.getVisibility() != View.VISIBLE) {
                            dialogWebView.scrollShift = 0
                            dialogWebView.badgeView?.setAlpha(1.0f)
                            dialogWebView.badgeView?.translationY = 0.0f
                            dialogWebView.badgeView?.setVisibility(View.VISIBLE)
                        }
                    }
                    dialogWebView.trans.transControl?.let { webTransControl ->
                        webTransControl.showState(
                            dialogWebView.trans.transLang,
                            dialogWebView.trans.transOn,
                            dialogWebView.trans.transState
                        )
                    }
                    if (dialogWebView.trans.transState != TranslateState.DETECTING) {
                        val transPick = dialogWebView.trans.transPick
                        dialogWebView.trans.transPick = null
                        if (!transPick.isNullOrEmpty()) {
                            dialogWebView.confirmPending = true
                            if (!transPick.isNullOrEmpty()) {
                                dialogWebView.runInBackground(evalLongPressJsTask(dialogWebView, transPick))
                            }
                        } else if (!AlbumSettings.transPick.value.isNullOrEmpty()) {
                            dialogWebView.page?.evaluateJavascript(
                                "document.cookie",
                                dialogWebView.trans.transLangFromCookieCallback()
                            )
                        }
                        val context = dialogWebView.appCtx
                        if (context != null && !DataTrans.instance(context).hasLanguages()) {
                            injectTransJs(dialogWebView.page)
                        }
                        if (dialogWebView.trans.transBannerClass.isNullOrEmpty()) {
                            checkTransClassJs(dialogWebView.page)
                        }
                    }
                }
            }
        }

        @JavascriptInterface
        fun onJsResult(callback: String?, result: String?) {
            if (callback.isNullOrEmpty()) {
                return
            }
            val isTransUser = callback == "onTransUser"
            val dialogWebView = this@DialogWebView
            if (isTransUser) {
                if ("1" == result) {
                    dialogWebView.trans.transState = TranslateState.BLOCKED
                    dialogWebView.trans.transOn = false
                    dialogWebView.trans.transLang = null
                    dialogWebView.trans.transPick = null
                    dialogWebView.hideCover()
                    return
                }
                val transExists = "2" == result
                dialogWebView.loadCover?.post { dialogWebView.showCover() }
                dialogWebView.runInBackground(evalJsTask(dialogWebView, transExists))
                return
            }
            if (callback == "onTransList") {
                if (dialogWebView.page == null || result.isNullOrEmpty()) {
                    return
                }
                dialogWebView.trans.transListJson = result
                dialogWebView.runInBackground(dialogWebView.trans.parseTransResultTask())
                return
            }
            if (callback == "onTransClass") {
                if (dialogWebView.page != null) {
                    if ("0" == result) {
                        dialogWebView.trans.transBannerClass = "-"
                        return
                    }
                    if (result.isNullOrEmpty()) {
                        dialogWebView.trans.transBannerClass = "-"
                    } else if (dialogWebView.trans.transBannerClass.isNullOrEmpty()) {
                        dialogWebView.trans.transClassResult = result
                        dialogWebView.runInBackground(dialogWebView.trans.langPrefixTask())
                    }
                }
            }
        }

        @JavascriptInterface
        fun onObserDet(transLang: String?, transOn: Int) {
            val dialogWebView = this@DialogWebView
            if (transOn == 0) {
                dialogWebView.trans.transState = TranslateState.DETECTING
            } else {
                dialogWebView.trans.transState = TranslateState.DETECTED
                dialogWebView.trans.transOn = transOn == 2
                dialogWebView.trans.transLang = transLang
                if (AlbumSettings.transPick.value.isNullOrEmpty()) {
                    AlbumSettings.editLocal { set(AlbumSettings.transPick, transLang) }
                    AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                    PrefAlbum.saveTrans(dialogWebView.appCtx)
                }
                if (MainUtil.sameObject(dialogWebView.trans.transPick, transLang)) {
                    dialogWebView.trans.transPick = null
                }
            }
            val handler = dialogWebView.mainHandler ?: return
            handler.post(pageReadyStep())
        }
    }

    fun loadPage(pageUrl: String?) {
        if (this.page != null) {
            val isHttp = isHttpUrl(pageUrl)
            val loadPending = this.loadPending
            if (isHttp) {
                if (loadPending) {
                    this.loadPending = false
                    this.page?.let { page ->
                        page.post(removeJsBridgeTask())
                        return
                    }
                    return
                }
                return
            }
            if (loadPending) {
                return
            }
            this.loadPending = true
            val page = this.page ?: return
            page.post(addJsBridgeTask())
        }
    }

    fun updateUpView() {
        if (ZoneSettings.showUpPos.value == 0) return
        val webUpView = this.upView ?: return
        if (!upViewShown) {
            webUpView.hide()
            return
        }
        val scrollY = (page ?: return).scrollY
        val height = (webFrameView ?: return).height
        val upView = this.upView
        if (scrollY <= height) {
            upView?.hide()
        } else {
            upView?.scheduleHide()
            upView?.setVisibility(View.VISIBLE)
        }
    }



    fun hideCover() {
        val loadCover = this.loadCover ?: return
        loadCover.post(hideCoverTask())
    }


    fun hasDialog(): Boolean {
        return !(trans.transLangDialog == null && area.areaGuideDialog == null && trans.transGuideDialog == null && area.editAreaDialog == null && trans.transControl == null)
    }

    fun updateUrlText() {
        var shownUrl: String?
        if (this.urlEdit == null || this.page == null) {
            return
        }
        area.clearArea(true)
        if (urlMode == 3) {
            shownUrl = pageUrl
        } else {
            shownUrl = trimSpaceSlash(this.urlEdit?.str())
            if (shownUrl.isNullOrEmpty()) {
                shownUrl = pageUrl
                if (shownUrl.isNullOrEmpty()) {
                    showToast(appCtx, AppR.string.empty)
                    progressVis?.visibility = View.VISIBLE
                    stopVis?.visibility = View.GONE
                    return
                }
            }
        }
        this.urlEdit?.let { urlEdit ->
            urlEdit.clearFocus()
            closeKeyboard(appCtx, window?.decorView)
        }
        val samePage = MainUtil.sameObject(shownUrl, pageUrl)
        val page = this.page
        if (samePage) {
            page?.prepareReload()
        } else {
            page?.openUrl(UrlExtract.normalizeUrl(null, shownUrl), null)
        }
    }

    fun pausePage() {
        page?.pauseOnce()
    }


    fun resumePage() {
        page?.onResume()
    }



    fun startNavi(start: Boolean, animate: Boolean) {
        if (swipe.swipeState != 0 || page == null) {
            return
        }
        swipe.swipeState = 2
        swipe.swipeDir = 0
        swipe.swipeEdge = 0
        swipe.swipeMoved = false
        swipe.moveCountX = 0
        swipe.moveCountY = 0
        swipe.swipeStarted = false
        if (!start) {
            this.naviLeft?.hide()
            this.naviRight?.let { naviRight ->
                naviRight.hide()
                return
            }
            return
        }
        val naviLeft = this.naviLeft
        if (layoutRtl) {
            if (animate) {
                naviLeft?.hide()
                this.naviRight?.let { naviRight ->
                    naviRight.hide()
                    return
                }
                return
            }
            naviLeft?.hide()
            this.naviRight?.let { naviRight ->
                naviRight.hide()
                return
            }
            return
        }
        if (animate) {
            naviLeft?.hide()
            this.naviRight?.let { naviRight ->
                naviRight.hide()
                return
            }
            return
        }
        naviLeft?.hide()
        this.naviRight?.hide()
    }

    fun navForward() {
        startNavi(true, false)
        val page = this.page
        if (page == null || !page.canGoForward()) {
            return
        }
        this.page?.goForward()
    }

    fun handleUrl(webNestView: WebNestView?, source: String?): Boolean {
        var source = source
        if (area.areaView == null) {
            if (webNestView == null || source.isNullOrEmpty()) {
                return false
            }
            if (source.startsWith("http")) {
                if (!source.startsWith("://", 4) && !source.startsWith("s://", 4)) {
                    try {
                        source = URLDecoder.decode(source, "UTF-8")
                    } catch (e: Exception) {
                        AppLog.skipped("DialogWebView.handleUrl", e)
                    }
                }
                val sourceUrl = source
                if (URLUtil.isNetworkUrl(sourceUrl) && sourceUrl?.endsWith(".pdf") == true) {
                    webListener?.onDownload(sourceUrl, null, "application/pdf", 0L)
                } else {
                    source = sourceUrl
                }
            } else if (source.startsWith("tel:") || source.startsWith("mailto:") || source.startsWith("sms:")) {
                AppIntents.openIntentUri(hostActivity, source)
                return true
            }
            if (hasKnownScheme(source)) {
                return false
            }
            val intentUrl = intentToUrl(source, true)
            if (intentUrl.isNullOrEmpty()) {
                return false
            }
            webNestView.openUrl(intentUrl, null)
            return true
        }
        val progressBar = this.progressBar
        if (progressBar != null && !progressBar.drawSkipped) {
            setProgress(100)
            return true
        }
        return true
    }

    fun navBack() {
        startNavi(true, true)
        val page = this.page
        if (page == null || !page.canGoBack()) {
            return
        }
        this.page?.goBack()
    }

    fun setProgress(newProgressValue: Int) {
        this.progressValue = newProgressValue
        val loadBar = this.progressBar ?: return
        if (area.areaView != null) {
            loadBar.setSkipDraw(true)
            progressVis?.visibility = View.VISIBLE
            stopVis?.visibility = View.GONE
            return
        }
        val progressValue = Math.round(loadBar.progress)
        if (newProgressValue == 100 && progressValue == 100) {
            this.progressBar?.setSkipDraw(true)
            progressVis?.visibility = View.VISIBLE
            stopVis?.visibility = View.GONE
            return
        }
        progressVis?.visibility = View.GONE
        stopVis?.visibility = View.VISIBLE
        val progressBar = loadBar
        if (progressBar.drawSkipped) {
            progressBar.progress = 0.0f
            this.progressBar?.setSkipDraw(false)
            setProgress(max(newProgressValue, 50))
        } else if (progressValue < newProgressValue) {
            progressBar.progress = (progressValue + 3).toFloat()
            progressRunnable?.let { runnable ->
                this.progressBar?.removeCallbacks(runnable)
                this.progressBar?.post(runnable)
            }
        }
    }


    override fun dismiss() {
        if (dismissed) {
            return
        }
        dismissed = true
        if (appCtx != null) {
            trans.dismissTransLang()
            area.areaGuideDialog?.dismiss()
            area.areaGuideDialog = null
            trans.transGuideDialog?.dismiss()
            trans.transGuideDialog = null
            area.editAreaDialog?.dismiss()
            area.editAreaDialog = null
            moreMenu?.dismissNow()
            moreMenu = null
            this.page?.let { page ->
                destroyWebView(page, true)
                this.page = null
            }
            trans.removeTransFrame()
            dialogFrame?.release()
            dialogFrame = null
            progressBar?.release()
            progressBar = null
            scrollBarView?.releaseAll()
            scrollBarView = null
            upView?.release()
            upView = null
            naviLeft?.release()
            naviLeft = null
            naviRight?.release()
            naviRight = null
            loadCover?.hide()
            loadCover = null
            badgeView = null
            trans.transAnchor = null
            trans.transLang = null
            trans.transPick = null
            trans.transBannerClass = null
            hostActivity = null
            appCtx = null
            webListener = null
            pageHost = null
            referer = null
            prevUrl = null
            historyUrl = null
            webFrameView = null
            gestureDetect = null
            area.areaText = null
            area.areaPreviewJs = null
            trans.notiListener = null
            cleanEngine = null
        }
        super.dismiss()
    }

    /**
     * Edge-swipe navigation: a touch starting at the left/right edge zone (ZoneSettings.portAreaLeft.value/S widths) or, when enabled,
     * anywhere (swipe state 3) and moving horizontally drags the back/forward indicator (NAVL/NAVR); releasing past the
     * threshold goes back or forward (mirrored for RTL, A). Vertical scrolling or a page that scrolls
     * horizontally cancels it. Always passes the event on.
     */
    public override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (gestureDetect != null) {
            gestureDetect?.onTouchEvent(ev)
        }
        val action = ev.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            swipe.swipeDown(ev)
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            swipe.swipeUp(layoutRtl)
        } else if (action == MotionEvent.ACTION_MOVE) {
            swipe.swipeMove(ev, layoutRtl)
        }
        return super.dispatchTouchEvent(ev)
    }






        fun stopTransIfAny() {
        if (trans.transControl != null) {
            trans.stopTrans()
            return
        }
        if (area.areaView != null) {
            area.clearArea(true)
            return
        }
        val page = this.page
        if (page == null || !page.canGoBack()) {
            dismiss()
        } else {
            this.page?.goBack()
        }
    }

    override fun backCloses(): Boolean = false

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (menuOpen) {
            menuOpen = false
            return
        }
        stopTransIfAny()
    }

    private inner class LocalWebViewClient : WebViewClient() {

        private fun pageStyleTask() {
            val dialogWebView = this@DialogWebView
            dialogWebView.area.applyAreaStyle()
            val page: WebNestView? = if (BrowserSettings.adsBlock.value) dialogWebView.page else null
            if (BrowserSettings.adsBlock.value && page != null) {
                page.blocking.startAdsClean(dialogWebView.pageUrl, dialogWebView.pageHost)
            }
            dialogWebView.area.clearArea(false)
        }

        private fun updateUpViewTask() {
            val dialogWebView = this@DialogWebView
            dialogWebView.updateUpView()
        }

        private fun applyAreaStyleTask() {
            val dialogWebView = this@DialogWebView
            dialogWebView.area.applyAreaStyle()
            if (!BrowserSettings.adsBlock.value) return
            val page = dialogWebView.page ?: return
            page.blocking.startAdsClean(dialogWebView.pageUrl, dialogWebView.pageHost)
        }

        private fun updateUpViewStep() {
            val dialogWebView = this@DialogWebView
            dialogWebView.updateUpView()
        }

        private fun applyAreaStyleAgainTask() {
            val dialogWebView = this@DialogWebView
            dialogWebView.area.applyAreaStyle()
        }

        override fun doUpdateVisitedHistory(webView: WebView?, url: String?, isReload: Boolean) {
            val dialogWebView = this@DialogWebView
            var found = false
            if (!MainUtil.sameObject(dialogWebView.pageUrl, url)) {
                val youTubeId = if (UrlSites.isYouTubeUrl(url) && UrlSites.isYouTubeWatch(url) && !UrlSites.isYouTubeShorts(url)) UrlSites.youTubeIdOf(url) else null
                if (!youTubeId.isNullOrEmpty() && youTubeId != dialogWebView.historyUrl) {
                    found = true
                }
                dialogWebView.historyUrl = youTubeId
            }
            dialogWebView.pageUrl = url
            dialogWebView.pageHost = hostOfUrl(url, true)
            val editPure: Edit? = if (dialogWebView.urlMode != 3) dialogWebView.urlEdit else null
            if (dialogWebView.urlMode != 3 && editPure != null && !editPure.isFocused()) {
                dialogWebView.urlEdit?.setText(dialogWebView.pageUrl)
            }
            if (found) {
                val page = dialogWebView.page ?: return
                page.reload()
                return
            }
            if (dialogWebView.confirmPending) {
                dialogWebView.hideCover()
                dialogWebView.trans.startTrans(null)
            }
            dialogWebView.runInBackground { applyAreaStyleAgainTask() }
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogWebView = this@DialogWebView
            val page = dialogWebView.page ?: return
            page.setWebLoading(false)
            dialogWebView.loadPage(url)
            if (!dialogWebView.finishHandled && !url.isNullOrEmpty() && (url != dialogWebView.lastFinishedUrl)) {
                dialogWebView.finishHandled = true
                dialogWebView.lastFinishedUrl = url
                dialogWebView.mainHandler?.post { dialogWebView.clearWebCache() }
            }
            dialogWebView.pageUrl = url
            dialogWebView.pageHost = hostOfUrl(url, true)
            dialogWebView.runInBackground { applyAreaStyleTask() }
            if (BrowserSettings.enableJs.value) {
                dialogWebView.page?.applyJsBlock(dialogWebView.pageUrl, dialogWebView.pageHost, true)
            }
            val editPure: Edit? = if (dialogWebView.urlMode != 3) dialogWebView.urlEdit else null
            if (dialogWebView.urlMode != 3 && editPure != null && !editPure.isFocused()) {
                dialogWebView.urlEdit?.setText(dialogWebView.pageUrl)
            }
            if (dialogWebView.confirmPending) {
                dialogWebView.hideCover()
                dialogWebView.trans.startTrans(null)
            }
            dialogWebView.page?.post { updateUpViewStep() }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogWebView = this@DialogWebView
            val page = dialogWebView.page ?: return
            page.setWebLoading(true)
            dialogWebView.loadPage(url)
            dialogWebView.pageUrl = url
            dialogWebView.pageHost = hostOfUrl(url, true)
            dialogWebView.runInBackground { pageStyleTask() }
            if (BrowserSettings.enableJs.value) {
                dialogWebView.page?.applyJsBlock(dialogWebView.pageUrl, dialogWebView.pageHost, false)
            }
            val editPure: Edit? = if (dialogWebView.urlMode != 3) dialogWebView.urlEdit else null
            if (dialogWebView.urlMode != 3 && editPure != null && !editPure.isFocused()) {
                dialogWebView.urlEdit?.setText(dialogWebView.pageUrl)
            }
            dialogWebView.page?.post { updateUpViewTask() }
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogWebView = this@DialogWebView
            dialogWebView.page = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogWebView.mainHandler ?: return true
            handler.post(dialogWebView.dismissTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val dialogWebView = this@DialogWebView
            if (dialogWebView.page == null || webResourceRequest == null || webResourceRequest.url == null) {
                return null
            }
            val url = webResourceRequest.url.toString()
            dialogWebView.loadPage(url)
            val webResourceResponse: WebResourceResponse? = if (ZoneSettings.userFont.value) StreamUtil.userFontResponse(dialogWebView.appCtx, url) else null
            if (ZoneSettings.userFont.value && webResourceResponse != null) {
                return webResourceResponse
            }
            if (!BrowserSettings.adsBlock.value) {
                return null
            }
            if (!MainUtil.sameObject(dialogWebView.prevUrl, dialogWebView.pageUrl)) {
                dialogWebView.prevUrl = dialogWebView.pageUrl
                dialogWebView.urlBlocked =
                    DataBookAds.instance(dialogWebView.appCtx).hasSiteOf(dialogWebView.pageUrl, dialogWebView.pageHost)
            }
            val webClean: WebClean? = if (dialogWebView.urlBlocked) null else dialogWebView.cleanEngine
            val response: WebResourceResponse? = if (dialogWebView.urlBlocked || webClean == null) null else webClean.intercept(
                    dialogWebView.appCtx,
                    webView,
                    webResourceRequest,
                    dialogWebView.pageUrl,
                    dialogWebView.pageHost,
                    url,
                    0
                )
            if (dialogWebView.urlBlocked || webClean == null || response == null) {
                return null
            }
            return response
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogWebView = this@DialogWebView
            if (dialogWebView.page == null || webResourceRequest == null || webResourceRequest.url == null) {
                return true
            }
            val source = webResourceRequest.url.toString()
            if (source.isNullOrEmpty()) {
                return true
            }
            dialogWebView.loadPage(source)
            return dialogWebView.handleUrl(dialogWebView.page, source)
        }
    }

    companion object {
    }
}
