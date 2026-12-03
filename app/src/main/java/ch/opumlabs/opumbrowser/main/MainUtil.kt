package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.list.FileType

import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import java.util.ArrayList
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Outline
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.Animation
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.Toast
import androidx.biometric.BiometricManager
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isAudioExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isPdfExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isVideoExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isMhtExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isAlbumExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isApkExt
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookBlock.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookDown.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookFilter.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookHistory.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookScript.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookUser.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBoolNow
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.widget.WidgetBookProviderDark
import ch.opumlabs.opumbrowser.widget.WidgetBookProviderLight



import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.File
import java.util.Arrays
import java.util.Locale
import kotlin.Any
import kotlin.Array
import kotlin.Boolean
import kotlin.BooleanArray
import kotlin.Comparator
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.Suppress
import kotlin.plus
import kotlin.times
import ch.opumlabs.opumbrowser.main.FileNames.deleteRecursive
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.TextFormat.hasChar
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlSites.isEmgPath
import ch.opumlabs.opumbrowser.main.UrlSites.isEmgUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleHome
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomi
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomiReader
import ch.opumlabs.opumbrowser.main.UrlUtil.isIpAddress
import ch.opumlabs.opumbrowser.main.UrlUtil.isPdfUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.main.FileNames.lowerExtOf
import ch.opumlabs.opumbrowser.main.UrlUtil.matchesNativeHost
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.main.AppIntents.openInExternalApp
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.AppIntents.restartActivity
import ch.opumlabs.opumbrowser.main.ImageUtil.saveBitmapPng
import ch.opumlabs.opumbrowser.main.ScreenUtil.setActivityOrientation
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix

@Suppress("deprecation")
object MainUtil {
    /** Host that [matchesNativeHost] compares against, set by the browser for one site. */
    var nativeHost: String? = null
    /** [nativeHost] without its prefix (`stripHostPrefix`), for the exact-match case. */
    var nativeHostBare: String? = null

