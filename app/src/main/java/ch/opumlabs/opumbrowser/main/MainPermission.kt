package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle

class MainPermission : MainActivity() {
    var appContext: Context? = null
    var waitResume: Boolean = false
    var permission: AppPermission? = null
    var apkPath: String? = null
    var externalOpen: Boolean = false
    var granted: Boolean = false
    var paused: Boolean = false

    /** Opens the system screen for [permission]; only picture-in-picture and app installs come here. */
    private fun parse() {
        if (mainHandler == null) {
            return
        }
        val action = when (permission) {
            AppPermission.PICTURE_IN_PICTURE -> "android.settings.PICTURE_IN_PICTURE_SETTINGS"
            AppPermission.APP_INSTALLS -> "android.settings.MANAGE_UNKNOWN_APP_SOURCES"
            else -> null
        }
        var granted = false
        if (action != null) {
            try {
                val intent = Intent(action)
                intent.data = Uri.parse("package:$packageName")
                launchForResult(intent, if (permission == AppPermission.PICTURE_IN_PICTURE) RequestCode.PIP_SETTINGS else RequestCode.INSTALL_SETTINGS)
                granted = true
            } catch (e: Exception) {
                AppLog.skipped("MainPermission.parse", e)
            }
        }
        this.granted = granted
        if (granted) {
            ScreenUtil.applyScreenOrientation(this)
        } else {
            MainUtil.showToast(this, AppR.string.no_permission)
            finish()
        }
    }

    override fun onLauncherResult(requestCode: Int, resultCode: Int, intent: Intent?) {
        granted = false
        if (requestCode == RequestCode.PIP_SETTINGS) {
            if (AppIntents.lacksPermission(appContext, AppPermission.PICTURE_IN_PICTURE)) {
                return
            }
            MainUtil.showToast(this, AppR.string.permission_granted)
        } else {
            if (requestCode != RequestCode.INSTALL_SETTINGS || AppIntents.lacksPermission(appContext, AppPermission.APP_INSTALLS)) {
                return
            }
            if (apkPath.isNullOrEmpty()) {
                MainUtil.showToast(this, AppR.string.permission_granted)
            } else {
                paused = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ownBackHandling = true
        super.onCreate(savedInstanceState)
        appContext = getApplicationContext()
        waitResume = true
        permission = AppPermission.fromName(getIntent().getStringExtra(AppPermission.EXTRA))
        if (permission == AppPermission.APP_INSTALLS) {
            apkPath = getIntent().getStringExtra("EXTRA_PATH")
            externalOpen = getIntent().getBooleanExtra("EXTRA_EXT", false)
        }
        launchForResult(null, RequestCode.PIP_SETTINGS)
        launchForResult(null, RequestCode.INSTALL_SETTINGS)
        val handler = mainHandler ?: return
        handler.post { parse() }
    }

    override fun onDestroy() {
        super.onDestroy()
        appContext = null
        apkPath = null
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing()) {
            MainApp.lastToast = null
        }
        if (paused) {
            paused = false
            AppIntents.openFileWith(this, apkPath, "application/vnd.android.package-archive", false, externalOpen)
        }
    }

    override fun onResume() {
        super.onResume()
        if (waitResume) {
            waitResume = false
            return
        }
        if (!granted) {
            finish()
        }
        granted = false
    }
}
