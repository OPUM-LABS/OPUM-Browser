package ch.opumlabs.opumbrowser.web

import android.content.Context
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.main.MainUtil.fillAllFlags

/**
 * List and selection model of the picture list (WebGridDialog / WebSiteDialog, drawn by [PictureListScreen]):
 * [imageUrls] the image addresses, [selectMode] select mode, [index] the selected flags and [checkedCount] their count, [loadedFlags] / [failedFlags] / [noRefererFlags] / [imageSizes] per-item
 * load state. The RecyclerView adapter part (rows with `MyThumbView` / `MyFadeView` / `MyButtonCheck`) was never
 * attached to a list after the Compose port and was removed on 2026-11-17.
 */
class WebGridAdapter(var context: Context?, var pageUrl: String?, imageTypeParam: Int) {
    var imageUrls: ArrayList<String?>? = null
    var selectMode: Boolean = false
    var checked: BooleanArray? = null
    var checkedCount: Int = 0
    var loadedFlags: BooleanArray? = null
    var failedFlags: BooleanArray? = null
    var noRefererFlags: BooleanArray? = null
    var imageSizes: IntArray? = null
    var imageType: Int

    init {
        this.imageType = imageTypeParam
    }

    fun allChecked(): Boolean {
        val count = itemCount()
        return count != 0 && checkedCount == count
    }

    fun validIndex(index: Int): Boolean {
        val imageUrls = this.imageUrls
        return imageUrls != null && index >= 0 && index < imageUrls.size
    }

    fun clear() {
        imageUrls = null
        pageUrl = null
        checked = null
        checkedCount = 0
        loadedFlags = null
        failedFlags = null
        noRefererFlags = null
        imageSizes = null
    }

    fun setAllChecked(checked: Boolean, refresh: Boolean) {
        var count = itemCount()
        if (count != 0) {
            if (selectMode) {
                val checks = this.checked ?: return
                fillAllFlags(checks, checked)
                if (!checked) {
                    count = 0
                }
                if (count == checkedCount) {
                    return
                } else {
                    checkedCount = count
                }
            }
        }
    }

    fun setSelectMode(index: Int, on: Boolean) {
        if (selectMode != on) {
            selectMode = on
            val count = itemCount()
            if (count == 0) {
                return
            }
            if (selectMode) {
                val booleanArray = BooleanArray(count)
                checked = booleanArray
                fillAllFlags(booleanArray, false)
                if (index >= 0) {
                    val checks = booleanArray
                    if (index < checks.size) {
                        checks[index] = true
                        checkedCount = 1
                    } else {
                        checkedCount = 0
                    }
                } else {
                    checkedCount = 0
                }
            } else {
                checked = null
                checkedCount = 0
            }
        }
    }

    fun setImages(list: ArrayList<String?>?) {
        if (selectMode) {
            return
        }
        imageUrls = list
        val count = itemCount()
        if (count > 0) {
            if (imageType == 0) {
                loadedFlags = null
                failedFlags = BooleanArray(count)
                noRefererFlags = BooleanArray(count)
            } else {
                loadedFlags = BooleanArray(count)
                failedFlags = null
                noRefererFlags = null
            }
            imageSizes = IntArray(count)
        } else {
            loadedFlags = null
            failedFlags = null
            noRefererFlags = null
            imageSizes = null
        }
    }

    fun updateUrl(index: Int, alt: String?) {
        (if (!validIndex(index)) null else imageUrls?.get(index))?.let { url ->
            val isNetwork = URLUtil.isNetworkUrl(alt)
            val loaded: BooleanArray? = if (isNetwork) loadedFlags else null
            if (isNetwork && loaded != null && index >= 0 && index < loaded.size) {
                if (loaded[index] && url == alt) {
                    return
                } else {
                    loaded[index] = true
                }
            }
            imageUrls?.set(index, alt)
            DataUrl.instance(context).addUrl(url, alt)
        }
    }

    fun toggleChecked(index: Int) {
        val checks = checked
        if (checks == null || index < 0 || index >= checks.size) {
            return
        }
        val wasChecked = checks[index]
        val nowChecked = !wasChecked
        val count = itemCount()
        if (count == 0) return
        val checksIfAny = checked ?: return
        if (index < 0 || index >= checksIfAny.size || checksIfAny[index] == nowChecked) return
        checksIfAny[index] = nowChecked
        val checkedCount = this.checkedCount
        if (wasChecked) {
            if (checkedCount > 0) {
                this.checkedCount = checkedCount - 1
            }
        } else if (checkedCount < count) {
            this.checkedCount = checkedCount + 1
        }
    }

    fun mergeUrls(urls: ArrayList<String?>?) {
        val current = imageUrls
        if (current == null || urls == null || urls.size != current.size) {
            return
        }
        val size = urls.size
        val length = loadedFlags?.size ?: 0
        for (index in 0..<size) {
            val url = urls[index]
            val loaded: BooleanArray? = if (URLUtil.isNetworkUrl(url)) loadedFlags else null
            if (URLUtil.isNetworkUrl(url) && loaded != null && index < length) {
                loaded[index] = true
            }
            imageUrls?.set(index, url)
        }
    }

    fun checkedUrls(): ArrayList<String?>? {
        val count = if (checkedCount <= 0) 0 else itemCount()
        if (checkedCount <= 0 || count == 0) {
            return null
        }
        if (allChecked()) {
            return ArrayList<String?>(imageUrls.orEmpty())
        }
        val urls: ArrayList<String?> = ArrayList<String?>()
        var index = 0
        while (index < count) {
            (imageUrls?.get(index))?.let { url ->
                val checks = checked
                if (!(checks == null || index < 0 || index >= checks.size) && (checks[index])) {
                    urls.add(url)
                }
            }
            index++
        }
        return urls
    }

    fun itemCount(): Int {
        val imageUrls = this.imageUrls ?: return 0
        return imageUrls.size
    }
}
