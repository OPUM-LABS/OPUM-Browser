package ch.opumlabs.opumbrowser.start

/**
 * One favourite on the start page: a site or a folder of sites, as kept in `DbBookQuick` (2026-12-03, start page
 * rewrite). A folder's [path] is its own key (a time stamp); its sites point to it.
 */
data class Favourite(
    val path: String,
    val label: String,
    /** The label without punctuation: its first letter is the tile's letter. */
    val letter: String,
    /** The tile's colour (0 = none). */
    val color: Int,
    /** The user chose the letter in the editor: no favicon. */
    val letterOnly: Boolean,
    val folder: Boolean,
    /** Up to four sites of a folder, for its mosaic icon. */
    val folderIcons: List<FolderIcon> = emptyList(),
    /** A drawn icon instead of the favicon or letter (0 = none), see [TileBadge]; [badgeLogo]: in its own colours. */
    val badge: Int = 0,
    val badgeLogo: Boolean = false,
)

/** A site's icon in a folder's mosaic. */
data class FolderIcon(
    val path: String?,
    val letter: String?,
    val color: Int,
    val letterOnly: Boolean,
    val badge: Int = 0,
    val badgeLogo: Boolean = false,
)

/** Where the start page's favourites are kept: `DbBookQuick` in the app, a list in tests. Blocking calls. */
interface FavouriteStore {
    /** The favourites of the workspace in use, in their order (folders' sites not included). */
    fun load(): List<Favourite>

    /** Gives each favourite of [paths] its index as its order. */
    fun saveOrder(paths: List<String>)

    /** Deletes the favourites (and folders with their sites) of [paths]. */
    fun delete(paths: Collection<String>)

    /**
     * [dragged] was dropped on [target]: a site joins a folder, two sites become a new folder at the target's place,
     * a folder's sites join the target (folder) or make a new folder with it (site). False when nothing changed.
     */
    fun merge(dragged: Favourite, target: Favourite): Boolean

    /** The sites of the folder [folder], in their order. */
    fun loadFolder(folder: String): List<Favourite>

    /** Gives each site of [folder] in [paths] its index as its order. */
    fun saveFolderOrder(folder: String, paths: List<String>)

    /**
     * Takes [site] out of [folder] to the end of the favourites. A folder left with one site gives way to it (the site
     * takes the folder's place); an empty one goes.
     */
    fun moveOut(folder: String, site: String)

    /** Deletes the sites [paths] of [folder]; the folder gives way as with [moveOut] when fewer than two are left. */
    fun deleteInFolder(folder: String, paths: Collection<String>)
}
