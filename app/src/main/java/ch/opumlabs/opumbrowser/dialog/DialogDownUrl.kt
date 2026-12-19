package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.main.AppLog
import android.app.Activity
import ch.opumlabs.opumbrowser.view.anyListener
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.drawable.Drawable
import android.graphics.drawable.PictureDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView.ScaleType
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.request.RequestListener
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogDownSize.DownSizeListener
import ch.opumlabs.opumbrowser.dialog.DialogPreview.PreviewListener
import ch.opumlabs.opumbrowser.down.DownParseList
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownAdapter.MainDownListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUri.storageVolume
import ch.opumlabs.opumbrowser.main.AppIntents.pickTreeFolder
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.main.UrlExtract.urlFromText
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.MainUtil.faceUrl
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
import ch.opumlabs.opumbrowser.main.UrlUtil.isFakeStream
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.ui.browser.DownRow
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebSnsLoad
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The download sheet (a link / image / video / page media from the browser, the download list, the image viewer):
 * file header (type icon and name, replaced by the picture preview once it loads), "file exists" note, name field
 * (size or the size button, settings), download folder (menu of known folders + "direct select") with open / share /
 * link details / play, the list of video variants (HLS, DASH, Reddit, Dzen, Vimeo, page face items) and the SNS
 * loader states (waiting, countdown, error + report), and Download / Fast download (or Retry / List / Link).
 * All the work is the old code; the old views became [Node] stand-ins that the Compose layout reads, except the
 * icon / preview images and the variant list, which stay the old views. Same constructor; shows itself once ready.
 */
