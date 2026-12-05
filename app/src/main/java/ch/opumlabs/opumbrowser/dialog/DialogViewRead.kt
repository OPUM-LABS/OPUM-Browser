package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.web.VideoSource
import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.ActionMode
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogPrintPage.PathChangeListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransLangListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ScreenUtil.isInsideView
import ch.opumlabs.opumbrowser.main.ScreenUtil.pointDistance
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyRotationLock
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.WebData.reloadWithDesktopMode
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.ScreenUtil.postRequestLayout
import ch.opumlabs.opumbrowser.main.StreamUtil.openFileInput
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyWindowBrightness
import ch.opumlabs.opumbrowser.main.MainUtil.cancelToast
import ch.opumlabs.opumbrowser.main.AppIntents.openWithApp
import ch.opumlabs.opumbrowser.main.FileNames.readerFontPath
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.ScreenUtil.isFullScreenOff
import ch.opumlabs.opumbrowser.view.GlideApp.with
import ch.opumlabs.opumbrowser.view.MyFadeFrame
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebReadTask
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.web.WebTransControl
import ch.opumlabs.opumbrowser.web.WebVideoImage
import java.util.Locale
import kotlin.Array
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.math.max
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.web.setWebLoading

@Suppress("deprecation")
class DialogViewRead(context: Context) : FrameLayout(context) {
    var toolsRow: ReaderBar? = null
    var morePopup: MyPopupMenu? = null
    /** Mini window. */
    val miniWin = ReadMiniWindow(this)
    var scrollRunnable: Runnable?
    var speakRow: ReaderBar? = null
    var printDialog: DialogPrintPage? = null
    var videoImageOut: WebVideoImage? = null
    var brightBtn: ReadBtn? = null
    var saveSourceDialog: DialogSaveSource? = null
    var videoTypeOut: VideoSource = VideoSource.PAGE
    var textSizeBtn: ReadBtn? = null
    /** Translation state. */
    val translation = ReadTrans(this)
    var videoRestore: Boolean = false
    var audioBtn: ReadBtn? = null
    var brightDialog: DialogSeekBright? = null
    var hintTouch: Boolean = false
    var speakBtn: ReadBtn? = null
    var textDialog: DialogSeekText? = null
    var touchX: Int = 0
    var translateBtn: ReadBtn? = null
    var audioDialog: DialogSeekAudio? = null
    var touchY: Int = 0
    var prevBtn: ReadBtn? = null
    var ttsDialog: DialogSetTts? = null
    /** Part read aloud. */
    val partRead = ReadPart(this)
    var pauseBtn: ReadBtn? = null
    var confirmDialog: DialogConfirm? = null
    var stopBtn: ReadBtn? = null
    var snackbar: MySnackbar? = null
    var speakFocusBtn: ReadBtn? = null
    var configChanged: Boolean = false
    var fullScreenSet: Boolean = false
    var currentBtn: ReadBtn? = null
    var textSizeState: Int = 0
    var nextBtn: ReadBtn? = null
    var fontPathState: String? = null
    var fontBoldState: Boolean = false
    var loadCover: ch.opumlabs.opumbrowser.ui.components.LoadCover? = null
    var readFromHtml: Boolean = false
    /** A saved read-later article to show instead of reading the page ([startStoredArticle]). */
    var storedArticle: ch.opumlabs.opumbrowser.web.ReaderExtract.Result? = null
    /** The read-later entry this reader shows, or -1. */
    var readLaterId: Long = -1L
    /** Where reading stopped last time, in percent. */
    var readLaterStart: Int = 0
    var readLaterRestored: Boolean = false
    /** The article Readability found in the page, kept for the more menu's "Read later". */
    var lastExtract: ch.opumlabs.opumbrowser.web.ReaderExtract.Result? = null
    internal var readLaterSaved by androidx.compose.runtime.mutableStateOf(false)
    var videoImage: WebVideoImage? = null
    var quickUrl: String? = null
    var pinchGuide: ch.opumlabs.opumbrowser.ui.components.PinchGuide? = null
    var newsIndex: Int = 0
    var fullView: View? = null
    var gestureDetect: GestureDetector? = null
    var newsImage: String? = null
    var bottomSheet: ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog? = null
    var scaleDetector: ScaleGestureDetector? = null
    var actionModeRef: ActionMode? = null
    var pageUrl: String? = null
    var pageTitle: String? = null
    var htmlLoading: Boolean = false
    var pageLang: String? = null
    var paragraphList: ArrayList<ReadItem?>? = null
    var readOpened: Boolean = false
    var loadPending: Boolean = false
    var alive: Boolean = true
    var pageVisible: Boolean = false
    var activity: MainActivity? = null
    var urlOverridden: Boolean = false
    var ctx: Context?
    var readTask: WebReadTask? = null
    var uiHandler: Handler?
    var speakBarShown: Boolean = false
    var coverLoading: Boolean = false
    internal var webHtml: String? = null
    var layoutRtl: Boolean
    var clickLocked: Boolean = false
    /** Open and close animation. */
    val openAnim = ReadOpenAnim(this)
    var scrollBase: Int = 0
    var readListener: DialogReadListener? = null
    var scrollShift: Int = 0
    var webBody: MyWebBody? = null
    /** Reading aloud (shared with the translation view). */
    internal val aloud = ReadAloud(AloudHost())
    var quickOpened: Boolean = false
    var barsHidden: Boolean = false
    var statusColor: Int = 0
    var naviColor: Int = 0
    var selRect: Rect? = null
    var windowColor: Int = 0
    var selRects: ArrayList<Rect?>? = null
    var savedStatusColor: Int = 0
    var savedNaviColor: Int = 0
    var backBtn: ReadBtn? = null
    var savedWindowColor: Int = 0
    var miniBtn: ReadBtn? = null
    var openBtn: ReadBtn? = null
    var opening: Boolean = false
    var saveBtn: ReadBtn? = null
    var closing: Boolean = false
    var reloadBtn: ReadBtn? = null
    var barInset: Int = 0
    var pendingJs: String? = null
    var moreBtn: ReadBtn? = null
    var miniBar: ReaderBar? = null
    var content: RelativeLayout? = null
    var fullBtn: ReadBtn? = null
    var pendingList: MutableList<String?>? = null
    var page: WebNestView? = null
    var closeBtn: ReadBtn? = null
    var progressBar: MyProgressBar? = null
    var rewindBtn: ReadBtn? = null
    var finishHandled: Boolean = false
    var customView: View? = null
    var pageJs: String? = null
    var playBtn: ReadBtn? = null
    var lastFinishedUrl: String? = null
    var scrollBar: MyScrollBar? = null
    var forwardBtn: ReadBtn? = null
    var progressValue: Int = 0
    var speakBar: MyFadeFrame? = null
    var progressRunnable: Runnable?
    var topBar: ReaderBar? = null
    var savePopup: MyPopupMenu? = null
    var scrollLocked: Boolean = false


