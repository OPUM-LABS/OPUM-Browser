package ch.opumlabs.opumbrowser.start

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the start page shows and what can be done on it (2026-12-03, start page rewrite): one place instead of the
 * old panel's busy flags. Every change goes through here and the screen redraws from it. Main thread; the store is
 * read and written on [io].
 */
class StartPageModel(
    private val store: FavouriteStore,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    /** The favourites in their order (sites and folders). */
    var favourites by mutableStateOf<List<Favourite>>(emptyList())
        private set

    /** The favourites have been read at least once. */
    var loaded by mutableStateOf(false)
        private set

    /** Bumped after each read: what the page reads along with the favourites (bookmarks) is read again too. */
    var version by mutableIntStateOf(0)
        private set

    /** The favourites are being edited (selected, moved, deleted). */
    var editing by mutableStateOf(false)
        private set

    /** The paths of the selected favourites while editing. */
    var checked by mutableStateOf<Set<String>>(emptySet())
        private set

    /** The news page is shown instead of the favourites. */
    var newsOpen by mutableStateOf(false)
        private set

    /** The folder whose pop-up is open (its path), or null. */
    var openFolder by mutableStateOf<String?>(null)
        private set

    /** The page shown (home or news) is scrolled to its top (written by the screen). */
    var atTop = true

    /**
     * A pull down may start now: only on the news page, at its top, where it reads the news again. On the favourites
     * it did nothing anyone could see (they are read again after every change anyway), so it is gone there (owner, 2026-12-04).
     */
    val canPull: Boolean get() = atTop && newsOpen && !editing && openFolder == null

    /** A change is being written (a drop on another favourite): taps wait for it. */
    var saving by mutableStateOf(false)
        private set

    /** The order was changed by a drag and is not saved yet. */
    private var orderChanged = false

    private var loadJob: Job? = null

    /** Page scrolls asked for by the browser (the page up / down keys): true up, false down. */
    val pageScrolls = kotlinx.coroutines.flow.MutableSharedFlow<Boolean>(extraBufferCapacity = 4)

    /** The page shown is scrolled well down (the browser's up button shows). */
    var farDown = false

    /** Nothing more below on the news page (asked by the scroll stick: a page that fits keeps the bars). */
    var atEnd = true

    /** The scroll stick's steps in px on the news page, + = down. */
    val stickScrolls = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 16)

    /** Scrolls the page shown (favourites or news) to its top ([up]) or down by a screen. */
    fun pageScroll(up: Boolean) {
        pageScrolls.tryEmit(up)
    }

    /** Reads the favourites again (start page shown, settings or another screen changed them). */
    fun reload() {
        loadJob?.cancel()
        loadJob = scope.launch {
            val list = withContext(io) { store.load() }
            favourites = list
            loaded = true
            version++
            // selected favourites that are gone are no longer selected
            if (checked.isNotEmpty()) checked = checked.filterTo(HashSet()) { path -> list.any { it.path == path } }
        }
    }

    /** Starts editing with [path] selected (a long press on it). */
    fun startEditing(path: String?) {
        if (saving) return
        editing = true
        checked = if (path == null) emptySet() else setOf(path)
    }

    /** Stops editing; a moved order is saved. True when it was editing. */
    fun stopEditing(): Boolean {
        if (!editing) return false
        editing = false
        checked = emptySet()
        saveOrderIfChanged()
        return true
    }

    /** Selects or unselects [path] while editing. */
    fun toggle(path: String) {
        if (!editing) return
        checked = if (path in checked) checked - path else checked + path
    }

    /** All selected, or none when all were. */
    fun toggleAll() {
        if (!editing) return
        checked = if (checked.size == favourites.size) emptySet() else favourites.mapTo(HashSet()) { it.path }
    }

    val allChecked: Boolean get() = favourites.isNotEmpty() && checked.size == favourites.size

    /** The one selected favourite (for "Edit"), or null when none or several are selected. */
    fun singleChecked(): Favourite? = if (checked.size == 1) favourites.firstOrNull { it.path in checked } else null

    /** Deletes the selected favourites; [done] runs with true when some were deleted. */
    fun deleteChecked(done: (Boolean) -> Unit = {}) {
        val paths = checked.toList()
        if (paths.isEmpty() || saving) {
            done(false)
            return
        }
        saving = true
        scope.launch {
            withContext(io) { store.delete(paths) }
            favourites = favourites.filter { it.path !in paths }
            checked = emptySet()
            saving = false
            done(true)
            reload()
        }
    }

    /** Moves the favourite at [from] to [to] while dragging (saved when the drag or editing ends). */
    fun move(from: Int, to: Int): Boolean {
        val list = favourites
        if (saving || from == to || from !in list.indices || to !in list.indices) return false
        favourites = moved(list, from, to)
        orderChanged = true
        return true
    }

    /** A drag ended: the new order is saved. */
    fun dragEnded() = saveOrderIfChanged()

    /** The favourite at [from] was dropped on the one at [to] (joins it in a folder). */
    fun merge(from: Int, to: Int) {
        val list = favourites
        if (saving || from == to || from !in list.indices || to !in list.indices) return
        val dragged = list[from]
        val target = list[to]
        saving = true
        scope.launch {
            withContext(io) {
                // the order the user sees is kept first, then the drop changes it
                if (orderChanged) store.saveOrder(list.map { it.path })
                if (store.merge(dragged, target)) store.saveOrder(store.load().map { it.path })
            }
            orderChanged = false
            saving = false
            reload()
        }
    }

    private fun saveOrderIfChanged() {
        if (!orderChanged) return
        orderChanged = false
        val paths = favourites.map { it.path }
        scope.launch { withContext(io) { store.saveOrder(paths) } }
    }

    fun openNews() {
        if (editing) return
        newsOpen = true
    }

    fun closeNews() {
        newsOpen = false
    }

    // ---- the folder pop-up ----

    /** The sites of the open folder. */
    var folderSites by mutableStateOf<List<Favourite>>(emptyList())
        private set

    /** The open folder's sites are being edited. */
    var folderEditing by mutableStateOf(false)
        private set

    /** The selected sites of the open folder while editing it. */
    var folderChecked by mutableStateOf<Set<String>>(emptySet())
        private set

    private var folderOrderChanged = false
    private var folderJob: Job? = null

    fun openFolder(path: String) {
        if (editing || saving) return
        openFolder = path
        folderSites = emptyList()
        folderEditing = false
        folderChecked = emptySet()
        loadFolder(path)
    }

    private fun loadFolder(path: String) {
        folderJob?.cancel()
        folderJob = scope.launch {
            val sites = withContext(io) { store.loadFolder(path) }
            if (openFolder == path) folderSites = sites
        }
    }

    fun closeFolder() {
        saveFolderOrderIfChanged()
        openFolder = null
        folderEditing = false
        folderChecked = emptySet()
    }

    /** Starts editing the open folder with [path] selected. */
    fun startFolderEditing(path: String?) {
        if (openFolder == null || saving) return
        folderEditing = true
        folderChecked = if (path == null) emptySet() else setOf(path)
    }

    fun stopFolderEditing(): Boolean {
        if (!folderEditing) return false
        folderEditing = false
        folderChecked = emptySet()
        saveFolderOrderIfChanged()
        return true
    }

    fun toggleInFolder(path: String) {
        if (!folderEditing) return
        folderChecked = if (path in folderChecked) folderChecked - path else folderChecked + path
    }

    fun toggleAllInFolder() {
        if (!folderEditing) return
        folderChecked = if (folderChecked.size == folderSites.size) emptySet() else folderSites.mapTo(HashSet()) { it.path }
    }

    fun singleCheckedInFolder(): Favourite? = if (folderChecked.size == 1) folderSites.firstOrNull { it.path in folderChecked } else null

    /** Moves a site of the open folder while dragging (saved when the drag or editing ends). */
    fun moveInFolder(from: Int, to: Int): Boolean {
        val list = folderSites
        if (saving || from == to || from !in list.indices || to !in list.indices) return false
        folderSites = moved(list, from, to)
        folderOrderChanged = true
        return true
    }

    fun folderDragEnded() = saveFolderOrderIfChanged()

    private fun saveFolderOrderIfChanged() {
        val folder = openFolder ?: return
        if (!folderOrderChanged) return
        folderOrderChanged = false
        val paths = folderSites.map { it.path }
        scope.launch { withContext(io) { store.saveFolderOrder(folder, paths) } }
    }

    /** A site was dragged out of the open folder: it goes to the end of the favourites and the folder closes. */
    fun moveOutOfFolder(site: String) {
        val folder = openFolder ?: return
        if (saving) return
        saving = true
        val order = if (folderOrderChanged) folderSites.map { it.path } else null
        folderOrderChanged = false
        openFolder = null
        folderEditing = false
        folderChecked = emptySet()
        scope.launch {
            withContext(io) {
                if (order != null) store.saveFolderOrder(folder, order)
                store.moveOut(folder, site)
            }
            saving = false
            reload()
        }
    }

    /** Deletes the selected sites of the open folder; the folder closes when it gave way. */
    fun deleteCheckedInFolder() {
        val folder = openFolder ?: return
        val paths = folderChecked.toList()
        if (paths.isEmpty() || saving) return
        saving = true
        scope.launch {
            withContext(io) { store.deleteInFolder(folder, paths) }
            val left = folderSites.filter { it.path !in paths }
            folderChecked = emptySet()
            folderEditing = false
            saving = false
            if (left.size < 2) closeFolder() else folderSites = left
            reload()
        }
    }

    /** The open folder's site changed in the editor: read it again. */
    fun folderChanged() {
        val folder = openFolder ?: return
        folderEditing = false
        folderChecked = emptySet()
        loadFolder(folder)
        reload()
    }

    /** The back key: leaves the folder's editing, closes the folder, then the news page, then leaves editing. */
    fun back(): Boolean {
        if (stopFolderEditing()) return true
        if (openFolder != null) {
            closeFolder()
            return true
        }
        if (newsOpen) {
            newsOpen = false
            return true
        }
        return stopEditing()
    }

    companion object {
        /** News page tab keys (a feed's tab is its address). */
        const val TAB_TOP = "top"
        const val TAB_ALL = "all"

        /** [list] with the item at [from] moved to [to]. */
        fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
            val out = list.toMutableList()
            out.add(to, out.removeAt(from))
            return out
        }
    }
}