class DialogDownUrl(
    mainActivity: android.app.Activity?,
    downUrlParam: String?,
    refererParam: String?,
    headerNameParam: String?,
    dispositionHeaderParam: String?,
    contentTypeParam: String?,
    fileSizeParam: Long,
    mimeTypeParam: Int,
    listStateParam: Int,
    faceList: ArrayList<ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem?>?,
    appCode: Int,
    list: MutableList<FaceItem?>?,
    mode: Int,
    downUrlListener: DownUrlListener?
) : ComposeBottomDialog(mainActivity) {
    /** Stand-in for one old view: what the old code set on it, for the Compose layout to show. */
    inner class Node(initVis: Int = 0) {
        var visibility by mutableIntStateOf(initVis)
        var textRes by mutableIntStateOf(0)
        var txt by mutableStateOf<CharSequence?>(null)
        var color by mutableIntStateOf(0)
        var dot by mutableStateOf(false)
        var busy by mutableStateOf(false)
        var count by mutableStateOf<String?>(null)
        var click: View.OnClickListener? = null
        var nodeWidth = 0
        var nodeHeight = 0
        fun setText(newTxt: CharSequence?) { txt = newTxt; textRes = 0 }
        fun setText(res: Int) { textRes = res; txt = null }
        fun str(): String? {
            val s = (if (textRes != 0) appCtx?.getString(textRes) else txt?.toString()) ?: return null
            return s.trim { it <= ' ' }
        }
        fun shown(): String = (if (textRes != 0) appCtx?.getString(textRes) else txt?.toString()) ?: ""
        fun setTextColor(newColor: Int) { color = newColor }
        fun setOnClickListener(newClick: View.OnClickListener?) { click = newClick }
        fun setNoti(newDot: Boolean) { dot = newDot }
        fun post(r: Runnable?): Boolean = r != null && mainHandler?.post(r) == true
        fun postDelayed(r: Runnable?, ms: Long): Boolean = r != null && mainHandler?.postDelayed(r, ms) == true
        fun getWidth(): Int = nodeWidth
        fun getHeight(): Int = nodeHeight
        /** The busy spinner over the sheet. */
        fun setBusy(height: Int, progress: Int, newBusy: Boolean, animate: Boolean) { busy = newBusy }
        /** The countdown text in the loading cover. */
        fun setCount(color: Int, dp: Int, label: String?) { count = label }
        /** Old `MyLineFrame.addView`: the picture preview moved into the header. */
        fun addView(view: View?, lp: ViewGroup.LayoutParams?) { headerImage = view; headerImageW = lp?.width ?: 0; tick++ }
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var previewImage: MyRoundImage? = null
    var m3u8Items: ArrayList<M3u8Item?>? = null
    val loadCover = Node(8)
    var faceItems: ArrayList<FaceItem?>?
    var progressValue: Int = 0
    var appCode: Int = 0
    val statusText: Node? get() = waitingText.takeIf { statusActive }
    var loadState: Int = 0
    val errorReport: Node? get() = reportButton.takeIf { reportReady }
    var itemsIn: ArrayList<DownListItem?>? = null
    /** The list of found files (was a `MyRecyclerView` with `MainDownAdapter`; Compose rows since 2026-11-17). */
    val listNode = Node(8)
    var sizeList: MutableList<FaceItem?>?
    internal var downItems by mutableStateOf<List<DownListItem>>(emptyList())
    internal var downListener: MainDownListener? = null
    var downItemList: ArrayList<DownListItem?>? = null
    val formNode = Node()
    var downItemIn: DownListItem? = null
    val mainButton = Node().also { it.setText(AppR.string.download) }
    var m3u8In: M3u8Item? = null
    val msgText: Node? get() = fastButton.takeIf { msgActive }
    var faceIn: FaceItem? = null
    val bodyToggle = Node()
    var posterUrl: String? = null
    val playNode = Node(8)
    var sizeDialog: DialogDownSize? = null
    val waitingText = Node(8).also { it.setText(AppR.string.waiting) }
    var linkDialog: DialogDownLink? = null
    val reportButton = Node(8).also { it.setText(AppR.string.report_error) }
    var nameList: ArrayList<String?>? = null
    val fastButton = Node(8).also { it.setText(AppR.string.fast_down) }
    /** The file can be split ("fast"): the one Download button then uses the Speed setting's connections (the
     *  separate "Fast download" button is gone, 2026-11-20). */
    var fastAllowed: Boolean = false
    var savedPath: String? = null
    var downUrl: String?
    var moreMenu: MyPopupMenu? = null
    var referer: String?
    var pendingName: String? = null
    var urlListener: DownUrlListener?
    var targetUri: UriItem? = null
    var posterListener: DownPosterListener? = null
    var nameEdited: Boolean = false
    var posterSrc: String? = null
    var imageOpened: Boolean = false
    var iconTinted: Boolean = false
    var dismissed: Boolean = false
    /** Looks up the sizes shown in the quality list and under the name. */
    internal val sizes = DownSizes(this)
    internal val sizeScope get() = taskScope
    var baseName: String? = null
    var smallLayout: Boolean = false
    var hostActivity: android.app.Activity?
    internal var fileName: String? = null
    var lineHidden: Boolean = false
    var appCtx: Context?
    var nameTyped: Boolean = false
    var headerName: String?
    var apkType: Boolean
    var dispositionHeader: String?
    var skipCheck: Boolean = false
    var mimeType: Int
    var iconFixed: Boolean = false
    var hasDownloaded: Boolean
    var sizeLoaded: Boolean = false
    var pendingMessage: String? = null
    var pendingTitle: String? = null
    var iconRes: Int = 0
    var refUrl: String? = null
    var hasDownloadedCopy: Boolean = false
    val rootNode = Node()
    var canOpen: Boolean = false
    val headerNode = Node()
    var checkName: Boolean = false
    var parseDone: Boolean = false
    val bodyNode = Node()
    var embedLoaded: Boolean = false
    var iconIndex: Int = 0
    val lineFrame = Node()
    var actionBusy: Boolean = false
    var pickIndex: Int = 0
    var iconImage: MyRoundImage? = null
    var contentType: String?
    var downItemOut: DownListItem? = null
    val nameText = Node()
    var fileSize: Long
    var faceOut: FaceItem? = null
    var thumbImage: MyRoundImage? = null
    var openMode: Int = 0
    var progressMax: Int = 0
    val lineNode = Node()
    var listState: Int
    var errorType: Int = 0
    val existsText = Node(8).also { it.setText(AppR.string.exist_file) }
    var mediaState: Int = 0
    var progressNow: Int = 0
    val nameLabel = Node().also { it.setText(AppR.string.name) }
    var downType: Int = 0
    var iconListener: RequestListener<Any?>?
    val nameField = Node()
    val coverRoot: Node? get() = rootNode.takeIf { coverShown }
    var previewListener: RequestListener<Any?>?
    var pickedItem: DownListItem? = null
    var startState: Int = 0
    val sizeText = Node(8)
    var webCoord: ViewGroup? = null
    var pickedM3u8: M3u8Item? = null
    val sizeLabel = Node(8)
    var sourcePage: WebNestView? = null
    var pickedFace: FaceItem? = null
    val settingsNode = Node(8)
    var snsState: Int = 0
    var pendingText: String? = null
    val locationNode = Node()
    var previewGlideUrl: GlideUrl? = null
    val locationLabel = Node().also { it.setText(AppR.string.down_location) }
    var glide: GlideRequests? = null
    val pathNode = Node()
    var iconColor: Int = 0
    val moveAction = Node(8)
    var previewFailed: Boolean = false
    val shareAction = Node(8)
    var snsLoad: WebSnsLoad? = null
    var m3u8Url: String? = null
    val playAction: Node? get() = playNode.takeIf { playActive }
    var parseList: DownParseList? = null
    /** Whether the link was downloaded before (set by the duplicate check). */
    var alreadyDownloaded: Boolean = false

    /** Bumped when the old code changes the real views (icon, preview, list), so the layout re-reads them. */
    internal var tick by mutableIntStateOf(0)
    /** The nodes are filled in ([buildNodes] ran). */
    var nodesBuilt: Boolean = false
    /** The loading cover replaces the form (video lists, SNS loads); [coverRoot]. */
    var coverShown: Boolean = false
    /** The secondary text button is in use ([msgText]: "Fast download", or a link / retry text). */
    var msgActive: Boolean = false
    /** The cover's status line is in use ([statusText]: waiting / no video / error). */
    var statusActive: Boolean = false
    /** "Report error" is set up ([errorReport]). */
    var reportReady: Boolean = false
    /** The file can be played ([playAction]). */
    var playActive: Boolean = false
    internal var built by mutableStateOf(false)
    internal var headerImage: View? = null
    internal var headerImageW = 0
    internal var coverTall by mutableStateOf(true)
    internal var folderMenu by mutableStateOf(false)
    internal var folderItems by mutableStateOf<List<String>>(emptyList())

    init {
        var effectiveType = contentTypeParam
        var effectiveMime = mimeTypeParam
        this.iconListener = ApplyIconLoadListener()
        this.previewListener = LoadPreviewLoadListener()
        if (UrlUtil.isFakeStream(downUrlParam)) {
            effectiveType = "video/*"
            effectiveMime = 5
        }
        this.hostActivity = mainActivity
        this.appCtx = getContext()
        this.downUrl = downUrlParam
        this.referer = refererParam
        this.contentType = effectiveType
        this.fileSize = fileSizeParam
        this.apkType = effectiveMime == 4
        this.listState = listStateParam
        this.faceItems = faceList
        this.sizeList = list
        this.urlListener = downUrlListener
        if (!faceList.isNullOrEmpty()) {
            this.appCode = appCode
        }
        this.headerName = headerNameParam
        this.dispositionHeader = dispositionHeaderParam
        this.mimeType = effectiveMime
        this.hasDownloaded = alreadyDownloaded
        setSheet { Sheet() }
        runInBackground(ApplyInfoTask())
    }

    // ---------------------------------------------------------------------------------------------- layout

    internal fun Modifier.dim(n: Node?): Modifier = if (n?.visibility == View.INVISIBLE) this.alpha(0f) else this

    /** The node exists and is not GONE. */
    @OptIn(kotlin.contracts.ExperimentalContracts::class)
    internal fun on(n: Node?): Boolean {
        kotlin.contracts.contract { returns(true) implies (n != null) }
        return n != null && n.visibility != View.GONE
    }

    @Composable
    private fun ColumnScope.Sheet() {
        @Suppress("UNUSED_VARIABLE") val tickNow = tick
        if (!built) return
        val density = LocalDensity.current
        Box {
            Column(Modifier.fillMaxWidth().onGloballyPositioned { lineFrame.nodeWidth = it.size.width; rootNode.nodeWidth = it.size.width }) {
                Header()
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).dim(bodyNode)
                        .onGloballyPositioned { headerNode.nodeHeight = it.size.height },
                ) {
                    if (on(bodyToggle)) Body()
                    val list = listNode
                    if (on(list)) {
                        val bg = list.color
                        Column(Modifier.fillMaxWidth().then(if (bg != 0) Modifier.background(Color(bg)) else Modifier)) {
                            downItems.forEachIndexed { pos, item ->
                                DownRow(
                                    hostActivity, item, pos, 0, referer,
                                    onClick = { downListener?.onDownload(item.index) },
                                    onInfo = { downListener?.onInfo(item.index) },
                                    onPlay = { downListener?.onPlay(item.index) },
                                )
                            }
                        }
                    }
                }
                if (on(formNode)) {
                    // the main action as a big filled button under the file's round buttons (owner, 2026-12-03: it was
                    // a small text button in the corner); "Fast download", when offered, shares the line
                    DialogButtonRow(Modifier.dim(formNode).onGloballyPositioned { formNode.nodeHeight = it.size.height }) {
                        val fast = msgText
                        if (fast != null && on(fast)) DialogButton(fast.shown(), { fast.click?.onClick(null) }, filled = false)
                        DialogButton(
                            mainButton.shown(), { mainButton.click?.onClick(null) },
                            icon = if (mainButton.textRes == AppR.string.download) AppR.drawable.outline_download_black_24 else 0,
                        )
                    }
                }
            }
            if (rootNode.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 28.dp))
            }
        }
        @Suppress("UNUSED_EXPRESSION") density
    }

    // ---------------------------------------------------------------------------------------------- old callbacks





    /** Landscape. */
    fun isLandscapeLayout(): Boolean = (hostActivity as? MainActivity)?.isLandscapeScreen() ?: ScreenUtil.isLandscape(context)

    /** Keyboard shown. */
    fun isSmallLayout(): Boolean = (hostActivity as? MainActivity)?.smallScreen ?: ScreenUtil.isSmallScreen(context)

    // ---------------------------------------------------------------------------------------------- build

    /** Fills in what needs a context (the icon and preview images), then finishes the setup on the next frame. */
    fun buildNodes() {
        val context = appCtx ?: return
        val icon = MyRoundImage(context)
        icon.setScaleType(ScaleType.CENTER_CROP)
        icon.setCircleRadius(MainApp.dp40 / 2.0f)
        iconImage = icon
        val preview = MyRoundImage(context)
        preview.setScaleType(ScaleType.FIT_CENTER)
        preview.setVisibility(View.GONE)
        previewImage = preview
        nodesBuilt = true
        mainHandler?.post { updateSizeNow() }
    }


    // ---------------------------------------------------------------------------------------------- old code

    internal inner class ApplyInfoTask : Runnable {

        private fun dismissStep(): Runnable {
            return Runnable {
                dismiss()
            }
        }

        override fun run() {
            try {
                applyInfo()
            } catch (_: Exception) {
                val handler = mainHandler ?: return
                handler.post(dismissStep())
            }
        }
    }

    internal fun settingsNodeClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val dialogDownUrl = this
            val mainActivity = dialogDownUrl.hostActivity
            if (mainActivity == null) {
                return@OnClickListener
            }
            setOverlayDark(mainActivity, false)
            val intent = Intent(dialogDownUrl.appCtx, ch.opumlabs.opumbrowser.ui.settings.DownSettingsActivity::class.java)
            intent.putExtra("EXTRA_PATH", dialogDownUrl.referer)
            dialogDownUrl.hostActivity?.startActivity(intent)
        }
    }

    internal fun moveActionClick(): View.OnClickListener {
        fun openWithNow() {
            if (urlListener == null) {
                return
            }
            urlListener?.openWith(
                firstUrlIn(downUrl),
                nameField.str(),
                contentType
            )
            actionBusy = false
        }
        return View.OnClickListener { view ->
            if (urlListener == null || actionBusy) {
                return@OnClickListener
            }
            actionBusy = true
            val handler = mainHandler
            if (handler == null) {
                return@OnClickListener
            }
            handler.post { openWithNow() }
        }
    }

    internal fun openAppClick(): View.OnClickListener {
        fun openAppNow() {
            if (urlListener == null) {
                return
            }
            urlListener?.openApp(firstUrlIn(downUrl), nameField.str())
            actionBusy = false
        }
        return View.OnClickListener { view ->
            if (urlListener == null || actionBusy) {
                return@OnClickListener
            }
            actionBusy = true
            val handler = mainHandler
            if (handler == null) {
                return@OnClickListener
            }
            handler.post { openAppNow() }
        }
    }

    internal inner class PlayActionClick : View.OnClickListener {

        private fun playStep() {
            val downUrlListener = urlListener
            if (downUrlListener == null) {
                return
            }
            downItemIn = null
            m3u8In = null
            faceIn = null
            val sizeLoaded = this@DialogDownUrl.sizeLoaded
            val downUrl = this@DialogDownUrl.downUrl
            if (sizeLoaded) {
                downUrlListener.preview(downUrl, nameField.str(), contentType, true)
            } else {
                urlListener?.preview(
                    firstUrlIn(downUrl),
                    nameField.str(),
                    contentType,
                    false
                )
            }
            actionBusy = false
        }

        override fun onClick(view: View?) {
            if (urlListener == null || actionBusy) {
                return
            }
            actionBusy = true
            val handler = mainHandler ?: return
            handler.post { playStep() }
        }
    }

    internal fun mainButtonClick(): View.OnClickListener {
        fun mainActionStep(): Runnable {
            fun updateListNow() {
                updateList(true)
                actionBusy = false
            }
            return Runnable {
                if (snsLoad == null) {
                    checkFileName(fastAllowed)
                    actionBusy = false
                    return@Runnable
                }
                val faceItems = this.faceItems
                if (faceItems.isNullOrEmpty()) {
                    showSnsWaiting()
                    actionBusy = false
                    return@Runnable
                }
                cancelSnsLoad()
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { updateListNow() }
            }
        }
        return View.OnClickListener { view ->
            val mainButton = this.mainButton
            if (!nodesBuilt || actionBusy) {
                return@OnClickListener
            }
            actionBusy = true
            mainButton.post(mainActionStep())
        }
    }

    internal fun msgTextClick(): View.OnClickListener {
        fun showFaceItems() {
            val faces: ArrayList<FaceItem?>? = if (snsLoad == null) null else faceItems
            if (snsLoad == null || faces.isNullOrEmpty()) {
                checkFileName(true)
            } else {
                showSnsWaiting()
            }
            actionBusy = false
        }
        return View.OnClickListener { view ->
            val msgText = this.msgText
            if (!msgActive || actionBusy) {
                return@OnClickListener
            }
            actionBusy = true
            fastButton.post { showFaceItems() }
        }
    }

    internal inner class IconClick {

        fun onClick(view: View?) {
            val dialogDownUrl = this@DialogDownUrl
            val parseDone = dialogDownUrl.parseDone
            val iconIndex = dialogDownUrl.iconIndex
            if (!dialogDownUrl.nodesBuilt || dialogDownUrl.appCtx == null) {
                return
            }
            dialogDownUrl.show()
            if (dialogDownUrl.listState == 0 && dialogDownUrl.coverShown) {
                if (dialogDownUrl.loadState != 1) {
                    val downType = dialogDownUrl.downType
                    val loadCover = dialogDownUrl.loadCover
                    if (downType == 13) {
                        if (nodesBuilt) {
                            dialogDownUrl.setWaiting(true)
                            dialogDownUrl.loadCover.postDelayed(
                                dialogDownUrl.coverClick(),
                                5000L
                            )
                            dialogDownUrl.runInBackground(dialogDownUrl.prepareUrlTask())
                        }
                    } else if (nodesBuilt) {
                        if (parseDone) {
                            dialogDownUrl.updateList(false)
                        } else {
                            val list = dialogDownUrl.sizeList
                            if (list != null) {
                                try {
                                    if (list.any { it?.url == dialogDownUrl.downUrl }) {
                                        dialogDownUrl.updateList(false)
                                    }
                                    if (dialogDownUrl.nodesBuilt) {
                                        dialogDownUrl.setWaiting(true)
                                        dialogDownUrl.loadCover.postDelayed(
                                            dialogDownUrl.coverClick(),
                                            5000L
                                        )
                                    }
                                    dialogDownUrl.runInBackground(DownUrlVariants(dialogDownUrl))
                                } catch (e: Exception) {
                                    AppLog.skipped("DialogDownUrl.onClick", e)
                                }
                            } else {
                                if (dialogDownUrl.nodesBuilt) {
                                    dialogDownUrl.setWaiting(true)
                                    dialogDownUrl.loadCover.postDelayed(
                                        dialogDownUrl.coverClick(),
                                        5000L
                                    )
                                }
                                dialogDownUrl.runInBackground(DownUrlVariants(dialogDownUrl))
                            }
                        }
                    }
                } else if (dialogDownUrl.nodesBuilt) {
                    dialogDownUrl.downItemList = dialogDownUrl.itemsIn
                    dialogDownUrl.lineNode.visibility = View.GONE
                    dialogDownUrl.formNode.visibility = View.GONE
                    dialogDownUrl.loadCover.visibility = View.GONE
                    dialogDownUrl.mainHandler?.post { dialogDownUrl.pickFirstItemTask() }
                }
            }
            dialogDownUrl.posterSrc = dialogDownUrl.downUrl
            dialogDownUrl.mainHandler?.post { dialogDownUrl.applyIconNow() }
        }
    }


    internal inner class BuildNodesTask : Runnable {
        override fun run() {
            this@DialogDownUrl.buildNodes()
        }
    }



    internal inner class ShowLoadErrorTask : Runnable {
        override fun run() {
            val downListItem = downItemOut
            val faceItem = faceOut
            downItemOut = null
            faceOut = null
            if (downListItem == null) {
                showLoadError()
                return
            }
            if (!nodesBuilt) {
                return
            }
            nameTyped = false
            setFileName(baseName)
            locationNode.visibility = View.VISIBLE
            val msgText = this@DialogDownUrl.msgText
            msgText?.visibility = View.VISIBLE
            if (downItemList?.size != 1) {
                runInBackground { loadDownloadsTask() }
                return
            }
            if (faceItem != null) {
                posterUrl = faceItem.posterUrl
                m3u8Url = joinUrl(downUrl, downListItem.title)
            } else {
                posterUrl = downListItem.audioUrl
                if (snsState == 1 && "JPG" == downListItem.fmt) {
                    val nameWithoutExt = FileNames.stripExtension(nameField.str())
                    if (nameWithoutExt.isNullOrEmpty()) {
                        nameField.setText("Instagram.jpg")
                    } else {
                        nameField.setText(StringBuilder().append(nameWithoutExt).append(".jpg").toString())
                    }
                }
            }
            downUrl = downListItem.url
            openExternal()
        }
    }




    internal inner class SetProgressTask : Runnable {
        override fun run() {
            if (!coverShown) return
            val coverView = loadCover
            if (coverView.visibility != View.VISIBLE) return
            setProgress(progressValue - 1)
        }
    }





    private fun prepareUrlTask(): Runnable {
        fun updateListNow() {
            updateList(false)
        }
        return Runnable {
            if (!nodesBuilt) {
                return@Runnable
            }
            downType = 0
            downUrl = firstUrlIn(downUrl)
            loadCover.post { updateListNow() }
        }
    }

    internal inner class LoadIconTask : Runnable {

        private fun loadIconStep(): Runnable {
            return Runnable {
                val glideRequests = glide ?: return@Runnable
                val previewImage = this@DialogDownUrl.previewImage ?: return@Runnable
                val glideUrl = previewGlideUrl
                val diskCacheStrategy = DiskCacheStrategy.NONE
                if (glideUrl != null) {
                    (glideRequests.load(glideUrl).diskCacheStrategy(diskCacheStrategy)).anyListener(
                        iconListener
                    ).into(previewImage)
                } else {
                    (glideRequests.load(posterSrc)
                        .diskCacheStrategy(diskCacheStrategy)).anyListener(iconListener)
                        .into(previewImage)
                }
            }
        }

        override fun run() {
            val dialogDownUrl = this@DialogDownUrl
            val mainActivity = dialogDownUrl.hostActivity ?: return
            if (dialogDownUrl.glide == null) {
                dialogDownUrl.glide = GlideApp.with(mainActivity)
            }
            val handler = dialogDownUrl.mainHandler ?: return
            handler.post(loadIconStep())
        }
    }

    internal inner class ApplyIconLoadListener : RequestListener<Any?> {

        private fun applyIconStep() {
            applyIcon(iconColor)
        }

        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (previewGlideUrl != null && !previewFailed && previewImage != null) {
                previewFailed = true
                mainHandler?.post { applyIconStep() }
            }
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val drawable = resource as Drawable
            if (glide == null || iconImage == null) {
                return false
            }
            applyPreviewSize(drawable)
            if (thumbImage != null) {
                iconImage?.setVisibility(View.GONE)
                nameText.visibility = View.GONE
                thumbImage?.setVisibility(View.VISIBLE)
            }
            return false
        }
    }

    internal inner class LoadPreviewTask : Runnable {

        private fun loadPreviewStep(): Runnable {
            return Runnable {
                val dialogDownUrl = this@DialogDownUrl
                val glideRequests = dialogDownUrl.glide ?: return@Runnable
                val previewImage = dialogDownUrl.previewImage ?: return@Runnable
                if (dialogDownUrl.previewGlideUrl != null) {
                    ((glideRequests.`as`(PictureDrawable::class.java)).load(
                        dialogDownUrl.previewGlideUrl
                    )).anyListener(dialogDownUrl.previewListener).into(previewImage)
                } else {
                    ((glideRequests.`as`(PictureDrawable::class.java)).load(
                        dialogDownUrl.posterSrc
                    )).anyListener(dialogDownUrl.previewListener).into(previewImage)
                }
            }
        }

        override fun run() {
            val dialogDownUrl = this@DialogDownUrl
            val mainActivity = dialogDownUrl.hostActivity ?: return
            if (dialogDownUrl.glide == null) {
                dialogDownUrl.glide = GlideApp.with(mainActivity)
            }
            val handler = dialogDownUrl.mainHandler ?: return
            handler.post(loadPreviewStep())
        }
    }

    internal inner class LoadPreviewLoadListener : RequestListener<Any?> {

        private fun loadPreviewAgain() {
            loadPreview()
        }

        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (previewGlideUrl != null && !previewFailed && previewImage != null) {
                previewFailed = true
                mainHandler?.post { loadPreviewAgain() }
            }
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val pictureDrawable = resource as PictureDrawable
            if (glide == null || iconImage == null) {
                return false
            }
            applyPreviewSize(pictureDrawable)
            if (thumbImage != null) {
                iconImage?.setVisibility(View.GONE)
                nameText.visibility = View.GONE
                thumbImage?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                thumbImage?.setVisibility(View.VISIBLE)
            }
            return false
        }
    }


    internal inner class CheckFileNameClick : View.OnClickListener {

        private fun checkFileNameNow() {
            checkFileName(true)
            actionBusy = false
        }

        override fun onClick(view: View?) {
            val msgText = this@DialogDownUrl.msgText
            if (!msgActive || actionBusy) {
                return
            }
            actionBusy = true
            fastButton.post { checkFileNameNow() }
        }
    }

    internal inner class DownloadTask : Runnable {

        private fun startDownload() {
            var nameEdited: Boolean = false
            val uriItem = targetUri
            targetUri = null
            if (uriItem != null) {
                val nameEdited = if (checkName) this@DialogDownUrl.nameEdited else false
                if (checkName && !nameEdited) {
                    urlListener?.let { downUrlListener ->
                        downUrlListener.onDownload(
                            refUrl,
                            uriItem,
                            mediaState,
                            nameEdited,
                            m3u8Url,
                            referer
                        )
                        return
                    }
                    return
                }
                val fileSize = this@DialogDownUrl.fileSize
                if (fileSize > 0) {
                    uriItem.size = fileSize
                }
                var downUrl = this@DialogDownUrl.downUrl
                if (!this@DialogDownUrl.posterUrl.isNullOrEmpty()) {
                    downUrl = this@DialogDownUrl.downUrl
                    val posterUrl = this@DialogDownUrl.posterUrl
                    if (!posterUrl.isNullOrEmpty() && posterUrl.startsWith("https://")) {
                        downUrl = "mix:" + posterUrl.substring(6) + "<,>" + downUrl
                    }
                }
                val downUrlNow = downUrl
                urlListener?.let { downUrlListener ->
                    downUrlListener.onDownload(
                        downUrlNow,
                        uriItem,
                        mediaState,
                        this@DialogDownUrl.nameEdited,
                        m3u8Url,
                        referer
                    )
                }
            }
        }

        override fun run() {
            var name = pendingName
            pendingName = null
            if (urlListener != null) {
                if (checkName && !this@DialogDownUrl.nameEdited && !name.isNullOrEmpty()) {
                    name = "$name.torrent"
                }
                val uriItem = MainUri.createUri(appCtx, MainUri.storageVolume(), null, name)
                if (uriItem == null) {
                    // no file could be made (folder gone or its permission withdrawn): say so instead of doing nothing
                    if (nodesBuilt) nameField.post { showToast(appCtx, AppR.string.fail) }
                    return
                }
                targetUri = uriItem
                if (!nodesBuilt) return
                val nameField = this@DialogDownUrl.nameField
                nameField.post { startDownload() }
            }
        }
    }

    internal inner class DownSizeChanged : DownSizeListener {
        override fun onSize(size: Long) {
            fileSize = size
            updateSize()
        }
    }

    internal inner class DownSizeDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogDownSize = sizeDialog ?: return
            dialogDownSize.dismiss()
            sizeDialog = null
        }
    }

    internal inner class UpdateSizeStep : PreviewListener {

        private fun openWithUrl() {
            val pendingText = this@DialogDownUrl.pendingText
            this@DialogDownUrl.pendingText = null
            if (urlListener == null) {
                return
            }
            urlListener?.openWith(pendingText, nameField.str(), contentType)
            actionBusy = false
        }

        private fun openAppUrl() {
            val pendingText = this@DialogDownUrl.pendingText
            this@DialogDownUrl.pendingText = null
            if (urlListener == null) {
                return
            }
            urlListener?.openApp(pendingText, nameField.str())
            actionBusy = false
        }

        override fun copyUrl(url: String?) {
        }

        override fun openFile(url: String?, size: Long, isVideo: Boolean) {
            pickedItem?.let { downListItem ->
                downListItem.fileSize = size
                return
            }
            pickedM3u8?.let { m3u8Item ->
                m3u8Item.fileSize = size
                return
            }
            val faceItem = pickedFace
            if (faceItem != null) {
                faceItem.fileSize = size
            } else {
                fileSize = size
                updateSize()
            }
        }

        override fun download(url: String?, mimeType: String?) {
            if (urlListener != null) {
                dismissLinkDialog()
                if (actionBusy) {
                    return
                }
                actionBusy = true
                this@DialogDownUrl.pendingText = url
                val handler = mainHandler ?: return
                handler.post { openWithUrl() }
            }
        }

        override fun share(url: String?) {
            if (urlListener != null) {
                dismissLinkDialog()
                if (actionBusy) {
                    return
                }
                actionBusy = true
                this@DialogDownUrl.pendingText = url
                val handler = mainHandler ?: return
                handler.post { openAppUrl() }
            }
        }

        override fun openWith(url: String?, mimeType: String?) {
        }
    }

    internal inner class DismissLinkDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            dismissLinkDialog()
            pickedItem = null
            pickedM3u8 = null
            pickedFace = null
        }
    }

    internal fun dismissNowStep(): MyPopupListener {
        return object : MyPopupListener {
            override fun onClose() {
                val moreMenu = this@DialogDownUrl.moreMenu ?: return
                moreMenu.dismissNow()
                this@DialogDownUrl.moreMenu = null
            }

            override fun onItem(view: View?, id: Int): Boolean {
                val nameList = this@DialogDownUrl.nameList
                if (nameList == null || id >= nameList.size) {
                    pickTreeFolder(hostActivity, MainUri.storageVolume())
                    return true
                }
                val picked = nameList[id]
                if (picked.isNullOrEmpty() || picked == PrefPath.picked) {
                    return true
                }
                PrefPath.picked = picked
                runInBackground(setFileNameTask())
                return true
            }
        }
    }


    interface DownPosterListener {
        fun posterUrl(url: String?): String?
    }

    interface DownUrlListener {
        fun currentWeb(): WebNestView?

        fun openApp(url: String?, name: String?)

        fun openWith(url: String?, name: String?, dirName: String?)

        fun onDownload(url: String?, uriItem: UriItem?, type: Int, isAudio: Boolean, name: String?, dirName: String?)

        fun openInApp(appCode: Int, url: String?)

        fun preview(url: String?, name: String?, dirName: String?, isImage: Boolean)

        fun share(url: String?, name: String?, dirName: String?)
    }

    fun releaseAll() {
        if (appCtx == null) {
            return
        }
        sizeDialog?.dismiss()
        sizeDialog = null
        dismissLinkDialog()
        moreMenu?.dismissNow()
        moreMenu = null
        cancelSnsLoad()
        parseList?.let { downParseList ->
            parseList = null
            downParseList.parsing = false
        }
        glide?.let { glideRequests ->
            previewImage?.let { glideRequests.clear(it) }
            thumbImage?.let { glideRequests.clear(it) }
            glide = null
        }
        iconImage?.release()
        iconImage = null
        thumbImage?.release()
        thumbImage = null
        previewImage?.release()
        previewImage = null
        downListener = null
        downItems = emptyList()
        headerImage = null
        hostActivity = null
        appCtx = null
        downUrl = null
        referer = null
        urlListener = null
        posterListener = null
        posterSrc = null
        baseName = null
        fileName = null
        pendingTitle = null
        refUrl = null
        contentType = null
        coverShown = false
        webCoord = null
        sourcePage = null
        previewGlideUrl = null
        m3u8Url = null
        m3u8Items = null
        faceItems = null
        itemsIn = null
        sizeList = null
        downItemList = null
        nameList = null
        savedPath = null
        posterUrl = null
        super.dismiss()
    }







    /** Header state while the keyboard is shown.  */
    fun updateLayout(smallLayout: Boolean) {
        var smallLayout = smallLayout
        if (!nodesBuilt || !nodesBuilt) {
            return
        }
        if (smallLayout) {
            smallLayout = isSmallLayout()
        }
        this.smallLayout = smallLayout
        updateLine()
    }







    fun pickItem(index: Int) {
        val downType = this.downType
        if (downType == 1 || downType == 3 || downType == 5 || downType == 7 || downType == 9) {
            val items = m3u8Items
            pickM3u8(items?.getOrNull(index))
        } else {
            faceAt(index)?.let { faceItem ->
                val label = faceItem.label
                val faceUrl = faceItem.url
                if ("HD" == label) {
                    if (!faceUrl.isNullOrEmpty() && !faceUrl.startsWith("http")) {
                        showItems(index, 3, faceItem.url)
                        return
                    }
                } else if ("SD" == label && !faceUrl.isNullOrEmpty() && !faceUrl.startsWith("http")) {
                    showItems(index, 4, faceItem.url)
                    return
                }
                m3u8Url = joinUrl(downUrl, label)
                downUrl = faceItem.url
                posterUrl = faceItem.posterUrl
                fileSize = faceItem.fileSize
                setExtension(label)
            }
        }
        updateList(false)
    }



    /** What to download for [m3u8Item]: the page's address with the quality's parts joined to it. */
    internal fun streamAddress(m3u8Item: M3u8Item): String? {
        val audioUrl: String?
        val downType = this.downType
        var downUrl: String? = null
        if (downType == 1) {
            val downUrlNow = this.downUrl
            val src = m3u8Item.src
            val audioUrlNow = m3u8Item.audioUrl
            if (!src.isNullOrEmpty()) {
                val m3u8PageUrl = urlFromText(downUrlNow)
                if (!m3u8PageUrl.isNullOrEmpty()) {
                    audioUrl = if (audioUrlNow.isNullOrEmpty()) "isNull" else audioUrlNow
                    val sb = StringBuilder("m3u8:").append(m3u8PageUrl).append("<,>").append(src).append("<,>")
                    sb.append(audioUrl)
                    downUrl = sb.toString()
                }
            }
        } else if (downType == 3) {
            val src = m3u8Item.src
            val audioUrlNow = m3u8Item.audioUrl
            if (!src.isNullOrEmpty()) {
                downUrl =
                    "reddit:$src<,>${if (audioUrlNow.isNullOrEmpty()) "isNull" else audioUrlNow}"
            }
        } else if (downType == 5) {
            val downUrlNow = this.downUrl
            val template = m3u8Item.template
            val src = m3u8Item.src
            var audioTemplate = m3u8Item.audioTemplate
            val audioUrlNow = m3u8Item.audioUrl
            if (!template.isNullOrEmpty() && !src.isNullOrEmpty()) {
                val kakaoPageUrl = urlFromText(downUrlNow)
                if (!kakaoPageUrl.isNullOrEmpty()) {
                    if (audioTemplate.isNullOrEmpty()) {
                        audioTemplate = "isNull"
                    }
                    audioUrl = if (audioUrlNow.isNullOrEmpty()) "isNull" else audioUrlNow
                    val sb = StringBuilder("kakao2:").append(kakaoPageUrl).append("<,>").append(template).append("<,>")
                    sb.append(src).append("<,>").append(audioTemplate).append("<,>")
                    sb.append(audioUrl)
                    downUrl = sb.toString()
                }
            }
        } else if (downType == 7) {
            val url = m3u8Item.url
            val template = m3u8Item.template
            val src = m3u8Item.src
            var audioTemplate = m3u8Item.audioTemplate
            val audioUrlNow = m3u8Item.audioUrl
            if (!template.isNullOrEmpty() && !src.isNullOrEmpty()) {
                val dzenPageUrl = urlFromText(url)
                if (!dzenPageUrl.isNullOrEmpty()) {
                    if (audioTemplate.isNullOrEmpty()) {
                        audioTemplate = "isNull"
                    }
                    audioUrl = if (audioUrlNow.isNullOrEmpty()) "isNull" else audioUrlNow
                    val sb = StringBuilder("dzen2:").append(dzenPageUrl).append("<,>").append(template).append("<,>")
                    sb.append(src).append("<,>").append(audioTemplate).append("<,>")
                    sb.append(audioUrl)
                    downUrl = sb.toString()
                }
            }
        } else if (downType == 9) {
            val downUrlNow = this.downUrl
            val base = m3u8Item.base
            val src = m3u8Item.src
            if (!base.isNullOrEmpty() && !src.isNullOrEmpty()) {
                val vimeoPageUrl = urlFromText(downUrlNow)
                if (!vimeoPageUrl.isNullOrEmpty()) {
                    val sb = StringBuilder("vimeo2:").append(vimeoPageUrl).append("<,>").append(base).append("<,>")
                    sb.append(src)
                    downUrl = sb.toString()
                }
            }
        }
        return downUrl
    }

    fun pickM3u8(m3u8Item: M3u8Item?) {
        if (m3u8Item == null) {
            return
        }
        m3u8Url = joinUrl(this.downUrl, m3u8Item.label)
        this.downUrl = streamAddress(m3u8Item)
        fileSize = m3u8Item.fileSize
        setExtension(m3u8Item.label)
    }














    override fun dismiss() {
        if (dismissed) {
            return
        }
        dismissed = true
        sizes.stop()
        releaseAll()
    }

    companion object {
        @JvmStatic
        fun m3u8Base(url: String?): String? {
            val length = if (url == null) 0 else url.length
            if (url == null || length == 0) {
                return null
            }
            try {
                val m3u8Index = url.indexOf(".m3u8")
                val pathStart = if (m3u8Index <= 0) 0 else (m3u8Index + 5)
                val urlStart = if (m3u8Index <= 0 || pathStart > length) 0 else url.lastIndexOf("https://", m3u8Index - 1)
                val quoteIndex = if (m3u8Index <= 0 || pathStart > length || urlStart < 0 || urlStart >= m3u8Index) 0 else url.indexOf('\'', pathStart)
                if (m3u8Index <= 0 || pathStart > length || urlStart < 0 || urlStart >= m3u8Index || quoteIndex < pathStart || quoteIndex >= length) {
                    return null
                }
                return url.substring(urlStart, quoteIndex)
            } catch (_: Exception) {
                return null
            }
        }

        @JvmStatic
        fun joinUrl(downUrl: String?, label: String?): String {
            return "$downUrl$label"
        }
    }
}
