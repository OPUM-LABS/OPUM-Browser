package ch.opumlabs.opumbrowser.main

import android.content.pm.ResolveInfo
import ch.opumlabs.opumbrowser.compress.Compress

class MainItem {
    class ChildItem {
        var time: Long = 0
        var size: Long = 0
        var readSize: Long = 0
        var parentId: Long = 0
        var uid: Long = 0
        var dateText: String? = null
        var subText: String? = null
        var groupIndex: Int = 0
        var position: Int = 0
        var isChecked: Boolean = false
        var isMarked: Boolean = false
        var isEnabled: Boolean = false
        var isSecret: Boolean = false
        var compress: Compress? = null
        var mimeType: String? = null
        var resolveInfo: ResolveInfo? = null
        var blockPerms: Int = 0
        var listType: Int = 0
        var rowType: Int = 0
        var itemType: Int = 0
        var status: Int = 0
        var dir: String? = null
        var dirName: String? = null
        var path: String? = null
        var name: String? = null
        var namespace: String? = null
        var author: String? = null
        var isDir: Boolean = false
        var groupKey: String? = null
        var sortName: String? = null
        var lowerName: String? = null
        var sortExt: String? = null
        var order: Long = 0
        var url: String? = null
        var referer: String? = null
        /** A download's version and checksums ([ch.opumlabs.opumbrowser.down.DownCheck.encode]). */
        var check: String? = null
        var count: Int = 0
        var index: Int = 0
        var page: Int = 0
        var iconColor: Int = 0
        var iconRes: Int = 0
        var badge: String? = null
        var id: Long = 0
        var filePath: String? = null
    }

    class GroupItem {
        var title: String? = null
        var itemCount: Int = 0
        var groupPos: Int = 0
        var checkedCount: Int = 0
        var allChecked: Boolean = false
    }

    class ViewItem {
        var itemType: Int = 0
        var compress: Compress? = null
        var position: Int = 0
        var url: String? = null
        var referer: String? = null
        var filePath: String? = null
        var cacheType: Int = 0
        var iconUrl: String? = null
    }
}
