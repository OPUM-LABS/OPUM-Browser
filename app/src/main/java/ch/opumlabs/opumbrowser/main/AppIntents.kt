package ch.opumlabs.opumbrowser.main

import android.app.Activity
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.provider.MediaStore
import android.webkit.WebView
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.lock.FingerActivity
import ch.opumlabs.opumbrowser.lock.PassActivity
import ch.opumlabs.opumbrowser.lock.PatternActivity
import ch.opumlabs.opumbrowser.lock.PinActivity
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.NotificationsTask
import ch.opumlabs.opumbrowser.main.MainUtil.OutOfMemoryToastTask
import ch.opumlabs.opumbrowser.main.MainUtil.SetActivityOrientationTask
import ch.opumlabs.opumbrowser.main.MainUtil.cancelNotifications
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.getContent
import ch.opumlabs.opumbrowser.main.StreamUtil.openHeadConnection
import ch.opumlabs.opumbrowser.main.UrlHeaders.cookieFor
import ch.opumlabs.opumbrowser.main.UrlExtract.googleRedirectTarget
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.UrlUtil.mimeForUrl
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.main.WebData.initUserAgent
import ch.opumlabs.opumbrowser.main.WebData.userAgentPref
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.store.ImageSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.HashMap
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.arrayOf
import kotlin.plus
import kotlin.times
import okhttp3.Headers.Companion.toHeaders
import okhttp3.OkHttpClient
import okhttp3.Request

object AppIntents {
    @JvmStatic
    fun requestCamera(activity: Activity?, requestCode: Int): Boolean {
        if (activity == null || ContextCompat.checkSelfPermission(activity, "android.permission.CAMERA") == 0) {
            return false
        }
        ActivityCompat.requestPermissions(activity, arrayOf<String?>("android.permission.CAMERA"), requestCode)
        return true
    }

