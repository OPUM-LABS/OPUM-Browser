package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchHolder
import ch.opumlabs.opumbrowser.list.ListKind
import java.util.ArrayList
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.PictureDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.util.Executors
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.view.GlideRequest
import ch.opumlabs.opumbrowser.view.GlideRequests


class MainListLoader(var context: Context?, var withThumb: Boolean, var listener: ListLoadListener?) {
    private var queue: ArrayList<LoadItem>? = null

    /** Drops the icons still waiting to load. */
    fun clearQueue() {
        queue = null
    }
    var glideRequests: GlideRequests? = null
    var mainHandler: Handler? = Handler(Looper.getMainLooper())
    var running: Boolean = false
    var doneItem: ChildItem? = null
    var doneView: View? = null
    var doneBitmap: Bitmap? = null
    var packageManager: PackageManager? = null

    internal inner class LoadTask : Runnable {
        /**
         * Takes the next queued row that is still on screen, loads its thumbnail/favicon
         * in the background and hands it to the UI thread.
         * Off the UI thread it only reads the row view's tag (the position check); the view itself is used by
         * [DeliverItemTask] on the UI thread, and the next load starts only after that delivery, so the `done*` fields
         * are never overwritten early.
         */
        @android.annotation.SuppressLint("ThreadConstraint")
        override fun run() {
            if (mainHandler == null) {
                return
            }
            var item: ChildItem? = null
            var view: View? = null
            try {
                val pending = queue
                if (pending == null || pending.isEmpty()) {
                    running = false
                    return
                }
                val it = pending.iterator()
                while (it.hasNext()) {
                    if (queue == null) {
                        running = false
                        return
                    }
                    val loadItem: LoadItem? = it.next()
                    it.remove()
                    if (loadItem == null || loadItem.childItem == null || loadItem.view == null) {
                        continue
                    }
                    if (isStillBound(loadItem.view?.tag, loadItem.childItem)) {
                        item = loadItem.childItem
                        view = loadItem.view
                        break
                    }
                }
            } catch (_: Exception) {
                item = null
                view = null
            }
            if (item == null || view == null) {
                running = false
                return
            }
            var bitmap: Bitmap? = null
            try {
                bitmap = load(this@MainListLoader, item)
            } catch (e: Exception) {
                AppLog.skipped("MainListLoader.run", e)
            }
            if (ImageUtil.isBitmapOk(bitmap)) {
                cache(item, bitmap)
            }
            doneItem = item
            doneView = view
            doneBitmap = bitmap
            if (mainHandler != null) {
                mainHandler?.post(deliverItemTask())
            }
        }

        /** True if the row view still shows `item` (views are recycled while scrolling).  */
        private fun isStillBound(tag: Any?, item: ChildItem?): Boolean {
            if (tag == null || item == null) {
                return false
            }
            if (tag is SearchHolder) {
                return (tag).itemPos == item.position
            }
            if (tag is Int) {
                return tag == item.position
            }
            if (tag is RecyclerView.ViewHolder) {
                return tag.bindingAdapterPosition == item.position
            }
            return false
        }

        @Throws(Exception::class)
        private fun load(loader: MainListLoader?, item: ChildItem?): Bitmap? {
            if (loader == null) {
                return null
            }
            val context = loader.context
            if (item == null) {
                return null
            }
            when (item.itemType) {
                1 -> {
                    val glideRequests = loader.glideRequests
                    if (glideRequests == null) {
                        return ImageUtil.childBitmap(item, loader.withThumb)
                    }
                    val executor = Executors.directExecutor()
                    val size: Int = MainApp.dp48
                    if (isSvgName(item.name)) {
                        val request =
                            (glideRequests.`as`(PictureDrawable::class.java) as GlideRequest<*>).load(item.path)
                        val builder = request.override(size, size)
                        val target = builder.submit()
                        return ImageUtil.drawableToBitmap(size, target.get() as PictureDrawable?)
                    }
                    val request = (glideRequests.asBitmap() as GlideRequest<*>).load(item.path)
                    val builder = request.override(size, size)
                    val target = builder.submit()
                    return target.get() as Bitmap?
                }

                2 -> return ImageUtil.childThumbCached(context, item)
                3 -> return ImageUtil.childThumb2(context, item)
                4 -> return ImageUtil.childThumb(context, item)
                6 -> {
                    val resolveInfo = item.resolveInfo
                    if (resolveInfo != null) {
                        val packageManager = loader.packageManager
                            ?: (context ?: return null).packageManager.also { loader.packageManager = it }
                        return ImageUtil.drawableToBitmap(MainApp.dp48, resolveInfo.loadIcon(packageManager))
                    }
                    return ImageUtil.appIcon(context, item.path)
                }

                8 -> return item.compress?.bitmapAt(item.position)
                11 -> return ImageUtil.loadAlbumThumb(item.listType, item.id, context, item.path)
                else -> return null
            }
        }

        private fun cache(item: ChildItem, bitmap: Bitmap?) {
            if (item.listType == ListKind.QUICK_ACCESS) {
                cacheListIcon(item.path, bitmap, item.isSecret)
                return
            }
            if (item.path.isNullOrEmpty()) {
                return
            }
            if (item.itemType == 11 && (item.listType == ListKind.HISTORY || item.listType == ListKind.TAB_BAR)) {
                ImageUtil.cacheIcon(UrlUtil.shortHostOf(item.path), bitmap)
                return
            }
            val key = ch.opumlabs.opumbrowser.glide.ImageCache.key(2, item.path)
            ch.opumlabs.opumbrowser.glide.ImageCache.put(key, bitmap)
        }
    }

