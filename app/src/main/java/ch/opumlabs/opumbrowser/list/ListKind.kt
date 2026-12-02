package ch.opumlabs.opumbrowser.list

/**
 * The kind of a list screen (`listType` of a screen, a dialog working on its rows, and a row's kind outside the
 * file lists). The numbers are part of saved settings keys and of what screens pass each other, so they never change.
 * File rows carry a [FileType] in the same field; filter-list rows a [FilterSource].
 */
object ListKind {
    const val FILES = 0
    const val ALBUM = 1
    const val PDF = 2
    const val ARCHIVE = 3
    const val CAST = 13
    const val ALBUM_RECORDS = 14
    const val PDF_RECORDS = 15
    const val ARCHIVE_RECORDS = 16
    const val BOOKMARKS = 17
    const val HISTORY = 18
    const val AD_SITES = 19
    const val OVERLAY_SITES = 20
    const val POPUP_SITES = 21
    const val LINK_SITES = 22
    const val BLOCKED_SITES = 23
    const val FILTERS = 24
    const val USER_FILTERS = 25
    const val SCRIPTS = 26
    const val JAVASCRIPT_SITES = 27
    const val TEMP_MEMORY_SITES = 28
    const val TRANSLATE_SITES = 29
    const val DOWNLOADS = 31
    const val QUICK_ACCESS = 32
    const val PASSWORDS = 33
    const val SEARCH_HISTORY = 34
    const val USER_AGENTS = 35
    const val MEMOS = 36
    const val TAB_BAR = 39
    const val TAB_THUMBNAILS = 40
    const val OPEN_TABS = 41
    const val GOOGLE_DRIVE = 42
}

/**
 * A file row's type (downloads, file lists), set from its name by MainUtil.classifyChild. Stored in the downloads
 * table and in the Downloads filter setting (`mBookDownType`), so the numbers never change.
 */
object FileType {
    const val FOLDER = 0
    const val ALBUM = 1
    const val PDF = 2
    const val ARCHIVE = 3
    const val IMAGE = 4
    const val VIDEO = 5
    const val AUDIO = 6
    const val DOCUMENT = 7
    const val SAVED_PAGE = 8
    const val APP = 9
    const val OTHER = 43
}

/** Where a filter-list row comes from (DbBookFilter / ListBookFilter rows). */
object FilterSource {
    const val USER = 0
    const val ADBLOCK = 1
    const val ADGUARD = 2
    const val WEB = 3
    const val OTHER = 4
}
