package ch.opumlabs.opumbrowser.ssh

/**
 * Finds a server's system for its icon (2026-12-06), only while the icon is on Automatic: first from the greeting the
 * server sends before signing in ("SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13"), then, once signed in, from a short
 * read-only command ([PROBE]) on its own hidden channel. The answer is a slug of [ServerIcon.SYSTEMS] or null.
 */
object OsDetect {
    /** What is asked after signing in: the kernel, the system's own description and a few files that only some systems have. */
    const val PROBE = "uname -sr 2>/dev/null; cat /etc/os-release 2>/dev/null; " +
        "ls -d /etc/unraid-version /etc/synoinfo.conf /etc/config/uLinux.conf /usr/bin/pveversion /usr/sbin/proxmox-backup-manager " +
        "/usr/bin/midclt " +
        "/usr/local/bin/midclt /.dockerenv 2>/dev/null"

    /** The system the greeting names, or null. */
    fun fromBanner(banner: String?): String? {
        val b = banner?.lowercase() ?: return null
        return when {
            "for_windows" in b -> "windows"
            "rosssh" in b -> "mikrotik"
            "cisco" in b -> "cisco"
            "raspbian" in b -> "raspberrypi"
            "ubuntu" in b -> "ubuntu"
            "debian" in b -> "debian"
            "freebsd" in b -> "freebsd"
            else -> null
        }
    }

    /** True when the greeting is enough: these servers have no Unix shell to ask. */
    fun bannerIsFinal(slug: String?): Boolean = slug == "windows" || slug == "mikrotik" || slug == "cisco"

    /** The system from what [PROBE] printed, or null when it says nothing known. */
    fun fromProbe(output: String): String? {
        val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        fun has(path: String) = lines.any { it == path }
        val uname = lines.firstOrNull { !it.contains('=') && !it.startsWith("/") } ?: ""
        when {
            has("/etc/unraid-version") -> return "unraid"
            has("/etc/synoinfo.conf") -> return "synology"
            has("/etc/config/uLinux.conf") -> return "qnap"
            // Proxmox VE or Proxmox Backup Server by their own tools: not by the kernel's "-pve", which a container
            // running on Proxmox (LXC) shares with its host (owner, 2026-12-07: a Debian container showed Proxmox)
            has("/usr/bin/pveversion") || has("/usr/sbin/proxmox-backup-manager") -> return "proxmox"
            has("/usr/bin/midclt") || has("/usr/local/bin/midclt") -> return "truenas"
            has("/.dockerenv") -> return "docker"
        }
        when (uname.substringBefore(' ')) {
            "Darwin" -> return "apple"
            "FreeBSD" -> return "freebsd"
            "OpenBSD" -> return "openbsd"
        }
        val release = lines.filter { it.contains('=') }.associate { line ->
            line.substringBefore('=').trim() to line.substringAfter('=').trim().trim('"', '\'')
        }
        val id = release["ID"]?.lowercase()
        mapId(id)?.let { return it }
        release["ID_LIKE"]?.lowercase()?.split(' ')?.firstNotNullOfOrNull { mapId(it) }?.let { return it }
        return if (id != null || uname.startsWith("Linux")) "linux" else null
    }

    private fun mapId(id: String?): String? = when {
        id.isNullOrBlank() -> null
        id == "ubuntu" -> "ubuntu"
        id == "debian" -> "debian"
        id == "raspbian" -> "raspberrypi"
        id == "rhel" -> "redhat"
        id == "centos" -> "centos"
        id == "almalinux" -> "almalinux"
        id == "arch" || id == "archarm" -> "arch"
        id == "alpine" -> "alpine"
        id.startsWith("manjaro") -> "manjaro"
        id == "linuxmint" -> "mint"
        id.startsWith("opensuse") || id == "sles" || id == "suse" -> "opensuse"
        id == "kali" -> "kali"
        id == "openwrt" -> "openwrt"
        else -> null
    }
}
