package ch.opumlabs.opumbrowser.ssh

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import ch.opumlabs.opumbrowser.R

/**
 * A saved server's icon (2026-12-06), kept as text in [SshHost.icon]: "" = Automatic (the system [OsDetect] found, kept
 * in [SshHost.os], else the first letter), `os:<slug>` = a system's logo, `g:<name>` = a device. Logos are the systems'
 * own colours (Simple Icons: CC0, Debian's CC BY-SA 3.0) and sit on a light disc; devices (Material Icons) are drawn
 * white on the server's colour. Windows has no free logo: it is not in the picker, and a Windows server found on
 * Automatic shows the computer.
 */
object ServerIcon {
    const val AUTO = ""
    private const val OS = "os:"
    private const val DEVICE = "g:"
    /** What [OsDetect] answers for Windows: shown as the computer, not offered in the picker (also for an icon chosen
     *  before 2026-12-07, when the picker had it). */
    private const val WINDOWS = "windows"

    /** The systems in the picker's order: slug, shown name, drawable. */
    val SYSTEMS: List<Triple<String, String, Int>> = listOf(
        Triple("ubuntu", "Ubuntu", R.drawable.ic_os_ubuntu),
        Triple("debian", "Debian", R.drawable.ic_os_debian),
        Triple("raspberrypi", "Raspberry Pi", R.drawable.ic_os_raspberrypi),
        Triple("redhat", "Red Hat", R.drawable.ic_os_redhat),
        Triple("centos", "CentOS", R.drawable.ic_os_centos),
        Triple("almalinux", "AlmaLinux", R.drawable.ic_os_almalinux),
        Triple("arch", "Arch Linux", R.drawable.ic_os_arch),
        Triple("manjaro", "Manjaro", R.drawable.ic_os_manjaro),
        Triple("alpine", "Alpine Linux", R.drawable.ic_os_alpine),
        Triple("mint", "Linux Mint", R.drawable.ic_os_mint),
        Triple("opensuse", "openSUSE", R.drawable.ic_os_opensuse),
        Triple("kali", "Kali Linux", R.drawable.ic_os_kali),
        Triple("linux", "Linux", R.drawable.ic_os_linux),
        Triple("freebsd", "FreeBSD", R.drawable.ic_os_freebsd),
        Triple("openbsd", "OpenBSD", R.drawable.ic_os_openbsd),
        Triple("apple", "macOS", R.drawable.ic_os_apple),
        Triple("proxmox", "Proxmox", R.drawable.ic_os_proxmox),
        Triple("truenas", "TrueNAS", R.drawable.ic_os_truenas),
        Triple("unraid", "Unraid", R.drawable.ic_os_unraid),
        Triple("synology", "Synology", R.drawable.ic_os_synology),
        Triple("qnap", "QNAP", R.drawable.ic_os_qnap),
        Triple("openwrt", "OpenWrt", R.drawable.ic_os_openwrt),
        Triple("mikrotik", "MikroTik", R.drawable.ic_os_mikrotik),
        Triple("cisco", "Cisco", R.drawable.ic_os_cisco),
        Triple("docker", "Docker", R.drawable.ic_os_docker),
        Triple("kubernetes", "Kubernetes", R.drawable.ic_os_kubernetes),
    )

    /** The devices in the picker's order: name, shown name, drawable. */
    val DEVICES: List<Triple<String, Int, Int>> = listOf(
        Triple("server", R.string.ssh_icon_server, R.drawable.ic_server_server),
        Triple("computer", R.string.ssh_icon_computer, R.drawable.ic_server_computer),
        Triple("laptop", R.string.ssh_icon_laptop, R.drawable.ic_server_laptop),
        Triple("nas", R.string.ssh_icon_nas, R.drawable.ic_server_nas),
        Triple("switch", R.string.ssh_icon_switch, R.drawable.ic_server_switch),
        Triple("router", R.string.ssh_icon_router, R.drawable.ic_server_router),
        Triple("firewall", R.string.ssh_icon_firewall, R.drawable.ic_server_firewall),
        Triple("board", R.string.ssh_icon_board, R.drawable.ic_server_board),
        Triple("cloud", R.string.ssh_icon_cloud, R.drawable.ic_server_cloud),
        Triple("phone", R.string.ssh_icon_phone, R.drawable.ic_server_phone),
        Triple("terminal", R.string.ssh_icon_terminal, R.drawable.ic_server_terminal),
    )

    fun os(slug: String) = "$OS$slug"
    fun device(name: String) = "$DEVICE$name"

    /** The icon [host] shows: its own choice, else the found system's, else null (its first letter). */
    fun shown(host: SshHost): String? = when {
        host.icon.isNotEmpty() -> host.icon
        host.os.isNotEmpty() -> os(host.os)
        else -> null
    }

    /** The drawable of [key], 0 when unknown (an icon of a newer version, say: the letter then). */
    @DrawableRes
    fun drawable(key: String?): Int = when {
        key == null -> 0
        key == os(WINDOWS) -> R.drawable.ic_server_computer
        key.startsWith(OS) -> SYSTEMS.firstOrNull { it.first == key.removePrefix(OS) }?.third ?: 0
        key.startsWith(DEVICE) -> DEVICES.firstOrNull { it.first == key.removePrefix(DEVICE) }?.third ?: 0
        else -> 0
    }

    /** True for a logo in its own colours (on a light disc); false for a device, drawn white on the server's colour. */
    fun isLogo(key: String?): Boolean = key != null && key.startsWith(OS) && key != os(WINDOWS)

    /** A system's name, or null for a device (its name is a string, [deviceName]). */
    fun systemName(key: String?): String? = when {
        key == os(WINDOWS) -> "Windows"
        key != null && key.startsWith(OS) -> SYSTEMS.firstOrNull { it.first == key.removePrefix(OS) }?.second
        else -> null
    }

    @StringRes
    fun deviceName(key: String?): Int =
        if (key != null && key.startsWith(DEVICE)) DEVICES.firstOrNull { it.first == key.removePrefix(DEVICE) }?.second ?: 0 else 0
}
