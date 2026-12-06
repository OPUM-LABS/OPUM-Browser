package ch.opumlabs.opumbrowser.ssh

import android.content.Context
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.start.FavouriteStore
import ch.opumlabs.opumbrowser.start.FolderIcon
import ch.opumlabs.opumbrowser.ui.browser.WORKSPACE_COLORS

/**
 * The saved servers as the start page's favourites (2026-12-06): the SSH start screen uses the browser start page's own
 * grid ([ch.opumlabs.opumbrowser.start.StartPageModel]), so servers are moved, put into folders and taken out of them
 * exactly as favourites are. A server's path is `h<id>`, a folder's `f<id>` ([DbSsh] keeps both). Blocking calls.
 */
class SshFavouriteStore(context: Context) : FavouriteStore {
    private val app = context.applicationContext

    override fun load(): List<Favourite> = arrange(DbSsh.hosts(app), DbSsh.folders(app))

    override fun saveOrder(paths: List<String>) {
        paths.forEachIndexed { order, path ->
            hostId(path)?.let { DbSsh.placeHost(app, it, 0L, order) }
            folderId(path)?.let { DbSsh.placeFolder(app, it, order) }
        }
    }

    override fun delete(paths: Collection<String>) {
        for (path in paths) {
            hostId(path)?.let { DbSsh.deleteHost(app, it) }
            // a folder goes with its servers, as a favourites folder does with its sites
            folderId(path)?.let { f ->
                for (h in DbSsh.hosts(app).filter { it.folder == f }) DbSsh.deleteHost(app, h.id)
                DbSsh.deleteFolder(app, f)
            }
        }
    }

    override fun merge(dragged: Favourite, target: Favourite): Boolean {
        if (dragged.path == target.path) return false
        val hosts = DbSsh.hosts(app)
        val draggedHost = hostId(dragged.path)
        val targetHost = hostId(target.path)
        val targetFolder = folderId(target.path)
        val draggedFolder = folderId(dragged.path)
        when {
            draggedHost != null && targetFolder != null -> {
                // a server joins a folder, at its end
                DbSsh.placeHost(app, draggedHost, targetFolder, hosts.count { it.folder == targetFolder })
            }
            draggedHost != null && targetHost != null -> {
                // two servers make a new folder where the target was
                val at = hosts.firstOrNull { it.id == targetHost }?.sort ?: 0
                val folder = DbSsh.saveFolder(app, SshFolder(name = "", color = nextColour(), sort = at))
                DbSsh.placeHost(app, targetHost, folder, 0)
                DbSsh.placeHost(app, draggedHost, folder, 1)
            }
            draggedFolder != null && targetFolder != null -> {
                // a folder's servers join the target folder
                var order = hosts.count { it.folder == targetFolder }
                for (h in hosts.filter { it.folder == draggedFolder }.sortedBy { it.sort }) DbSsh.placeHost(app, h.id, targetFolder, order++)
                DbSsh.deleteFolder(app, draggedFolder)
            }
            draggedFolder != null && targetHost != null -> {
                // a folder dropped on a server: the server goes first into the folder, which takes the server's place
                val at = hosts.firstOrNull { it.id == targetHost }?.sort ?: 0
                var order = 1
                for (h in hosts.filter { it.folder == draggedFolder }.sortedBy { it.sort }) DbSsh.placeHost(app, h.id, draggedFolder, order++)
                DbSsh.placeHost(app, targetHost, draggedFolder, 0)
                DbSsh.placeFolder(app, draggedFolder, at)
            }
            else -> return false
        }
        return true
    }

    override fun loadFolder(folder: String): List<Favourite> {
        val f = folderId(folder) ?: return emptyList()
        return DbSsh.hosts(app).filter { it.folder == f }.sortedBy { it.sort }.map { favouriteOf(it) }
    }

