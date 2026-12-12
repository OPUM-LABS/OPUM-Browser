package ch.opumlabs.opumbrowser.pref.store

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefCore
import ch.opumlabs.opumbrowser.pref.PrefFloat

/**
 * Settings of the file `PrefFloat`, formerly its static fields (2026-11-17). Same keys and defaults. Names come from the keys.
 */
object FloatSettings : SettingStore() {
    override fun open(context: Context): PrefCore? = PrefFloat.get(context)

    val flt1Icon = int("mFlt1Icon") { 0 }
    val flt2Icon = int("mFlt2Icon") { 0 }
    val flt3Icon = int("mFlt3Icon") { 0 }
    val flt1Show = bool("mFlt1Show") { false }
    val flt2Show = bool("mFlt2Show") { false }
    val flt3Show = bool("mFlt3Show") { false }
    val flt1Alpha = int("mFlt1Alpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val flt1Color = int("mFlt1Color") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val flt1Pos = float("mFlt1Pos") { MainConst.presetPositions[5] }
    val flt2Alpha = int("mFlt2Alpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val flt2Color = int("mFlt2Color") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val flt2Pos = float("mFlt2Pos") { MainConst.presetPositions[5] }
    val flt3Alpha = int("mFlt3Alpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val flt3Color = int("mFlt3Color") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val flt3Pos = float("mFlt3Pos") { MainConst.presetPositions[5] }
    val flt1LtX = float("mFlt1LtX") { -1.0f }
    val flt1RtX = float("mFlt1RtX") { -1.0f }
    val flt1UpY = float("mFlt1UpY") { -1.0f }
    val flt1DnY = float("mFlt1DnY") { -1.0f }
    val flt2LtX = float("mFlt2LtX") { -1.0f }
    val flt2RtX = float("mFlt2RtX") { -1.0f }
    val flt2UpY = float("mFlt2UpY") { -1.0f }
    val flt2DnY = float("mFlt2DnY") { -1.0f }
    val flt3LtX = float("mFlt3LtX") { -1.0f }
    val flt3RtX = float("mFlt3RtX") { -1.0f }
    val flt3UpY = float("mFlt3UpY") { -1.0f }
    val flt3DnY = float("mFlt3DnY") { -1.0f }

    /** The action a switched-off button had (2026-11-27): switching it on again brings it back. */
    val flt1Last = int("mFlt1Last") { 0 }
    val flt2Last = int("mFlt2Last") { 0 }
    val flt3Last = int("mFlt3Last") { 0 }

    /** Size of all floating buttons in % of the old 48 dp (2026-11-27). */
    val fltSize = int("mFltSize") { SIZE_DEFAULT }

    /**
     * The scroll stick ([ch.opumlabs.opumbrowser.ui.browser.StickView], 2026-12-12): on, also in the tab overview, its
     * size in % of 70 dp (its own since 2026-12-12, before it followed [fltSize]), its speed in %, the action of a tap on a page (back to top) and its place, 0–1 of the way between the screen's edges
     * and between the bars.
     */
    val stickOn = bool("mStickOn") { false }
    val stickTabs = bool("mStickTabs") { true }
    val stickSize = int("mStickSize") { STICK_SIZE }
    val stickSpeed = int("mStickSpeed") { STICK_SPEED }
    val stickAction = int("mStickAction") { STICK_ACTION }
    val stickX = float("mStickX") { 1.0f }
    val stickY = float("mStickY") { 0.8f }

    const val STICK_SIZE = 100
    const val STICK_SIZE_MIN = 60
    const val STICK_SIZE_MAX = 200
    const val STICK_SPEED = 100
    const val STICK_SPEED_MIN = 25
    const val STICK_SPEED_MAX = 200
    const val STICK_ACTION = 55

    const val SIZE_DEFAULT = 125
    const val SIZE_MIN = 75
    const val SIZE_MAX = 150

    override fun afterLoad() {
        // PrefFloat.r reloads the file while this marker is empty
        PrefFloat.loadedTag = "PrefFloat"
    }
}
