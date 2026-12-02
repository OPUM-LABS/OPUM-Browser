package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.list.FileKind
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.pref.PrefList
import ch.opumlabs.opumbrowser.pref.PrefUtil
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetButtons
import ch.opumlabs.opumbrowser.ui.browser.SheetChoiceRow

/**
 * Sort options of a list screen ([sortTypeParam] = the list type: files, albums, cast, bookmark lists, filters, scripts, downloads,
 * Google Drive, ...): sort by (the type's choices from [sortLabels]), ascending / descending, and for most types group by
 * ([groupLabels]). Apply stores them for that type and calls [DialogApplyListener.onApply].
 * Compose now (on [ComposeBottomDialog]); same constructor, shows itself. The companion tables stay (also used by
 * [DialogSetSort2]).
 */
class DialogSetSort(mainActivity: android.app.Activity?, sortTypeParam: Int, dialogApplyListener: DialogApplyListener?) : ComposeBottomDialog(mainActivity) {
    var appContext: Context? = context
    var sortType: Int = sortTypeParam
    var applyListener: DialogApplyListener? = dialogApplyListener

    private var groupMode by mutableIntStateOf(PrefUtil.foldMode(sortTypeParam) % 8)
    private var sortMode by mutableIntStateOf(PrefUtil.itemMode(sortTypeParam) % 5)
    private var isReversed by mutableStateOf(PrefUtil.reversed(sortTypeParam))

    init {
        setSheet {
            val t = sortType
            val sorts = when (t) {
                0 -> sorts0
                1, 2 -> sorts12
                3, 13 -> sorts3
                24 -> sorts24
                else -> sortsOther
            }
            SheetChoiceRow(
                stringResource(AppR.string.sort_by), sorts.map { sortLabels[it] }, sorts.indexOf(sortMode),
                { sortMode = sorts[it % sorts.size] }, value = stringResource(sortLabels[sortMode]),
            )
            SheetChoiceRow(
                stringResource(AppR.string.order_by), listOf(AppR.string.order_ascend, AppR.string.order_descend),
                if (isReversed) 1 else 0, { isReversed = it != 0 },
            )
            if (t != 0 && t != 13 && t != 24 && t != 26 && t != 42) {
                val groups = when (t) {
                    1, 2 -> groups12
                    3 -> groups3
                    14, 15, 16 -> groups14
                    31 -> groups31
                    19, 20, 21, 22, 23, 25, 27, 28, 29 -> groupsList
                    else -> groupsOther
                }
                SheetChoiceRow(
                    stringResource(AppR.string.group_by), groups.map { groupLabels[it] }, groups.indexOf(groupMode),
                    { groupMode = groups[it % groups.size] }, value = stringResource(groupLabels[groupMode]),
                )
            }
            SheetButtons({ apply() })
        }
        show()
    }

