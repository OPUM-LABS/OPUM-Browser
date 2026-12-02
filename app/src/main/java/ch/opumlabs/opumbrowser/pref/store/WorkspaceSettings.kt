package ch.opumlabs.opumbrowser.pref.store

import android.content.Context
import ch.opumlabs.opumbrowser.pref.PrefCore
import ch.opumlabs.opumbrowser.pref.PrefSpace

/**
 * The stored values of the workspaces (file `PrefSpace`, 2026-11-24); [Workspaces] reads and changes them.
 */
object WorkspaceSettings : SettingStore() {
    override fun open(context: Context): PrefCore? = PrefSpace.get(context, false)

    /** The workspaces other than Main, as JSON ([Workspaces.format]). */
    val list = string("mSpaces") { "" }

    /** The number of the workspace in use ([Workspaces.MAIN] when none was chosen). */
    val current = int("mSpaceNow") { Workspaces.MAIN }

    /** The number the next new workspace gets: numbers are never used twice ([Workspaces.nextNumber]). */
    val next = int("mSpaceNext") { Workspaces.FIRST_NUMBER }

    /** The open tab of each space (Main and workspaces) when it was left, as JSON ([Workspaces.formatTabs]). */
    val tabs = string("mSpaceTabs") { "" }

    /** What incognito kept before it became temporary has been moved into a workspace, once (2026-11-24). */
    val migrated = bool("mSpaceMoved") { false }

    /** A backup was restored: the next start deletes leftovers of workspaces not in the restored list ([ch.opumlabs.opumbrowser.web.WorkspaceData.dropUnlisted]). */
    val restored = bool("mSpaceRestored") { false }

    /** WebView profiles of deleted workspaces still to delete (comma-separated numbers; [Workspaces.dropList]). */
    val drop = string("mSpaceDrop") { "" }
}
