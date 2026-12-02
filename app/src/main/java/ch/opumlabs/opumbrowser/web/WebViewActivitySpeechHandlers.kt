package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.speech.tts.TextToSpeech.OnInitListener
import android.speech.tts.UtteranceProgressListener
import android.view.View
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
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import ch.opumlabs.opumbrowser.wview.WebTtsView
import java.lang.Exception

/*
 * The browser activity's speech callbacks and runnables (its former inner classes),
 * now top-level classes that get the activity as `wa`. Bodies unchanged except that activity members are reached
 * through `wa`.
 */

internal fun useTtsDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setUseTtsDialog?.let { dialogSetUseTts ->
            dialogSetUseTts.dismiss()
            webViewActivity.dialogsState.setUseTtsDialog = null
        }
    }
}

internal fun ttsShutdown(webViewActivity: WebViewActivity) {
    webViewActivity.speech.shutdown()
    webViewActivity.speechState.pageSpeechBlocked = false
}

internal fun ttsStop(webViewActivity: WebViewActivity) {
    webViewActivity.speech.stop()
    webViewActivity.speechState.pageSpeechBlocked = false
}

internal fun showTtsPanel(webViewActivity: WebViewActivity): Runnable {
    fun ttsButtonListener(): FltViewListener {
        return object : FltViewListener {
            override fun onTap(view: View?, button: Int) {
                webViewActivity.stopTts()
            }

            override fun onGone() {
                webViewActivity.hideMoveHint()
            }

            override fun onLongPress(view: View?) {
                webViewActivity.showMoveHint(view)
            }
        }
    }
    return Runnable {
        if (webViewActivity.speechState.ttsButton != null || webViewActivity.pageState.webBody == null) {
            return@Runnable
        }
        try {
            val webTtsView = WebTtsView(webViewActivity.appContext ?: throw IllegalStateException("no context"))
            webViewActivity.speechState.ttsButton = webTtsView
            webTtsView.refreshColors()
            webViewActivity.speechState.ttsButton?.setVisibility(View.GONE)
            webViewActivity.speechState.ttsButton?.setTtsListener(ttsButtonListener())
            val webBody = webViewActivity.pageState.webBody
            val ttsButton = webViewActivity.speechState.ttsButton
            val width = MainApp.dp48
            webViewActivity.floatingState.overlays?.addView(ttsButton, width, width)
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivitySpeechHandlers.onLongPress", e)
        }
    }
}

internal fun removeTtsPanel(webViewActivity: WebViewActivity) {
    val webTtsView = webViewActivity.speechState.ttsButton ?: return
    webTtsView.release()
    webViewActivity.pageState.webBody?.let { webBody ->
        webViewActivity.floatingState.overlays?.removeView(webViewActivity.speechState.ttsButton)
    }
    webViewActivity.speechState.ttsButton = null
}

internal fun updateTtsPanel(webViewActivity: WebViewActivity, isShown: Boolean, animate: Boolean): Runnable {
    return Runnable {
        val webTtsView = webViewActivity.speechState.ttsButton
        if (webTtsView == null || webViewActivity.pageState.webBody == null) {
            return@Runnable
        }
        if (isShown) {
            webTtsView.appear(animate)
        } else {
            webTtsView.fadeAway()
        }
    }
}

class TtsProgressListener(val wa: WebViewActivity) : UtteranceProgressListener() {
    override fun onDone(utteranceId: String?) {
        ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId)
        wa.updateTtsPanel(false, false)
    }

    override fun onStop(utteranceId: String?, interrupted: Boolean) {
        ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId)
    }

    @Deprecated("Deprecated in Java")
    override fun onError(utteranceId: String?) {
        ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId)
        wa.mainHandler?.post { wa.ttsFailed() }
    }

    override fun onError(utteranceId: String?, errorCode: Int) {
        @Suppress("DEPRECATION") onError(utteranceId)
    }

    override fun onStart(utteranceId: String?) {
        ch.opumlabs.opumbrowser.main.SpeechGuard.started(utteranceId)
        val webViewActivity = wa
        if (webViewActivity.speechState.ttsSpeaking && !webViewActivity.isPaused && webViewActivity.videoFrame == null) {
            webViewActivity.updateTtsPanel(true, false)
        } else {
            webViewActivity.stopTts()
        }
    }
}

internal fun ttsInitListener(webViewActivity: WebViewActivity): OnInitListener {
    return object : OnInitListener {
        override fun onInit(status: Int) {
            if (status == -1) {
                webViewActivity.shutdownTts()
            }
        }
    }
}
