package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.R as AppR
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import ch.opumlabs.opumbrowser.dialog.DialogOpenType

class MainLauncher : MainActivity() {
    var pendingIntent: Intent? = null
    var openTypeDialog: DialogOpenType? = null

    private fun handleIntentNow() {
        handleIntent()
    }

    private fun handleNewIntent() {
        handleIntent()
    }

    internal inner class OpenTypeDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            (this@MainLauncher.openTypeDialog)?.let { dialogOpenType ->
                dialogOpenType.dismiss()
                this@MainLauncher.openTypeDialog = null
            }
            finish()
        }
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)
        val dialogOpenType = openTypeDialog ?: return
        dialogOpenType.dismiss()
        openTypeDialog = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ownBackHandling = true
        super.onCreate(savedInstanceState)
        pendingIntent = getIntent()
        val handler = mainHandler ?: return
        handler.post { handleIntentNow() }
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingIntent = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingIntent = intent
        val handler = mainHandler ?: return
        handler.post { handleNewIntent() }
    }

    override fun onPause() {
        super.onPause()
        val dialogOpenType = openTypeDialog ?: return
        dialogOpenType.dismiss()
        openTypeDialog = null
    }

    fun handleIntent() {
        val intent = pendingIntent
        pendingIntent = null
        if (intent != null) {
            val stringExtra = intent.getStringExtra("EXTRA_NOTI")
            if (stringExtra.isNullOrEmpty()) {
                MainUtil.showToast(this, AppR.string.not_supported)
                finish()
                return
            }
            val type = intent.getStringExtra(Extras.MIME)
            val applicationContext = getApplicationContext()
            val mainApp: MainApp? = MainApp.from(applicationContext)
            if (!(if (mainApp == null) null else mainApp.pendingVideoUrl).isNullOrEmpty()) {
                try {
                    val playerIntent =
                        Intent(applicationContext, ch.opumlabs.opumbrowser.ui.viewer.VideoPlayerActivity::class.java)
                    playerIntent.putExtra("EXTRA_NOTI", stringExtra)
                    if (!type.isNullOrEmpty()) {
                        playerIntent.putExtra(Extras.MIME, type)
                    }
                    playerIntent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    startActivity(playerIntent)
                    finish()
                    return
                } catch (e: Exception) {
                    AppLog.skipped("MainLauncher.handleIntent", e)
                }
            }
            if (AppIntents.openWithApp(this, stringExtra, type, false, false)) {
                finish()
                return
            }
            val dialogOpenType = this.openTypeDialog
            if (dialogOpenType == null) {
                var theme = AppR.style.DialogExpandTheme
                if (isLandscapeScreen()) {
                    theme = 0
                }
                val openTypeDialog = DialogOpenType(this, theme, stringExtra, false)
                this.openTypeDialog = openTypeDialog
                openTypeDialog.setOnDismissListener(OpenTypeDialogDismiss())
            }
        }
    }

    companion object {
    }
}
