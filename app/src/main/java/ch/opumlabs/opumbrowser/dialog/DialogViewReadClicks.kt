package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.Animator
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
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
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfListener
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import ch.opumlabs.opumbrowser.web.WebReadTask
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.web.WebReadTask.WebReadListener
import ch.opumlabs.opumbrowser.web.WebVideoFrame.VideoFrameListener
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.SavedSourceStep
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.HideAnimUpdate
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.PrintPathChange
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.PrintDialogDismiss
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.TtsDialogDismiss
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.ConfirmDialogDismiss

internal fun DialogViewRead.showAnimListener(): Animator.AnimatorListener {
    return object : Animator.AnimatorListener {
        override fun onAnimationCancel(animator: Animator) {
            if (openAnim.showAnim == null) {
                return
            }
            openAnim.showAnim = null
            invalidate()
        }

        override fun onAnimationEnd(animator: Animator) {
            if (openAnim.showAnim == null) {
                return
            }
            MainApp.postToMain(ctx, showAnimEndTask())
        }

        override fun onAnimationRepeat(animator: Animator) {
        }

        override fun onAnimationStart(animator: Animator) {
        }
    }
}

internal fun DialogViewRead.closeReaderAnimListener(): Animator.AnimatorListener {
    return object : Animator.AnimatorListener {
        override fun onAnimationCancel(animator: Animator) {
            if (openAnim.hideAnim == null) {
                return
            }
            openAnim.hideAnim = null
            closeReader(readListener)
        }

        override fun onAnimationEnd(animator: Animator) {
            if (openAnim.hideAnim == null) {
                return
            }
            MainApp.postToMain(ctx, Runnable { closeReaderNow() })
        }

        override fun onAnimationRepeat(animator: Animator) {
        }

        override fun onAnimationStart(animator: Animator) {
        }
    }
}

internal fun DialogViewRead.pageScrollBarListener(): MyScrollBar.ScrollBarListener {
    return object : MyScrollBar.ScrollBarListener {
        override fun scrollTo(position: Int) {
            val page = this@pageScrollBarListener.page ?: return
            page.scrollTo(0, position)
        }

        override fun scrollPos(): Int {
            val page = this@pageScrollBarListener.page ?: return 0
            return page.scrollTop
        }

        override fun onDragEnd() {
        }

        override fun scrollRange(): Int {
            val page = this@pageScrollBarListener.page ?: return 0
            return page.scrollRange
        }

        override fun scrollExtent(): Int {
            val page = this@pageScrollBarListener.page ?: return 0
            return page.scrollExtent
        }
    }
}

internal fun DialogViewRead.dismissSaveMenuStep(): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            dismissSaveMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            if (id != 0) {
                if (translation.autoTrans && !translation.transDone) {
                    translatePage(true)
                    return true
                }
                showCoverProgress()
                runInBackground(hideCoverProgressTask())
                return true
            }
            if (activity == null || hasDialog()) {
                return true
            }
            (this@dismissSaveMenuStep.printDialog)?.let { dialogPrintPage ->
                dialogPrintPage.dismiss()
                this@dismissSaveMenuStep.printDialog = null
            }
            val printDialog = DialogPrintPage(
                activity,
                pageTitle,
                null,
                PrintPathChange()
            )
            this@dismissSaveMenuStep.printDialog = printDialog
            printDialog.setOnDismissListener(PrintDialogDismiss())
            return true
        }
    }
}