    @JvmStatic
    fun openCustomTab(activity: Activity?, packageName: String?, input: String?): Boolean {
        if (activity == null) {
            return false
        }
        var packageName = packageName
        try {
            if (packageName.isNullOrEmpty()) {
                packageName = "com.android.chrome"
            }
            val builder = CustomTabsIntent.Builder()
            builder.setStartAnimations(activity, R.anim.trans_in, R.anim.no_anim)
            // exit animation bundle, colour scheme, share state off, no share menu item, URL bar hiding
            builder.setExitAnimations(
                activity,
                R.anim.no_anim, R.anim.trans_out
            )
            builder.setColorScheme(
                if (AppState.darkWeb) CustomTabsIntent.COLOR_SCHEME_DARK else CustomTabsIntent.COLOR_SCHEME_LIGHT
            )

            builder.setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            builder.setUrlBarHidingEnabled(true)
            val customTabsIntent = builder.build()
            val intent = customTabsIntent.intent
            intent.setPackage(packageName)
            intent.data = Uri.parse(input)
            activity.startActivity(intent, customTabsIntent.startAnimationBundle)
            return true
        } catch (_: ActivityNotFoundException) {
            showToast(activity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            showToast(activity, R.string.not_supported)
            return false
        }
    }

    @JvmStatic
    fun pickTreeFolder(mainActivity: android.app.Activity?, input: String?): Boolean {
        if (mainActivity == null) {
            return false
        }
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            if (!input.isNullOrEmpty()) {
                intent.putExtra("android.provider.extra.INITIAL_URI", Uri.parse(input))
            }
            (mainActivity as? ActivityHost)?.launchExternalForResult(intent, RequestCode.SAVE_LOCATION)
            return true
        } catch (_: ActivityNotFoundException) {
            showToast(mainActivity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            showToast(mainActivity, R.string.not_supported)
            return false
        }
    }

    @JvmStatic
    fun openWithChooser(
        mainActivity: android.app.Activity?,
        dir: String?,
        dname: String?,
        url: String?,
        pageUrl: String?,
        name: String?,
        mime: String?
    ): Boolean {
        var mime = mime
        if (!dir.isNullOrEmpty() && dir.startsWith("isCustomTab:")) {
            return openCustomTab(mainActivity, dir.substring(12), url)
        }
        if (mime.isNullOrEmpty()) {
            mime = "*/*"
        }
        if (openWithComponent(mainActivity, dir, dname, url, pageUrl, name, mime)) {
            return true
        }
        return openWithComponent(mainActivity, dir, dname, url, pageUrl, name, null)
    }

    @JvmStatic
    fun openWithComponent(
        mainActivity: android.app.Activity?,
        dir: String?,
        dname: String?,
        input: String?,
        pageUrl: String?,
        name: String?,
        mime: String?
    ): Boolean {
        var input = input
        var pageUrl = pageUrl
        val cookies: String?
        val referer: String?
        if (mainActivity == null || input.isNullOrEmpty()) {
            return false
        }
        try {
            val intent = Intent()
            if (dname == null) {
                return false
            }
            if (dir == null) {
                return false
            }
            intent.component = ComponentName(dir, dname)
            if (mime.isNullOrEmpty()) {
                intent.data = Uri.parse(input)
            } else {
                intent.setDataAndType(Uri.parse(input), mime)
            }
            if (dir.startsWith("idm")) {
                if (isGoogleSearch(pageUrl)) {
                    referer = null
                    cookies = null
                } else {
                    if (UrlSites.isGoogleUserContent(input)) {
                        pageUrl = input
                    }
                    val cookie = cookieFor(mainActivity, pageUrl)
                    if (!pageUrl.isNullOrEmpty()) {
                        input = pageUrl
                    }
                    cookies = cookie
                    referer = input
                }
                if (!name.isNullOrEmpty()) {
                    intent.putExtra("extra_filename", name)
                }
                intent.putExtra("extra_useragent", userAgentPref())
                if (!referer.isNullOrEmpty()) {
                    intent.putExtra("extra_referer", referer)
                }
                if (!cookies.isNullOrEmpty()) {
                    intent.putExtra("extra_cookies", cookies)
                }
            }
            mainActivity.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            if (!mime.isNullOrEmpty()) {
                return false
            }
            showToast(mainActivity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            if (!mime.isNullOrEmpty()) {
                return false
            }
            showToast(mainActivity, R.string.not_supported)
            return false
        }
    }

    @JvmStatic
    fun imageViewerDualPage(mainActivity: MainActivity?): Boolean {
        mainActivity?.isLandscapeScreen()
        return ImageSettings.splitPort.value
    }

    @JvmStatic
    fun openInExternalApp(activity: Activity?, url: String?): Boolean {
        var resolveInfoResolveActivity: ResolveInfo?
        if (activity == null) {
            return false
        }
        val redirectTarget = googleRedirectTarget(url)
        if (redirectTarget.isNullOrEmpty()) {
            return false
        }
        val sdkInt = Build.VERSION.SDK_INT
        if (sdkInt >= 30) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(redirectTarget))
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.flags = Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER or Intent.FLAG_ACTIVITY_NEW_TASK
                startInAppActivity(activity, intent)
                return true
            } catch (_: Exception) {
                return false
            }
        }
        if (!redirectTarget.isNullOrEmpty()) {
            try {
                val uri = Intent.parseUri(redirectTarget, Intent.URI_INTENT_SCHEME)
                activity.packageManager?.let { packageManager ->
                    var listQueryIntentActivities: MutableList<ResolveInfo?>? = null
                    try {
                        resolveInfoResolveActivity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.resolveActivity(
                            uri,
                            PackageManager.ResolveInfoFlags.of(0L)
                        ) else packageManager.resolveActivity(uri, 0)
                    } catch (_: Exception) {
                        resolveInfoResolveActivity = null
                    }
                    if (resolveInfoResolveActivity == null) {
                        return false
                    }
                    val packageName = resolveInfoResolveActivity.activityInfo.packageName
                    if (!packageName.isNullOrEmpty() && (packageName == "android" || packageName == "ch.opumlabs.opumbrowser" || packageName.contains(
                            "chrome"
                        ))
                    ) {
                        return false
                    }
                    uri.addCategory(Intent.CATEGORY_BROWSABLE)
                    uri.component = null
                    uri.selector = null
                    try {
                        listQueryIntentActivities =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.queryIntentActivities(
                                uri,
                                PackageManager.ResolveInfoFlags.of(PackageManager.GET_RESOLVED_FILTER.toLong())
                            ) else packageManager.queryIntentActivities(uri, PackageManager.GET_RESOLVED_FILTER)
                    } catch (e: Exception) {
                        AppLog.skipped("AppIntents.openInExternalApp", e)
                    }
                    if (listQueryIntentActivities.isNullOrEmpty()) {
                        return false
                    }
                    val it = listQueryIntentActivities.iterator()
                    while (it.hasNext()) {
                        val intentFilter = it.next()?.filter
                        if (intentFilter != null && (intentFilter.countDataAuthorities() != 0 || intentFilter.countDataPaths() != 0)) {
                            return activity.startActivityIfNeeded(uri, -1)
                        }
                    }
                    return false
                }
            } catch (_: Exception) {
                return false
            }
        }
        return false
    }

    @JvmStatic
    fun pickContent(mainActivity: android.app.Activity?, type: Int, multiple: Boolean, requestCode: Int): Boolean {
        var mimeType: String?
        if (mainActivity == null) {
            return false
        }
        if (type == 4) {
            mimeType = "image/*"
        } else if (type == 5) {
            mimeType = "video/*"
        } else if (type == 6) {
            mimeType = "audio/*"
        } else {
            mimeType = if (type == 7) "text/*" else null
        }
        if (mimeType.isNullOrEmpty()) {
            mimeType = "*/*"
        }
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            intent.addCategory(Intent.CATEGORY_OPENABLE)
            intent.type = mimeType
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            (mainActivity as? ActivityHost)?.launchExternalForResult(intent, requestCode)
            return true
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun pickImages(requestCode: Int, mainActivity: android.app.Activity?, multiple: Boolean): Boolean {
        if (mainActivity == null) {
            return false
        }
        try {
            val intent =
                Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            (mainActivity as? ActivityHost)?.launchExternalForResult(intent, requestCode)
            return true
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun quickViewPdf(activity: Activity?, input: String?): Boolean {
        try {
            val intent = Intent(Intent.ACTION_QUICK_VIEW)
            intent.setDataAndType(Uri.parse(input), "application/pdf")
            if (activity == null) {
                return false
            }
            activity.startActivity(intent)
            return true
        } catch (_: Exception) {
            showToast(activity, R.string.not_support_device)
            return false
        }
    }

    @JvmStatic
    fun openPermissionScreen(activity: Activity?, permission: AppPermission): Boolean {
        if (activity == null) {
            return false
        }
        val intent = Intent(activity, MainPermission::class.java)
        intent.putExtra(AppPermission.EXTRA, permission.name)
        activity.startActivity(intent)
        return true
    }

    @JvmStatic
    fun requestStoragePermission(mainActivity: android.app.Activity?, requestCode: Int) {
        if (getContent(mainActivity, 4, false, requestCode) || pickImages(requestCode, mainActivity, false) || pickContent(
                mainActivity,
                4,
                false,
                requestCode
            )
        ) {
            return
        }
        showToast(mainActivity, R.string.apps_none)
    }

    @JvmStatic
    fun openVideoWithApp(mainActivity: android.app.Activity, packageName: String, className: String, input: String?, mode: Int): Boolean {
        val intent: Intent?
        if (input.isNullOrEmpty()) {
            return false
        }
        try {
            if (mode == 1) {
                intent = Intent(Intent.ACTION_VIEW)
                intent.setPackage(packageName)
                intent.setDataAndTypeAndNormalize(Uri.parse(input), "video/*")
            } else if (mode == 2) {
                intent = Intent(Intent.ACTION_VIEW)
                intent.setPackage(packageName)
                intent.setDataAndNormalize(Uri.parse(input))
            } else if (mode == 3) {
                val typedIntent = Intent()
                typedIntent.component = ComponentName(packageName, className)
                typedIntent.setDataAndType(Uri.parse(input), "video/*")
                intent = typedIntent
            } else {
                val plainIntent = Intent()
                plainIntent.component = ComponentName(packageName, className)
                plainIntent.data = Uri.parse(input)
                intent = plainIntent
            }
            mainActivity.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            if (mode != 0) {
                return false
            }
            showToast(mainActivity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            if (mode != 0) {
                return false
            }
            showToast(mainActivity, R.string.not_supported)
            return false
        }
    }

    @JvmStatic
    fun openPlayStore(activity: Activity?, input: String?): Boolean {
        if (activity == null || input.isNullOrEmpty()) {
            return false
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = Uri.parse("https://play.google.com/store/apps/details?id=" + input)
            intent.setPackage("com.android.vending")
            activity.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            showToast(activity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            showToast(activity, R.string.not_supported)
            return false
        }
    }

    /** The released app's id: qa and debug builds rate and recommend the store listing, not their own id. */
    const val RELEASE_ID = "ch.opumlabs.opumbrowser"

    /** OPUM's Play Store page, to rate it (Settings > About, the rate tip). */
    @JvmStatic
    fun rateApp(activity: Activity?): Boolean = openPlayStore(activity, RELEASE_ID)

    /** Shares OPUM's store link (Settings > About "Recommend to a friend", the rate tip). */
    @JvmStatic
    fun shareApp(activity: Activity?): Boolean =
        FileNames.shareText(activity, "https://play.google.com/store/apps/details?id=$RELEASE_ID", activity?.getString(R.string.app_name))

    /**
     * The Play Store installed this copy: only then the rate tip offers "Rate" (copies from F-Droid or elsewhere have
     * no rating there, and the store app may be missing).
     */
    @JvmStatic
    fun installedFromPlay(context: Context): Boolean = try {
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName == "com.android.vending"
    } catch (_: Exception) {
        false
    }

    @JvmStatic
    fun fileProviderUri(context: Context?, path: String?): Uri? {
        if (path.isNullOrEmpty() || context == null) {
            return null
        }
        try {
            return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", File(path))
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun imageViewerIntent(context: Context?): Intent {
        return Intent(context, ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity::class.java)
    }

    /** True when [permission] is not granted. */
    @JvmStatic
    fun lacksPermission(context: Context?, permission: AppPermission): Boolean {
        if (context == null) {
            return false
        }
        fun denied(name: String) = ContextCompat.checkSelfPermission(context, name) != PackageManager.PERMISSION_GRANTED
        return when (permission) {
            AppPermission.CAMERA -> denied("android.permission.CAMERA")
            AppPermission.MICROPHONE -> denied("android.permission.RECORD_AUDIO")
            AppPermission.LOCATION -> denied("android.permission.ACCESS_FINE_LOCATION")
            AppPermission.NOTIFICATIONS -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && denied("android.permission.POST_NOTIFICATIONS")
            AppPermission.APP_INSTALLS -> !context.packageManager.canRequestPackageInstalls()
            AppPermission.PICTURE_IN_PICTURE -> {
                val appOpsManager = context.getSystemService(AppOpsManager::class.java) ?: return false
                @Suppress("DEPRECATION") // the op check every supported Android version answers the same way
                val mode = appOpsManager.unsafeCheckOpNoThrow("android:picture_in_picture", Process.myUid(), context.packageName)
                mode != AppOpsManager.MODE_ALLOWED
            }
        }
    }

    @JvmStatic
    fun shareFile(type: Int, activity: Activity?, input: String?, name: String?, mimeType: String?): Boolean {
        var mimeType = mimeType
        val mime: String?
        if (activity == null) {
            return false
        }
        if (input.isNullOrEmpty()) {
            showToast(activity, R.string.invalid_path)
            return false
        }
        val isContent = MainUri.isContentUri(input)
        if (mimeType.isNullOrEmpty()) {
            if (type == 4) {
                mimeType = "image/*"
            } else if (type == 5) {
                mimeType = "video/*"
            } else if (type == 6) {
                mimeType = "audio/*"
            } else if (type == 7) {
                mimeType = "text/*"
            } else {
                if (isContent) {
                    mime = mimeForUrl(if (name.isNullOrEmpty()) MainUri.treeDisplayPath(activity, input) else name)
                } else {
                    mime = mimeForUrl(input)
                }
                mimeType = mime
                if (mimeType.isNullOrEmpty()) {
                    mimeType = "*/*"
                }
            }
        }
        try {
            val uri = if (isContent) Uri.parse(input) else fileProviderUri(activity, input)
            val intent = Intent(Intent.ACTION_SEND)
            intent.setDataAndType(uri, mimeType)
            intent.putExtra(Intent.EXTRA_STREAM, uri)
            if (!name.isNullOrEmpty()) {
                intent.putExtra(Intent.EXTRA_TITLE, name)
                intent.putExtra(Intent.EXTRA_SUBJECT, name)
            }
            intent.putExtra("EXTRA_IN_APP", true)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.share)))
            return true
        } catch (_: ActivityNotFoundException) {
            showToast(activity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            showToast(activity, R.string.invalid_path)
            return false
        }
    }

    @JvmStatic
    fun openWithCookies(context: Context?, url: String?, pageUrl: String?, map: Map<String, String>?): InputStream? {
        if (url.isNullOrEmpty() || map == null) {
            return null
        }
        try {
            // a copy: the caller's map (a WebView request's headers) is not changed
            val headers = HashMap(map)
            val cookie = cookieFor(context, pageUrl)
            if (!cookie.isNullOrEmpty()) {
                headers.put("Cookie", cookie)
            }
            val builder = Request.Builder()
            builder.url(url)
            builder.headers(headers.toHeaders())
            val responseBody =
                OkHttpClient().newCall(builder.build()).execute().body
            return responseBody.byteStream()
            return null
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun addShortcut(context: Context?, webNestView: WebNestView?, paused: Boolean, playing: Boolean) {
        if (context == null || webNestView == null) {
            return
        }
        Background.run(
            context,
            NotificationsTask(context, webNestView.title, playing, paused, webNestView.favicon)
        )
    }

    @JvmStatic
    fun restartActivity(context: Context?, path: String?, onStartPage: Boolean) {
        val restartIntent: Intent
        if (context == null || MainApp.restarting) {
            return
        }
        MainApp.restarting = true
        cancelNotifications(context, true, true)
        try {
            if (isDarkPage(onStartPage)) {
                restartIntent =
                    Intent(context, MainSwitchBlack::class.java)
                restartIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
            } else {
                restartIntent = Intent.makeRestartActivityTask(
                    context.packageManager
                        .getLaunchIntentForPackage(context.packageName)?.component
                        ?: throw IllegalStateException("no launch intent")
                )
            }
            if (!path.isNullOrEmpty()) {
                restartIntent.putExtra("EXTRA_PATH", path)
                if (TtsSettings.appKeypad.value && path == "short_new_tab") {
                    restartIntent.putExtra("EXTRA_KEYPAD", true)
                }
            }
            context.startActivity(restartIntent)
            if (context is Activity) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    context.overrideActivityTransition(
                        Activity.OVERRIDE_TRANSITION_OPEN,
                        R.anim.slide_in_left,
                        R.anim.slide_out_left
                    )
                } else {
                    // before Android 14
                    @Suppress("DEPRECATION")
                    context.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_left)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("AppIntents.restartActivity", e)
        }
        if (AppState.exiting) {
            return
        }
        AppState.exiting = true
        try {
            System.exit(0)
        } catch (e: Exception) {
            AppLog.skipped("AppIntents.restartActivity", e)
        }
    }

    @JvmStatic
    fun restartTask(activity: Activity?, path: String?, onStartPage: Boolean) {
        if (MainConst.isApi28) {
            AppIntents.restartActivity(activity, path, onStartPage)
            return
        }
        if (activity != null) {
            cancelNotifications(activity, true, false)
            try {
                activity.finishAffinity()
                val intent = browserIntent(activity)
                if (!path.isNullOrEmpty()) {
                    intent.putExtra("EXTRA_PATH", path)
                }
                activity.startActivity(intent)
            } catch (e: Exception) {
                AppLog.skipped("AppIntents.restartTask", e)
            }
        }
    }

    @JvmStatic
    fun openWithApp(activity: Activity?, path: String?, mime: String?, multiple: Boolean, chooser: Boolean): Boolean {
        var mime = mime
        if (activity != null && !path.isNullOrEmpty()) {
            if (mime.isNullOrEmpty()) {
                mime = mimeForUrl(MainUri.treeDisplayPath(activity, path))
                if (mime.isNullOrEmpty()) {
                    if (multiple) {
                        mime = "*/*"
                    }
                }
            }
            if (mime == "application/vnd.android.package-archive" && lacksPermission(activity, AppPermission.APP_INSTALLS)) {
                val intent = Intent(activity, MainPermission::class.java)
                intent.putExtra(AppPermission.EXTRA, AppPermission.APP_INSTALLS.name)
                intent.putExtra("EXTRA_PATH", path)
                intent.putExtra("EXTRA_EXT", chooser)
                activity.startActivity(intent)
                return true
            }
            return openFileWith(activity, path, mime, multiple, chooser)
        }
        return false
    }

    @JvmStatic
    fun lockIntent(context: Context?, type: Int): Intent {
        if (type == 2) {
            return Intent(context, PinActivity::class.java)
        }
        if (type == 3) {
            return Intent(context, PassActivity::class.java)
        }
        return if (type == 4) Intent(context, FingerActivity::class.java) else Intent(
            context,
            PatternActivity::class.java
        )
    }

    @JvmStatic
    fun openBrowserConnection(context: Context?, source: String?): HttpURLConnection? {
        initUserAgent(context)
        val defaultUserAgent: String? = MainApp.defaultUserAgent
        return openHeadConnection(
            context,
            source,
            null,
            0,
            0,
            false,
            if (!defaultUserAgent.isNullOrEmpty()) defaultUserAgent.replace(
                "; wv",
                ""
            ) else "Mozilla/5.0 (Linux; Android 14; SM-S24 Build/PQ3A.190801.002) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36",
            false
        )
    }

    @JvmStatic
    fun browserIntent(context: Context?): Intent {
        return Intent(context, WebViewActivity::class.java)
    }

    @JvmStatic
    fun showPermissionNote(activity: Activity?, requestCode: Int) {
        if (activity == null) {
            return
        }
        Background.run(activity, SetActivityOrientationTask(activity, requestCode))
    }

    @JvmStatic
    fun keepUriPermission(context: Context?, uri: Uri?) {
        if (context != null) {
            try {
                if (uri != null) {
                    try {
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    } catch (_: SecurityException) {
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("AppIntents.keepUriPermission", e)
            }
        }
    }

    @JvmStatic
    fun openFileWith(activity: Activity?, input: String?, mime: String?, externalFlag: Boolean, externalOpen: Boolean): Boolean {
        if (activity == null || input.isNullOrEmpty()) {
            return false
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(Uri.parse(input), mime)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            // the app's own file may open in its own viewers when the user picks them (OutsideIntents)
            OutsideIntents.allowOwn(intent)
            if (externalOpen) {
                activity.startActivity(
                    Intent.createChooser(
                        intent,
                        activity.getString(R.string.open_with)
                    )
                )
                return true
            }
            activity.startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
            if (!externalFlag) {
                return false
            }
            showToast(activity, R.string.apps_none)
            return false
        } catch (_: Exception) {
            if (!externalFlag) {
                return false
            }
            showToast(activity, R.string.invalid_path)
            return false
        }
    }

    @JvmStatic
    fun openIntentUri(activity: Activity?, intentUri: String?): Boolean {
        if (activity != null && !intentUri.isNullOrEmpty()) {
            try {
                val uri = Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME) ?: return false
                try {
                    uri.addCategory(Intent.CATEGORY_BROWSABLE)
                    uri.component = null
                    uri.selector = null
                    uri.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startInAppActivity(activity, uri)
                    return true
                } catch (_: Exception) {
                    val packageName = uri.getPackage()
                    if (!packageName.isNullOrEmpty()) {
                        return openPlayStore(activity, packageName)
                    }
                    return false
                }
            } catch (e: Exception) {
                AppLog.skipped("AppIntents.openIntentUri", e)
            }
        }
        return false
    }

    @JvmStatic
    fun startInAppActivity(activity: Activity?, intent: Intent) {
        if (activity == null) {
            return
        }
        intent.putExtra("EXTRA_IN_APP", true)
        if (activity !is WebViewActivity) {
            activity.startActivity(intent)
            return
        }
        val webViewActivity = activity
        webViewActivity.miscState.launchingOwnActivity = true
        webViewActivity.startActivity(intent)
        webViewActivity.miscState.launchingOwnActivity = false
    }

    @JvmStatic
    fun restartLater(context: Context?) {
        if (context != null) {
            try {
                Handler(Looper.getMainLooper()).post(OutOfMemoryToastTask(context))
            } catch (e: Exception) {
                AppLog.skipped("AppIntents.restartLater", e)
            }
        }
    }
}