    /**
     * The client for pages that are hidden (the previous tab), detached or being closed (2026-11-21): a plain
     * `WebViewClient` there does not handle a dead renderer, and since the pages share one renderer process, its death
     * (memory pressure with many tabs) then took the whole app down. This one handles it like the main client.
     */
    val quietWebClient: android.webkit.WebViewClient = object : android.webkit.WebViewClient() {
        override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
            onPageRenderGone(view, detail)
            return true
        }
    }

    @JvmStatic
    fun legacyBackupKey(index: Int): String = if (index == 0) backupTag else backupTag + index

    @JvmStatic
    fun isKoreanLocale(): Boolean {
        val locale: Locale = MainApp.currentLocale()
        return "ko".equals(locale.language, ignoreCase = true)
    }

    @JvmStatic
    fun cancelNotifications(context: Context?, cancelDown: Boolean, cancelOther: Boolean) {
        try {
            MainApp.notifications(context)?.let { notifications ->
                if (cancelDown) {
                    notifications.cancel(2147483642)
                }
                notifications.cancel(2147483641)
                notifications.cancel(2147483639)
            }
            if (TtsSettings.checkBack.value) {
                TtsSettings.editLocal { set(TtsSettings.checkBack, false) }
                putBoolNow(12, context, "mCheckBack", false)
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUtil.cancelNotifications", e)
        }
    }

    @JvmStatic
    fun parseTransResult(context: Context?, html: String?) {
        var document: Document?
        var list: ArrayList<String?>? = null
        try {
            if (html == null) {
                return
            }
            document = Jsoup.parse(html)
        } catch (_: Exception) {
            document = null
        } catch (_: LinkageError) {
            document = null
        } catch (_: OutOfMemoryError) {
            document = null
        }
        if (document != null) {
            try {
                val elementsSelect = document.select("span.text")
                if (elementsSelect.isNotEmpty()) {
                    for (element in elementsSelect) {
                        val elementText = element.text()
                        if (!elementText.isNullOrEmpty()) {
                            if (list == null) {
                                list = ArrayList()
                            }
                            list.add(elementText)
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("MainUtil.parseTransResult", e)
            }
            val dataTrans = DataTrans.instance(context)
            if (list != null) {
                try {
                    if (list.isEmpty()) {
                        return
                    }
                    val languages = dataTrans.languages
                    if (languages.isNullOrEmpty()) {
                        dataTrans.languages = list
                        if (!AlbumSettings.transPick.value.isNullOrEmpty() && !list.contains(AlbumSettings.transPick.value)) {
                            AlbumSettings.editLocal { set(AlbumSettings.transPick, "") }
                            AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                            saveTrans(context)
                        }
                        if (ZtwoSettings.newsPick.value.isNullOrEmpty() || list.contains(ZtwoSettings.newsPick.value)) {
                            return
                        }
                        ZtwoSettings.edit(context) { set(ZtwoSettings.newsPick, "") }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainUtil.parseTransResult", e)
                }
            }
        }
    }

    @JvmStatic
    fun parseLocale(lang: String?): Locale? {
        val tag: String?
        var localeOf: Locale?
        if (lang.isNullOrEmpty()) {
            return null
        }
        if (hasChar(95, lang)) {
            tag = "_"
        } else {
            tag = if (hasChar(45, lang)) "-" else null
        }
        val parts: Array<String?>? = if (lang.isNullOrEmpty() || tag.isNullOrEmpty()) null else lang.split(tag.toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray()
        val length = if (lang.isNullOrEmpty() || tag.isNullOrEmpty() || parts == null) 0 else parts.size
        if (lang.isNullOrEmpty() || tag.isNullOrEmpty() || parts == null || length == 0) {
            localeOf = null
        } else {
            val language = parts[0]
            if (language.isNullOrEmpty()) {
                localeOf = null
            } else {
                val country = (if (length > 1) parts[1] else null) ?: ""
                val variant = (if (length > 2) parts[2] else null) ?: ""
                try {
                    localeOf =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) Locale.of(language, country, variant) else Locale(
                            language,
                            country,
                            variant
                        )
                } catch (_: Exception) {
                    localeOf = null
                }
            }
        }
        if (localeOf != null) {
            return localeOf
        }
        try {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) Locale.of(lang) else Locale(lang)
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun isAudioPlaying(context: Context?): Boolean {
        try {
            if (context == null) {
                return false
            }
            val audioManager = context.getSystemService(AudioManager::class.java)
            if (audioManager == null) {
                return false
            }
            return audioManager.isMusicActive()
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun hasClipboard(context: Context?): Boolean {
        if (context == null) {
            return false
        }
        try {
            val clipboardManager: ClipboardManager = MainApp.clipboard(context) ?: return false
            return clipboardManager.hasPrimaryClip()
        } catch (_: Exception) {
            return false
        } catch (_: OutOfMemoryError) {
            return false
        }
    }

    @JvmStatic
    fun isSecretLocked(): Boolean {
        val secureKey = SecretSettings.secureKey.value
        if (secureKey == 1) {
            return true
        }
        if (secureKey == 2) {
            return SyncSettings.secretMode.value
        }
        return false
    }

    @JvmStatic
    fun classifyChild(childItem: ChildItem?, ext: String?): ChildItem? {
        if (childItem != null && childItem.iconColor == 0) {
            if (childItem.isDir) {
                childItem.listType = FileType.FOLDER
                childItem.itemType = 0
                childItem.iconColor = 0
                childItem.iconRes = R.drawable.outline_folder_black_24
                return childItem
            }
            if (childItem.listType == ListKind.DOWNLOADS) {
                childItem.itemType = 0
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_public_black_24
                return childItem
            }
            if (ext.isNullOrEmpty()) {
                childItem.listType = FileType.OTHER
                childItem.itemType = 0
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_draft_black_24
                return childItem
            }
            if (isAlbumExt(ext)) {
                childItem.listType = FileType.ALBUM
                childItem.itemType = 4
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_local_library_black_24
                return childItem
            }
            if (isPdfExt(ext)) {
                childItem.listType = FileType.PDF
                childItem.itemType = 5
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_picture_as_pdf_black_24
                return childItem
            }
            if (Compress.isArchiveExt(ext)) {
                childItem.listType = FileType.ARCHIVE
                childItem.itemType = 0
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_folder_zip_black_24
                return childItem
            }
            if (isImageExt(ext)) {
                childItem.listType = FileType.IMAGE
                childItem.itemType = 1
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_image_black_24
                return childItem
            }
            if (isVideoExt(ext)) {
                childItem.listType = FileType.VIDEO
                childItem.itemType = 2
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.baseline_play_arrow_black_24
                return childItem
            }
            if (isAudioExt(ext)) {
                childItem.listType = FileType.AUDIO
                childItem.itemType = 3
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.baseline_music_note_black_24
                return childItem
            }
            if (Compress.isDocExt(ext)) {
                childItem.listType = FileType.DOCUMENT
                childItem.itemType = 0
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_description_black_24
                return childItem
            }
            if (isMhtExt(ext)) {
                childItem.listType = FileType.SAVED_PAGE
                childItem.itemType = 11
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_public_black_24
                return childItem
            }
            if (isApkExt(ext)) {
                childItem.listType = FileType.APP
                childItem.itemType = 6
                childItem.iconColor = MainConst.ICON_LIGHT
                childItem.iconRes = R.drawable.outline_android_black_24
                return childItem
            }
            childItem.listType = FileType.OTHER
            childItem.itemType = 0
            childItem.iconColor = MainConst.ICON_LIGHT
            childItem.iconRes = R.drawable.outline_draft_black_24
        }
        return childItem
    }

    @JvmStatic
    fun classifyChildIfNeeded(childItem: ChildItem?) {
        if (childItem == null || childItem.iconColor != 0) {
            return
        }
        classifyChild(childItem, if (childItem.isDir) null else lowerExtOf(childItem.name))
    }

    @JvmStatic
    fun appVersion(context: Context?): String? {
        var packageInfo: PackageInfo?
        if (context == null) {
            return null
        }
        try {
            packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.packageManager
                .getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                ) else context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: Exception) {
            packageInfo = null
        }
        if (packageInfo == null) {
            return null
        }
        return packageInfo.versionName
    }

    @JvmStatic
    fun showToast(context: Context?, invalidPath: Int) {
        if (context == null) {
            return
        }
        cancelToast()
        // OPUM's in-app message pill (2026-11-20); system toast only without a visible screen
        val text = try { context.getString(invalidPath) } catch (_: Exception) { return }
        ch.opumlabs.opumbrowser.ui.components.OpumMessage.show(context, text)
    }

    @JvmStatic
    fun downMenuCount(tint: Int, withVideo: Boolean): Int {
        val showPip = ZoneSettings.showPip.value
        val showFull = ZoneSettings.showFull.value
        var index = if (showFull) (if (showPip) 1 else 0) + 1 else if (showPip) 1 else 0
        if (ZoneSettings.showDown.value) {
            index++
        }
        if (index > 1) {
            if (withVideo) {
                return R.drawable.outline_video_library_white_24
            }
            return if (tint == 0) R.drawable.outline_video_library_black_24 else R.drawable.outline_video_library_dark_24
        }
        if (showPip) {
            if (withVideo) {
                return R.drawable.outline_picture_in_picture_alt_white_24
            }
            return if (tint == 0) R.drawable.outline_picture_in_picture_alt_black_24 else R.drawable.outline_picture_in_picture_alt_dark_24
        }
        if (showFull) {
            if (withVideo) {
                return R.drawable.outline_fullscreen_white_24
            }
            return if (tint == 0) R.drawable.outline_fullscreen_black_24 else R.drawable.outline_fullscreen_dark_24
        }
        if (withVideo) {
            return R.drawable.outline_download_white_24
        }
        return if (tint == 0) R.drawable.outline_download_black_24 else R.drawable.outline_download_dark_24
    }

    @JvmStatic
    fun fillAllFlags(flags: BooleanArray?, boolValue: Boolean) {
        if (flags == null) {
            return
        }
        Arrays.fill(flags, boolValue)
    }

    @JvmStatic
    fun childComparator(group: Int, key: Int, reverse: Boolean): Comparator<ChildItem?> {
        if (key == 0) {
            return SortChildName(group, reverse)
        }
        if (key == 1) {
            return SortChildData(group, reverse)
        }
        if (key == 2) {
            return SortChildExt(group, reverse)
        }
        if (key != 3) {
            return if (key != 4) SortChildName(group, reverse) else SortChildSize(group, reverse)
        }
        return SortChildTime(group, reverse)
    }

    @JvmStatic
    fun cancelToast() {
        ch.opumlabs.opumbrowser.ui.components.OpumMessage.hide()
        val toast: Toast? = MainApp.lastToast
        MainApp.lastToast = null
        if (toast != null) {
            try {
                toast.cancel()
            } catch (_: Exception) {
            }
        }
    }

    @JvmStatic
    fun isChinaLocale(): Boolean {
        val locale: Locale = MainApp.currentLocale()
        return "CN".equals(locale.country, ignoreCase = true)
    }

    @JvmStatic
    fun canUseBiometric(context: Context?, notify: Boolean): Boolean {
        try {
            if (context == null) {
                return false
            }
            val result = BiometricManager.from(context).canAuthenticate()
            if (result != -2) {
                if (result != -1) {
                    if (result == 0) {
                        return true
                    }
                    if (result != 1) {
                        if (result != 11) {
                            if (result != 12) {
                                if (result == 15) {
                                    if (notify) {
                                        showToast(context, R.string.finger_security)
                                        return false
                                    }
                                } else if (notify) {
                                    showToast(context, R.string.pay_fail)
                                }
                            } else if (notify) {
                                showToast(context, R.string.finger_no_hardware)
                                return false
                            }
                        } else if (notify) {
                            showToast(context, R.string.finger_register)
                            return false
                        }
                    } else if (notify) {
                        showToast(context, R.string.finger_unavailable)
                        return false
                    }
                } else if (notify) {
                    showToast(context, R.string.finger_unknown)
                    return false
                }
            } else if (notify) {
                showToast(context, R.string.finger_unsupported)
                return false
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUtil.canUseBiometric", e)
        }
        return false
    }

    @JvmStatic
    fun languageTag(locale: Locale?): String? {
        if (locale == null) {
            return null
        }
        val language = locale.language
        if (language.isNullOrEmpty()) {
            return null
        }
        val country = locale.country
        if (country.isNullOrEmpty()) {
            return null
        }
        return "$language-$country"
    }

    @JvmStatic
    fun appLocaleTag(): String {
        val tag = languageTag(MainApp.currentLocale())
        return (if (tag.isNullOrEmpty()) "en-US" else tag)
    }

    @JvmStatic
    fun notifyBookUpdate(context: Context?, always: Boolean) {
        if ((always || !SyncSettings.secretMode.value) && context != null) {
            try {
                val intent = Intent(context, WidgetBookProviderLight::class.java)
                intent.action = AppActions.BOOKGET_UPDATE
                context.sendBroadcast(intent)
                val darkIntent = Intent(context, WidgetBookProviderDark::class.java)
                darkIntent.action = AppActions.BOOKGET_UPDATE
                context.sendBroadcast(darkIntent)
            } catch (e: Exception) {
                AppLog.skipped("MainUtil.notifyBookUpdate", e)
            }
        }
    }

    /** Name part of the key old backups were sealed with (legacyBackupKey). */
    private const val backupTag = "layer_log"

    /** Site addresses and keys the video download helpers use. */
    const val faceUrl = "https://www.facebook.com/watch/?v="

    const val instaAid = "X-IG-App-ID"

    const val instaMid1 = "media?id="

    const val instaMid2 = "\"media_id\":\""

    const val twitUrl = "https://x.com/i/status/"

    @JvmStatic
    fun hasVideoButton(): Boolean {
        if (ZoneSettings.downPos.value == 0) {
            return false
        }
        return ZoneSettings.youRate.value
    }

    @JvmStatic
    fun sameObject(first: Any?, second: Any?): Boolean {
        if (first == null) {
            return second == null
        }
        if (second == null) {
            return false
        }
        return first == second
    }

    @JvmStatic
    fun zoneFlags(): BooleanArray {
        val length = MainConst.engineNames.size
        val booleanArray = BooleanArray(length)
        val searchUse = ZoneSettings.searchUse.value
        val parts: Array<String?>? =
            if (!searchUse.isNullOrEmpty()) searchUse.split("/".toRegex()).dropLastWhile { it.isEmpty() }
                .toTypedArray() else null
        if (parts == null || parts.size != length) {
            ZoneSettings.editLocal { set(ZoneSettings.searchUse, "") }
            for (index in 0..<length) {
                booleanArray[index] = true
            }
        } else {
            for (index in 0..<length) {
                if (index == ZtwoSettings.searchType.value) {
                    booleanArray[index] = true
                } else {
                    booleanArray[index] = parseIntSafe(parts[index]) == 1
                }
            }
        }
        return booleanArray
    }

    @JvmStatic
    fun copyTextToast(context: Context?, copiedClipboard: Int, label: String?, url: String?) {
        var label = label
        if (context == null || url.isNullOrEmpty()) {
            return
        }
        if (label.isNullOrEmpty()) {
            label = "text"
        }
        Background.run(context, ClipboardTask(context, copiedClipboard, label, url))
    }

    @JvmStatic
    fun shouldOpenInNewTab(
        webNestView: WebNestView?,
        pageUrl: String?,
        pageHost: String?,
        linkUrl: String?,
        linkHost: String?,
        strict: Boolean
    ): Boolean {
        var pageHost = pageHost
        var linkHost = linkHost
        if (!ZtwoSettings.addPage.value || sameObject(pageUrl, linkUrl)) {
            return false
        }
        if (START_URL == pageUrl) {
            return true
        }
        if (strict && webNestView != null && webNestView.pageState != 4) {
            return false
        }
        if (isIpAddress(pageUrl) || isIpAddress(linkUrl)) {
            return false
        }
        if (pageHost.isNullOrEmpty()) {
            pageHost = hostOf(pageUrl, true)
            if (pageHost.isNullOrEmpty()) {
                return true
            }
        }
        if (linkUrl.isNullOrEmpty()) {
            return true
        }
        if (linkHost.isNullOrEmpty()) {
            linkHost = UrlUtil.hostOf(linkUrl, false)
            if (linkHost.isNullOrEmpty()) {
                return true
            }
        }
        if (!isGoogleHome(pageHost) || !isGoogleHome(linkHost)) {
            return true
        }
        return linkUrl.lastIndexOf("&sclient=") == -1
    }

    @JvmStatic
    fun handleDownloadLink(
        activity: Activity?,
        context: Context?,
        webNestView: WebNestView?,
        pageUrl: String?,
        pageHost: String?,
        url: String?,
        urlHost: String?,
        start: Int
    ): Int {
        val txtIndex: Int
        val titleIndex: Int
        if (activity == null || webNestView == null || url.isNullOrEmpty()) {
            return 0
        }
        if (UrlUtil.isPdfUrl(url)) {
            return 6
        }
        if (DataBookLink.instance(context).hasPage(url)) {
            return 9
        }
        if (urlHost.isNullOrEmpty()) {
            val httpIndex = if (!url.isNullOrEmpty() && url.startsWith("abp:subscribe")) url.indexOf("http") else 0
            val listEnd = if (!url.isNullOrEmpty() && url.startsWith("abp:subscribe") && httpIndex > 0 && httpIndex < url.length) url.indexOf(".txt", httpIndex) else 0
            if (!url.isNullOrEmpty() && url.startsWith("abp:subscribe") && httpIndex > 0 && httpIndex < url.length && listEnd > httpIndex && listEnd + 4 <= url.length) {
                return 7
            }
        } else {
            if (!url.isNullOrEmpty() && url.startsWith("https://subscribe.adblockplus.org/?location=http")) {
                val txtIndex = url.indexOf(".txt", 44)
                val titleIndex = url.indexOf("&title=", 44)
                if ((txtIndex > 44 && txtIndex + 4 <= url.length) || titleIndex > 44) {
                    return 7
                }
            }
            if (BrowserSettings.popBlock.value == 0 || !isYouTubeHost(pageHost)) {
                if (isHitomi(pageHost)) {
                    if (UrlSites.isHitomiReader(url, urlHost)) {
                        return 4
                    }
                    if (!isHitomi(urlHost)) {
                        return 8
                    }
                } else if (UrlSites.isEmgPath(url, urlHost) && !isEmgUrl(pageUrl)) {
                    return 4
                }
            } else if ((urlHost.isNullOrEmpty() || (!isYouTubeHost(urlHost) && !urlHost.endsWith("accounts.google.com"))) && !urlHost.endsWith(
                    "youtu.be"
                )
            ) {
                return 4
            }
        }
        if (url.startsWith("https://play.google.com/store/apps/details")) {
            if (pageUrl.isNullOrEmpty() || !pageUrl.startsWith("https://play.google.com")) {
                val appBlock = PdfSettings.appBlock.value
                if (appBlock == 2) {
                    return 13
                }
                if (appBlock == 0) {
                    if (openInExternalApp(activity, url)) {
                        return 14
                    }
                }
            }
        } else if (AlbumSettings.linkApp.value) {
            if (openInExternalApp(activity, url)) {
                return 14
            }
        }
        return start
    }

    @JvmStatic
    fun isLockEnabled(): Boolean {
        if (SecretSettings.lockType.value == 0) {
            return false
        }
        // only locked workspaces: asks when one is in use (never in incognito)
        return !SecretSettings.lockSecret.value || ch.opumlabs.opumbrowser.pref.store.Workspaces.currentLocked()
    }

    @JvmStatic
    fun hasZtwoFlag(key: Int): Boolean {
        return (ZtwoSettings.tabOpen.value and key) == key
    }

    @JvmStatic
    fun noOp(segmentDir: String?) {
        if (segmentDir.isNullOrEmpty()) {
            return
        }
        deleteRecursive(File(segmentDir))
    }

    internal class RequestFocusTask(val view: View) : Runnable {
        override fun run() {
            view.requestFocus()
        }
    }

    internal class SetActivityOrientationTask(val activity: Activity?, val orientation: Int) :
        Runnable {
        override fun run() {
            setActivityOrientation(activity, orientation)
        }
    }

    internal class TopRound16Outline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            val width = view.width
            val height = view.height
            val dp16Px: Int = MainApp.dp16
            outline.setRoundRect(0, 0, width, height + dp16Px, dp16Px.toFloat())
        }
    }

    internal class ClipboardTask(val context: Context?,
                                 val messageRes: Int,
                                 val label: String?,
                                 val clipText: String?
    ) : Runnable {

        internal class CopiedToastStep(val context: Context?,
                                       val messageRes: Int
        ) : Runnable {
            override fun run() {
                showToast(context, messageRes)
            }
        }

        override fun run() {
            val context = this.context
            try {
                MainApp.clipboard(context)?.setPrimaryClip(ClipData.newPlainText(label, clipText))
                val messageRes = this.messageRes
                // Android 13+ shows its own clipboard confirmation: no second message on top of it (2026-11-20)
                if (messageRes != 0 && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                    Handler(Looper.getMainLooper()).post(CopiedToastStep(context, messageRes))
                }
            } catch (e: Exception) {
                AppLog.skipped("MainUtil.run", e)
            } catch (_: OutOfMemoryError) {
            }
        }
    }

    internal class MessageToastTask(val context: Context?,
                                    val messageRes: Int
    ) : Runnable {
        override fun run() {
            showToast(context, messageRes)
        }
    }

    internal class FlushCookiesCallback(val context: Context?) : ValueCallback<Boolean?> {
        override fun onReceiveValue(bool: Boolean?) {
            flushCookies(context, true)
        }
    }

    internal class RestartActivityTask(val context: Context) : Runnable {
        override fun run() {
            restartActivity(context, null, false)
        }
    }

    internal class DestroyTask(val webView: WebView?) : Runnable {
        override fun run() {
            val webView = this.webView ?: return
            try {
                webView.destroy()
            } catch (_: Exception) {
            }
        }
    }

    internal class EvaluateJavascriptTask(val webView: WebView, val script: String) :
        Runnable {
        override fun run() {
            webView.evaluateJavascript(script, null)
        }
    }

    internal class HideAfterAnimation(val view: View) : Animation.AnimationListener {
        override fun onAnimationEnd(animation: Animation?) {
            val view = this.view
            val tag = view.tag
            view.clearAnimation()
            if (tag != null && (tag is Boolean) && tag) {
                view.setVisibility(View.GONE)
            }
        }

        override fun onAnimationRepeat(animation: Animation?) {
        }

        override fun onAnimationStart(animation: Animation?) {
        }
    }

    internal class SaveBitmapPngTask(val context: Context?,
                                     val bitmap: Bitmap?,
                                     val path: String?
    ) : Runnable {
        override fun run() {
            saveBitmapPng(context, bitmap, path)
        }
    }

    internal class OutOfMemoryToastTask(val context: Context?) : Runnable {
        override fun run() {
            showToast(context, R.string.out_of_memory)
            MainApp.lastToast = null
        }
    }

    interface LoopCancelListener {
        val isCancelled: Boolean
    }

    class SizeItem {
        constructor() : super()

        var width: Int = 0
        var height: Int = 0

        constructor(width: Int, height: Int) {
            this.width = width
            this.height = height
        }
    }

}
