package ch.opumlabs.opumbrowser.web

/** What turned the bars off, if anything (see [setBarsDisabled]). */
enum class BarsLock {
    NONE,

    /** Edit mode of the start page's quick access. */
    QUICK_EDIT,

    /** Edit mode inside the search-engine sheet. */
    SEARCH_EDIT,

    /** An open quick-access folder. */
    QUICK_FOLDER,
}
