package ch.opumlabs.opumbrowser.main

import android.content.Context
import ch.opumlabs.opumbrowser.list.ListKind
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.PictureDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.animation.AnimationUtils
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import ch.opumlabs.opumbrowser.R
import com.caverock.androidsvg.SVG
import ch.opumlabs.opumbrowser.compress.Compress.Companion.create
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum
import ch.opumlabs.opumbrowser.db.book.DbBookCmp
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookPdf
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.thumbById
import ch.opumlabs.opumbrowser.dialog.DialogSetPopup
import ch.opumlabs.opumbrowser.main.ColorUtil.barInk
import ch.opumlabs.opumbrowser.main.FileNames.backupDirPath
import ch.opumlabs.opumbrowser.main.FileNames.backupDirPath2
import ch.opumlabs.opumbrowser.main.FileNames.cacheFilePathFor
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.FileNames.lowerExtOf
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil.HideAfterAnimation
import ch.opumlabs.opumbrowser.main.RefreshZoneNotiTask
import ch.opumlabs.opumbrowser.main.MainUtil.SaveBitmapPngTask
import ch.opumlabs.opumbrowser.main.MainUtil.SizeItem
import ch.opumlabs.opumbrowser.main.StreamUtil.deleteUri
import ch.opumlabs.opumbrowser.main.StreamUtil.moveFileOrUri
import ch.opumlabs.opumbrowser.main.StreamUtil.openOutput
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.shortHostOf
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.Array
import kotlin.Boolean
import kotlin.ByteArray
import kotlin.Exception
import kotlin.Int
import kotlin.IntArray
import kotlin.Long
import kotlin.String
import kotlin.arrayOf
import kotlin.intArrayOf
import kotlin.math.min
import kotlin.plus
import kotlin.times
import kotlin.toString

