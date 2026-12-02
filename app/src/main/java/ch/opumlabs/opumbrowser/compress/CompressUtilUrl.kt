package ch.opumlabs.opumbrowser.compress

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil

import java.io.InputStream
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class CompressUtilUrl(context: Context?, path: String?, referer: String?) : Compress(context, path, referer) {
    var entryNames: ArrayList<String?>? = null

    override fun load() {
        var index = 0
        entryTotal = 0
        this.entryNames = null
        val imageType = AlbumSettings.imageType.value
        if (imageType != 0) {
            val context = this.context
            if (imageType == 126) {
                val urls: ArrayList<String?>? = instance(context).urls
                this.entryNames = urls
                entryTotal = if (urls != null) urls.size else 0
                return
            }
            val urls: ArrayList<String?>? = instance(context).urls
            if (urls.isNullOrEmpty()) {
                return
            }
            val typeFlags = AlbumSettings.imageType.value
            val entryNames: ArrayList<String?> = ArrayList()
            val sortedUrls: ArrayList<String?> = ArrayList(urls)
            val loadType = this.loadType
            if (loadType == 1) {
                val size = sortedUrls.size
                while (index < size) {
                    val rawUrl = sortedUrls[index]
                    index++
                    val url = rawUrl
                    if ((typeFlags and 2) == 2) {
                        entryNames.add(url)
                    }
                }
            } else if (loadType == 2) {
                val size = sortedUrls.size
                while (index < size) {
                    val url = sortedUrls[index]
                    index++
                    if ((typeFlags and 16) == 16) {
                        entryNames.add(url)
                    }
                }
            } else {
                val size = sortedUrls.size
                while (index < size) {
                    val urlText = sortedUrls[index]
                    index++
                    val ext = FileNames.fileExtFromName(urlText, true)
                    if (ext.isNullOrEmpty()) {
                        if ((typeFlags and 64) == 64) {
                            entryNames.add(urlText)
                        }
                    } else if (ext == "jpg") {
                        if ((typeFlags and 2) == 2) {
                            entryNames.add(urlText)
                        }
                    } else if (ext == "png") {
                        if ((typeFlags and 4) == 4) {
                            entryNames.add(urlText)
                        }
                    } else if (ext == "gif") {
                        if ((typeFlags and 8) == 8) {
                            entryNames.add(urlText)
                        }
                    } else if (ext == "webp") {
                        if ((typeFlags and 16) == 16) {
                            entryNames.add(urlText)
                        }
                    } else if ((typeFlags and 32) == 32) {
                        entryNames.add(urlText)
                    }
                }
            }
            if (entryNames.isEmpty()) {
                return
            }
            this.entryNames = entryNames as ArrayList<String?>?
            entryTotal = entryNames.size
        }
    }

    override fun entryCount(): Int {
        return entryTotal
    }

    override fun syncNames() {
        val urls: ArrayList<String?>? = instance(context).urls
        val entryNames = this.entryNames
        if (urls == null || entryNames == null || urls.size != entryNames.size) {
            return
        }
        for (index in 0..<urls.size) {
            entryNames[index] = urls[index]
        }
    }

    override fun setNameAt(index: Int, name: String?) {
        val entryNames = this.entryNames
        if (entryNames == null || index < 0 || index >= entryNames.size) {
            return
        }
        entryNames.set(index, name)
    }

    override fun replaceName(index: Int, url: String?, name: String?) {
        val entryNames = this.entryNames
        if (entryNames == null || index < 0 || index >= entryNames.size) {
            return
        }
        entryNames.set(index, name)
        instance(context).addUrl(url, name)
    }

    override fun release() {
        super.release()
        entryNames = null
    }

    override fun albumCount(): Int {
        return entryTotal
    }

    override fun albumIndexOf(name: String?): Int {
        val names: ArrayList<String?>? = if (name.isNullOrEmpty()) null else entryNames
        if (name.isNullOrEmpty() || names.isNullOrEmpty()) {
            return -1
        }
        return names.indexOf(name)
    }

    override fun albumItemAt(index: Int): ChildItem? {
        return null
    }

    override fun albumItems(): MutableList<ChildItem?>? {
        return null
    }

    override fun indexOfName(name: String?): Int {
        val names: ArrayList<String?>? = if (name.isNullOrEmpty()) null else entryNames
        if (name.isNullOrEmpty() || names.isNullOrEmpty()) {
            return -1
        }
        return names.indexOf(name)
    }

    override fun nameAt(index: Int): String? {
        val entryNames = this.entryNames
        val name =
            if (entryNames == null || index < 0 || index >= entryNames.size) null else entryNames[index]
        return if (name != null) name else path
    }

    override fun bitmapAt(index: Int): Bitmap? {
        var inputStream: InputStream?
        var bitmap: Bitmap? = null
        val names: ArrayList<String?>? = if (this.context != null) entryNames else null
        if (this.context != null && names != null && index >= 0 && index < names.size) {
            val address = names[index]
            if (!address.isNullOrEmpty()) {
                val options = BitmapFactory.Options()
                options.inSampleSize = 4
                val context = this.context
                val referer = this.referer
                if (context != null) {
                    try {
                        inputStream = ch.opumlabs.opumbrowser.glide.ViewItemLoader.openStream(context, address, referer)
                    } catch (_: Exception) {
                        inputStream = null
                    }
                    if (inputStream != null) {
                        bitmap = if (Compress.isSvgName(
                                FileNames.guessDownloadName(
                                    address,
                                    null,
                                    null,
                                    true
                                )
                            )
                        ) ImageUtil.svgToBitmap(inputStream) else BitmapUtil.decodeStream(inputStream, options)
                        try { inputStream.close() } catch (_: Exception) {}
                    }
                }
            }
        }
        return bitmap
    }
}