    /** Apply. */
private fun apply() {
    val context = appContext
    val sortType = this.sortType
    val groupMode = this.groupMode
    val sortMode = this.sortMode
    val isReversed = this.isReversed
    if (sortType == 0) {
        ListSettings.editLocal { set(ListSettings.fileItem, sortMode) }
        ListSettings.editLocal { set(ListSettings.fileRvse, isReversed) }
        val prefList = PrefList.get(context, false)
        prefList.putInt(ListSettings.fileItem.value, "mFileItem")
        prefList.putBool("mFileRvse", ListSettings.fileRvse.value)
        prefList.saveAsync()
    } else if (sortType in 1..3) {
        ListSettings.edit(context) {
            set(ListSettings.foldOf(FileKind.of(sortType)), groupMode)
            set(ListSettings.itemOf(FileKind.of(sortType)), sortMode)
            set(ListSettings.rvseOf(FileKind.of(sortType)), isReversed)
        }
    } else if (sortType == 13) {
        ListSettings.editLocal { set(ListSettings.castItem, sortMode) }
        ListSettings.editLocal { set(ListSettings.castRvse, isReversed) }
        val prefList = PrefList.get(context, false)
        prefList.putInt(ListSettings.castItem.value, "mCastItem")
        prefList.putBool("mCastRvse", ListSettings.castRvse.value)
        prefList.saveAsync()
    } else if (sortType == 14) {
        ListSettings.editLocal { set(ListSettings.bookAlbumFold, groupMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumItem, sortMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumRvse, isReversed) }
        val prefList = PrefList.get(context, false)
        prefList.putInt(ListSettings.bookAlbumFold.value, "mBookAlbumFold2")
        prefList.putInt(ListSettings.bookAlbumItem.value, "mBookAlbumItem")
        prefList.putBool("mBookAlbumRvse", ListSettings.bookAlbumRvse.value)
        prefList.saveAsync()
    } else if (sortType == 15) {
        ListSettings.editLocal { set(ListSettings.bookAlbumFold, groupMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumItem, sortMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumRvse, isReversed) }
        val prefList = PrefList.get(context, false)
        prefList.putInt(ListSettings.bookAlbumFold.value, "mBookAlbumFold2")
        prefList.putInt(ListSettings.bookAlbumItem.value, "mBookAlbumItem")
        prefList.putBool("mBookAlbumRvse", ListSettings.bookAlbumRvse.value)
        prefList.saveAsync()
    } else if (sortType == 16) {
        ListSettings.editLocal { set(ListSettings.bookAlbumFold, groupMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumItem, sortMode) }
        ListSettings.editLocal { set(ListSettings.bookAlbumRvse, isReversed) }
        val prefList = PrefList.get(context, false)
        prefList.putInt(ListSettings.bookAlbumFold.value, "mBookAlbumFold2")
        prefList.putInt(ListSettings.bookAlbumItem.value, "mBookAlbumItem")
        prefList.putBool("mBookAlbumRvse", ListSettings.bookAlbumRvse.value)
        prefList.saveAsync()
    } else if (sortType != 17) {
        if (sortType == 18) {
            ListSettings.editLocal { set(ListSettings.bookHistFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookHistItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookHistRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookHistFold.value, "mBookHistFold2")
            prefList.putInt(ListSettings.bookHistItem.value, "mBookHistItem")
            prefList.putBool("mBookHistRvse", ListSettings.bookHistRvse.value)
            prefList.saveAsync()
        } else if (sortType == 19) {
            ListSettings.editLocal { set(ListSettings.bookAdsFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookAdsItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookAdsRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookAdsFold.value, "mBookAdsFold")
            prefList.putInt(ListSettings.bookAdsItem.value, "mBookAdsItem")
            prefList.putBool("mBookAdsRvse", ListSettings.bookAdsRvse.value)
            prefList.saveAsync()
        } else if (sortType == 20) {
            ListSettings.editLocal { set(ListSettings.bookOverFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookOverItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookOverRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookOverFold.value, "mBookOverFold")
            prefList.putInt(ListSettings.bookOverItem.value, "mBookOverItem")
            prefList.putBool("mBookOverRvse", ListSettings.bookOverRvse.value)
            prefList.saveAsync()
        } else if (sortType == 21) {
            ListSettings.editLocal { set(ListSettings.bookPopFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookPopItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookPopRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookPopFold.value, "mBookPopFold")
            prefList.putInt(ListSettings.bookPopItem.value, "mBookPopItem")
            prefList.putBool("mBookPopRvse", ListSettings.bookPopRvse.value)
            prefList.saveAsync()
        } else if (sortType == 22) {
            ListSettings.editLocal { set(ListSettings.bookLinkFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookLinkItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookLinkRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookLinkFold.value, "mBookLinkFold")
            prefList.putInt(ListSettings.bookLinkItem.value, "mBookLinkItem")
            prefList.putBool("mBookLinkRvse", ListSettings.bookLinkRvse.value)
            prefList.saveAsync()
        } else if (sortType == 23) {
            ListSettings.editLocal { set(ListSettings.bookBlockFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookBlockItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookBlockRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookBlockFold.value, "mBookBlockFold")
            prefList.putInt(ListSettings.bookBlockItem.value, "mBookBlockItem")
            prefList.putBool("mBookBlockRvse", ListSettings.bookBlockRvse.value)
            prefList.saveAsync()
        } else if (sortType == 24) {
            ListSettings.editLocal { set(ListSettings.bookFilterItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookFilterRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookFilterItem.value, "mBookFilterItem")
            prefList.putBool("mBookFilterRvse", ListSettings.bookFilterRvse.value)
            prefList.saveAsync()
        } else if (sortType == 25) {
            ListSettings.editLocal { set(ListSettings.bookUserFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookUserItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookUserRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookUserFold.value, "mBookUserFold")
            prefList.putInt(ListSettings.bookUserItem.value, "mBookUserItem")
            prefList.putBool("mBookUserRvse", ListSettings.bookUserRvse.value)
            prefList.saveAsync()
        } else if (sortType == 26) {
            ListSettings.editLocal { set(ListSettings.bookScrItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookScrRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookScrItem.value, "mBookScrItem")
            prefList.putBool("mBookScrRvse", ListSettings.bookScrRvse.value)
            prefList.saveAsync()
        } else if (sortType == 27) {
            ListSettings.editLocal { set(ListSettings.bookJavaFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookJavaItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookJavaRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookJavaFold.value, "mBookJavaFold")
            prefList.putInt(ListSettings.bookJavaItem.value, "mBookJavaItem")
            prefList.putBool("mBookJavaRvse", ListSettings.bookJavaRvse.value)
            prefList.saveAsync()
        } else if (sortType == 28) {
            ListSettings.editLocal { set(ListSettings.bookTmemFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookTmemItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookTmemRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookTmemFold.value, "mBookTmemFold")
            prefList.putInt(ListSettings.bookTmemItem.value, "mBookTmemItem")
            prefList.putBool("mBookTmemRvse", ListSettings.bookTmemRvse.value)
            prefList.saveAsync()
        } else if (sortType == 29) {
            ListSettings.editLocal { set(ListSettings.bookTransFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookTransItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookTransRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookTransFold.value, "mBookTransFold")
            prefList.putInt(ListSettings.bookTransItem.value, "mBookTransItem")
            prefList.putBool("mBookTransRvse", ListSettings.bookTransRvse.value)
            prefList.saveAsync()
        } else if (sortType == 31) {
            ListSettings.editLocal { set(ListSettings.bookDownFold, groupMode) }
            ListSettings.editLocal { set(ListSettings.bookDownItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.bookDownRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.bookDownFold.value, "mBookDownFold2")
            prefList.putInt(ListSettings.bookDownItem.value, "mBookDownItem")
            prefList.putBool("mBookDownRvse", ListSettings.bookDownRvse.value)
            prefList.saveAsync()
        } else if (sortType == 42) {
            ListSettings.editLocal { set(ListSettings.gdriveItem, sortMode) }
            ListSettings.editLocal { set(ListSettings.gdriveRvse, isReversed) }
            val prefList = PrefList.get(context, false)
            prefList.putInt(ListSettings.gdriveItem.value, "mGdriveItem")
            prefList.putBool("mGdriveRvse", ListSettings.gdriveRvse.value)
            prefList.saveAsync()
        }
    }
    applyListener?.onApply()
    dismiss()
}

    override fun dismiss() {
        appContext = null
        applyListener = null
        super.dismiss()
    }

    companion object {
        val groupLabels: IntArray
        val groups12: IntArray
        val groups3: IntArray
        val groups14: IntArray
        val groups31: IntArray
        val groupsList: IntArray
        val groupsOther: IntArray
        val sortLabels: IntArray
        val sorts0: IntArray
        val sorts12: IntArray
        val sorts3: IntArray
        val sorts24: IntArray
        val sortsOther: IntArray

        init {
            groupLabels = intArrayOf(AppR.string.not_used, AppR.string.folder_dir, AppR.string.file, AppR.string.sort_data, AppR.string.sort_ext, AppR.string.sort_time, AppR.string.domain_name)
            groups12 = intArrayOf(1, 0)
            groups3 = intArrayOf(1, 4, 0)
            groups14 = intArrayOf(2, 0)
            groups31 = intArrayOf(1, 3, 0)
            groupsList = intArrayOf(6, 0)
            groupsOther = intArrayOf(5, 6, 0)
            sortLabels = intArrayOf(AppR.string.sort_name, AppR.string.sort_data, AppR.string.sort_ext, AppR.string.sort_time, AppR.string.sort_size)
            sorts0 = intArrayOf(0, 1, 2, 3, 4)
            sorts12 = intArrayOf(0, 3, 4)
            sorts3 = intArrayOf(0, 2, 3, 4)
            sorts24 = intArrayOf(0, 1, 3)
            sortsOther = intArrayOf(0, 3)
        }
    }
}
