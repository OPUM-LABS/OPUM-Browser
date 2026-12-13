package ch.opumlabs.opumbrowser.ui.settings

import android.app.Activity
import android.content.Context
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingsListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefZone
import ch.opumlabs.opumbrowser.pref.PrefZtri
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.main.StreamUtil

/*
 * Rows that moved between settings pages when the settings were regrouped (2026-11-19): the old "Advanced" and "Site"
 * pages were split up, text size and font went to Appearance. Each row keeps its own state and dialog, so a page only
 * adds the section. [version] is bumped by the page's reset so the rows read their values again.
 */

/**
 * A limit as one slider: its left end (below [minOn]) shows [offRes] ("Unlimited", "Never") and stores 0. Greyed out
 * with [reason] when not [enabled]. Used by Performance & memory and Tabs (the open limit).
 */
internal fun SettingsListScope.limitSlider(
    titleRes: Int,
    state: ch.opumlabs.opumbrowser.ui.prefs.PrefState<Int>,
    max: Int,
    minOn: Int = 3,
    offRes: Int = R.string.history_none,
    enabled: Boolean = true,
    reason: String? = null,
    label: (Int) -> String = { it.toString() },
) {
    item {
        val off = stringResource(offRes)
        SettingSliderRow(
            title = stringResource(titleRes),
            value = if (state.value < minOn) minOn - 1 else state.value.coerceAtMost(max),
            range = (minOn - 1)..max,
            label = { if (it < minOn) off else label(it) },
            enabled = enabled,
            summary = if (enabled) null else reason,
            onValueChange = { state.set(if (it < minOn) 0 else it) },
        )
    }
}

// ---- Appearance: text size and font (from Web content) -----------------------------------------------------------

internal fun fontName(context: Context): String {
    if (!ZoneSettings.userFont.value) return context.getString(R.string.font_default)
    val path = ZoneSettings.fontPath.value
    val name = if (!path.isNullOrEmpty() && path.startsWith("app://")) {
        val comma = path.lastIndexOf(',')
        if (comma > 0 && comma + 1 < path.length) path.substring(comma + 1) else null
    } else {
        StreamUtil.uriFileName(context, path)
    }
    return if (name.isNullOrEmpty()) context.getString(R.string.no_title) else name
}

/** Restores the defaults of [TextSettingsActivity] (text size, the zoom button, the font). */
fun resetTextFont(context: Context) {
    val color = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
    val pos = MainConst.presetPositions[5]
    if (ZtriSettings.zoomIcon.value || ZtriSettings.zoomSize.value != 200) {
        ZtriSettings.editLocal { set(ZtriSettings.zoomIcon, false) }; ZtriSettings.editLocal { set(ZtriSettings.zoomSize, 200) }
        val p = PrefZtri.get(context)
        p.removeKey("mZoomIcon"); p.removeKey("mZoomSize"); p.save()
    }
    if (ZoneSettings.textSize.value != 100) ZoneSettings.reset(context, listOf(ZoneSettings.textSize))
    if (EditorSettings.zoomAlpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || EditorSettings.zoomColor.value != color || EditorSettings.zoomPos.value.compareTo(pos) != 0) {
        EditorSettings.editLocal { set(EditorSettings.zoomAlpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }; EditorSettings.editLocal { set(EditorSettings.zoomColor, color) }; EditorSettings.editLocal { set(EditorSettings.zoomPos, pos) }; PrefEditor.zoomArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
        val p = PrefEditor.get(context)
        p.removeKey("mZoomAlpha"); p.removeKey("mZoomColor"); p.removeKey("mZoomPos"); p.save()
    }
    if (ZoneSettings.userFont.value || ZoneSettings.fontBold.value || !ZoneSettings.fontPath.value.isNullOrEmpty()) {
        ZoneSettings.editLocal { set(ZoneSettings.userFont, false) }; ZoneSettings.editLocal { set(ZoneSettings.fontPath, "") }; ZoneSettings.editLocal { set(ZoneSettings.fontBold, false) }
        val p = PrefZone.get(context, false)
        p.removeKey("mUserFont"); p.removeKey("mFontPath"); p.removeKey("mFontBold"); p.save()
    }
}

// ---- Links to other screens -------------------------------------------------------------------------------------

/** A row that opens another settings screen. */
fun SettingsListScope.screenLinkRow(titleRes: Int, summary: String? = null, open: (Activity) -> Unit) {
    item {
        val activity = activityOf(LocalContext.current)
        SettingRow(title = stringResource(titleRes), summary = summary, onClick = { activity?.let(open) }, mark = { SubpageMark() })
    }
}

/** The activity behind [context] (Compose may hand out a wrapped context). */
fun activityOf(context: Context): Activity? {
    var c: Context? = context
    while (c is android.content.ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