    internal inner class TransSheetDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            if (bottomSheet != null) {
                updateSpeakBar()
            }
            dismissTransSheet()
        }
    }

    internal inner class TransLangPicked : TransLangListener {
        override fun onLanguage(lang: String?) {
            translation.transLangDialog?.let { dialogTransLang ->
                dialogTransLang.dismiss()
                translation.transLangDialog = null
            }
            translation.transPickLast = AlbumSettings.transPick.value
            if (!translation.transJsCache.isNullOrEmpty()) {
                dismissTransSheet()
                setTransJs(true)
            } else if (translation.transState == TranslateState.DETECTED) {
                dismissTransSheet()
                if (lang.isNullOrEmpty()) {
                    return
                }
                runInBackground(evalLongPressJsTask(this@DialogViewRead, lang))
            }
        }
    }

    internal inner class TransLangDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogTransLang = translation.transLangDialog ?: return
            dialogTransLang.dismiss()
            translation.transLangDialog = null
        }
    }



    private fun invalidateActionMode() {
        val actionMode = actionModeRef ?: return
        try {
            actionMode.invalidateContentRect()
        } catch (e: Exception) {
            AppLog.skipped("DialogViewRead.invalidateActionMode", e)
        }
    }



    internal fun setMiniModeClick(): OnClickListener {
        fun exitMiniMode() {
            setMiniMode(false)
            opening = false
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val fullBtn = this@DialogViewRead.fullBtn
                if (fullBtn == null || opening) {
                    return
                }
                opening = true
                fullBtn.post { exitMiniMode() }
            }
        }
    }

    internal inner class SavedSourceStep(val path: String?
    ) : Runnable {

        private fun saveSnackbarListener(): SnackbarListener {
            return object : SnackbarListener {
                override fun onSecond() {
                }

                override fun onDismissed() {
                }

                override fun onFirst() {
                }

                override fun onDismiss() {
                    this@DialogViewRead.snackbar = null
                }
            }
        }

        internal inner class OpenSavedFileSnackbar(val path: String?
        ) : SnackbarListener {
            override fun onSecond() {
            }

            override fun onDismissed() {
            }

            override fun onFirst() {
                openWithApp(this@DialogViewRead.activity, path, "text/plain", true, false)
            }

            override fun onDismiss() {
                this@DialogViewRead.snackbar = null
            }
        }

        override fun run() {
            if (miniWin.miniMode || !alive) {
                return
            }
            cancelToast()
            (this@DialogViewRead.snackbar)?.let { toastBar ->
                toastBar.hide(false)
                this@DialogViewRead.snackbar = null
            }
            val activity = this@DialogViewRead.activity ?: return
            val snackbar = MySnackbar(activity)
            this@DialogViewRead.snackbar = snackbar
            val path = this.path
            if (path.isNullOrEmpty()) {
                snackbar.showSingle(
                    this@DialogViewRead,
                    AppR.string.save_fail,
                    saveSnackbarListener()
                )
            } else {
                snackbar.showWithButton(
                    this@DialogViewRead,
                    AppR.string.save_success,
                    1,
                    OpenSavedFileSnackbar(path)
                )
            }
        }
    }




    internal inner class MiniAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (miniWin.miniAnim == null || !alive) {
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Float)
            if (miniWin.miniAnim == null || !alive) {
                return
            }
            miniWin.miniAnimValue = animatedValue
            if (miniWin.miniAnimPosted) {
                return
            }
            miniWin.miniAnimPosted = true
            MainApp.postToMain(ctx, miniWin.miniAnimEnd)
        }
    }






    internal fun closeReaderClick(): OnClickListener {
        fun closeReaderNow() {
            closeReader(readListener)
            opening = false
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val closeBtn = this@DialogViewRead.closeBtn
                if (closeBtn == null || opening) {
                    return
                }
                opening = true
                closeBtn.post { closeReaderNow() }
            }
        }
    }


    internal inner class RoundOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            outline.setRoundRect(0, 0, view.width, view.height, MainApp.dp16.toFloat())
        }
    }

    internal inner class SetScaleGestureStep : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(scaleGestureDetector: ScaleGestureDetector): Boolean {
            val dialogViewRead = this@DialogViewRead
            if (dialogViewRead.miniWin.miniMode) {
                return false
            }
            dialogViewRead.setScaleGesture(scaleGestureDetector)
            return true
        }
    }

    internal fun ttsPrevClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (aloud.speaking) {
                    ttsPrev()
                }
            }
        }
    }

    internal fun ttsPauseClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val speakMode = aloud.speaking
                if (speakMode) {
                    ttsPause()
                    return
                }
                if (speakMode) return
                val dialogReadListener = readListener ?: return
                if (dialogReadListener.isSpeaking()) {
                    post { ttsStartNow() }
                } else {
                    ttsStart()
                }
            }
        }
    }

    internal fun ttsNextClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (aloud.speaking) {
                    ttsNext()
                }
            }
        }
    }

    private fun handleBackClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                handleBack()
            }
        }
    }

    internal fun rootClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun dismissDialogsClick(): OnClickListener {
        fun toMiniModeStep(): Runnable {
            fun setMiniModeLater() {
                setMiniMode(true)
                opening = false
            }
            return Runnable {
                if (this.miniBtn == null) {
                    return@Runnable
                }
                dismissDialogs()
                dismissSaveMenu()
                dismissMoreMenu()
                finishActionMode()
                this.miniBtn?.post { setMiniModeLater() }
            }
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val miniBtn = this@DialogViewRead.miniBtn
                if (miniBtn == null || opening) {
                    return
                }
                opening = true
                miniBtn.post(toMiniModeStep())
            }
        }
    }

    private fun openUrlClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (!readOpened) {
                    showToast(ctx, AppR.string.wait_retry)
                    return
                }
                readListener?.openUrl(pageUrl)
            }
        }
    }

    private fun dismissSaveMenuClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (!readOpened) {
                    showToast(ctx, AppR.string.wait_retry)
                    return
                }
                if (saveMenu == null) {
                    dismissSaveMenu()
                    val speakBar = this@DialogViewRead.speakBar
                    speakBar?.setAutoHide(false)
                    saveMenu = listOf(ReaderMenuItem(0, "PDF"), ReaderMenuItem(1, "TXT"))
                }
            }
        }
    }

    private fun stopTtsClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (!readOpened) {
                    showToast(ctx, AppR.string.wait_retry)
                    return
                }
                this@DialogViewRead.stopTts()
                (this@DialogViewRead.content)?.let { content ->
                    postRequestLayout(content)
                }
                val loadCover = this@DialogViewRead.loadCover
                if (loadCover == null || loadCover.isCoverShown()) {
                    return
                }
                val readFromHtml = this@DialogViewRead.readFromHtml
                if (readFromHtml) {
                    val readTask = this@DialogViewRead.readTask ?: return
                    showCoverProgress()
                    readTask.createWebView()
                    return
                }
                if (startStoredArticle()) return
                val dialogReadListener: DialogReadListener? = readListener
                if (readFromHtml || dialogReadListener == null) return
                val page = dialogReadListener.currentWeb() ?: return
                showCoverProgress()
                page.evaluateJavascript(
                    "document.documentElement.lang",
                    articleHtmlCallback()
                )
            }
        }
    }

    private fun dismissMoreMenuClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (!readOpened) {
                    showToast(ctx, AppR.string.wait_retry)
                    return
                }
                if (moreMenu == null) {
                    dismissMoreMenu()
                    val speakBar = this@DialogViewRead.speakBar
                    speakBar?.setAutoHide(false)
                    moreMenu = listOf(
                        ReaderMenuItem(0, null, AppR.string.font),
                        ReaderMenuItem(1, "TTS"),
                        ReaderMenuItem(2, null, AppR.string.tts_highlight, ZtriSettings.readAccent.value),
                        ReaderMenuItem(3, null, AppR.string.auto_speak, ReadSettings.autoSpeak.value),
                        ReaderMenuItem(4, null, AppR.string.trans_auto, ReadSettings.autoTrans.value),
                        ReaderMenuItem(5, null, AppR.string.show_image, ReadSettings.readImages.value),
                        ReaderMenuItem(6, null, AppR.string.read_later, readLaterSaved),
                    )
                }
            }
        }
    }

    private fun hasDialogClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val mainActivity = activity
                if (mainActivity != null && !hasDialog()) {
                    (this@DialogViewRead.brightDialog)?.let { dialogSeekBright ->
                        dialogSeekBright.dismiss()
                        this@DialogViewRead.brightDialog = null
                    }
                    val brightDialog = DialogSeekBright(mainActivity, mainActivity.window, 0, null)
                    this@DialogViewRead.brightDialog = brightDialog
                    brightDialog.setOnDismissListener(BrightDialogDismiss())
                }
                val speakBar = this@DialogViewRead.speakBar
                speakBar?.hide(true)
            }
        }
    }

    private fun textSizeClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (activity != null && !hasDialog()) {
                    textDialog?.let { dialogSeekText ->
                        dialogSeekText.dismiss()
                        textDialog = null
                    }
                    val dialog =
                        DialogSeekText(activity, TextSizeSeek())
                    textDialog = dialog
                    dialog.setOnDismissListener(TextSizeDialogDismiss())
                }
                val speakBar = this@DialogViewRead.speakBar
                speakBar?.hide(true)
            }
        }
    }

    private fun audioClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (activity != null && !hasDialog()) {
                    (this@DialogViewRead.audioDialog)?.let { dialogSeekAudio ->
                        dialogSeekAudio.dismiss()
                        this@DialogViewRead.audioDialog = null
                    }
                    val audioDialog = DialogSeekAudio(activity, null)
                    this@DialogViewRead.audioDialog = audioDialog
                    audioDialog.setOnDismissListener(AudioDialogDismiss())
                }
                val speakBar = this@DialogViewRead.speakBar
                speakBar?.hide(true)
            }
        }
    }

    private fun ttsStartClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                ttsStart()
            }
        }
    }

    private fun translateBtnClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val activity = this@DialogViewRead.activity
                if (activity != null && !hasDialog()) {
                    dismissTransSheet()
                    if (translation.transControl == null) {
                        translation.transControl = WebTransControl(activity)
                        uiHandler?.post(showTransControlTask())
                    }
                }
                val speakBar = this@DialogViewRead.speakBar
                speakBar?.hide(true)
            }
        }
    }

    private fun barTtsPrevClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                ttsPrev()
            }
        }
    }

    private fun currentBtnClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                setIconCurr(true)
            }
        }
    }

    private fun barTtsNextClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                ttsNext()
            }
        }
    }

    private fun barTtsPauseClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                ttsPause()
            }
        }
    }

    internal inner class LockClick : OnClickListener {
        override fun onClick(view: View?) {
            if (lockClick()) {
                return
            }
            if (this@DialogViewRead.isBusy(true)) {
                showToast(ctx, AppR.string.wait_retry)
                return
            }
            aloud.speaking = false
            aloud.clearMove()
            this@DialogViewRead.stopTts()
            hideSpeakBar()
        }
    }

    internal inner class ShowAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (openAnim.showAnim == null || !alive) {
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Float)
            if (openAnim.showAnim == null || !alive) {
                return
            }
            openAnim.showAnimValue = animatedValue
            if (openAnim.showAnimPosted) {
                return
            }
            openAnim.showAnimPosted = true
            MainApp.postToMain(ctx, openAnim.showAnimEnd)
        }
    }





    internal inner class HideAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (openAnim.hideAnim == null || !alive) {
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Float)
            if (openAnim.hideAnim == null || !alive) {
                return
            }
            openAnim.hideAnimValue = animatedValue
            if (openAnim.hideAnimPosted) {
                return
            }
            openAnim.hideAnimPosted = true
            MainApp.postToMain(ctx, openAnim.hideAnimEnd)
        }
    }






    private fun showPinchGuideTask() {
        if (ReadSettings.guideRead.value) {
            val dialogViewRead = this@DialogViewRead
            val mainActivity: MainActivity? = if (dialogViewRead.pinchGuide == null && dialogViewRead.alive) dialogViewRead.activity else null
            if (dialogViewRead.pinchGuide == null && dialogViewRead.alive && mainActivity != null) {
                // one-time pinch guide (Compose; was a MyFadeFrame with a card): first touch turns it off, then it
                // fades out and is removed
                dialogViewRead.pinchGuide = ch.opumlabs.opumbrowser.ui.components.PinchGuide(
                    mainActivity,
                    onTouch = {
                        if (ReadSettings.guideRead.value) {
                            ReadSettings.edit(dialogViewRead.ctx) { set(ReadSettings.guideRead, false) }
                        }
                    },
                    onGone = {
                        dialogViewRead.pinchGuide?.let { guide ->
                            dialogViewRead.removeView(guide)
                            dialogViewRead.pinchGuide = null
                        }
                        dialogViewRead.updateSpeakBar()
                    },
                )
                dialogViewRead.addView(dialogViewRead.pinchGuide, -1, -1)
            }
        }
    }






    internal inner class PageGestures : SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            val insideView: Boolean
            val dialogViewRead = this@DialogViewRead
            if (!dialogViewRead.miniWin.miniMode && dialogViewRead.page != null) {
                val linearLayout = dialogViewRead.speakRow
                if (linearLayout == null || linearLayout.visibility != View.VISIBLE) {
                    insideView = false
                } else {
                    insideView = isInsideView(
                        e.x.toInt(),
                        e.y.toInt(),
                        0,
                        dialogViewRead.speakRow
                    )
                }
                if (!insideView) {
                    val index = ReadSettings.textSize.value
                    dialogViewRead.setTextSize(if (index <= 90 || index >= 110) 100 else 200)
                    return true
                }
            }
            return false
        }

        override fun onFling(down: MotionEvent?, move: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val dialogViewRead = this@DialogViewRead
            if (dialogViewRead.miniWin.miniMode || dialogViewRead.page == null) {
                return false
            }
            return super.onFling(down, move, velocityX, velocityY)
        }

        override fun onScroll(down: MotionEvent?, move: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            val dialogViewRead = this@DialogViewRead
            if (dialogViewRead.miniWin.miniMode || dialogViewRead.page == null) {
                return false
            }
            return super.onScroll(down, move, distanceX, distanceY)
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val insideView: Boolean
            val dialogViewRead = this@DialogViewRead
            if (!dialogViewRead.miniWin.miniMode && dialogViewRead.content != null && !dialogViewRead.hasDialog() && dialogViewRead.savePopup == null && dialogViewRead.morePopup == null && dialogViewRead.saveMenu == null && dialogViewRead.moreMenu == null) {
                if (isInsideView(
                        e.x.toInt(),
                        e.y.toInt(),
                        0,
                        dialogViewRead.content
                    ) && dialogViewRead.speakBar != null
                ) {
                    val linearLayout = dialogViewRead.speakRow
                    if (linearLayout == null || linearLayout.visibility != View.VISIBLE) {
                        insideView = false
                    } else {
                        insideView = isInsideView(
                            e.x.toInt(),
                            e.y.toInt(),
                            0,
                            dialogViewRead.speakRow
                        )
                    }
                    if (!insideView) {
                        val speakBar = dialogViewRead.speakBar ?: return true
                        val speakBarShown = speakBar.isShowingNow()
                        if (!speakBarShown) {
                            dialogViewRead.updateBottomRows()
                        }
                        speakBar.toggle(!speakBarShown)
                        return true
                    }
                }
            }
            return false
        }
    }


    internal inner class ReleaseStep : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            translation.transText?.let { mainTransText ->
                mainTransText.release()
                translation.transText = null
            }
            if (page == null) {
                return
            }
            translation.transDone = true
            if (translation.transFromSpeak) {
                translation.transFromSpeak = false
                showCoverProgress()
                runInBackground(hideCoverProgressTask())
            } else {
                startReading(true)
            }
            (this@DialogViewRead.speakFocusBtn)?.let { speakFocusBtn ->
                speakFocusBtn.setLoad(false)
                this@DialogViewRead.speakFocusBtn = null
            }
            updatePlayIcon()
        }
    }


    internal fun parseFloatOrTask(outer: DialogViewRead, range: String?): Runnable {
        return Runnable {
            if (range.isNullOrEmpty()) {
                return@Runnable
            }
            val rangeParts = range.split(",".toRegex()).dropLastWhile { it.isEmpty() }
            if (rangeParts.size != 2) {
                return@Runnable
            }
            val dialogViewRead = outer
            val partTop =
                Math.round(ScreenUtil.dpToPx(dialogViewRead.ctx, TextFormat.parseFloatOr(rangeParts[0], -1.0f)))
            val partBottom =
                Math.round(ScreenUtil.dpToPx(dialogViewRead.ctx, TextFormat.parseFloatOr(rangeParts[1], -1.0f)))
            if (partTop == -1 || partBottom == -1) return@Runnable
            val page = dialogViewRead.page ?: return@Runnable
            val scrollY = page.scrollY - MainApp.dp16
            val dp4Px = MainApp.dp4
            val top = (scrollY - dp4Px) + partTop
            val bottom = dp4Px + scrollY + partBottom
            val scrollUpTo = max(0, top - dialogViewRead.barInset)
            if (scrollUpTo < scrollY) {
                page.scrollTo(0, scrollUpTo)
                return@Runnable
            }
            val content = dialogViewRead.content ?: return@Runnable
            val scrollDownTo = min(top, bottom - (content.height - (MainApp.dp8 * 15)))
            if (scrollDownTo > scrollY) {
                page.scrollTo(0, scrollDownTo)
            }
        }
    }

    internal fun startReadingNow() {
        val readItems: ArrayList<WebReadTask.ReadItem?>? = if (!htmlLoading || !pageVisible || translation.transRunning || !alive) null else paragraphList
        if (!htmlLoading || !pageVisible || translation.transRunning || !alive || readItems.isNullOrEmpty()) {
            return
        }
        if (!ReadSettings.autoTrans.value || translation.autoTrans) {
            htmlLoading = false
            if (aloud.state == SpeechState.STOPPED) {
                partRead.partPlay = false
                if (!translation.autoTrans || translation.transDone) {
                    startReading(true)
                } else {
                    translatePage(false)
                }
                speakBar?.hide(true)
            }
        }
    }



    internal inner class PrintPathChange : PathChangeListener {
        override fun onPath(path: String?) {
            val pathEmpty = path.isNullOrEmpty()
            if (pathEmpty) {
                showToast(ctx, AppR.string.input_name)
                return
            }
            printDialog?.let { dialogPrintPage ->
                dialogPrintPage.dismiss()
                printDialog = null
            }
            readListener?.printPage(page, path)
        }
    }

    internal inner class PrintDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogPrintPage = printDialog ?: return
            dialogPrintPage.dismiss()
            printDialog = null
        }
    }




    internal inner class SaveSourceDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogSaveSource = saveSourceDialog ?: return
            dialogSaveSource.dismiss()
            saveSourceDialog = null
        }
    }

    internal inner class BrightDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            brightDialog?.let { dialogSeekBright ->
                dialogSeekBright.dismiss()
                brightDialog = null
            }
            updateSpeakBar()
        }
    }

    internal inner class TextSizeSeek : DialogSeekListener {
        override fun onValue(newValue: Int) {
            setTextSize(newValue)
        }
    }

    internal inner class TextSizeDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            textDialog?.let { dialogSeekText ->
                dialogSeekText.dismiss()
                textDialog = null
            }
            updateSpeakBar()
        }
    }

    internal inner class AudioDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            audioDialog?.let { dialogSeekAudio ->
                dialogSeekAudio.dismiss()
                audioDialog = null
            }
            updateSpeakBar()
        }
    }

    internal inner class TtsDialogDismiss : DialogInterface.OnDismissListener {

        private fun speakAfterTtsDialog() {
            if (alive) {
                speakNow()
            }
        }

        override fun onDismiss(dialogInterface: DialogInterface?) {
            ttsDialog?.let { dialogSetTts ->
                dialogSetTts.dismiss()
                ttsDialog = null
            }
            // rate and pitch are set again only when they changed; the language before the next sentence
            this@DialogViewRead.applyTtsSettings()
            if (aloud.state != SpeechState.PAUSED) return
            val handler = uiHandler ?: return
            handler.post { speakAfterTtsDialog() }
        }
    }


    internal inner class ConfirmDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogConfirm = confirmDialog ?: return
            dialogConfirm.dismiss()
            confirmDialog = null
        }
    }




    internal inner class SpeakNowDismiss : DialogInterface.OnDismissListener {

        private fun speakAfterDismiss() {
            if (alive) {
                speakNow()
            }
        }

        override fun onDismiss(dialogInterface: DialogInterface?) {
            translation.transDialog?.let { dialogViewTrans ->
                dialogViewTrans.dismiss()
                translation.transDialog = null
            }
            translation.transPickLast = AlbumSettings.transPick.value
            if (aloud.state != SpeechState.PAUSED) return
            val handler = uiHandler ?: return
            handler.post { speakAfterDismiss() }
        }
    }

    internal fun pageLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                return aloud.speaking
            }
        }
    }




    private fun handleBackNow() {
        handleBack()
    }








    internal inner class ReleaseVideoImageTask : Runnable {

        internal inner class ApplyWindowStep : Runnable {

            private fun restoreWindowStep(): Runnable {
                fun rotationLockStep(): Runnable {
                    fun windowColorStep(): Runnable {
                        fun clearFocusStep(): Runnable {
                            fun applyDarkUi() {
                                if (videoImage == null && alive) {
                                    val darkUi = AppState.darkUi
                                    applyWindow(if (darkUi) 0xFF000000.toInt() else -1, darkUi)
                                }
                            }
                            return Runnable {
                                if (videoImage == null && alive) {
                                    val page = this@DialogViewRead.page
                                    page?.clearFocus()
                                    val handler = uiHandler
                                    if (handler == null) {
                                        return@Runnable
                                    }
                                    handler.post { applyDarkUi() }
                                }
                            }
                        }
                        return Runnable {
                            if (videoImage == null && alive) {
                                if (!AppState.darkUi) {
                                    applyWindowColor(-1)
                                }
                                val handler = uiHandler
                                if (handler == null) {
                                    return@Runnable
                                }
                                handler.post(clearFocusStep())
                            }
                        }
                    }
                    return Runnable {
                        if (videoImage == null && alive) {
                            applyRotationLock(videoTypeOut, activity, this@DialogViewRead.videoRestore)
                            val handler = uiHandler
                            if (handler == null) {
                                return@Runnable
                            }
                            handler.post(windowColorStep())
                        }
                    }
                }
                return Runnable {
                    if (videoImage == null && alive) {
                        val mainActivity = activity
                        val videoRestore = this@DialogViewRead.videoRestore
                        if (mainActivity != null && !videoRestore) {
                            ScreenUtil.applyWindowBrightness(mainActivity.window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
                        }
                        runInBackground(rotationLockStep())
                    }
                }
            }

            override fun run() {
                if (videoImage == null && alive) {
                    reloadWithDesktopMode(this@DialogViewRead.page, videoTypeOut, this@DialogViewRead.videoRestore)
                    val handler = uiHandler ?: return
                    handler.post(restoreWindowStep())
                }
            }
        }

        override fun run() {
            val webVideoImage = videoImageOut
            videoImageOut = null
            webVideoImage?.releaseFrame()
            val handler = uiHandler ?: return
            handler.post(ApplyWindowStep())
        }
    }







    interface DialogReadListener {
        fun currentWeb(): WebNestView?

        fun openUrl(url: String?)

        fun openInNewTab(url: String?)

        fun onClosed()

        fun applyColors(topColor: Int, bottomColor: Int, backColor: Int)

        fun printPage(webView: WebView?, title: String?)

        fun onSpeak()

        fun isSpeaking(): Boolean
    }

    internal inner class LocalChromeClient : WebChromeClient() {
        override fun onHideCustomView() {
            this@DialogViewRead.releaseVideo()
        }

        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            val dialogViewRead = this@DialogViewRead
            if (dialogViewRead.readFromHtml) {
                return
            }
            dialogViewRead.setProgressBar(newProgress)
        }

        override fun onShowCustomView(view: View?, customViewCallback: CustomViewCallback?) {
            if (view != null) {
                val dialogViewRead = this@DialogViewRead
                if (dialogViewRead.videoImage != null) {
                    customViewCallback?.onCustomViewHidden()
                } else if (dialogViewRead.page != null) {
                    val webVideoImage = WebVideoImage(dialogViewRead.activity)
                    dialogViewRead.videoImage = webVideoImage
                    webVideoImage.showVideo(
                        dialogViewRead.activity,
                        dialogViewRead,
                        dialogViewRead.page,
                        dialogViewRead.pageUrl,
                        VideoSource.READER,
                        view,
                        customViewCallback
                    )
                    val handler = dialogViewRead.uiHandler ?: return
                    handler.post(dialogViewRead.setupVideoFrameTask())
                }
            }
        }
    }

    class TtsItem {
        var start: Int = 0
        var end: Int = 0
        var speech: String? = null
    }

    init {
        this.progressRunnable = Runnable { setProgressBarNow() }
        this.scrollRunnable = updatePosTask()
        this.ctx = context
        this.uiHandler = Handler(Looper.getMainLooper())
        this.layoutRtl = isRtl(this.ctx)
        this.selRect = Rect()
        val selRects: ArrayList<Rect?> = ArrayList()
        this.selRects = selRects
        selRects.add(this.selRect)
    }

    internal val newsLocale: Locale?
        get() {
            val context = this.ctx
            val stringArray: Array<String>? = if (context != null) context.resources
                    .getStringArray(AppR.array.news_code) else null
            val i = if (context != null && stringArray != null) ZtwoSettings.newsLang.value else 0
            if (context != null && stringArray != null && i >= 0 && i < stringArray.size) {
                val entry = stringArray[i]
                val colonIndex = entry.lastIndexOf(':')
                val equalsIndex = entry.lastIndexOf('=', colonIndex)
                try {
                    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) Locale.of(
                        entry.substring(
                            colonIndex + 1
                        ), entry.substring(equalsIndex + 1, colonIndex)
                    ) else Locale(
                        entry.substring(colonIndex + 1),
                        entry.substring(equalsIndex + 1, colonIndex)
                    )
                } catch (e: Exception) {
                    AppLog.skipped("DialogViewRead.onObserDet", e)
                }
            }
            return null
        }



    val textList: MutableList<String?>?

        get() {
            val paragraphList = this.paragraphList
            if (paragraphList.isNullOrEmpty()) {
                return null
            }
            val parts: ArrayList<String?> = ArrayList()
            val size = paragraphList.size
            var i = 0
            while (i < size) {
                val readItem = paragraphList[i]
                i++
                if (readItem != null) {
                    val text = if (translation.autoTrans) readItem.transText else readItem.articleTitle
                    if (!text.isNullOrEmpty()) {
                        parts.add(text)
                        parts.add("\n")
                    }
                }
            }
            return parts
        }




    fun setMiniMode(mini: Boolean) {
        val animator: ValueAnimator
        if (alive && miniWin.miniAnim == null && miniWin.miniMode != mini) {
            miniWin.miniMode = mini
            ch.opumlabs.opumbrowser.ui.state.ReaderState.on = !mini
            // the small window floats over the page: the browser's bars come back for it
            browserBars(mini)
            this.webBody?.let { webBody ->
                val paddingLeft = webBody.paddingLeft
                val paddingTop = webBody.paddingTop
                val width = (webBody.width - paddingLeft) - webBody.paddingRight
                val height = (webBody.height - paddingTop) - webBody.paddingBottom
                miniWin.miniX = paddingLeft
                miniWin.miniY = paddingTop
                miniWin.maxX = width
                miniWin.maxY = height
                applyMiniBarColors()
                if (miniWin.showFromMini) {
                    miniWin.showFromMini = false
                    setVisibility(View.VISIBLE)
                    content?.setVisibility(View.GONE)
                    setValAnimMini(0.0f)
                    val handler: Handler? = if ((topBar == null || page == null)) uiHandler else null
                    if ((topBar == null || page == null) && handler != null) {
                        handler.post(createPageTask())
                        return
                    }
                    return
                }
                dismissDialogs()
                dismissSaveMenu()
                dismissMoreMenu()
                finishActionMode()
                miniWin.miniAnimating = true
                if (miniWin.miniMode) {
                    miniWin.miniAnimValue = 1.0f
                    miniWin.miniAnimPosted = false
                    animator = ValueAnimator.ofFloat(1.0f, 0.0f)
                    miniWin.miniAnim = animator
                } else {
                    miniWin.miniAnimValue = 0.0f
                    miniWin.miniAnimPosted = false
                    animator = ValueAnimator.ofFloat(0.0f, 1.0f)
                    miniWin.miniAnim = animator
                }
                animator.duration = 300L
                animator.interpolator = if (miniWin.miniMode) android.view.animation.AccelerateInterpolator() else android.view.animation.DecelerateInterpolator()
                animator.addUpdateListener(MiniAnimUpdate())
                animator.addListener(miniAnimListener())
                animator.start()
            }
        }
    }




    fun setScaleGesture(scaleGestureDetector: ScaleGestureDetector?) {
        if (scaleGestureDetector == null || page == null) {
            return
        }
        var textSize = ReadSettings.textSize.value
        if (textSize == 0) {
            textSize = 100
        }
        var zoomPercent =
            Math.round(100.0f / ((1.0f - scaleGestureDetector.scaleFactor) + (100.0f / textSize)))
        var clamped = 50
        if (zoomPercent >= 50) {
            clamped = 500
            if (zoomPercent > 500) {
                zoomPercent = clamped
            }
        } else {
            zoomPercent = clamped
        }
        setTextSize(zoomPercent)
    }







    /** The article as last loaded, without the picture style (the Pictures choice loads it again). */
    internal var articleHtml: String? = null









    fun finishActionMode() {
        val actionMode = actionModeRef ?: return
        actionMode.finish()
        actionModeRef = null
    }



    /** Reads aloud: [fromStart] from the first paragraph (or the selected part), else from the next piece. */
    fun startReading(fromStart: Boolean) {
        aloud.start(fromStart, if (partRead.partPlay) partRead.partList else paragraphList)
    }

    /** The reader's side of [ReadAloud]: its page, language and speak bar. */
    private inner class AloudHost : ReadAloud.Host {
        override val page: WebView? get() = this@DialogViewRead.page
        override val context: Context? get() = ctx
        override val activity: Activity? get() = this@DialogViewRead.activity
        override val translated: Boolean get() = translation.autoTrans
        override val markWords: Boolean get() = ZtriSettings.readAccent.value
        override val controlsShown: Boolean get() = speakBarShown
        override fun language(): String? = readAloudLanguage()
        override fun canChangeState(): Boolean = speakBtn != null && alive
        override fun onStateChanged() = hideSpeakBarNow()
        override fun onStopped() {
            partRead.partPlay = false
            speakFocusBtn?.let { button ->
                button.setLoad(false)
                speakFocusBtn = null
            }
            updatePlayIcon()
        }
        override fun onPaused() = updatePlayIcon()
        override fun onEngineReady() {
            translation.transRunning = false
            startAutoTrans()
        }
    }










    /** Keeps the reader's own bars clear of the browser's bars, which lie over the reader (they slide with scrolling). */
    internal val barsFit = android.view.ViewTreeObserver.OnPreDrawListener { fitToBrowserBars(); true }


    fun buildTopBar() {
        val fadeFrame: MyFadeFrame? = speakBar
        if (topBar != null || fadeFrame == null) return
        val mainActivity = activity ?: return
        var barInset = MainApp.dp56
        var barTop = MainApp.dp4
        if (ScreenUtil.isFullScreenOff()) {
            val extraTop = dpToPx(mainActivity, 28.0f).toInt()
            barInset += extraTop
            barTop += extraTop
        }
        this.barInset = barInset
        getViewTreeObserver().addOnPreDrawListener(barsFit)
        val host: View = this
        val top = ReaderBar(mainActivity)
        fadeFrame.addView(top, -1, this.barInset)
        val btnBack = ReadBtn(host)
        val btnMini = ReadBtn(host)
        val btnOpen = ReadBtn(host)
        if (!readFromHtml) {
            btnOpen.visible = false
        }
        val btnSave = ReadBtn(host)
        val btnReload = ReadBtn(host)
        val btnMore = ReadBtn(host)
        val rowHeight = dpToPx(mainActivity, 80.0f).toInt()
        val rowTools = ReaderBar(mainActivity)
        rowTools.setVisibility(View.GONE)
        val bottomRowParams = LayoutParams(MATCH_PARENT, rowHeight)
        bottomRowParams.gravity = Gravity.BOTTOM
        fadeFrame.addView(rowTools, bottomRowParams)
        val rowSpeak = ReaderBar(mainActivity)
        rowSpeak.setVisibility(View.GONE)
        val layoutParams = LayoutParams(MATCH_PARENT, rowHeight)
        layoutParams.gravity = Gravity.BOTTOM
        fadeFrame.addView(rowSpeak, layoutParams)
        backBtn = btnBack
        miniBtn = btnMini
        openBtn = btnOpen
        saveBtn = btnSave
        reloadBtn = btnReload
        moreBtn = btnMore
        topBar = top
        toolsRow = rowTools
        speakRow = rowSpeak
        val brightBtn = ReadBtn(host)
        this.brightBtn = brightBtn
        val textSizeBtn = ReadBtn(host)
        this.textSizeBtn = textSizeBtn
        val audioBtn = ReadBtn(host)
        this.audioBtn = audioBtn
        val speakBtn = ReadBtn(host)
        this.speakBtn = speakBtn
        val translateBtn = ReadBtn(host)
        this.translateBtn = translateBtn
        val prevBtn = ReadBtn(host)
        this.prevBtn = prevBtn
        val pauseBtn = ReadBtn(host)
        this.pauseBtn = pauseBtn
        val stopBtn = ReadBtn(host)
        this.stopBtn = stopBtn
        val currentBtn = ReadBtn(host)
        this.currentBtn = currentBtn
        val nextBtn = ReadBtn(host)
        this.nextBtn = nextBtn
        // fixed names: these swap their icons in right-to-left languages, and play reads the page aloud
        speakBtn.labelRes = AppR.string.speak_page
        prevBtn.labelRes = AppR.string.seek_rewind
        nextBtn.labelRes = AppR.string.seek_forward
        val topPx = barTop
        top.content({ readerDark }) {
            ReaderTopBar(
                top, topPx, MainApp.dp4, btnBack, btnMini, btnOpen, btnSave, btnReload, btnMore,
                readerSite, saveMenu, moreMenu,
                onMenuDismiss = { more -> if (more) dismissMoreMenu() else dismissSaveMenu() },
                onMenuPick = { more, id -> pickMenu(more, id) },
            )
        }
        val tools = listOf(brightBtn, textSizeBtn, audioBtn, speakBtn, translateBtn)
        rowTools.content({ readerDark }) { ReaderBottomRow(rowTools, tools) }
        val speak = listOf(prevBtn, pauseBtn, stopBtn, currentBtn, nextBtn)
        rowSpeak.content({ readerDark }) { ReaderBottomRow(rowSpeak, speak) }
        applyTopBarColors()
        btnBack.setOnClickListener(handleBackClick())
        btnMini.setOnClickListener(dismissDialogsClick())
        if (readFromHtml) {
            btnOpen.setOnClickListener(openUrlClick())
        }
        btnSave.setOnClickListener(dismissSaveMenuClick())
        btnReload.setOnClickListener(stopTtsClick())
        btnMore.setOnClickListener(dismissMoreMenuClick())
        brightBtn.setOnClickListener(hasDialogClick())
        textSizeBtn.setOnClickListener(textSizeClick())
        audioBtn.setOnClickListener(audioClick())
        speakBtn.setOnClickListener(ttsStartClick())
        translateBtn.setOnClickListener(translateBtnClick())
        prevBtn.setOnClickListener(barTtsPrevClick())
        currentBtn.setOnClickListener(currentBtnClick())
        nextBtn.setOnClickListener(barTtsNextClick())
        pauseBtn.setOnClickListener(barTtsPauseClick())
        stopBtn.setOnClickListener(LockClick())
    }

    /** Compose chrome state: theme, and the save (PDF / TXT) and more menus of the top bar (null = closed). */
    internal var readerDark by androidx.compose.runtime.mutableStateOf(AppState.darkUi)

    /** The site's name in the top bar (set when the reader opens). */
    internal var readerSite by androidx.compose.runtime.mutableStateOf("")
    internal var saveMenu by androidx.compose.runtime.mutableStateOf<List<ReaderMenuItem>?>(null)
    internal var moreMenu by androidx.compose.runtime.mutableStateOf<List<ReaderMenuItem>?>(null)








    fun isSamePage(url: String?, fromHtml: Boolean, checkTrans: Boolean): Boolean {
        if (readFromHtml != fromHtml || !MainUtil.sameObject(pageUrl, url)) {
            return false
        }
        if (!checkTrans) {
            val handler = uiHandler
            if (handler != null && !opening) {
                opening = true
                handler.post { setMiniModeNow() }
                return true
            }
        } else if (!aloud.speaking && readListener != null) {
            if (readListener?.isSpeaking() == true) {
                post(Runnable { ttsStartNow() })
                return true
            }
            ttsStart()
            return true
        }
        return true
    }

    fun hasDialog(): Boolean {
        return !(printDialog == null && saveSourceDialog == null && brightDialog == null && textDialog == null && audioDialog == null && ttsDialog == null && confirmDialog == null && translation.transDialog == null && bottomSheet == null && translation.transLangDialog == null)
    }

    fun isBusy(checkTrans: Boolean): Boolean {
        return translation.transRunning || htmlLoading || (checkTrans && translation.autoTrans && !translation.transDone) || translation.transState == TranslateState.DETECTING || loadCover?.isCoverShown() == true
    }

    fun canSelect(): Boolean {
        return miniWin.miniMode && miniWin.miniAnim == null && selRect != null && selRects != null
    }




    fun clearSelection() {
        if (!ZtriSettings.readAccent.value) return
        val page = this.page ?: return
        evalJsNow(page, "window.getSelection().removeAllRanges();", true)
    }



    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(ctx, runnable)
    }




    public override fun dispatchDraw(canvas: Canvas) {
        if (alive) {
            super.dispatchDraw(canvas)
            val paint = miniWin.miniPaint
            if (paint == null) return
            val rect = miniWin.miniRect ?: return
            val radius = MainApp.dp16.toFloat()
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (!alive) {
            return super.dispatchTouchEvent(event)
        }
        if (openAnim.showAnim != null || openAnim.hideAnim != null || miniWin.miniAnim != null) {
            return true
        }
        if (event == null) {
            return super.dispatchTouchEvent(event)
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            hintTouch = true
            miniWin.miniBarShown = false
            if (miniWin.miniMode) {
                val rawX = event.rawX
                val rawY = event.rawY
                touchX = Math.round(rawX)
                touchY = Math.round(rawY)
                val rangeX = (miniWin.maxX - miniWin.minX).toFloat()
                val leftX = ZtriSettings.readLtX.value
                val anchorX = Math.round((rangeX / (leftX + ZtriSettings.readRtX.value)) * leftX)
                val rangeY = (miniWin.maxY - miniWin.minY).toFloat()
                val upY = ZtriSettings.readUpY.value
                val anchorY = Math.round((rangeY / (upY + ZtriSettings.readDnY.value)) * upY)
                miniWin.dragOffsetX = anchorX - touchX
                miniWin.dragOffsetY = anchorY - touchY
            }
        } else if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
            val dragged = miniWin.miniBarShown
            hintTouch = false
            miniWin.miniBarShown = false
            if (miniWin.miniMode) {
                speakBar?.restartTimer()
                scrollBar?.restartTimer()
                if (dragged) {
                    // a drag of the mini window ended: keep it where it was put; the buttons already got a cancel
                    saveMiniPos()
                    return true
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            if (!miniWin.miniMode && event.pointerCount > 1 && scaleDetector == null) {
                this.ctx?.let { ctx ->
                    scaleDetector = ScaleGestureDetector(ctx, SetScaleGestureStep())
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_MOVE && miniWin.miniMode) {
            val rawX = event.rawX
            val rawY = event.rawY
            val distance = pointDistance(touchX.toFloat(), rawX, touchY.toFloat(), rawY)
            if (miniWin.miniBarShown) {
                if (distance >= MainApp.dp4 / 2.0f) {
                    touchX = Math.round(rawX)
                    touchY = Math.round(rawY)
                    moveMini(touchX + miniWin.dragOffsetX, touchY + miniWin.dragOffsetY)
                }
                return true
            }
            if (distance >= MainApp.dp4) {
                miniWin.miniBarShown = true
                // the finger moves the window, so it stays over the button it started on: cancel that button's
                // press, or lifting the finger after the drag would click it
                val cancel = MotionEvent.obtain(event)
                cancel.action = MotionEvent.ACTION_CANCEL
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                touchX = Math.round(rawX)
                touchY = Math.round(rawY)
                moveMini(touchX + miniWin.dragOffsetX, touchY + miniWin.dragOffsetY)
                return true
            }
        }
        if (!miniWin.miniMode) {
            gestureDetect?.onTouchEvent(event)
            scaleDetector?.onTouchEvent(event)
        }
        return super.dispatchTouchEvent(event)
    }



    fun selectArea(left: Int, top: Int, right: Int, bottom: Int) {
        var menuLeft: Int = 0
        var left = left
        var right = right
        val index: Int
        if (selRect == null || this.selRects == null) {
            return
        }
        val viewX = getX().toInt()
        val dp48Px = MainApp.dp48
        if (viewX < dp48Px) {
            index = dp48Px - viewX
            if (index <= left) {
                return
            } else {
                menuLeft = index - dp48Px
            }
        } else {
            val webBody = this.webBody ?: return
            val rightEdge = viewX + right
            val width = webBody.width
            val handleSize = MainApp.dp48
            val maxLeft = width - handleSize
            val menuLeft = if (rightEdge <= maxLeft) 0 else (right - (rightEdge - maxLeft))
            if (rightEdge <= maxLeft || menuLeft >= right) {
                return
            } else {
                index = menuLeft + handleSize
            }
        }
        if (menuLeft >= left) {
            left = menuLeft
        }
        if (index <= right) {
            right = index
        }
        try {
            val selRects = this.selRects ?: return
            selRect?.set(left, top, right, bottom)
            setSystemGestureExclusionRects(selRects)
        } catch (e: Exception) {
            AppLog.skipped("DialogViewRead.selectArea", e)
        }
    }



    override fun invalidate() {
        if (alive) {
            super.invalidate()
        }
    }







    public override fun onConfigurationChanged(configuration: Configuration?) {
        super.onConfigurationChanged(configuration)
        setPos(false)
    }

    public override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (canSelect()) {
            selectArea(0, 0, getWidth(), getHeight())
        }
    }

    public override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        setPos(false)
        if (changed && canSelect()) {
            selectArea(left, top, right, bottom)
        }
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        setPos(false)
        val rect = miniWin.miniRect ?: return
        val inset = MainApp.dp1 / 2.0f
        rect.set(inset, inset, width - inset, height - inset)
    }





    fun setActionMode(actionMode: ActionMode?) {
        actionModeRef = null
        if (actionMode != null) {
            try {
                val menu = actionMode.menu
                if (menu != null) {
                    val size = menu.size()
                    var maxId = -1
                    var maxOrder = -1
                    for (index in 0..<size) {
                        val item = menu.getItem(index) ?: continue
                        maxId = max(maxId, item.itemId)
                        maxOrder = max(maxOrder, item.order)
                    }
                    menu.add(0, maxId + 1, maxOrder + 1, AppR.string.play).setOnMenuItemClickListener(
                        evalJsStep()
                    )
                    menu.add(0, maxId + 2, maxOrder + 2, AppR.string.google_trans)
                        .setOnMenuItemClickListener(
                            jsResultStep()
                        )
                    addHighlightItem(actionMode, menu, maxId + 3, maxOrder + 3)
                    actionModeRef = actionMode
                    page?.post { invalidateActionMode() }
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogViewRead.setActionMode", e)
            }
        }
    }










    fun handleBack(): Boolean {
        var handled = false
        if (alive && openAnim.hideAnim == null) {
            if (miniWin.miniMode) {
                closeReader(readListener)
                return false
            }
            handled = true
            if (!closing) {
                closing = true
                closeAll()
            }
            return true
        }
        return handled
    }






    internal inner class LocalWebViewClient : WebViewClient() {

        private fun showPinchGuideStep() {
            val dialogViewRead = this@DialogViewRead
            val handler: Handler? = if (ReadSettings.guideRead.value && dialogViewRead.pinchGuide == null && dialogViewRead.alive) dialogViewRead.uiHandler else null
            if (ReadSettings.guideRead.value && dialogViewRead.pinchGuide == null && dialogViewRead.alive && handler != null) {
                handler.post { dialogViewRead.showPinchGuideTask() }
            }
        }

        private fun startAutoTransNow() {
            val dialogViewRead = this@DialogViewRead
            dialogViewRead.startAutoTrans()
        }

        override fun onPageCommitVisible(webView: WebView?, url: String?) {
            super.onPageCommitVisible(webView, url)
            val dialogViewRead = this@DialogViewRead
            val firstShow = !dialogViewRead.readOpened
            dialogViewRead.readOpened = true
            dialogViewRead.applyBold()
            // the controls show for a moment when the article appears (they were hidden until a tap)
            if (firstShow && !dialogViewRead.aloud.speaking) {
                dialogViewRead.updateSpeakBar()
            }
            if (dialogViewRead.readFromHtml) {
                dialogViewRead.hideCoverProgress()
            }
            val handler: Handler? = if (ReadSettings.guideRead.value) dialogViewRead.uiHandler else null
            if (ReadSettings.guideRead.value && handler != null) {
                handler.post { showPinchGuideStep() }
            }
            if (dialogViewRead.translation.transApplied) {
                dialogViewRead.startTrans()
            }
            if (dialogViewRead.htmlLoading) {
                dialogViewRead.pageVisible = true
                val page = dialogViewRead.page ?: return
                page.post { startAutoTransNow() }
            }
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogViewRead = this@DialogViewRead
            val page = dialogViewRead.page ?: return
            page.setWebLoading(false)
            dialogViewRead.loadPage(url)
            if (!dialogViewRead.finishHandled && !url.isNullOrEmpty() && (url != dialogViewRead.lastFinishedUrl)) {
                dialogViewRead.finishHandled = true
                dialogViewRead.lastFinishedUrl = url
                dialogViewRead.uiHandler?.post(dialogViewRead.clearCacheTask())
            }
            dialogViewRead.applyBold()
            dialogViewRead.fitUnderTopBar()
            dialogViewRead.restoreReadLaterPosition()
            dialogViewRead.showHighlights()
            dialogViewRead.startTrans()
            if (dialogViewRead.pageJs.isNullOrEmpty()) {
                dialogViewRead.runInBackground(dialogViewRead.injectPageJsTask())
            } else {
                evalJsNow(dialogViewRead.page, dialogViewRead.pageJs, true)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogViewRead = this@DialogViewRead
            val page = dialogViewRead.page ?: return
            page.setWebLoading(true)
            dialogViewRead.loadPage(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogViewRead = this@DialogViewRead
            dialogViewRead.page = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogViewRead.uiHandler ?: return true
            handler.post { dialogViewRead.handleBackNow() }
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val view = this@DialogViewRead
            if (view.page == null || request == null || request.url == null) {
                return null
            }
            val url = request.url.toString()
            view.loadPage(url)
            // The reader page asks for the user's own font file when one is chosen.
            if (!url.isNullOrEmpty() && ReadSettings.userFont.value && url.contains("opum_user_font.ttf")) {
                try {
                    return WebResourceResponse("application/x-font-ttf", "UTF-8", openFileInput(FileNames.readerFontPath(view.ctx)))
                } catch (e: Exception) {
                    AppLog.skipped("DialogViewRead.shouldInterceptRequest", e)
                }
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogViewRead = this@DialogViewRead
            if (dialogViewRead.page == null || webResourceRequest == null || webResourceRequest.url == null) {
                return false
            }
            val url = webResourceRequest.url.toString()
            if (url.isNullOrEmpty()) {
                return false
            }
            dialogViewRead.loadPage(url)
            if (!dialogViewRead.urlOverridden) {
                return false
            }
            val dialogReadListener = dialogViewRead.readListener ?: return true
            dialogReadListener.openUrl(url)
            return true
        }
    }

    companion object {

        /**
         * Splits reader paragraphs into text-to-speech chunks within the engine's input limit,
         * breaking at a line, sentence, comma or word boundary in the second half of each chunk.
         *
         * @param translated speak the translated text (`isSpeaking`) instead of the original (`b`)
         */
        @JvmStatic
        fun ttsChunks(paragraphs: List<ReadItem?>?, translated: Boolean): ArrayList<TtsItem?> {
            val chunks: ArrayList<TtsItem?> = ArrayList<TtsItem?>()
            val limit = min(TextToSpeech.getMaxSpeechInputLength(), 160)
            if (paragraphs == null) {
                return chunks
            }
            for (entry in paragraphs) {
                val item = entry ?: continue
                val text = (if (translated) item.transText else item.articleTitle) ?: continue
                val length = text.length
                var start = 0
                while (start < length) {
                    var end = min(start + limit, length)
                    if (end < length) {
                        end = Companion.splitPoint(text, start, end)
                    }
                    val chunk = text.substring(start, end).replace("\n", "")
                    if (!chunk.isNullOrEmpty() && !(chunk.trim { it <= ' ' }).isNullOrEmpty()) {
                        val tts = TtsItem()
                        tts.start = item.index
                        tts.end = item.end + start
                        tts.speech = chunk
                        chunks.add(tts)
                        item.end = 0
                    }
                    start = end
                }
            }
            return chunks
        }

        /** Best break before `end` in the second half of the chunk, skipping following spaces.  */
        @JvmStatic
        fun splitPoint(text: String, start: Int, end: Int): Int {
            val half = start + (end - start) / 2
            val last = end - 1
            var cut = -1
            // prefer a line break, then a sentence end, then a comma, then any space in the second half
            for (sep in arrayOf("\n", ". ", ", ", " ")) {
                val at = text.lastIndexOf(sep, last)
                if (at > half && at + sep.length < end) {
                    cut = at + sep.length
                    break
                }
            }
            if (cut <= start || cut >= end) {
                return end
            }
            var skip = cut
            while (text.startsWith(" ", skip) || text.startsWith("\n", skip)) {
                skip++
            }
            return if (skip > start && skip < end) skip else cut
        }

    }
}
