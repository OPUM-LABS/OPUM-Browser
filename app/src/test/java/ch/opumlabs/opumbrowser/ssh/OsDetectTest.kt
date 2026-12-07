package ch.opumlabs.opumbrowser.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsDetectTest {

    @Test
    fun greetings() {
        assertEquals("ubuntu", OsDetect.fromBanner("SSH-2.0-OpenSSH_9.6p1 Ubuntu-3ubuntu13.5"))
        assertEquals("debian", OsDetect.fromBanner("SSH-2.0-OpenSSH_9.2p1 Debian-2+deb12u3"))
        assertEquals("raspberrypi", OsDetect.fromBanner("SSH-2.0-OpenSSH_7.9p1 Raspbian-10+deb10u2"))
        assertEquals("freebsd", OsDetect.fromBanner("SSH-2.0-OpenSSH_9.7 FreeBSD-20240318"))
        assertEquals("windows", OsDetect.fromBanner("SSH-2.0-OpenSSH_for_Windows_9.5"))
        assertEquals("mikrotik", OsDetect.fromBanner("SSH-2.0-ROSSSH"))
        assertEquals("cisco", OsDetect.fromBanner("SSH-2.0-Cisco-1.25"))
        assertNull(OsDetect.fromBanner("SSH-2.0-OpenSSH_9.8"))
        assertNull(OsDetect.fromBanner("SSH-2.0-dropbear_2022.83"))
        assertNull(OsDetect.fromBanner(null))
        assertTrue(OsDetect.bannerIsFinal("windows"))
        assertFalse(OsDetect.bannerIsFinal("debian"))
        assertFalse(OsDetect.bannerIsFinal(null))
    }

    @Test
    fun osRelease() {
        val ubuntu = "Linux 6.8.0-49-generic\nPRETTY_NAME=\"Ubuntu 24.04.1 LTS\"\nNAME=\"Ubuntu\"\nID=ubuntu\nID_LIKE=debian\n"
        assertEquals("ubuntu", OsDetect.fromProbe(ubuntu))
        assertEquals("redhat", OsDetect.fromProbe("Linux 5.14.0\nID=\"rhel\"\nID_LIKE=\"fedora\"\n"))
        // a system without its own logo goes by what it is like, else Tux
        assertEquals("ubuntu", OsDetect.fromProbe("Linux 6.9.3\nID=pop\nID_LIKE=\"ubuntu debian\"\n"))
        assertEquals("redhat", OsDetect.fromProbe("Linux 5.14.0\nID=\"rocky\"\nID_LIKE=\"rhel centos fedora\"\n"))
        assertEquals("linux", OsDetect.fromProbe("Linux 6.11.4\nID=fedora\n"))
        assertEquals("linux", OsDetect.fromProbe("Linux 4.19.0"))
        assertEquals("opensuse", OsDetect.fromProbe("Linux 6.4\nID=\"opensuse-tumbleweed\"\n"))
        assertEquals("openwrt", OsDetect.fromProbe("Linux 5.15.150\nNAME=\"OpenWrt\"\nID=\"openwrt\"\n"))
        assertEquals("arch", OsDetect.fromProbe("Linux 6.12.1-arch1-1\nID=arch\n"))
    }

    @Test
    fun appliancesWinOverTheirBase() {
        // a container on Proxmox (LXC) has the host's "-pve" kernel but is its own system
        assertEquals("debian", OsDetect.fromProbe("Linux 6.8.12-4-pve\nID=debian\n"))
        assertEquals("ubuntu", OsDetect.fromProbe("Linux 6.8.12-4-pve\nID=ubuntu\nID_LIKE=debian\n"))
        // Proxmox Backup Server
        assertEquals("proxmox", OsDetect.fromProbe("Linux 6.8.12-4-pve\nID=debian\n/usr/sbin/proxmox-backup-manager\n"))
        assertEquals("proxmox", OsDetect.fromProbe("Linux 6.8.12\nID=debian\n/usr/bin/pveversion\n"))
        assertEquals("unraid", OsDetect.fromProbe("Linux 6.1.106-Unraid\nID=slackware\n/etc/unraid-version\n"))
        assertEquals("synology", OsDetect.fromProbe("Linux 4.4.302+\n/etc/synoinfo.conf\n"))
        assertEquals("qnap", OsDetect.fromProbe("Linux 5.10.60-qnap\n/etc/config/uLinux.conf\n"))
        assertEquals("truenas", OsDetect.fromProbe("Linux 6.6.44-production+truenas\nID=debian\n/usr/bin/midclt\n"))
        assertEquals("truenas", OsDetect.fromProbe("FreeBSD 13.1-RELEASE-p9\n/usr/local/bin/midclt\n"))
        assertEquals("docker", OsDetect.fromProbe("Linux 6.10.4\nID=alpine\n/.dockerenv\n"))
    }

    @Test
    fun otherKernels() {
        assertEquals("apple", OsDetect.fromProbe("Darwin 24.1.0"))
        assertEquals("freebsd", OsDetect.fromProbe("FreeBSD 14.1-RELEASE"))
        assertEquals("openbsd", OsDetect.fromProbe("OpenBSD 7.6"))
        assertNull(OsDetect.fromProbe(""))
        assertNull(OsDetect.fromProbe("bad command: uname"))
    }

    @Test
    fun iconChoice() {
        val plain = SshHost(name = "a", host = "a.example", user = "me")
        assertNull(ServerIcon.shown(plain))
        assertEquals("os:debian", ServerIcon.shown(plain.copy(os = "debian")))
        // the user's choice wins over what was found
        assertEquals("g:nas", ServerIcon.shown(plain.copy(os = "debian", icon = "g:nas")))
        assertTrue(ServerIcon.isLogo("os:debian"))
        assertFalse(ServerIcon.isLogo("os:windows"))
        assertFalse(ServerIcon.isLogo("g:nas"))
        assertNotEquals(0, ServerIcon.drawable("os:debian"))
        assertNotEquals(0, ServerIcon.drawable("g:switch"))
        assertEquals(0, ServerIcon.drawable("os:unknown"))
        assertEquals(0, ServerIcon.drawable(null))
        assertEquals("Debian", ServerIcon.systemName("os:debian"))
        // Windows has no free logo: not in the picker, shown as the computer
        assertTrue(ServerIcon.SYSTEMS.none { it.first == "windows" })
        assertEquals(ServerIcon.drawable("g:computer"), ServerIcon.drawable("os:windows"))
        assertEquals("Windows", ServerIcon.systemName("os:windows"))
        // every system OsDetect can answer has an icon
        for (slug in listOf("ubuntu", "debian", "raspberrypi", "redhat", "centos", "almalinux", "arch", "alpine", "manjaro", "mint",
            "opensuse", "kali", "linux", "freebsd", "openbsd", "apple", "windows", "proxmox", "truenas", "unraid", "synology", "qnap",
            "openwrt", "mikrotik", "cisco", "docker")) {
            assertNotEquals(slug, 0, ServerIcon.drawable(ServerIcon.os(slug)))
        }
    }
}
