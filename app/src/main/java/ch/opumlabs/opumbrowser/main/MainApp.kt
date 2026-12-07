package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.R

import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import ch.opumlabs.opumbrowser.data.DataAlbum
import ch.opumlabs.opumbrowser.data.DataCast
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.data.DataSearch
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookAlbum
import ch.opumlabs.opumbrowser.data.book.DataBookBlock
import ch.opumlabs.opumbrowser.data.book.DataBookCmp
import ch.opumlabs.opumbrowser.data.book.DataBookDown
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookHistory
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.data.book.DataBookOver
import ch.opumlabs.opumbrowser.data.book.DataBookPdf
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.data.book.DataBookSearch
import ch.opumlabs.opumbrowser.data.book.DataBookTmem
import ch.opumlabs.opumbrowser.data.book.DataBookTrans
import ch.opumlabs.opumbrowser.data.book.DataBookUser
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownBusyListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownListListener
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefEditor.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefFloat
import ch.opumlabs.opumbrowser.pref.PrefImage
import ch.opumlabs.opumbrowser.pref.PrefList
import ch.opumlabs.opumbrowser.pref.PrefMain
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefPdf
import ch.opumlabs.opumbrowser.pref.PrefRead
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.pref.PrefSub
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefTts
import ch.opumlabs.opumbrowser.pref.PrefVideo
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.PrefZone
import ch.opumlabs.opumbrowser.pref.PrefZtri
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.web.WebClean

