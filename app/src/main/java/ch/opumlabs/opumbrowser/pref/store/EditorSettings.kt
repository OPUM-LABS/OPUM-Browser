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

    val iconAlpha = int("mIconAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val iconColor = int("mIconColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val iconPos = float("mIconPos") { MainConst.presetPositions[5] }
    val ttsAlpha = int("mTtsAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val ttsColor = int("mTtsColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val ttsPos = float("mTtsPos") { MainConst.presetPositions[5] }
    val zoomAlpha = int("mZoomAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val zoomColor = int("mZoomColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val zoomPos = float("mZoomPos") { MainConst.presetPositions[5] }
    val scrFilUse = int("mScrFilUse") { 0 }
    val scrFilAlpha = int("mScrFilAlpha") { 60 }
    val scrFilColor = int("mScrFilColor") { MainConst.gradientColors[7] }
    val scrFilPos = float("mScrFilPos") { MainConst.presetPositions[7] }
    val gridAlpha = int("mGridAlpha") { 0 }
    val gridColor = int("mGridColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val gridPos = float("mGridPos") { MainConst.presetPositions[5] }
    val botAlpha = int("mBotAlpha") { 0 }
    /** Top bar transparency 0–90 % (added 2026-11-19); since 2026-12-03 one slider on Appearance › Theme sets it and [botAlpha] together. */
    val topAlpha = int("mTopAlpha") { 0 }
    val upAlpha = int("mUpAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val newsAlpha = int("mNewsAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val newsColor = int("mNewsColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val newsPos = float("mNewsPos") { MainConst.presetPositions[5] }
    val handAlpha = int("mHandAlpha") { 0 }
    val handColor = int("mHandColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val handPos = float("mHandPos") { MainConst.presetPositions[5] }
    val passAlpha = int("mPassAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val passColor = int("mPassColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val passPos = float("mPassPos") { MainConst.presetPositions[5] }
    val trnsAlpha = int("mTrnsAlpha") { ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME }
    val trnsColor = int("mTrnsColor") { ch.opumlabs.opumbrowser.pref.ButtonTint.THEME }
    val trnsPos = float("mTrnsPos") { MainConst.presetPositions[5] }

    override fun afterLoad() {
        // PrefEditor.r reloads the file while this marker is empty
        PrefEditor.loadedTag = "PrefEditor"
    }
}
