package ch.opumlabs.opumbrowser.pref.store

import android.content.Context
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefCore

/**
 * Settings of the file `PrefAlbum`, formerly its static fields (2026-11-17). Same keys and defaults. Names come from the keys.
 */
object AlbumSettings : SettingStore() {
    override fun open(context: Context): PrefCore? = PrefAlbum.get(context, false)

    val guideDown = bool("mGuideDown") { true }
    /** The image list leaves out icons and other small pictures. */
    val imageNoSmall = bool("mImageNoSmall") { false }
    val imageType = int("mImageType2") { 126 }
    val guideTab = bool("mGuideTab") { true }
    val filterAdd = string("mFilterAdd4") { "" }
    val adguardAdd = string("mAdguardAdd2") { "" }
    /** Lists picked in the uBlock Origin catalog of `DialogSetFilter` (indexes, "/"-separated). */
    val uboAdd = string("mUboAdd") { "" }
    /** Lists picked in the Brave catalog of `DialogSetFilter` (indexes, "/"-separated). */
    val braveAdd = string("mBraveAdd") { "" }
    /** The "add uBlock Origin's recommended lists" card on the Ad filter screen was answered (added or dismissed). */
    val uboOfferDone = bool("mUboOfferDone") { false }
    /** Requests the web filter blocked since the app was installed (shown in the Web Filter dialog; `PageStats`). */
    val uboBlockedTotal = long("mUboBlockedTotal") { 0L }
    /** The day ([java.time.LocalDate.toEpochDay]) [uboBlockedToday] counts (the "Trackers blocked" home tile, 2026-12-02). */
    val uboBlockedDay = long("mUboBlockedDay") { 0L }
    /** Requests the web filter blocked on [uboBlockedDay]. */
    val uboBlockedToday = long("mUboBlockedToday") { 0L }
    /** The day the blocked counters were set back to 0 (epoch ms); 0 = they count since the install. */
    val uboResetTime = long("mUboResetTime") { 0L }
    /** The last days' numbers ("Privacy this week" home tile, 2026-12-03; `WeekCounts`). */
    val uboWeek = string("mUboWeek") { "" }
    val transMode = int("mTransMode2") { 0 }
    val transIcon = bool("mTransIcon") { false }
    val transPage = bool("mTransPage") { false }
    /** No translate button at all, neither in the address bar nor floating (2026-11-26); the menu still translates. */
    val transHide = bool("mTransHide") { false }
    val transPick = string("mTransPick") { "" }
    val transCode = string("mTransCode") { "" }
    val dappName = string("mDappName2") { "" }
    val dappPkg = string("mDappPkg2") { "" }
    val dappCls = string("mDappCls2") { "" }
    val playName = string("mPlayName2") { "" }
    val playPkg = string("mPlayPkg2") { "" }
    val playCls = string("mPlayCls2") { "" }
    val webBookDir = string("mWebBookDir") { "" }
    val tabAnim = bool("mTabAnim") { true }
    val linkApp = bool("mLinkApp") { false }

    override fun afterLoad() {
        // PrefAlbum.r reloads the file while this marker is empty
        PrefAlbum.loadedTag = "PrefAlbum"
    }
}
