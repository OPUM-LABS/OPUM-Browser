package ch.opumlabs.opumbrowser.list

import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem

open class ListTask {
    class ListTaskConfig {
        var groups: MutableList<GroupItem?>? = null
        var items: MutableList<ChildItem?>? = null
        var markedIndex: Int = 0
        var folder: String? = null
        var lastIndex: Int = 0
        var addedCount: Int = 0
    }

    interface ListTaskListener {
        fun onStart()

        fun onLoading()

        fun onLoaded()

        fun onDone()

        fun onConfig(listTaskConfig: ListTaskConfig?)
    }

    open class ListTaskSimpleListener : ListTaskListener {
        override fun onStart() {
        }

        override fun onLoading() {
        }

        override fun onLoaded() {
        }

        override fun onDone() {
        }

        override fun onConfig(listTaskConfig: ListTaskConfig?) {
        }
    }

    open fun cancel() {
    }

    open fun currentFolder(): String? {
        return null
    }

    open fun isAlbum(): Boolean {
        return false
    }

    open fun hasThumbs(): Boolean {
        return false
    }

    open fun isBusy(): Boolean {
        return false
    }

    open fun refresh(deepScan: Boolean) {
    }

    open fun load(scan: Boolean, deepScan: Boolean, reload: Boolean) {
    }

    open fun search(query: String?) {
    }

    open fun endSearch() {
    }

    open fun resumeTask() {
    }

    open fun loadPaths(paths: ArrayList<String?>?, checkExists: Boolean) {
    }


    open fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
    }

    open fun loadMarks(force: Boolean, folderPath: String?, checkedIds: ArrayList<Long>?, markedIds: ArrayList<Long>?) {
    }
}
