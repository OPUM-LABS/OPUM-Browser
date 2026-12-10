package ch.opumlabs.opumbrowser.ui.ssh

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * "Upload with SFTP" in other apps' share sheets (2026-12-07): the shared files go to SSH mode, which asks for the
 * server (an open session or a saved server) and then shows its folders to pick where they go. Only in the share sheet
 * while the SSH client is on ([follow]). Hands the files on with their read permission and closes.
 */
class SftpUploadShare : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: emptyList()
            else -> emptyList()
        }.filterNot { ch.opumlabs.opumbrowser.main.UrlUtil.isPrivateSource(this, it.toString()) } // not the app's own data
        if (uris.isEmpty() || !MainSettings.sshOn.value) {
            MainUtil.showToast(applicationContext, R.string.sftp_nothing_shared)
            finish()
            return
        }
        val clip = ClipData.newRawUri(null, uris[0]).apply { for (u in uris.drop(1)) addItem(ClipData.Item(u)) }
        startActivity(
            Intent(this, SshActivity::class.java)
                .setAction(SshActivity.ACTION_UPLOAD)
                .putParcelableArrayListExtra(SshActivity.EXTRA_UPLOADS, ArrayList(uris))
                .also { it.clipData = clip }
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    companion object {
        @Volatile private var following = false

        /** Keeps the share target in the share sheet exactly while the SSH client is on (from the settings' load on). */
        fun follow(context: Context) {
            if (following) return
            following = true
            val app = context.applicationContext
            MainScope().launch { MainSettings.sshOn.flow.collect { set(app, it) } }
        }

        private fun set(context: Context, on: Boolean) {
            try {
                val pm = context.packageManager
                val name = ComponentName(context, SftpUploadShare::class.java)
                val want = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                if (pm.getComponentEnabledSetting(name) != want) pm.setComponentEnabledSetting(name, want, PackageManager.DONT_KILL_APP)
            } catch (e: Exception) {
                AppLog.skipped("SftpUploadShare.set", e)
            }
        }
    }
}
