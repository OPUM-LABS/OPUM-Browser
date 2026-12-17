package ch.opumlabs.opumbrowser.ssh

/**
 * The plain parts of the SFTP file browser (2026-12-07): a server's folder entry, sorting and filtering a listing,
 * and the server's paths (always "/" separated, whatever the phone does). No JSch here, so it is unit tested.
 */
data class RemoteEntry(
    val name: String,
    /** The full path on the server. */
    val path: String,
    val size: Long,
    /** Last change, in seconds since 1970 (as SFTP gives it). */
    val mtime: Long,
    val isDir: Boolean,
    val isLink: Boolean,
    /** The permissions as `ls -l` shows them ("drwxr-xr-x"). */
    val perms: String,
) {
    val hidden: Boolean get() = name.startsWith(".")
}

object SftpFiles {
    const val SORT_NAME = 0
    const val SORT_SIZE = 1
    const val SORT_DATE = 2

    /** [entries] without "." and "..", without hidden ones unless [showHidden], folders first, then by [sort]. */
    fun arrange(entries: List<RemoteEntry>, showHidden: Boolean, sort: Int): List<RemoteEntry> {
        val shown = entries.filter { it.name != "." && it.name != ".." && (showHidden || !it.hidden) }
        val byName = compareBy<RemoteEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val order = when (sort) {
            SORT_SIZE -> compareByDescending<RemoteEntry> { if (it.isDir) 0L else it.size }.then(byName)
            SORT_DATE -> compareByDescending<RemoteEntry> { it.mtime }.then(byName)
            else -> byName
        }
        return shown.sortedWith(compareBy<RemoteEntry> { !it.isDir }.then(order))
    }

    /** [name] inside [folder]. */
    fun join(folder: String, name: String): String = if (folder.endsWith("/")) folder + name else "$folder/$name"

    /** The folder holding [path], or null for "/". */
    fun parent(path: String): String? {
        val p = path.trimEnd('/')
        if (p.isEmpty()) return null
        val i = p.lastIndexOf('/')
        return if (i <= 0) "/" else p.substring(0, i)
    }

    /** The steps of [path] for the bar: ("/", "/"), ("home", "/home"), ("me", "/home/me"). */
    fun crumbs(path: String): List<Pair<String, String>> {
        val list = mutableListOf("/" to "/")
        var at = ""
        for (part in path.split('/').filter { it.isNotEmpty() }) {
            at += "/$part"
            list += part to at
        }
        return list
    }

    /** A name not in [taken]: "a.txt", then "a (2).txt", "a (3).txt"… (the extension stays at the end). */
    fun freeName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        var n = 2
        while ("$base ($n)$ext" in taken) n++
        return "$base ($n)$ext"
    }

    /**
     * The name to upload a picked or shared file as: another app's name may hold a path ("../x"), so only its last
     * part is kept (a Windows server may also split at a backslash); null when nothing usable is left.
     */
    fun uploadName(name: String?): String? {
        val last = name?.substringAfterLast('/')?.substringAfterLast('\\')?.trim() ?: return null
        return last.takeIf { validName(it) }
    }

    /** The hidden name an upload is written to before it takes [name] ([id] keeps two uploads apart). */
    fun partName(name: String, id: Long): String = ".$name.$id.part"

    /** A name the user typed for a file or folder: not empty, no "/", not "." or "..". */
    fun validName(name: String): Boolean {
        val n = name.trim()
        return n.isNotEmpty() && '/' !in n && n != "." && n != ".." && n.none { it == '\u0000' }
    }
}