    override fun saveFolderOrder(folder: String, paths: List<String>) {
        val f = folderId(folder) ?: return
        paths.forEachIndexed { order, path -> hostId(path)?.let { DbSsh.placeHost(app, it, f, order) } }
    }

    override fun moveOut(folder: String, site: String) {
        val h = hostId(site) ?: return
        DbSsh.placeHost(app, h, 0L, DbSsh.nextSort(app))
        folderId(folder)?.let { dissolveIfSmall(it) }
    }

    override fun deleteInFolder(folder: String, paths: Collection<String>) {
        for (path in paths) hostId(path)?.let { DbSsh.deleteHost(app, it) }
        folderId(folder)?.let { dissolveIfSmall(it) }
    }

    /** A folder with one server left gives way to it (at the folder's place); an empty one goes. */
    private fun dissolveIfSmall(folder: Long) {
        val left = DbSsh.hosts(app).filter { it.folder == folder }
        if (left.size >= 2) return
        val at = DbSsh.folders(app).firstOrNull { it.id == folder }?.sort ?: DbSsh.nextSort(app)
        left.firstOrNull()?.let { DbSsh.placeHost(app, it.id, 0L, at) }
        DbSsh.deleteFolder(app, folder)
    }

    /** The next colour for a new folder, round the workspace colours as the favourites' folders go round theirs. */
    private fun nextColour(): Int {
        val used = DbSsh.folders(app).size
        val colours = WORKSPACE_COLORS.filter { it != 0 }
        return colours[used % colours.size]
    }

    companion object {
        private const val HOST = "h"
        private const val FOLDER = "f"

        fun hostPath(id: Long) = "$HOST$id"
        fun folderPath(id: Long) = "$FOLDER$id"
        fun hostId(path: String): Long? = if (path.startsWith(HOST)) path.substring(1).toLongOrNull() else null
        fun folderId(path: String): Long? = if (path.startsWith(FOLDER)) path.substring(1).toLongOrNull() else null

        /**
         * The start screen's tiles from [hosts] (in [DbSsh.hosts]' order) and [folders]: servers outside a folder and
         * folders with servers, in one order ([SshHost.sort], a server before a folder on a tie; servers saved before
         * there was an order keep their name order). A server in a folder that is gone shows on its own.
         */
        fun arrange(hosts: List<SshHost>, folders: List<SshFolder>): List<Favourite> {
            val top = hosts.filter { it.folder == 0L || folders.none { f -> f.id == it.folder } }
            val items = top.map { Triple(it.sort, 0, favouriteOf(it)) } +
                folders.mapNotNull { f ->
                    val inside = hosts.filter { it.folder == f.id }
                    if (inside.isEmpty()) null else Triple(f.sort, 1, folderOf(f, inside))
                }
            return items.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }
        }

        /** A saved server as a tile: its icon ([ServerIcon]), else its first letter, on its colour. */
        fun favouriteOf(host: SshHost): Favourite {
            val title = host.title
            val icon = ServerIcon.shown(host)
            return Favourite(
                path = hostPath(host.id), label = title, letter = TextFormat.stripPunctuation(title, null) ?: title,
                color = host.color, letterOnly = true, folder = false,
                badge = ServerIcon.drawable(icon), badgeLogo = ServerIcon.isLogo(icon),
            )
        }

        private fun folderOf(folder: SshFolder, inside: List<SshHost>): Favourite = Favourite(
            path = folderPath(folder.id), label = folder.name, letter = TextFormat.stripPunctuation(folder.name, null) ?: folder.name,
            color = folder.color, letterOnly = true, folder = true,
            folderIcons = inside.sortedBy { it.sort }.take(4).map { h ->
                val icon = ServerIcon.shown(h)
                FolderIcon(
                    null, TextFormat.stripPunctuation(h.title, null) ?: h.title, h.color, true,
                    badge = ServerIcon.drawable(icon), badgeLogo = ServerIcon.isLogo(icon),
                )
            },
        )
    }
}