internal fun DialogViewRead.dismissMoreMenuStep(): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            dismissMoreMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            val dialogViewRead = this@dismissMoreMenuStep
            if (id != 0) {
                if (id == 1) {
                    if (dialogViewRead.activity != null && !dialogViewRead.hasDialog()) {
                        dialogViewRead.ttsDialog?.let { dialogSetTts ->
                            dialogSetTts.dismiss()
                            dialogViewRead.ttsDialog = null
                        }
                        if (dialogViewRead.aloud.state == SpeechState.SPEAKING) {
                            dialogViewRead.pauseTts(true)
                        }
                        val ttsDialog = DialogSetTts(dialogViewRead.activity)
                        dialogViewRead.ttsDialog = ttsDialog
                        ttsDialog.setOnDismissListener(dialogViewRead.TtsDialogDismiss())
                        return true
                    }
                } else {
                    if (id == 2) {
                        if (ZtriSettings.readAccent.value) {
                            dialogViewRead.clearSelection()
                        }
                        val accent = !ZtriSettings.readAccent.value
                        ZtriSettings.edit(dialogViewRead.ctx) { set(ZtriSettings.readAccent, accent) }
                        return true
                    }
                    if (id == 3) {
                        val autoSpeak = !ReadSettings.autoSpeak.value
                        ReadSettings.edit(dialogViewRead.ctx) { set(ReadSettings.autoSpeak, autoSpeak) }
                        if (ReadSettings.autoSpeak.value && ReadSettings.guideTts.value && dialogViewRead.activity != null && !dialogViewRead.hasDialog()) {
                            dialogViewRead.confirmDialog?.let { dialogConfirm ->
                                dialogConfirm.dismiss()
                                dialogViewRead.confirmDialog = null
                            }
                            val confirmDialog = DialogConfirm(
                                dialogViewRead.activity,
                                AppR.string.auto_speak,
                                AppR.string.auto_speak_guide,
                                dialogViewRead.confirmResult()
                            )
                            dialogViewRead.confirmDialog = confirmDialog
                            confirmDialog.setOnDismissListener(dialogViewRead.ConfirmDialogDismiss())
                            return true
                        }
                    } else if (id == 4) {
                        val autoTrans = !ReadSettings.autoTrans.value
                        ReadSettings.edit(dialogViewRead.ctx) { set(ReadSettings.autoTrans, autoTrans) }
                        if (ReadSettings.autoTrans.value) {
                            dialogViewRead.setTransJs(true)
                            return true
                        }
                    }
                }
            } else if (dialogViewRead.activity != null) {
                val intent = Intent(dialogViewRead.ctx, ch.opumlabs.opumbrowser.ui.settings.FontSettingsActivity::class.java)
                intent.putExtra("EXTRA_PAGE", true)
                dialogViewRead.activity?.startActivity(intent)
                return true
            }
            return true
        }
    }
}

internal fun DialogViewRead.articleLoadListener(): WebReadListener {
    fun openInNewTabNow() {
        readListener?.openInNewTab(pageUrl)
    }
    return object : WebReadListener {
        override fun onFailed() {
            hideCoverProgress()
        }

        override fun onArticle(pageUrl: String?, pageTitle: String?, html: String?, readItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?>?) {
            this@articleLoadListener.pageTitle = pageTitle
            paragraphList = readItems
            if (!readFromHtml) {
                hideCoverProgress()
            }
            setWebHtml(html)
            if (htmlLoading) {
                startAutoTrans()
            }
        }

        override fun onEmpty() {
            urlOverridden = true
        }

        override fun onImageUrl(imageUrl: String?) {
            newsImage = imageUrl
            if (!readFromHtml) {
                return
            }
            if (!imageUrl.isNullOrEmpty()) {
                val news = DataNews.instance(ctx)
                val items = news.items
                if (items != null && newsIndex in items.indices) {
                    (items[newsIndex])?.let { item ->
                        item.imageUrl = imageUrl
                        news.loadedAt = System.currentTimeMillis()
                    }
                }
            }
            uiHandler?.post { openInNewTabNow() }
        }
    }
}

internal fun DialogViewRead.savePageListener(): DownPageListener {
    return object : DownPageListener {
        override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
            if (miniWin.miniMode) return
            val handler = uiHandler ?: return
            handler.post(SavedSourceStep(path))
        }
    }
}

internal fun DialogViewRead.confirmResult(): DialogConfListener {
    return object : DialogConfListener {
        override fun onResult(confirmed: Boolean) {
            val dialogViewRead = this@confirmResult
            if (confirmed) {
                ReadSettings.edit(dialogViewRead.ctx) { set(ReadSettings.guideTts, false) }
            }
            val dialogConfirm = dialogViewRead.confirmDialog ?: return
            dialogConfirm.dismiss()
            dialogViewRead.confirmDialog = null
        }
    }
}

internal fun DialogViewRead.unlockClickTask(): Runnable {
    return Runnable {
        clickLocked = false
    }
}

