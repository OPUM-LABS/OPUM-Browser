package ch.opumlabs.opumbrowser.pref.store

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefCore
import ch.opumlabs.opumbrowser.pref.PrefEditor

/**
 * Settings of the file `PrefEditor`, formerly its static fields (2026-11-17). Same keys and defaults. Names come from the keys.
 */
object EditorSettings : SettingStore() {
    override fun open(context: Context): PrefCore? = PrefEditor.get(context)

    val iconAlpha = int("mIconAlpha") { MainConst.BUTTON_ALPHA }
    val iconColor = int("mIconColor") { MainConst.gradientColors[5] }
    val iconPos = float("mIconPos") { MainConst.presetPositions[5] }
    val ttsAlpha = int("mTtsAlpha") { MainConst.BUTTON_ALPHA }
    val ttsColor = int("mTtsColor") { MainConst.gradientColors[5] }
    val ttsPos = float("mTtsPos") { MainConst.presetPositions[5] }
    val zoomAlpha = int("mZoomAlpha") { MainConst.BUTTON_ALPHA }
    val zoomColor = int("mZoomColor") { MainConst.gradientColors[5] }
    val zoomPos = float("mZoomPos") { MainConst.presetPositions[5] }
    val scrFilUse = int("mScrFilUse") { 0 }
    val scrFilAlpha = int("mScrFilAlpha") { 60 }
    val scrFilColor = int("mScrFilColor") { MainConst.gradientColors[7] }
    val scrFilPos = float("mScrFilPos") { MainConst.presetPositions[7] }
    val gridAlpha = int("mGridAlpha") { 0 }
    val gridColor = int("mGridColor") { MainConst.gradientColors[5] }
    val gridPos = float("mGridPos") { MainConst.presetPositions[5] }
    val botAlpha = int("mBotAlpha") { 0 }
    /** Top bar transparency 0–90 % (added 2026-11-19); since 2026-12-03 one slider on Appearance › Theme sets it and [botAlpha] together. */
    val topAlpha = int("mTopAlpha") { 0 }
    val upAlpha = int("mUpAlpha") { 25 }
    val newsAlpha = int("mNewsAlpha") { MainConst.BUTTON_ALPHA }
    val newsColor = int("mNewsColor") { MainConst.gradientColors[5] }
    val newsPos = float("mNewsPos") { MainConst.presetPositions[5] }
    val handAlpha = int("mHandAlpha") { 0 }
    val handColor = int("mHandColor") { MainConst.gradientColors[5] }
    val handPos = float("mHandPos") { MainConst.presetPositions[5] }
    val passAlpha = int("mPassAlpha") { MainConst.BUTTON_ALPHA }
    val passColor = int("mPassColor") { MainConst.gradientColors[5] }
    val passPos = float("mPassPos") { MainConst.presetPositions[5] }
    val trnsAlpha = int("mTrnsAlpha") { MainConst.BUTTON_ALPHA }
    val trnsColor = int("mTrnsColor") { MainConst.gradientColors[5] }
    val trnsPos = float("mTrnsPos") { MainConst.presetPositions[5] }

    override fun afterLoad() {
        // PrefEditor.r reloads the file while this marker is empty
        PrefEditor.loadedTag = "PrefEditor"
    }
}