    private fun deliverItemTask(): Runnable {
        return Runnable {
            if (mainHandler == null) {
                return@Runnable
            }
            val childItem = doneItem
            val view = doneView
            val bitmap = doneBitmap
            doneItem = null
            doneView = null
            doneBitmap = null
            val bitmapOk = ImageUtil.isBitmapOk(bitmap)
            val listLoadListener = listener
            if (bitmapOk) {
                listLoadListener?.onLoaded(childItem, view, bitmap)
            } else if (listLoadListener != null) {
                listLoadListener.onFailed(childItem, view)
            }
            running = false
            startLoading()
        }
    }

    interface ListLoadListener {
        fun onFailed(childItem: ChildItem?, view: View?)

        fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?)
    }

    private class LoadItem {
        var childItem: ChildItem? = null
        var view: View? = null
    }

    fun startLoading() {
        if (mainHandler == null || running) {
            return
        }
        running = true
        val loadTask: LoadTask = LoadTask()
        Background.run(context, loadTask)
    }

    fun enqueue(childItem: ChildItem?, view: View?) {
        if (childItem == null || view == null) {
            return
        }
        try {
            var queue = this.queue
            if (queue == null) {
                queue = ArrayList()
                this.queue = queue
            }
            val loadItem = LoadItem()
            loadItem.childItem = childItem
            loadItem.view = view
            queue.add(loadItem)
            startLoading()
        } catch (e: Exception) {
            AppLog.skipped("MainListLoader.enqueue", e)
        }
    }

    fun release() {
        if (glideRequests != null) {
            glideRequests = null
        }
        queue = null
        listener = null
        WebData.clearHandler(mainHandler)
        mainHandler = null
        doneItem = null
        doneView = null
        doneBitmap = null
        packageManager = null
    }

    companion object {
        @JvmStatic
        fun cachedIconFor(childItem: ChildItem?): Bitmap? {
            if (childItem == null || childItem.path.isNullOrEmpty()) {
                return null
            }
            return if (childItem.itemType == 11 && (childItem.listType == ListKind.HISTORY || childItem.listType == ListKind.TAB_BAR)) ImageUtil.cachedIcon(UrlUtil.shortHostOf(childItem.path)) else ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, childItem.path))
        }

        @JvmStatic
        fun cachedListIcon(path: String?, secret: Boolean): Bitmap? {
            try {
                val key: String? = cacheKey(path, secret)
                if (key.isNullOrEmpty()) {
                    return null
                }
                return ch.opumlabs.opumbrowser.glide.ImageCache.listGet(key)
            } catch (_: Exception) {
                return null
            }
        }

        @JvmStatic
        fun cacheKey(path: String?, secret: Boolean): String? {
            if (path.isNullOrEmpty()) {
                return null
            }
            val sb = StringBuilder().append(path)
            sb.append(if (secret) ".sec" else ".nor")
            return sb.toString()
        }

        @JvmStatic
        fun cacheListIcon(path: String?, bitmap: Bitmap?, secret: Boolean) {
            try {
                val key: String? = cacheKey(path, secret)
                if (key.isNullOrEmpty()) {
                    return
                }
                ch.opumlabs.opumbrowser.glide.ImageCache.listPut(key, bitmap)
            } catch (e: Exception) {
                AppLog.skipped("MainListLoader.cacheListIcon", e)
            }
        }
    }
}