internal fun DialogViewRead.pageListener(): WebViewListener {
    return object : WebViewListener {
        override fun onCrashAction(action: Int) {
        }

        override fun openAdvanced() {
        }

        override fun onProgress(progress: Int) {
            val view = customView
            var offset = 0
            view?.setVisibility(if (progress > 0) View.VISIBLE else View.GONE)
            val scrollBase = this@pageListener.scrollBase
            val fullView = this@pageListener.fullView
            val height = if (fullView != null && fullView.visibility == View.VISIBLE) fullView.height else 0
            if (fullView != null && fullView.visibility == View.VISIBLE && height != 0) {
                val scrollShift = (progress - scrollBase) + this@pageListener.scrollShift
                this@pageListener.scrollShift = scrollShift
                if (scrollShift > height) {
                    this@pageListener.scrollShift = height
                    offset = height
                } else if (scrollShift < 0) {
                    this@pageListener.scrollShift = 0
                } else {
                    offset = scrollShift
                }
                fullView.setAlpha(1.0f - offset.toFloat() / height)
                fullView.translationY = this@pageListener.scrollShift.toFloat()
            }
            barsOnScroll(scrollBase, progress)
            this@pageListener.scrollBase = progress
            val runnable = scrollRunnable
            val scrollBar = this@pageListener.scrollBar
            if (scrollBar == null || scrollLocked) {
                return
            }
            scrollLocked = true
            scrollBar.removeCallbacks(runnable)
            scrollBar.post(runnable)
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

internal fun DialogViewRead.videoDownloadListener(): VideoFrameListener {
    return object : VideoFrameListener {
        override fun onDownload() {
        }
    }
}

internal fun DialogViewRead.dismissDialogs() {
    printDialog?.let { dialogPrintPage ->
        dialogPrintPage.dismiss()
        printDialog = null
    }
    saveSourceDialog?.let { dialogSaveSource ->
        dialogSaveSource.dismiss()
        saveSourceDialog = null
    }
    brightDialog?.let { dialogSeekBright ->
        dialogSeekBright.dismiss()
        brightDialog = null
    }
    textDialog?.let { dialogSeekText ->
        dialogSeekText.dismiss()
        textDialog = null
    }
    audioDialog?.let { dialogSeekAudio ->
        dialogSeekAudio.dismiss()
        audioDialog = null
    }
    ttsDialog?.let { dialogSetTts ->
        dialogSetTts.dismiss()
        ttsDialog = null
    }
    confirmDialog?.let { dialogConfirm ->
        dialogConfirm.dismiss()
        confirmDialog = null
    }
    translation.transDialog?.let { dialogViewTrans ->
        dialogViewTrans.dismiss()
        translation.transDialog = null
    }
    dismissTransSheet()
    val dialogTransLang = translation.transLangDialog ?: return
    dialogTransLang.dismiss()
    translation.transLangDialog = null
}

internal fun DialogViewRead.dismissMoreMenu() {
    moreMenu = null
    this.morePopup?.let { morePopup ->
        activity?.popupMenu = null
        morePopup.dismissNow()
        this.morePopup = null
    }
    speakBar?.setAutoHide(true)
}

internal fun DialogViewRead.dismissSaveMenu() {
    saveMenu = null
    this.savePopup?.let { savePopup ->
        activity?.popupMenu = null
        savePopup.dismissNow()
        this.savePopup = null
    }
    speakBar?.setAutoHide(true)
}

internal fun DialogViewRead.pickMenu(more: Boolean, id: Int) {
    if (more) {
        dismissMoreMenu()
        when (id) {
            5 -> togglePictures()
            6 -> toggleReadLater()
            else -> dismissMoreMenuStep().onItem(null, id)
        }
    } else {
        dismissSaveMenu()
        dismissSaveMenuStep().onItem(null, id)
    }
}

internal fun DialogViewRead.lockClick(): Boolean {
    if (clickLocked) {
        return true
    }
    clickLocked = true
    val handler = uiHandler ?: return false
    handler.post(unlockClickTask())
    return false
}

internal fun DialogViewRead.closeAll() {
    ch.opumlabs.opumbrowser.ui.state.ReaderState.on = false
    browserBars(true)
    dismissDialogs()
    dismissSaveMenu()
    dismissMoreMenu()
    finishActionMode()
    readListener?.applyColors(statusColor, naviColor, windowColor)
    openAnim.hideAnimValue = 1.0f
    openAnim.hideAnimPosted = false
    val hideAnim = ValueAnimator.ofFloat(1.0f, 0.0f)
    openAnim.hideAnim = hideAnim
    hideAnim.duration = 200L
    hideAnim.interpolator = android.view.animation.AccelerateInterpolator()
    hideAnim.addUpdateListener(HideAnimUpdate())
    hideAnim.addListener(closeReaderAnimListener())
    openAnim.showAnim?.let { showAnim ->
        showAnim.cancel()
        openAnim.showAnim = null
    }
    hideAnim.start()
}