import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainApp : Application() {
    /**
     * Debug builds only (2026-11-21, stability pass): StrictMode logs main-thread disk reads / writes and network use and
     * leaked cursors / closeables to logcat (tag `StrictMode`), so hitches can be found; it never crashes or shows
     * anything. Release and qa builds are not debuggable and skip this.
     */
    private fun strictModeInDebug() {
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
        )
        android.os.StrictMode.setVmPolicy(
            android.os.StrictMode.VmPolicy.Builder().detectLeakedSqlLiteObjects().detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects().penaltyLog().build(),
        )
    }

    var pendingDownList: ArrayList<ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem?>? = null
    var bookUser: DataBookUser? = null
    var downBusyListener: DownBusyListener? = null
    var downListListener: DownListListener? = null
    var mainHandler: Handler? = null
    var hostCache: LruCache<String, String>? = null
    var webDestroy: MainWebDestroy? = null
    var executorService: ExecutorService? = null
    var prefAlbum: PrefAlbum? = null
    var prefEditor: PrefEditor? = null
    var prefFloat: PrefFloat? = null
    var prefImage: PrefImage? = null
    var prefList: PrefList? = null
    var prefMain: PrefMain? = null
    var nextDownUrl: String? = null
    var prefPath: PrefPath? = null
    var nextDownName: String? = null
    var prefPdf: PrefPdf? = null
    var nextDownItem: UriItem? = null
    var prefRead: PrefRead? = null
    var nextDownMulti: Int = 0
    var prefSecret: PrefSecret? = null
    var nextDownList: ArrayList<ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem?>? = null
    var prefSub: PrefSub? = null
    var prefSync: PrefSync? = null
    var prefTts: PrefTts? = null
    var prefVideo: PrefVideo? = null
    var prefWeb: PrefWeb? = null
    var prefZone: PrefZone? = null
    var prefZtri: PrefZtri? = null
    var prefZtwo: PrefZtwo? = null
    var webTimersPaused: Boolean = false
    var dataAlbum: DataAlbum? = null
    var payState: Int = 0
    var dataCast: DataCast? = null
    var dataCmp: DataCmp? = null
    var dataNews: DataNews? = null
    var pendingVideoUrl: String? = null
    var dataPdf: DataPdf? = null
    var instaAppId: String? = null
    var dataSearch: DataSearch? = null
    var notificationCache: NotificationManager? = null
    var dataTrans: DataTrans? = null
    var clipboardCache: ClipboardManager? = null
    var dataUrl: DataUrl? = null
    var inputMethodCache: InputMethodManager? = null
    var bookAds: DataBookAds? = null
    var lifecycle: MyLifeCycle? = null
    var bookAlbum: DataBookAlbum? = null
    var startedActivities: Int = 0
    var bookBlock: DataBookBlock? = null
    var skipLockOnce: Boolean = false
    var bookCmp: DataBookCmp? = null
    var webCleanCache: WebClean? = null
    var bookDown: DataBookDown? = null
    var cookieCache: CookieManager? = null
    var bookFilter: DataBookFilter? = null
    var cookieAcceptState: Int = 0
    var bookHistory: DataBookHistory? = null
    var cookieFlushPending: Boolean = false
    var bookJava: DataBookJava? = null
    var downBinding: Boolean = false
    var bookLink: DataBookLink? = null
    var downService: MainDownSvc? = null
    var bookOver: DataBookOver? = null
    var downStarting: Boolean = false
    var bookPdf: DataBookPdf? = null
    var pendingActionId: Long = 0
    var pendingAction: Int = 0
    var bookPop: DataBookPop? = null
    var pendingDownUrl: String? = null
    var bookRecent: DataBookRecent? = null
    var pendingDownName: String? = null
    var bookSearch: DataBookSearch? = null
    var pendingDownItem: UriItem? = null
    var bookScript: DataBookScript? = null
    var pendingDownMulti: Int = 0
    var bookTmem: DataBookTmem? = null
    var pendingRefresh: Boolean = false
    var bookTrans: DataBookTrans? = null

    private fun initSystemServicesTask(): Runnable {
        fun initServices() {
            val applicationContext = this.applicationContext
            val dp600Px: Int = dp600
            initSystemServices(applicationContext, false)
        }
        return Runnable {
            val applicationContext = this.applicationContext
            val dp600Px: Int = dp600
            val localeListCompatH = AppCompatDelegate.getApplicationLocales()
            val locale =
                if (localeListCompatH.isEmpty()) null else localeListCompatH[0]
            AppState.appLocale = locale
            AppState.localeCache = locale
            currentLocale()
            ch.opumlabs.opumbrowser.glide.ImageCache.init(applicationContext)
            val cacheDir = applicationContext.cacheDir
            if (cacheDir == null || !cacheDir.exists() || cacheDir.length() == 0L) {
                ch.opumlabs.opumbrowser.glide.ImageCache.clearMemory()
            }
            loadMediaSettings(applicationContext)
            if (ColorUtil.isDarkMode()) {
                FileNames.backupDirPath(applicationContext, SyncSettings.secretMode.value, false)
            }
            if (initSystemServices(applicationContext, true)) {
                return@Runnable
            }
            try {
                Handler(Looper.getMainLooper()).post { initServices() }
            } catch (e: Exception) {
                AppLog.skipped("MainApp.initServices", e)
            }
        }
    }

    private fun scheduleTask() {
        val mainApp = this
        try {
            // Android 14+: a user-initiated transfer job keeps the engine alive (no daily limit, waits for the
            // network); else, or when Android refuses the job, the foreground service as before (2026-11-20)
            if (ch.opumlabs.opumbrowser.down.DownTransferJob.schedule(mainApp.applicationContext)) {
                return
            }
            val intent =
                Intent(mainApp.applicationContext, MainDownSvc::class.java)
            mainApp.startForegroundService(intent)
        } catch (_: Exception) {
            mainApp.downBinding = false
            mainApp.downService = null
            mainApp.downStarting = false
            mainApp.downListListener?.onDisconnected()
            Handler(Looper.getMainLooper()).post { mainApp.downFailToast() }
        }
    }

    private fun downFailToast() {
        MainUtil.showToast(getApplicationContext(), AppR.string.down_fail)
    }

    fun loadSaved() {
        val pendingRefresh = this.pendingRefresh
        this.pendingRefresh = false
        try {
            if (!downBinding) return
            val mainDownSvc = this.downService ?: return
            if (pendingRefresh) {
                mainDownSvc.loadSaved()
            }
            val pendingActionId = this.pendingActionId
            if (pendingActionId != 0L) {
                val pendingAction = this.pendingAction
                val downService: MainDownSvc? = if (downBinding) this.downService else null
                if (downBinding && downService != null && pendingActionId != 0L && pendingAction != 0) {
                    downService.handleAction(pendingAction, pendingActionId)
                }
                this.pendingActionId = 0L
                this.pendingAction = 0
            }
            val uriItem: UriItem? = if (!pendingDownUrl.isNullOrEmpty()) pendingDownItem else null
            if (!pendingDownUrl.isNullOrEmpty() && uriItem != null) {
                sendDownload(pendingDownUrl, pendingDownName, uriItem, pendingDownMulti)
                pendingDownUrl = null
                pendingDownName = null
                pendingDownItem = null
                pendingDownMulti = 0
            }
            this.pendingDownList?.let { pendingDownList ->
                sendDownloads(pendingDownList)
                this.pendingDownList = null
            }
            downStarting = false
            downListListener?.onConnected()
            val downService = this.downService ?: return
            if (downService.queue.hasItems || downService.merge.merging) return
            val handler = downService.uiHandler ?: return
            handler.post { downService.stopIfIdleNow() }
        } catch (e: Exception) {
            AppLog.skipped("MainApp.loadSaved", e)
        }
    }

    fun flush() {
        val dp600Px: Int = dp600
        try {
            val cookies: CookieManager? = cookieManager(applicationContext)
            cookies?.flush()
        } catch (e: Exception) {
            AppLog.skipped("MainApp.flush", e)
        } catch (_: NoSuchMethodError) {
        }
        cookieFlushPending = false
    }

    private fun cancelNotificationsTask() {
        MainUtil.cancelNotifications(getApplicationContext(), SyncSettings.secretMode.value, false)
    }

    private fun sendDownloadNow() {
        val nextDownUrl = this.nextDownUrl
        val nextDownName = this.nextDownName
        val uriItem = nextDownItem
        val nextDownMulti = this.nextDownMulti
        this.nextDownUrl = null
        this.nextDownName = null
        nextDownItem = null
        sendDownload(nextDownUrl, nextDownName, uriItem, nextDownMulti)
    }

    private fun sendDownloadsNow() {
        val nextDownList = this.nextDownList
        this.nextDownList = null
        sendDownloads(nextDownList)
    }

    inner class MyLifeCycle : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        }

        override fun onActivityDestroyed(activity: Activity) {
            if (this@MainApp.startedActivities == 0) {
                execute { cancelNotificationsTask() }
            }
        }

        override fun onActivityPaused(activity: Activity) {
        }

        override fun onActivityResumed(activity: Activity) {
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {
        }

        override fun onActivityStarted(activity: Activity) {
            val startedActivities = this@MainApp.startedActivities + 1
            this@MainApp.startedActivities = startedActivities
            if (startedActivities == 1 && !skipLockOnce && !SecretSettings.lockSkip.value && MainUtil.isLockEnabled()) {
                val intent = AppIntents.lockIntent(applicationContext, SecretSettings.lockType.value)
                intent.putExtra(Extras.KIND, LockComposeActivity.UNLOCK_OPEN)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
            skipLockOnce = false
            if (SecretSettings.lockSkip.value) {
                SecretSettings.editLocal { set(SecretSettings.lockSkip, false) }
                PrefSet.putBool(9, applicationContext, "mLockSkip", SecretSettings.lockSkip.value)
            }
        }

        override fun onActivityStopped(activity: Activity) {
            this@MainApp.startedActivities--
        }
    }

    fun execute(runnable: Runnable?) {
        val executorService = ensureExecutor() ?: return
        try {
            executorService.execute(runnable)
        } catch (e: Exception) {
            AppLog.skipped("MainApp.execute", e)
        }
    }

    fun startDownloads(nextDownList: ArrayList<ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem?>?) {
        if (downService != null) {
            this.nextDownList = nextDownList
            execute(Runnable { sendDownloadsNow() })
        } else {
            if (downStarting) {
                return
            }
            downStarting = true
            pendingDownList = nextDownList
            bindDownService()
        }
    }

    fun startDownload(nextDownUrl: String?, nextDownName: String?, uriItem: UriItem?, isAudio: Boolean) {
        // isAudio is the "split this download" flag: the connections come from the Speed setting (Auto by default)
        val nextDownMulti = if (isAudio) ch.opumlabs.opumbrowser.down.DownSpeed.connections(this) else 0
        if (downService != null) {
            this.nextDownUrl = nextDownUrl
            this.nextDownName = nextDownName
            nextDownItem = uriItem
            this.nextDownMulti = nextDownMulti
            execute(Runnable { sendDownloadNow() })
            return
        }
        if (downStarting) {
            return
        }
        downStarting = true
        pendingDownUrl = nextDownUrl
        pendingDownName = nextDownName
        pendingDownItem = uriItem
        pendingDownMulti = nextDownMulti
        bindDownService()
    }

    fun bindDownService() {
        if (downBinding) {
            return
        }
        downBinding = true
        execute { scheduleTask() }
    }

    fun sendDownloads(imageItems: ArrayList<ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem?>?) {
        if (!downBinding || downService == null || imageItems.isNullOrEmpty()) {
            return
        }
        val mainDownSvc = downService ?: return
        val secretMode = SyncSettings.secretMode.value
        if (imageItems.isEmpty()) {
            return
        }
        synchronized(mainDownSvc.merge.mergeLock) {
            mainDownSvc.merge.mergeTotal += imageItems.size
            if (mainDownSvc.merge.merging) {
                var mergeQueue = mainDownSvc.merge.mergeQueue
                if (mergeQueue == null) {
                    mergeQueue = ArrayList()
                    mainDownSvc.merge.mergeQueue = mergeQueue
                }
                mergeQueue.addAll(imageItems)
            } else {
                mainDownSvc.merge.startMerge(imageItems, secretMode)
            }
        }
    }

    fun sendDownAction(pendingActionId: Long) {
        val mainDownSvc = downService
        if (mainDownSvc != null) {
            if (downBinding) {
                mainDownSvc.cancelItem(pendingActionId)
            }
        } else {
            if (downStarting) {
                return
            }
            downStarting = true
            this.pendingActionId = pendingActionId
            pendingAction = 2
            bindDownService()
        }
    }

    fun sendDownload(pendingDownUrl: String?, pendingDownName: String?, uriItem: UriItem?, pendingDownMulti: Int) {
        if (!downBinding || downService == null || pendingDownUrl.isNullOrEmpty() || uriItem == null || uriItem.uriString.isNullOrEmpty()
        ) {
            return
        }
        downService?.addDownload(pendingDownUrl, pendingDownName, uriItem, pendingDownMulti, SyncSettings.secretMode.value, false)
    }

    fun ensureExecutor(): ExecutorService? {
        var executorServiceNewCachedThreadPool = executorService
        if (executorServiceNewCachedThreadPool != null && !executorServiceNewCachedThreadPool.isShutdown() && !executorServiceNewCachedThreadPool.isTerminated()) {
            return executorServiceNewCachedThreadPool
        }
        if (executorServiceNewCachedThreadPool != null) {
            try {
                executorServiceNewCachedThreadPool.shutdownNow()
            } catch (_: Exception) {
            }
        }
        try {
            executorServiceNewCachedThreadPool = Executors.newCachedThreadPool()
            if (executorServiceNewCachedThreadPool == null) {
                return null
            }
            executorService = executorServiceNewCachedThreadPool
        } catch (e: Exception) {
            AppLog.skipped("MainApp.ensureExecutor", e)
        }
        return executorServiceNewCachedThreadPool
    }

    fun hostCacheValue(input: String?): String? {
        try {
            val lruCache = hostCache ?: return null
            val cached = if (input == null) null else lruCache[input]
            if (!cached.isNullOrEmpty()) {
                return cached
            }
            return UrlUtil.hostOfUrl(input, false)?.let { lruCache[it] }
        } catch (_: Exception) {
            return null
        }
    }

    override fun onCreate() {
        super.onCreate()
        strictModeInDebug()
        val applicationContext = getApplicationContext()
        CrashGuard.install(applicationContext)
        JsAssets.init(applicationContext)
        ch.opumlabs.opumbrowser.ui.components.OpumMessage.attach(this)
        PrefSync.load(applicationContext, false)
        ch.opumlabs.opumbrowser.pref.PrefSpace.load(applicationContext, false)
        // incognito keeps nothing any more: what it kept moves into a workspace once (before the incognito folder is chosen)
        ch.opumlabs.opumbrowser.web.WorkspaceData.atStart(applicationContext, getString(R.string.space_private))
        // read off the main thread now: the first menu (Downloads badge) otherwise read this file while composing (StrictMode)
        Background.run(applicationContext, Runnable { ch.opumlabs.opumbrowser.down.DownState.unseenCount(applicationContext) })
        // saved passwords still in plain text (saved before sealing, or from a restored backup) are sealed (PassCrypt)
        Background.run(applicationContext, Runnable {
            ch.opumlabs.opumbrowser.db.book.DbBookPass.sealPlain(applicationContext)
            ch.opumlabs.opumbrowser.db.book.DbBookAddr.sealPlain(applicationContext)
            // SSH passwords and keys from a restored backup (only when the SSH client has data at all)
            if (getDatabasePath(ch.opumlabs.opumbrowser.ssh.DbSsh.NAME).exists()) ch.opumlabs.opumbrowser.ssh.DbSsh.sealPlain(applicationContext)
            ch.opumlabs.opumbrowser.sync.BookmarkSyncStore.sealPlain(applicationContext)
            ch.opumlabs.opumbrowser.sync.BookmarkSync.schedule(applicationContext)
            ch.opumlabs.opumbrowser.watch.PageWatch.schedule(applicationContext)
            ch.opumlabs.opumbrowser.backup.AutoBackup.schedule(applicationContext)
        })
        payState = 0
        pendingVideoUrl = null
        instaAppId = null
        notificationCache = null
        clipboardCache = null
        inputMethodCache = null
        cookieCache = null
        mainHandler = null
        AppState.appLocale = null
        AppState.localeCache = null
        AppState.webViewHint = 0
        AppState.startupPending = true
        if (SyncSettings.secretMode.value && MainConst.isApi28) {
            WebView.setDataDirectorySuffix("secret")
            ch.opumlabs.opumbrowser.web.WebProfiles.incognitoProcess = true
        }
        startedActivities = 0
        val lifecycle = MyLifeCycle()
        this.lifecycle = lifecycle
        registerActivityLifecycleCallbacks(lifecycle)
        val resources = getResources()
        val displayMetrics = resources.displayMetrics.density
        dp600 = Math.round(600.0f * displayMetrics)
        dp144 = Math.round(144.0f * displayMetrics)
        dp140 = Math.round(140.0f * displayMetrics)
        dp90 = Math.round(90.0f * displayMetrics)
        dp80 = Math.round(80.0f * displayMetrics)
        dp64 = Math.round(64.0f * displayMetrics)
        dp56 = Math.round(56.0f * displayMetrics)
        dp48 = Math.round(48.0f * displayMetrics)
        dp40 = Math.round(40.0f * displayMetrics)
        dp24 = Math.round(24.0f * displayMetrics)
        dp20 = Math.round(20.0f * displayMetrics)
        dp16 = Math.round(16.0f * displayMetrics)
        dp15 = Math.round(15.0f * displayMetrics)
        dp10 = Math.round(10.0f * displayMetrics)
        dp8 = Math.round(8.0f * displayMetrics)
        dp4 = Math.round(4.0f * displayMetrics)
        dp3 = Math.round(3.0f * displayMetrics)
        dp1 = Math.round(1.0f * displayMetrics)
        loadEarlySettings(applicationContext)
        ch.opumlabs.opumbrowser.web.WorkspaceData.enforceIncognitoRules()
        ch.opumlabs.opumbrowser.ui.settings.FloatSettingsActivity.moveHandButton(applicationContext)
        ch.opumlabs.opumbrowser.ui.settings.ButtonsSettingsActivity.replaceLavender(applicationContext)
        updateDarkMode(resources)
        execute(initSystemServicesTask())
    }

    override fun onTerminate() {
        super.onTerminate()
        this.lifecycle?.let { lifecycle ->
            unregisterActivityLifecycleCallbacks(lifecycle)
            this.lifecycle = null
        }
        webCleanCache = null
        cookieCache = null
        execute { cancelNotificationsTask() }
    }

    fun initSystemServices(context: Context?, retry: Boolean): Boolean {
        var first = true
        if (context == null) {
            return true
        }
        if (notificationCache == null) {
            try {
                notificationCache = context.getSystemService(NotificationManager::class.java)
            } catch (exc: Exception) {
                if (retry && isLooperError(exc)) {
                    first = false
                }
            }
        }
        if (clipboardCache == null) {
            try {
                clipboardCache = context.getSystemService(ClipboardManager::class.java)
            } catch (exc: Exception) {
                if (retry && first && isLooperError(exc)) {
                    first = false
                }
            }
        }
        if (inputMethodCache == null) {
            try {
                inputMethodCache = context.getSystemService(InputMethodManager::class.java)
            } catch (exc: Exception) {
                if (retry && first && isLooperError(exc)) {
                    return false
                }
            }
        }
        return first
    }

    companion object {
        // Sizes in pixels for the given dp, set once in onCreate.
        var dp600: Int = 0
            private set
        var dp144: Int = 0
            private set
        var dp140: Int = 0
            private set
        var dp90: Int = 0
            private set
        var dp80: Int = 0
            private set
        var dp64: Int = 0
            private set
        var dp56: Int = 0
            private set
        var dp48: Int = 0
            private set
        var dp40: Int = 0
            private set
        var dp24: Int = 0
            private set
        var dp20: Int = 0
            private set
        var dp16: Int = 0
            private set
        var dp15: Int = 0
            private set
        var dp10: Int = 0
            private set
        var dp8: Int = 0
            private set
        var dp4: Int = 0
            private set
        var dp3: Int = 0
            private set
        var dp1: Int = 0
            private set
        /** Set while AppIntents.restartActivity restarts the app. */
        var restarting: Boolean = false
        /** The toast shown last, cancelled before the next one. */
        var lastToast: Toast? = null
        /** Cached path of the user font. */
        var userFontPathCache: String? = null
        /** Cached path of the reader font. */
        var readerFontPathCache: String? = null
        /** Cached background image paths (`.back` folder), portrait / landscape: from backupDirPath
         *  and backupDirPath2. */
        var backPortPath: String? = null
        var backLandPath: String? = null
        var backPortPath2: String? = null
        var backLandPath2: String? = null
        /** WebView default user agent, cached. */
        var defaultUserAgent: String? = null
        /** Chrome version taken from [defaultUserAgent], cached. */
        var chromeVersionCache: String? = null
        /** Reused buffer for View.getLocationOnScreen. */
        var locationBuffer: IntArray? = null
        @JvmStatic
        fun isLooperError(exc: Exception): Boolean {
            try {
                val message = exc.message
                if (message.isNullOrEmpty()) {
                    return false
                }
                return message.contains("Can't create handler inside thread")
            } catch (_: Exception) {
                return false
            }
        }

        @JvmStatic
        fun pauseWebTimers(context: Context?, webView: WebView?) {
            if (webView == null) return
            val mainApp = from(context) ?: return
            if (mainApp.webTimersPaused) return
            try {
                mainApp.webTimersPaused = true
                webView.pauseTimers()
            } catch (e: Exception) {
                AppLog.skipped("MainApp.pauseWebTimers", e)
            }
        }

        @JvmStatic
        fun resumeWebTimers(context: Context?, webView: WebView?) {
            if (webView == null) return
            val mainApp = from(context) ?: return
            if (!mainApp.webTimersPaused) return
            try {
                webView.resumeTimers()
                mainApp.webTimersPaused = false
            } catch (e: Exception) {
                AppLog.skipped("MainApp.resumeWebTimers", e)
            }
        }

        @JvmStatic
        fun setAcceptCookies(context: Context?, accept: Boolean) {
            val mainApp: MainApp = from(context) ?: return
            val acceptState = if (accept) 1 else 2
            if (mainApp.cookieAcceptState != acceptState) {
                try {
                    cookieManager(context)?.let { cookies ->
                        cookies.setAcceptCookie(accept)
                        mainApp.cookieAcceptState = acceptState
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainApp.setAcceptCookies", e)
                } catch (_: NoSuchMethodError) {
                }
            }
        }

        @JvmStatic
        fun applyCookieSetting(context: Context?) {
            setAcceptCookies(context, cookiesAllowed(false))
        }

        @JvmStatic
        fun postToMain(context: Context?, runnable: Runnable?) {
            val mainApp: MainApp = from(context) ?: return
            var handler = mainApp.mainHandler
            if (handler == null) {
                handler = Handler(Looper.getMainLooper())
                mainApp.mainHandler = handler
            }
            if (runnable == null) {
                return
            }
            handler.post(runnable)
        }

        @JvmStatic
        fun setThirdPartyCookies(context: Context?, webView: WebView?, third: Boolean) {
            if (webView != null) {
                try {
                    val cookies: CookieManager? = cookieManager(context)
                    cookies?.setAcceptThirdPartyCookies(webView, third)
                } catch (e: Exception) {
                    AppLog.skipped("MainApp.setThirdPartyCookies", e)
                } catch (_: NoSuchMethodError) {
                }
            }
        }

        @JvmStatic
        fun executor(context: Context?): ExecutorService? {
            val mainApp: MainApp = from(context) ?: return null
            return mainApp.ensureExecutor()
        }

        @JvmStatic
        fun currentLocale(): Locale {
            AppState.localeCache?.let { locale ->
                return locale
            }
            val appLocale: Locale? = AppState.appLocale
            AppState.localeCache = appLocale
            if (appLocale != null) {
                return appLocale
            }
            val default = Locale.getDefault()
            AppState.localeCache = default
            return default
        }

        @JvmStatic
        fun clipboard(context: Context?): ClipboardManager? {
            val mainApp: MainApp = from(context) ?: return null
            var clipboardManager = mainApp.clipboardCache
            if (clipboardManager != null) {
                return clipboardManager
            }
            try {
                if (context == null) {
                    return null
                }
                clipboardManager = context.getSystemService(ClipboardManager::class.java)
            } catch (e: Exception) {
                AppLog.skipped("MainApp.clipboard", e)
            }
            if (clipboardManager == null) {
                return null
            }
            mainApp.clipboardCache = clipboardManager
            return clipboardManager
        }

        @JvmStatic
        fun cookiesAllowed(third: Boolean): Boolean {
            val cookieType = if (third) BrowserSettings.thirdType.value else BrowserSettings.cookieType.value
            if (cookieType != 1) {
                return !(cookieType == 2 && SyncSettings.secretMode.value)
            }
            return false
        }

        /** The cookie manager of the space in use (its WebView profile, [ch.opumlabs.opumbrowser.web.WebProfiles]). */
        @JvmStatic
        fun cookieManager(context: Context?): CookieManager? {
            val mainApp: MainApp? = from(context)
            val manager = try {
                ch.opumlabs.opumbrowser.web.WebProfiles.cookieManager()
            } catch (_: Throwable) {
                null
            }
            if (mainApp != null && manager !== mainApp.cookieCache) {
                // another profile: its accept setting is not known yet
                mainApp.cookieCache = manager
                mainApp.cookieAcceptState = 0
            }
            return manager
        }

        @JvmStatic
        fun inputMethods(context: Context?): InputMethodManager? {
            val mainApp: MainApp = from(context) ?: return null
            var inputMethodManager = mainApp.inputMethodCache
            if (inputMethodManager != null) {
                return inputMethodManager
            }
            try {
                inputMethodManager =
                    (context ?: return null).getSystemService(InputMethodManager::class.java)
            } catch (e: Exception) {
                AppLog.skipped("MainApp.inputMethods", e)
            }
            if (inputMethodManager == null) {
                return null
            }
            mainApp.inputMethodCache = inputMethodManager
            return inputMethodManager
        }

        @JvmStatic
        fun from(context: Context?): MainApp? {
            if (context == null) {
                return null
            }
            try {
                val applicationContext = context.applicationContext
                if (applicationContext != null && (applicationContext is MainApp)) {
                    return applicationContext
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }

        @JvmStatic
        fun notifications(context: Context?): NotificationManager? {
            val mainApp: MainApp = from(context) ?: return null
            var notificationCache = mainApp.notificationCache
            if (notificationCache != null) {
                return notificationCache
            }
            try {
                notificationCache =
                    (context ?: return null).getSystemService(NotificationManager::class.java)
            } catch (e: Exception) {
                AppLog.skipped("MainApp.notifications", e)
            }
            if (notificationCache == null) {
                return null
            }
            mainApp.notificationCache = notificationCache
            return notificationCache
        }

        @JvmStatic
        fun loadEarlySettings(context: Context?) {
            if (context != null) {
                ch.opumlabs.opumbrowser.pref.store.EditorSettings.load(context)
                PrefEditor.iconArgb = PrefEditor.withAlpha(EditorSettings.iconColor.value, EditorSettings.iconAlpha.value)
                PrefEditor.color = PrefEditor.withAlpha(EditorSettings.ttsColor.value, EditorSettings.ttsAlpha.value)
                PrefEditor.zoomArgb = PrefEditor.withAlpha(EditorSettings.zoomColor.value, EditorSettings.zoomAlpha.value)
                PrefEditor.scrFilArgb = PrefEditor.withAlpha(EditorSettings.scrFilColor.value, EditorSettings.scrFilAlpha.value)
                PrefEditor.gridArgb = PrefEditor.withAlpha(EditorSettings.gridColor.value, EditorSettings.gridAlpha.value)
                PrefEditor.newsArgb = PrefEditor.withAlpha(EditorSettings.newsColor.value, EditorSettings.newsAlpha.value)
                PrefEditor.passArgb = PrefEditor.withAlpha(EditorSettings.passColor.value, EditorSettings.passAlpha.value)
                PrefEditor.trnsArgb = PrefEditor.withAlpha(EditorSettings.trnsColor.value, EditorSettings.trnsAlpha.value)
            }
            if (context != null) {
                ch.opumlabs.opumbrowser.pref.store.FloatSettings.load(context)
                PrefFloat.flt1Argb = PrefEditor.withAlpha(FloatSettings.flt1Color.value, FloatSettings.flt1Alpha.value)
                PrefFloat.flt2Argb = PrefEditor.withAlpha(FloatSettings.flt2Color.value, FloatSettings.flt2Alpha.value)
                PrefFloat.flt3Argb = PrefEditor.withAlpha(FloatSettings.flt3Color.value, FloatSettings.flt3Alpha.value)
            }
            PrefMain.load(context, false)
            PrefPdf.load(context, false)
            PrefSecret.load(context, false)
            PrefTts.load(context, false)
            PrefWeb.load(context, false)
        }

        @JvmStatic
        fun loadMediaSettings(context: Context?) {
            PrefAlbum.load(context, false)
            PrefImage.load(context, false)
            PrefList.load(context, false)
            PrefPath.load(context, false)
            PrefRead.load(context, false)
            if (context != null) ch.opumlabs.opumbrowser.pref.store.SubtitleSettings.load(context)
            if (context != null) ch.opumlabs.opumbrowser.pref.store.VideoSettings.load(context)
        }

        @JvmStatic
        fun loadLateSettings(context: Context?, resources: Resources?) {
            PrefZone.load(context, resources, false)
            PrefZtwo.load(context, false)
            if (context != null) ch.opumlabs.opumbrowser.pref.store.ZtriSettings.load(context)
        }

        @JvmStatic
        fun loadSettingsOnce(context: Context?, resources: Resources?) {
            if (AppState.settingsLoaded) {
                return
            }
            AppState.settingsLoaded = true
            loadLateSettings(context, resources)
            // the SFTP share target follows the SSH client's switch
            if (context != null) ch.opumlabs.opumbrowser.ui.ssh.SftpUploadShare.follow(context)
        }

        @JvmStatic
        fun webClean(context: Context?, create: Boolean): WebClean? {
            val mainApp: MainApp = from(context) ?: return null
            mainApp.webCleanCache?.let { webClean ->
                return webClean
            }
            if (!create) {
                return null
            }
            val webCleanCache = WebClean()
            mainApp.webCleanCache = webCleanCache
            return webCleanCache
        }

        @JvmStatic
        fun webDestroy(context: Context?): MainWebDestroy? {
            val mainApp: MainApp = from(context) ?: return null
            return mainApp.webDestroy
        }

        @JvmStatic
        fun updateDarkMode(resources: Resources?) {
            AppState.setThemeDark(ColorUtil.isDarkResources(resources, true))
            AppState.darkWeb = ColorUtil.isDarkResources(resources, false)
            WebData.applyNightMode()
        }

    }
}
