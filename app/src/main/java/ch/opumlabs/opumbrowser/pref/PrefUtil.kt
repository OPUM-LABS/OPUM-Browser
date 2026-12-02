package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.ListSettings as L
import ch.opumlabs.opumbrowser.pref.store.Setting

/** View and sort settings of each list screen, looked up by its list type. */
object PrefUtil {
    /** The settings of one list type; a missing setting means the list has no such choice. */
    private class ListPrefs(
        val detail: Setting<Boolean>? = null,
        val single: Setting<Boolean>? = null,
        val fold: Setting<Int>? = null,
        val item: Setting<Int>? = null,
        val rvse: Setting<Boolean>? = null,
        val recent: Setting<Boolean>? = null,
        /** Always one line without details. */
        val compact: Boolean = false,
        /** Sort order when the list has no sort setting. */
        val fixedItem: Int = 0,
    )

    private val lists: Map<Int, ListPrefs> by lazy {
        mapOf(
            ListKind.FILES to ListPrefs(detail = L.fileDetail, single = L.fileSingle, item = L.fileItem, rvse = L.fileRvse), // files
            ListKind.ALBUM to ListPrefs(detail = L.albumDetail, single = L.albumSingle, fold = L.albumFold, item = L.albumItem, rvse = L.albumRvse, recent = L.albumRecent), // album
            ListKind.PDF to ListPrefs(detail = L.albumDetail, single = L.albumSingle, fold = L.pdfFold, item = L.pdfItem, rvse = L.pdfRvse, recent = L.albumRecent), // PDF
            ListKind.ARCHIVE to ListPrefs(detail = L.albumDetail, single = L.albumSingle, fold = L.zipFold, item = L.zipItem, rvse = L.zipRvse, recent = L.albumRecent), // ZIP
            ListKind.CAST to ListPrefs(detail = L.castDetail, single = L.castSingle, item = L.castItem, rvse = L.castRvse), // cast
            ListKind.ALBUM_RECORDS to ListPrefs(detail = L.bookAlbumDetail, single = L.bookAlbumSingle, fold = L.bookAlbumFold, item = L.bookAlbumItem, rvse = L.bookAlbumRvse), // bookmark albums
            ListKind.PDF_RECORDS to ListPrefs(detail = L.bookAlbumDetail, single = L.bookAlbumSingle, fold = L.bookAlbumFold, item = L.bookAlbumItem, rvse = L.bookAlbumRvse), // bookmark albums
            ListKind.ARCHIVE_RECORDS to ListPrefs(detail = L.bookAlbumDetail, single = L.bookAlbumSingle, fold = L.bookAlbumFold, item = L.bookAlbumItem, rvse = L.bookAlbumRvse), // bookmark albums
            ListKind.BOOKMARKS to ListPrefs(detail = L.bookWebDetail, single = L.bookWebSingle, fixedItem = 3), // bookmarks, fixed order
            ListKind.HISTORY to ListPrefs(detail = L.bookHistDetail, single = L.bookHistSingle, fold = L.bookHistFold, item = L.bookHistItem, rvse = L.bookHistRvse),
            ListKind.AD_SITES to ListPrefs(detail = L.bookAdsDetail, single = L.bookAdsSingle, fold = L.bookAdsFold, item = L.bookAdsItem, rvse = L.bookAdsRvse),
            ListKind.OVERLAY_SITES to ListPrefs(detail = L.bookOverDetail, single = L.bookOverSingle, fold = L.bookOverFold, item = L.bookOverItem, rvse = L.bookOverRvse),
            ListKind.POPUP_SITES to ListPrefs(detail = L.bookPopDetail, single = L.bookPopSingle, fold = L.bookPopFold, item = L.bookPopItem, rvse = L.bookPopRvse),
            ListKind.LINK_SITES to ListPrefs(detail = L.bookLinkDetail, single = L.bookLinkSingle, fold = L.bookLinkFold, item = L.bookLinkItem, rvse = L.bookLinkRvse),
            ListKind.BLOCKED_SITES to ListPrefs(detail = L.bookBlockDetail, single = L.bookBlockSingle, fold = L.bookBlockFold, item = L.bookBlockItem, rvse = L.bookBlockRvse),
            ListKind.FILTERS to ListPrefs(detail = L.bookFilterDetail, single = L.bookFilterSingle, item = L.bookFilterItem, rvse = L.bookFilterRvse),
            ListKind.USER_FILTERS to ListPrefs(compact = true, fold = L.bookUserFold, item = L.bookUserItem, rvse = L.bookUserRvse),
            ListKind.SCRIPTS to ListPrefs(detail = L.bookScrDetail, single = L.bookScrSingle, item = L.bookScrItem, rvse = L.bookScrRvse),
            ListKind.JAVASCRIPT_SITES to ListPrefs(detail = L.bookJavaDetail, single = L.bookJavaSingle, fold = L.bookJavaFold, item = L.bookJavaItem, rvse = L.bookJavaRvse),
            ListKind.TEMP_MEMORY_SITES to ListPrefs(detail = L.bookTmemDetail, single = L.bookTmemSingle, fold = L.bookTmemFold, item = L.bookTmemItem, rvse = L.bookTmemRvse),
            ListKind.TRANSLATE_SITES to ListPrefs(detail = L.bookTransDetail, single = L.bookTransSingle, fold = L.bookTransFold, item = L.bookTransItem, rvse = L.bookTransRvse),
            ListKind.DOWNLOADS to ListPrefs(detail = L.bookDownDetail, single = L.bookDownSingle, fold = L.bookDownFold, item = L.bookDownItem, rvse = L.bookDownRvse),
            ListKind.SEARCH_HISTORY to ListPrefs(compact = true),
            ListKind.USER_AGENTS to ListPrefs(compact = true),
            ListKind.MEMOS to ListPrefs(detail = L.bookMemoDetail, single = L.bookMemoSingle),
            ListKind.GOOGLE_DRIVE to ListPrefs(detail = L.gdriveDetail, single = L.gdriveSingle, item = L.gdriveItem, rvse = L.gdriveRvse), // Google Drive
        )
    }

    @JvmStatic
    fun showDetail(listType: Int): Boolean {
        val prefs = lists[listType] ?: return true
        return !prefs.compact && prefs.detail?.value != false
    }

    @JvmStatic
    fun showRecent(listType: Int): Boolean =
        lists[listType]?.recent?.value ?: (listType == ListKind.DOWNLOADS || listType == ListKind.SEARCH_HISTORY || listType == ListKind.USER_AGENTS || listType == ListKind.OPEN_TABS)

    @JvmStatic
    fun singleLine(listType: Int): Boolean {
        val prefs = lists[listType] ?: return false
        return prefs.compact || prefs.single?.value == true
    }

    @JvmStatic
    fun foldMode(listType: Int): Int = lists[listType]?.fold?.value ?: 0

    @JvmStatic
    fun itemMode(listType: Int): Int {
        val prefs = lists[listType] ?: return 0
        return prefs.item?.value ?: prefs.fixedItem
    }

    @JvmStatic
    fun reversed(listType: Int): Boolean = lists[listType]?.rvse?.value ?: false

    @JvmStatic
    fun setDetail(context: Context?, listType: Int, showDetail: Boolean) {
        val setting = lists[listType]?.detail ?: return
        ListSettings.edit(context) { set(setting, showDetail) }
    }

    @JvmStatic
    fun setSingleLine(context: Context?, listType: Int, single: Boolean) {
        val setting = lists[listType]?.single ?: return
        ListSettings.edit(context) { set(setting, single) }
    }
}