object ImageUtil {
    /** True when the image file/URI at `str` is animated (GIF, animated WebP, ...).  */
    @JvmStatic
    fun isAnimatedImage(context: Context?, input: String?): Boolean {
        if (input.isNullOrEmpty()) {
            return false
        }
        try {
            val source = if (MainUri.isContentUri(input))
                ImageDecoder.createSource((context ?: return false).contentResolver, Uri.parse(input))
            else
                ImageDecoder.createSource(File(input))
            val drawable = ImageDecoder.decodeDrawable(source)
            return drawable is AnimatedImageDrawable
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun drawableToBitmap(size: Int, drawable: Drawable?): Bitmap? {
        if (drawable == null) {
            return null
        }
        var heightValue: Int = 0
        try {
            if (drawable is BitmapDrawable) {
                val bitmap = drawable.bitmap
                if (isBitmapOk(bitmap)) {
                    if (size > 0) {
                        val width = bitmap.width
                        val height = bitmap.height
                        if (width > size || height > size) {
                            val scale = min(width, height).toFloat() / size
                            var scaledWidth = Math.round(width / scale)
                            val scaledHeight = Math.round(height / scale)
                            if (scaledWidth == 0) {
                                scaledWidth = 1
                            }
                            val bitmapH = scaleBitmap(scaledWidth, if (scaledHeight != 0) scaledHeight else 1, bitmap)
                            if (isBitmapOk(bitmapH)) {
                                return bitmapH
                            }
                        }
                    }
                    return bitmap
                }
            }
            var intrinsicWidth = drawable.intrinsicWidth
            val intrinsicHeight = drawable.intrinsicHeight
            if (intrinsicWidth > 0 && intrinsicHeight > 0) {
                if (size <= 0 || (intrinsicWidth <= size && intrinsicHeight <= size)) {
                    heightValue = intrinsicHeight
                } else {
                    val intrinsicScale = min(intrinsicWidth, intrinsicHeight).toFloat() / size
                    var scaledIntrinsicWidth = Math.round(intrinsicWidth / intrinsicScale)
                    val scaledIntrinsicHeight = Math.round(intrinsicHeight / intrinsicScale)
                    if (scaledIntrinsicWidth == 0) {
                        scaledIntrinsicWidth = 1
                    }
                    heightValue = if (scaledIntrinsicHeight != 0) scaledIntrinsicHeight else 1
                    intrinsicWidth = scaledIntrinsicWidth
                }
                val bitmapCreateBitmap =
                    Bitmap.createBitmap(intrinsicWidth, heightValue, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmapCreateBitmap)
                drawable.setBounds(0, 0, intrinsicWidth, heightValue)
                drawable.draw(canvas)
                return bitmapCreateBitmap
            }
        } catch (e: Exception) {
            AppLog.skipped("ImageUtil.drawableToBitmap", e)
        } catch (_: OutOfMemoryError) {
        }
        return null
    }

    @JvmStatic
    fun releaseRetriever(mediaMetadataRetriever: MediaMetadataRetriever) {
        try {
            mediaMetadataRetriever.release()
        } catch (_: Exception) {
        }
        try {
            ch.opumlabs.opumbrowser.outline.LegacyViews.release(mediaMetadataRetriever)
        } catch (_: Exception) {
        }
    }

    @JvmStatic
    fun gifUriFor(context: Context?, downItem: DownItem?): UriItem? {
        val uriItem: UriItem? = if (downItem != null) downItem.uriItem else null
        if (downItem != null && uriItem != null) {
            try {
                val name = uriItem.name
                if ("jpg" == lowerExtOf(name) && ("jpg" != lowerExtOf(guessDownloadName(downItem.url, null, null, true))) && isAnimatedImage(
                        context,
                        downItem.path
                    )
                ) {
                    (MainUri.createUri(context, PrefPath.downFolder(context), null, stripExtension(name) + ".gif"))?.let { gifUri ->
                        if (moveFileOrUri(context, downItem.path, gifUri.uriString)) {
                            return gifUri
                        }
                        deleteUri(context, gifUri.uriString)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("ImageUtil.gifUriFor", e)
            }
        }
        return null
    }

    @JvmStatic
    fun childThumb(context: Context?, childItem: ChildItem): Bitmap? {
        if (!childItem.path.isNullOrEmpty()) {
            if (childItem.filePath.isNullOrEmpty()) {
                childItem.filePath = cacheFilePathFor(context, childItem.path)
            }
            val filePath = childItem.filePath
            if (filePath != null && File(filePath).length() > 0) {
                return BitmapUtil.decodeFile(filePath)
            }
            val path = childItem.path
            if (!path.isNullOrEmpty() && !filePath.isNullOrEmpty()) {
                val compress = create(context, 1, path, null)
                val bitmap = compress.coverBitmap()
                compress.release()
                if (bitmap != null) {
                    Background.run(context, SaveBitmapPngTask(context, bitmap, filePath))
                    return bitmap
                }
            }
        }
        return null
    }

    @JvmStatic
    fun cacheIcon(url: String?, bitmap: Bitmap?) {
        if (url.isNullOrEmpty() || !isBitmapOk(bitmap)) {
            return
        }
        ch.opumlabs.opumbrowser.glide.ImageCache.put(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url), bitmap)
    }

    @JvmStatic
    fun loadDrawable(context: Context?, res: Int): Drawable? {
        if (context == null) {
            return null
        }
        try {
            ContextCompat.getDrawable(context, res)?.let { drawable ->
                return drawable
            }
        } catch (e: Exception) {
            AppLog.skipped("ImageUtil.loadDrawable", e)
        }
        try {
            val resources = context.resources
            ResourcesCompat.getDrawable(resources, res, null)?.let { drawable ->
                return drawable
            }
        } catch (e: Exception) {
            AppLog.skipped("ImageUtil.loadDrawable", e)
        }
        try {
            val applicationContext = context.applicationContext ?: return null
            val resources = applicationContext.resources
            ResourcesCompat.getDrawable(resources, res, null)?.let { drawable ->
                return drawable
            }
        } catch (e: Exception) {
            AppLog.skipped("ImageUtil.loadDrawable", e)
        }
        return null
    }

    @JvmStatic
    fun cachedBitmapAny(path: String?): Bitmap? {
        val found: Boolean
        if (!path.isNullOrEmpty()) {
            var index = 1
            var cached: Bitmap? = null
            while (true) {
                if (index >= 26) {
                    found = false
                    break
                }
                try {
                    val cacheKey = ch.opumlabs.opumbrowser.glide.ImageCache.key(ch.opumlabs.opumbrowser.glide.ImageCache.TYPES[index], path)
                    if (!cacheKey.isNullOrEmpty()) {
                        cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(cacheKey)
                        if (isBitmapOk(cached)) {
                            found = true
                            break
                        }
                    }
                    index++
                } catch (_: Exception) {
                    return cached
                } catch (_: OutOfMemoryError) {
                    return cached
                }
            }
            if (found) {
                val width = (cached ?: return null).width
                val height = cached.height
                val dp48Px: Int = MainApp.dp48
                val sampleSize = if (width > dp48Px || height > dp48Px) sampleSizeFor(width, height, dp48Px, dp48Px) else 1
                if (sampleSize <= 1) {
                    return cached
                }
                val sample = sampleSize.toFloat()
                var scaledWidth = Math.round(width / sample)
                val scaledHeight = Math.round(height / sample)
                if (scaledWidth == 0) {
                    scaledWidth = 1
                }
                return scaleBitmap(scaledWidth, if (scaledHeight != 0) scaledHeight else 1, cached)
            }
        }
        return null
    }

    @JvmStatic
    fun appIcon(context: Context?, sourceDir: String?): Bitmap? {
        var packageArchiveInfo: PackageInfo?
        if (context == null || sourceDir.isNullOrEmpty()) return null
        val packageManager = context.packageManager ?: return null
        try {
            packageArchiveInfo =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.getPackageArchiveInfo(
                    sourceDir,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
                ) else packageManager.getPackageArchiveInfo(sourceDir, PackageManager.GET_ACTIVITIES)
        } catch (_: Exception) {
            packageArchiveInfo = null
        }
        if (packageArchiveInfo == null) return null
        val applicationInfo = packageArchiveInfo.applicationInfo ?: return null
        applicationInfo.sourceDir = sourceDir
        applicationInfo.publicSourceDir = sourceDir
        return drawableToBitmap(MainApp.dp48, applicationInfo.loadIcon(packageManager))
    }

    @JvmStatic
    fun imageSize(context: Context, input: String?): SizeItem? {
        var inputStreamOpenInputStream: InputStream?
        var sizeItem: SizeItem? = null
        if (input.isNullOrEmpty()) {
            return null
        }
        try {
            inputStreamOpenInputStream =
                context.contentResolver.openInputStream(Uri.parse(input))
            try {
                val options = BitmapFactory.Options()
                options.inJustDecodeBounds = true
                BitmapUtil.decodeStream(inputStreamOpenInputStream, options)
                sizeItem = SizeItem(options.outWidth, options.outHeight)
            } catch (e: Exception) {
                AppLog.skipped("ImageUtil.imageSize", e)
            }
        } catch (_: Exception) {
            inputStreamOpenInputStream = null
        }
        if (inputStreamOpenInputStream != null) {
            try {
                inputStreamOpenInputStream.close()
            } catch (_: Exception) {
            }
        }
        return sizeItem
    }

    @JvmStatic
    fun childBitmap(childItem: ChildItem, withThumb: Boolean): Bitmap? {
        if (childItem.path.isNullOrEmpty()) {
            return null
        }
        if (withThumb) {
            val bitmap = cachedBitmapAny(childItem.path)
            if (isBitmapOk(bitmap)) {
                return bitmap
            }
        }
        val path = childItem.path
        if (path.isNullOrEmpty()) {
            return null
        }
        try {
            val options = BitmapFactory.Options()
            options.inJustDecodeBounds = true
            try {
                BitmapFactory.decodeFile(path, options)
            } catch (e: Exception) {
                AppLog.skipped("ImageUtil.childBitmap", e)
            } catch (_: OutOfMemoryError) {
            }
            val outWidth = options.outWidth
            val dp48Px: Int = MainApp.dp48
            if (outWidth > dp48Px || options.outHeight > dp48Px) {
                options.inSampleSize = sampleSizeFor(outWidth, options.outHeight, dp48Px, dp48Px)
            }
            options.inJustDecodeBounds = false
            return BitmapFactory.decodeFile(path, options)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun childThumbCached(context: Context?, childItem: ChildItem?): Bitmap? {
        if (childItem == null) {
            return null
        }
        if (childItem.path.isNullOrEmpty()) {
            return null
        }
        if (childItem.filePath.isNullOrEmpty()) {
            childItem.filePath = cacheFilePathFor(context, childItem.path)
        }
        val filePath = childItem.filePath
        if (filePath != null && File(filePath).length() > 0) {
            return BitmapUtil.decodeFile(filePath)
        }
        val bitmap = videoFrameBitmap(context, childItem.path)
        saveBitmapPng(context, bitmap, childItem.filePath)
        return bitmap
    }

    @JvmStatic
    @OptIn(kotlin.contracts.ExperimentalContracts::class)
    fun isBitmapOk(bitmap: Bitmap?): Boolean {
        kotlin.contracts.contract { returns(true) implies (bitmap != null) }
        return bitmap != null && !bitmap.isRecycled() && bitmap.width != 0 && bitmap.height != 0
    }

    @JvmStatic
    fun videoFrameBitmap(context: Context?, input: String?): Bitmap? {
        var bitmap: Bitmap?
        var frameAtTime: Bitmap?
        if (context != null && !input.isNullOrEmpty()) {
            try {
                val mediaMetadataRetriever = MediaMetadataRetriever()
                try {
                    mediaMetadataRetriever.setDataSource(context, Uri.parse(input))
                    mediaMetadataRetriever.extractMetadata(1)
                    frameAtTime = mediaMetadataRetriever.getFrameAtTime(1000000L, MediaMetadataRetriever.OPTION_CLOSEST)
                } catch (_: Exception) {
                    frameAtTime = null
                } catch (_: OutOfMemoryError) {
                    frameAtTime = null
                }
                releaseRetriever(mediaMetadataRetriever)
                if (isBitmapOk(frameAtTime)) {
                    if (frameAtTime.width > MainApp.dp48 || frameAtTime.height > MainApp.dp48) {
                        val width = frameAtTime.width
                        val height = frameAtTime.height
                        val dp48Px: Int = MainApp.dp48
                        val sampleSize = sampleSizeFor(width, height, dp48Px, dp48Px)
                        if (sampleSize > 1) {
                            val sample = sampleSize.toFloat()
                            var scaledWidth = Math.round(frameAtTime.width / sample)
                            var scaledHeight = Math.round(frameAtTime.height / sample)
                            if (scaledWidth == 0) {
                                scaledWidth = 8
                            }
                            if (scaledHeight == 0) {
                                scaledHeight = 8
                            }
                            bitmap = scaleBitmap(scaledWidth, scaledHeight, frameAtTime)
                            try {
                                frameAtTime.recycle()
                            } catch (_: Exception) {
                            } catch (_: OutOfMemoryError) {
                            }
                            if (isBitmapOk(bitmap)) {
                                return bitmap
                            }
                        }
                    }
                    return frameAtTime
                }
            } catch (_: Exception) {
                bitmap = null
            } catch (_: OutOfMemoryError) {
                bitmap = null
            }
        }
        return null
    }

    @JvmStatic
    fun animateIcon(context: Context?, view: View?, animRes: Int, tagValue: Boolean) {
        if (view != null) {
            if (animRes == R.anim.ic_rotate_in) {
                if (view.visibility == View.VISIBLE) {
                    view.setTag(tagValue)
                    view.clearAnimation()
                    return
                }
            } else if (animRes == R.anim.ic_rotate_out && view.visibility != View.VISIBLE) {
                view.setTag(tagValue)
                view.clearAnimation()
                return
            }
            val animationLoadAnimation = AnimationUtils.loadAnimation(context, animRes) ?: return
            animationLoadAnimation.setAnimationListener(HideAfterAnimation(view))
            view.setTag(tagValue)
            view.clearAnimation()
            view.setVisibility(View.VISIBLE)
            view.startAnimation(animationLoadAnimation)
        }
    }

    @JvmStatic
    fun sampleSizeFor(width: Int, outHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        val halfWidth = width / 2
        val halfHeight = outHeight / 2
        var index = 1
        while (halfWidth / index > reqWidth && halfHeight / index > reqHeight) {
            index = index shl 1
        }
        if (index < 1) {
            return 1
        }
        return index
    }

    @JvmStatic
    fun zoneIconList(iconSet: Int, articleA: Boolean): IntArray {
        var order: String? = null
        if (iconSet == 0) {
            val linkPopupValues = DialogSetPopup.popupValues
            order = ZoneSettings.linkOrder.value
        } else {
            val imagePopupValues = DialogSetPopup.popupValues
            order = ZoneSettings.imgOrder.value
        }
        val icons = IntArray(12)
        var index = 0
        if (articleA) {
            while (index < 12) {
                val next = index + 1
                icons[index] = next
                index = next
            }
        } else {
            val parts: Array<String?>? =
                if (!order.isNullOrEmpty()) order.split("/".toRegex())
                    .dropLastWhile { it.isEmpty() }.toTypedArray() else null
            if (parts == null || parts.size != 12) {
                if (iconSet == 0) {
                    ZoneSettings.editLocal { set(ZoneSettings.linkOrder, "") }
                } else {
                    ZoneSettings.editLocal { set(ZoneSettings.imgOrder, "") }
                }
                while (index < 12) {
                    val nextIcon = index + 1
                    icons[index] = nextIcon
                    index = nextIcon
                }
            } else {
                while (index < 12) {
                    icons[index] = parseIntSafe(parts[index])
                    index++
                }
            }
        }
        return icons
    }

    @JvmStatic
    fun refreshZoneIcons(context: Context?) {
        if (context == null || !ZoneSettings.backPlay.value) {
            return
        }
        Background.run(context, RefreshZoneNotiTask(context))
    }

    @JvmStatic
    fun bitmapToStream(bitmap: Bitmap?): ByteArrayInputStream? {
        if (!isBitmapOk(bitmap)) {
            return null
        }
        val byteArrayOutputStream = ByteArrayOutputStream()
        bitmap.compress(CompressFormat.PNG, 0, byteArrayOutputStream)
        return ByteArrayInputStream(byteArrayOutputStream.toByteArray())
    }

    @JvmStatic
    fun imageCountChanged(imgCntItem: ImgCntItem?, lastType: Int, newType: Int): Boolean {
        if (imgCntItem == null) {
            return true
        }
        if (imgCntItem.jpgCount > 0) {
            if (((lastType and 2) == 2) != ((newType and 2) == 2)) {
                return true
            }
        }
        if (imgCntItem.pngCount > 0) {
            if (((lastType and 4) == 4) != ((newType and 4) == 4)) {
                return true
            }
        }
        if (imgCntItem.gifCount > 0) {
            if (((lastType and 8) == 8) != ((newType and 8) == 8)) {
                return true
            }
        }
        if (imgCntItem.webpCount > 0) {
            if (((lastType and 16) == 16) != ((newType and 16) == 16)) {
                return true
            }
        }
        if (imgCntItem.otherCount > 0) {
            if (((lastType and 32) == 32) != ((newType and 32) == 32)) {
                return true
            }
        }
        if (imgCntItem.noExtCount > 0) {
            if (((lastType and 64) == 64) != ((newType and 64) == 64)) {
                return true
            }
        }
        return false
    }

    /**
     * Stored icon/thumbnail for a list item: `i` is the list type, `id` the row id, `str` the path.
     */
    @JvmStatic
    fun loadAlbumThumb(listType: Int, id: Long, context: Context?, black: String?): Bitmap? {
        if (context == null) {
            return null
        }
        val secret = ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()
        when (listType) {
            ListKind.ALBUM_RECORDS -> return if (id > 0) iconById(
                DbBookAlbum.get(context).writableDatabase,
                "DbBookAlbum_table",
                id
            ) else null

            ListKind.PDF_RECORDS -> return if (id > 0) iconById(
                DbBookPdf.get(context).writableDatabase,
                "DbBookPdf_table",
                id
            ) else null

            ListKind.ARCHIVE_RECORDS -> return if (id > 0) iconById(
                DbBookCmp.get(context).writableDatabase,
                "DbBookCmp_table",
                id
            ) else null

            ListKind.BOOKMARKS -> {
                if (id > 0) {
                    return iconById(
                        DbBookWeb.get(context).writableDatabase,
                        "DbBookWeb_table",
                        id
                    )
                }
                if (black.isNullOrEmpty()) {
                    return null
                }
                return ImageUtil.iconWhere(
                    DbBookWeb.get(context).writableDatabase,
                    "DbBookWeb_table",
                    "_secret=? AND _path=?",
                    arrayOf<String?>(secret, black),
                    0
                )
            }

            ListKind.HISTORY, ListKind.TAB_BAR -> return DbBookIcon.iconOf(context, shortHostOf(black))
            ListKind.DOWNLOADS -> return if (id > 0) iconById(
                DbBookPage.get(context).writableDatabase,
                "DbBookPage_table",
                id
            ) else null

            ListKind.QUICK_ACCESS -> {
                if (black.isNullOrEmpty()) {
                    return null
                }
                return ImageUtil.iconWhere(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    "_secret=? AND _path=?",
                    arrayOf<String?>(secret, black),
                    1
                )
            }

            ListKind.PASSWORDS -> return DbBookPass.iconOf(context, black)
            ListKind.SEARCH_HISTORY -> {
                if (black.isNullOrEmpty()) {
                    return null
                }
                return ImageUtil.iconWhere(
                    DbBookSearch.get(context).writableDatabase,
                    "DbBookSearch_table",
                    "_text=?",
                    arrayOf<String?>(black),
                    1
                )
            }

            ListKind.TAB_THUMBNAILS -> return thumbById(context, id)
            ListKind.FILES -> {
                if (black.isNullOrEmpty()) {
                    return null
                }
                return ImageUtil.iconWhere(
                    DbBookPage.get(context).writableDatabase,
                    "DbBookPage_table",
                    "_secret=? AND _path=?",
                    arrayOf<String?>(secret, black),
                    0
                )
            }

            else -> return null
        }
    }

    private fun iconById(db: SQLiteDatabase?, table: String?, id: Long): Bitmap? {
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.queryById(db, table, arrayOf<String?>("_icon"), id)
            return iconFromCursor(cursor, 0)
        } catch (_: Exception) {
            return null
        } finally {
            cursor?.close()
        }
    }

    private fun iconWhere(
        db: SQLiteDatabase?,
        table: String?,
        selection: String?,
        args: Array<String?>?,
        minLength: Int
    ): Bitmap? {
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(db, table, arrayOf<String?>("_icon"), selection, args, null)
            return iconFromCursor(cursor, minLength)
        } catch (_: Exception) {
            return null
        } finally {
            cursor?.close()
        }
    }

    /** Decodes the `_icon` blob of the first row if it is longer than `minLength` bytes.  */
    private fun iconFromCursor(cursor: Cursor?, minLength: Int): Bitmap? {
        if (cursor == null || !cursor.moveToFirst()) {
            return null
        }
        val blob = cursor.getBlob(cursor.getColumnIndex("_icon"))
        if (blob == null || blob.size <= minLength) {
            return null
        }
        return BitmapUtil.decodeBytes(blob, blob.size)
    }

    @JvmStatic
    fun scaleBitmap(width: Int, height: Int, bitmap: Bitmap?): Bitmap? {
        if (!isBitmapOk(bitmap)) {
            return null
        }
        try {
            return Bitmap.createScaledBitmap(bitmap, width, height, true)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun moreIconFor(color: Int, dark: Boolean): Int {
        if (barInk(color) == 0) {
            return if (dark) R.drawable.outline_more_vert_black_24 else MainConst.mainMenuIconsBlack[2]
        }
        return if (dark) R.drawable.outline_more_vert_dark_24 else MainConst.mainMenuIconsDark[2]
    }

    @JvmStatic
    fun backupBitmap(context: Context?, backdropLandscape: Boolean): Bitmap? {
        val backDir = backupDirPath(context, SyncSettings.secretMode.value, backdropLandscape)
        if (backDir.isNullOrEmpty()) {
            return null
        }
        return ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, backDir))
    }

    @JvmStatic
    fun iconResFor(id: Int, barColor: Int): Int {
        // a button group (ui/browser/BarGroups) shows its lead button's icon; an empty one (or the editor's "Group" tile) a stack
        if (ch.opumlabs.opumbrowser.ui.browser.BarGroups.isGroup(id) || id == ch.opumlabs.opumbrowser.ui.browser.BarGroups.NEW) {
            val lead = if (id == ch.opumlabs.opumbrowser.ui.browser.BarGroups.NEW) 0 else ch.opumlabs.opumbrowser.ui.browser.BarGroups.lead(id)
            if (lead != 0) return iconResFor(lead, barColor)
            return if (barInk(barColor) == 0) R.drawable.outline_layers_black_24 else R.drawable.outline_layers_dark_24
        }
        // a family of actions (MenuCatalog.families) has an icon of its own
        ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.family(id)?.let { return if (barInk(barColor) == 0) it.icon else it.iconDark }
        // a light custom bar colour gets the dark icons of the light bar
        val colour = barInk(barColor)
        var found = false
        if (colour == 0) {
            if (id < 0 || id >= MainConst.mainMenuIconsBlack.size) {
                return MainConst.mainMenuIconsBlack[0]
            }
        } else if (id < 0 || id >= MainConst.mainMenuIconsDark.size) {
            return MainConst.mainMenuIconsDark[0]
        }
        if (id == 6) {
            val hideImage = ZoneSettings.hideImage.value
            if (colour == 0) {
                return if (hideImage) R.drawable.outline_image_black_24 else MainConst.mainMenuIconsBlack[id]
            }
            return if (hideImage) R.drawable.outline_image_dark_24 else MainConst.mainMenuIconsDark[id]
        }
        if (id == 21) {
            val secretMode = SyncSettings.secretMode.value
            if (colour == 0) {
                return if (secretMode) R.drawable.outline_mood_black_24 else MainConst.mainMenuIconsBlack[id]
            }
            return if (secretMode) R.drawable.outline_mood_dark_24 else MainConst.mainMenuIconsDark[id]
        }
        if (id != 22) {
            return if (colour == 0) MainConst.mainMenuIconsBlack[id] else MainConst.mainMenuIconsDark[id]
        }
        if (AppState.darkUi && AppState.darkWeb) {
            found = true
        }
        if (colour == 0) {
            return if (found) R.drawable.outline_sunny_black_24 else MainConst.mainMenuIconsBlack[id]
        }
        return if (found) R.drawable.outline_sunny_dark_24 else MainConst.mainMenuIconsDark[id]
    }

    @JvmStatic
    fun backupBitmapCopy(context: Context?, backdropLandscape: Boolean): Bitmap? {
        if (backdropLandscape) {
            val copyPath = backupDirPath2(context, SyncSettings.secretMode.value, true)
            if (!copyPath.isNullOrEmpty() && !File(copyPath).exists()) {
                copyFile(backupDirPath2(context, SyncSettings.secretMode.value, false), copyPath)
            }
        }
        val landPath = backupDirPath(context, SyncSettings.secretMode.value, backdropLandscape)
        if (landPath.isNullOrEmpty()) {
            return null
        }
        val cacheKey = ch.opumlabs.opumbrowser.glide.ImageCache.key(0, landPath)
        val bitmap = BitmapUtil.decodeFile(landPath)
        if (isBitmapOk(bitmap)) {
            ch.opumlabs.opumbrowser.glide.ImageCache.put(cacheKey, bitmap)
            // the glass look's frosted bars and cards drawn before the picture was there draw again
            Glass.pictureLoaded()
        }
        return bitmap
    }

    @JvmStatic
    fun menuLabelAt(id: Int): Int {
        if (id >= 0) {
            val menuNames = MainConst.mainMenuNames
            if (id < menuNames.size) {
                if (id == 6) {
                    return if (ZoneSettings.hideImage.value) R.string.show_image else menuNames[id]
                }
                if (id == 21) {
                    return if (SyncSettings.secretMode.value) R.string.normal_mode else menuNames[id]
                }
                if (id == 22) {
                    return if (AppState.darkUi && AppState.darkWeb) R.string.day_mode else menuNames[id]
                }
                return menuNames[id]
            }
        }
        return MainConst.mainMenuNames[0]
    }

    @JvmStatic
    fun siteIcon(context: Context?, address: String?): Bitmap? {
        if (context == null || address.isNullOrEmpty()) {
            return null
        }
        val shortHost = UrlUtil.shortHostOf(address)
        if (shortHost.isNullOrEmpty()) {
            return null
        }
        val bitmap = cachedIcon(shortHost)
        if (isBitmapOk(bitmap)) {
            return bitmap
        }
        val icon = DbBookIcon.iconOf(context, shortHost)
        if (isBitmapOk(icon)) {
            return icon
        }
        val hosts =
            arrayOf("google.com", "youtube.com", "facebook.com", "instagram.com", "x.com")
        val icons = intArrayOf(
            R.drawable.baseline_search_google,
            R.drawable.baseline_search_youtube,
            R.drawable.ic_facebook,
            R.drawable.ic_instagram,
            R.drawable.ic_twitter
        )
        for (index in 0..4) {
            if (shortHost.endsWith(hosts[index])) {
                return BitmapUtil.decodeResource(context.resources, icons[index])
            }
        }
        return null
    }

    @JvmStatic
    fun cachedIcon(url: String?): Bitmap? {
        if (url.isNullOrEmpty()) {
            return null
        }
        return ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url))
    }

    @JvmStatic
    fun menuIconDarkAt(id: Int, color: Int): Int {
        if (color == 0) {
            if (id >= 0) {
                val blackIcons = MainConst.mainMenuIconsBlack
                if (id < blackIcons.size) {
                    return blackIcons[id]
                }
            }
            return MainConst.mainMenuIconsBlack[0]
        }
        if (id >= 0) {
            val darkIcons = MainConst.mainMenuIconsDark
            if (id < darkIcons.size) {
                return darkIcons[id]
            }
        }
        return MainConst.mainMenuIconsDark[0]
    }

    @JvmStatic
    fun menuIconAt(id: Int): Int {
        if (id >= 0) {
            val menuNames = MainConst.mainMenuNames
            if (id < menuNames.size) {
                return menuNames[id]
            }
        }
        return MainConst.mainMenuNames[0]
    }

    @JvmStatic
    fun saveBitmapPng(context: Context?, bitmap: Bitmap?, filePath: String?): Boolean {
        if (isBitmapOk(bitmap)) {
            return saveBitmap(
                context,
                bitmap,
                filePath,
                if (bitmap.hasAlpha()) CompressFormat.PNG else CompressFormat.JPEG
            )
        }
        return false
    }

    @JvmStatic
    fun saveBitmap(
        context: Context?,
        bitmap: Bitmap?,
        path: String?,
        compressFormat: CompressFormat
    ): Boolean {
        var outputStream: OutputStream?
        var found = false
        if (context != null && isBitmapOk(bitmap)) {
            if (path.isNullOrEmpty()) {
                return false
            }
            try {
                outputStream = openOutput(context, path, false)
                try {
                    if (outputStream != null) {
                        bitmap.compress(compressFormat, 100, outputStream)
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("ImageUtil.saveBitmap", e)
                }
            } catch (_: Exception) {
                outputStream = null
            }
            if (outputStream != null) {
                try {
                    outputStream.close()
                } catch (_: Exception) {
                }
            }
        }
        return found
    }

    @JvmStatic
    fun embeddedPictureOf(context: Context?, input: String?): ByteArray? {
        var embeddedPicture: ByteArray?
        if (context != null && !input.isNullOrEmpty()) {
            val mediaMetadataRetriever = MediaMetadataRetriever()
            try {
                mediaMetadataRetriever.setDataSource(context, Uri.parse(input))
                embeddedPicture = mediaMetadataRetriever.embeddedPicture
            } catch (_: Exception) {
                embeddedPicture = null
            }
            releaseRetriever(mediaMetadataRetriever)
            if (embeddedPicture != null) {
                return embeddedPicture
            }
        }
        return null
    }

    @JvmStatic
    fun childThumb2(context: Context?, childItem: ChildItem): Bitmap? {
        var decoded: Bitmap? = null
        if (childItem.path.isNullOrEmpty()) {
            return null
        }
        if (childItem.filePath.isNullOrEmpty()) {
            childItem.filePath = cacheFilePathFor(context, childItem.path)
        }
        val filePath = childItem.filePath
        if (filePath != null && File(filePath).length() > 0) {
            return BitmapUtil.decodeFile(filePath)
        }
        val path = childItem.path
        val bytes: ByteArray? = if (!path.isNullOrEmpty()) embeddedPictureOf(context, path) else null
        if (!path.isNullOrEmpty() && bytes != null && bytes.isNotEmpty()) {
            try {
                val options = BitmapFactory.Options()
                options.inJustDecodeBounds = true
                BitmapUtil.decodeBytesWith(bytes, bytes.size, options)
                val outWidth = options.outWidth
                val dp48Px: Int = MainApp.dp48
                if (outWidth > dp48Px || options.outHeight > dp48Px) {
                    options.inSampleSize = sampleSizeFor(outWidth, options.outHeight, dp48Px, dp48Px)
                }
                options.inJustDecodeBounds = false
                decoded = BitmapUtil.decodeBytesWith(bytes, bytes.size, options)
            } catch (e: Exception) {
                AppLog.skipped("ImageUtil.childThumb2", e)
            }
        }
        saveBitmapPng(context, decoded, childItem.filePath)
        return decoded
    }

    @JvmStatic
    fun resourceBitmap(context: Context?, baselineErrorGray: Int): Bitmap? {
        try {
            val url = baselineErrorGray.toString()
            val bitmap = cachedIcon(url)
            if (isBitmapOk(bitmap)) {
                return bitmap
            }
            if (context == null) {
                return null
            }
            val fallback = BitmapUtil.decodeResource(context.resources, baselineErrorGray)
            cacheIcon(url, fallback)
            return fallback
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun svgToBitmap(inputStream: InputStream?): Bitmap? {
        try {
            return drawableToBitmap(0, PictureDrawable(SVG.getFromInputStream(inputStream).renderToPicture()))
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }
}
