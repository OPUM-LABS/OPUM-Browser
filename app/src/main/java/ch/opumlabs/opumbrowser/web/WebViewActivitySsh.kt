package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ui.ssh.SshActivity

/**
 * Opens the SSH client (2026-12-06), at [uri] (`ssh://user@host`) when given. While it is off (Settings › General ›
 * SSH client) a button that still carries the action says so.
 */
fun WebViewActivity.openSsh(uri: String?) {
    if (!MainSettings.sshOn.value) {
        MainUtil.showToast(this, R.string.ssh_off)
        return
    }
    LockedSpaceGuard.onOpenSsh()
    SshActivity.open(this, uri)
}

/** An `ssh://` address typed or followed: opens the SSH client while it is on; true when it was taken. */
fun WebViewActivity.takeSshAddress(text: String?): Boolean {
    if (!MainSettings.sshOn.value || !ch.opumlabs.opumbrowser.ssh.SshUri.isSsh(text)) return false
    LockedSpaceGuard.onOpenSsh()
    SshActivity.open(this, text?.trim())
    return true
}
