package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import androidx.compose.runtime.LaunchedEffect
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefFloat
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The three floating buttons: the action of each, its colour as circles and its transparency (the colour dialog
 * before 2026-11-26) and whether it is always visible.
 */
class FloatSettingsActivity : OpumComposeActivity() {

    private fun action(n: Int) = when (n) { 1 -> FloatSettings.flt1Icon.value; 2 -> FloatSettings.flt2Icon.value; else -> FloatSettings.flt3Icon.value }
    private fun color(n: Int) = when (n) {
        1 -> ch.opumlabs.opumbrowser.pref.ButtonTint.argb(FloatSettings.flt1Color.value, FloatSettings.flt1Alpha.value)
        2 -> ch.opumlabs.opumbrowser.pref.ButtonTint.argb(FloatSettings.flt2Color.value, FloatSettings.flt2Alpha.value)
        else -> ch.opumlabs.opumbrowser.pref.ButtonTint.argb(FloatSettings.flt3Color.value, FloatSettings.flt3Alpha.value)
    }

    @Composable
    override fun Content() {
        val context: Context = this
        val actions = listOf(
            rememberPref({ FloatSettings.flt1Icon.value }) { FloatSettings.edit(context) { set(FloatSettings.flt1Icon, it) } },
            rememberPref({ FloatSettings.flt2Icon.value }) { FloatSettings.edit(context) { set(FloatSettings.flt2Icon, it) } },
            rememberPref({ FloatSettings.flt3Icon.value }) { FloatSettings.edit(context) { set(FloatSettings.flt3Icon, it) } },
        )
        // the action each button had before it was switched off
        val lasts = listOf(
            rememberPref({ FloatSettings.flt1Last.value }) { FloatSettings.edit(context) { set(FloatSettings.flt1Last, it) } },
            rememberPref({ FloatSettings.flt2Last.value }) { FloatSettings.edit(context) { set(FloatSettings.flt2Last, it) } },
            rememberPref({ FloatSettings.flt3Last.value }) { FloatSettings.edit(context) { set(FloatSettings.flt3Last, it) } },
        )
        val buttonSize = rememberPref({ FloatSettings.fltSize.value.coerceIn(FloatSettings.SIZE_MIN, FloatSettings.SIZE_MAX) }) {
            FloatSettings.edit(context) { set(FloatSettings.fltSize, it) }
        }
        var liveSize by remember { mutableIntStateOf(buttonSize.value) }
        val shows = listOf(
            rememberPref({ FloatSettings.flt1Show.value }) { FloatSettings.edit(context) { set(FloatSettings.flt1Show, it) } },
            rememberPref({ FloatSettings.flt2Show.value }) { FloatSettings.edit(context) { set(FloatSettings.flt2Show, it) } },
            rememberPref({ FloatSettings.flt3Show.value }) { FloatSettings.edit(context) { set(FloatSettings.flt3Show, it) } },
        )
        val looks = listOf(
            Triple(FloatSettings.flt1Color, FloatSettings.flt1Alpha, FloatSettings.flt1Pos),
            Triple(FloatSettings.flt2Color, FloatSettings.flt2Alpha, FloatSettings.flt2Pos),
            Triple(FloatSettings.flt3Color, FloatSettings.flt3Alpha, FloatSettings.flt3Pos),
        )
        fun storeArgb(n: Int) {
            val argb = color(n)
            when (n) { 1 -> PrefFloat.flt1Argb = argb; 2 -> PrefFloat.flt2Argb = argb; else -> PrefFloat.flt3Argb = argb }
        }
        val baseColors = looks.mapIndexed { i, (c, _, p) ->
            rememberPref({ c.value }) { v ->
                val at = MainConst.gradientColors.indexOf(v)
                FloatSettings.edit(context) { set(c, v); if (at >= 0) set(p, MainConst.presetPositions[at]) }
                storeArgb(i + 1)
            }
        }
        val alphas = looks.mapIndexed { i, (_, a, _) ->
            rememberPref({ a.value }) { v -> FloatSettings.edit(context) { set(a, v) }; storeArgb(i + 1) }
        }
        val liveAlphas = remember { listOf(mutableIntStateOf(ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alphas[0].value)), mutableIntStateOf(ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alphas[1].value)), mutableIntStateOf(ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alphas[2].value))) }
        val colors = (0..2).map { ch.opumlabs.opumbrowser.pref.ButtonTint.argb(baseColors[it].value, liveAlphas[it].intValue) }
        var pickerFor by remember { mutableIntStateOf(0) } // button number whose action picker is open
        var resetting by remember { mutableStateOf(false) }

        fun reloadLooks() {
            for (i in 0..2) { baseColors[i].reload(looks[i].first.value); alphas[i].reload(looks[i].second.value); liveAlphas[i].intValue = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alphas[i].value) }
        }
        OnScreenResume { reloadLooks() }

        SettingsScaffold(
            title = stringResource(R.string.float_button),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            // what the buttons look like on a page (colour, icon), live
            item { FloatPreview(actions.map { it.value }, colors, liveSize) }
            // one size for all floating buttons (2026-11-27)
            item {
                SettingSliderRow(
                    title = stringResource(R.string.float_size), value = buttonSize.value,
                    range = FloatSettings.SIZE_MIN..FloatSettings.SIZE_MAX, label = { "$it%" },
                    onValueChange = { buttonSize.set(it); liveSize = it },
                    below = { v -> LaunchedEffect(v) { liveSize = v } },
                )
            }
            for (n in 1..3) {
                val used = actions[n - 1].value != 0
                // switched off, the button keeps its action for when it is switched on again
                val kept = if (used) actions[n - 1].value else lasts[n - 1].value
                settingsHeader(getString(R.string.button_title) + " " + n)
                item {
                    // on: its action, or the picker when it never had one; off: the action is kept (dimmed)
                    SettingRow(
                        title = stringResource(R.string.hd_action),
                        summary = if (kept != 0) stringResource(ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.labelRes(kept)) else stringResource(R.string.not_used),
                        onClick = { pickerFor = n },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (used) FloatFace(actions[n - 1].value, colors[n - 1], 30.dp)
                                Switch(
                                    checked = used,
                                    onCheckedChange = { on ->
                                        if (!on) { lasts[n - 1].set(actions[n - 1].value); actions[n - 1].set(0) }
                                        else if (lasts[n - 1].value > 0) actions[n - 1].set(lasts[n - 1].value)
                                        else pickerFor = n
                                    },
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                        },
                    )
                }
                if (used) {
                    item {
                        ButtonColorCircles(
                            title = stringResource(R.string.icon_color), enabled = true, reason = null,
                            selected = baseColors[n - 1].value, transparency = liveAlphas[n - 1].intValue, onPick = baseColors[n - 1]::set,
                        )
                    }
                    item {
                        ButtonAlphaRow(
                            title = stringResource(R.string.color_alpha),
                            alphas[n - 1].value, enabled = true,
                            onSet = { alphas[n - 1].set(it); liveAlphas[n - 1].intValue = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(it) }, onLive = { liveAlphas[n - 1].intValue = it },
                        )
                    }
                    item {
                        SettingSwitchRow(
                            title = stringResource(R.string.always_visible),
                            checked = shows[n - 1].value,
                            onCheckedChange = shows[n - 1]::set,
                        )
                    }
                    // one-handed mode: how far the page moves down (was under the one-handed mode button's own settings)
                    if (actions[n - 1].value == ONE_HAND) {
                        item {
                            SettingRow(
                                title = stringResource(R.string.onehand_area),
                                onClick = { startActivity(android.content.Intent(context, HandAreaSettingsActivity::class.java)) },
                                mark = { SubpageMark() },
                            )
                        }
                    }
                }
            }
            settingsFooter(getString(R.string.drag_move_guide))
        }

        if (pickerFor != 0) {
            val n = pickerFor
            // closing the picker without a choice leaves the button as it was (off stays off)
            ch.opumlabs.opumbrowser.ui.components.OpumSheetBox(onDismiss = { pickerFor = 0 }) {
                androidx.compose.foundation.layout.Box {
                    Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
                        Text(
                            stringResource(R.string.button_title) + " " + n, style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        ch.opumlabs.opumbrowser.ui.browser.ActionCatalog(
                            // any action; a family opens to show its members (one button runs one action)
                            onPick = { id ->
                                if (id > 0 && !ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.isFamily(id)) { actions[n - 1].set(id); lasts[n - 1].set(id) }
                                pickerFor = 0
                            },
                            chosen = setOf(actions[n - 1].value), maxHeight = 460.dp, expandFamilies = true,
                        )
                        TextButton(onClick = { pickerFor = 0 }, modifier = Modifier.align(Alignment.End).padding(end = 12.dp)) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    FloatSettingsActivity.resetToDefaults(context)
                    for (menuFor in 1..3) {
                        actions[menuFor - 1].reload(action(menuFor))
                    }
                    reloadLooks()
                    for (i in 0..2) lasts[i].reload(0)
                    buttonSize.reload(FloatSettings.fltSize.value); liveSize = buttonSize.value
                    shows[0].reload(FloatSettings.flt1Show.value); shows[1].reload(FloatSettings.flt2Show.value); shows[2].reload(FloatSettings.flt3Show.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** A floating button as the browser draws it: a circle in its colour with the action's white icon and a thin ring. */
    @Composable
    private fun FloatFace(action: Int, color: Int, size: androidx.compose.ui.unit.Dp) {
        Box(
            Modifier.size(size).clip(CircleShape).background(Color(color)).border(1.dp, Color(0x33000000), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(painterResource(ImageUtil.iconResFor(action, 2)), null, Modifier.size(size * 0.6f))
        }
    }

    /**
     * Preview: a small page with the bars and the buttons that are on, as on a web page (along the right edge, where they
     * start; on the real page each can be dragged to its own place).
     */
    @Composable
    private fun FloatPreview(actions: List<Int>, colors: List<Int>, sizePct: Int) {
        val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUi
        val bar = if (dark) MyBarFrameColors.dark else MyBarFrameColors.light
        Surface(
            shape = RoundedCornerShape(18.dp), color = if (dark) Color(0xFF101114) else Color.White,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(170.dp),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().height(22.dp).background(bar))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val line = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        for (w in floatArrayOf(0.5f, 0.9f, 0.8f, 0.95f, 0.6f)) Box(Modifier.fillMaxWidth(w).height(6.dp).background(line, RoundedCornerShape(3.dp)))
                    }
                    Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // drawn at the chosen size (the old 48 dp buttons were 26 dp here)
                        for (i in 0..2) if (actions[i] != 0) FloatFace(actions[i], colors[i], 26.dp * (sizePct / 100f))
                    }
                    if (actions.all { it == 0 }) {
                        Text(
                            stringResource(R.string.not_used), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(22.dp).background(bar))
            }
        }
    }

    companion object {
    /** The floating button action "One-handed mode" (index in `MainConst.mainMenuNames`). */
    const val ONE_HAND = 46

    /**
     * Once (2026-11-25): the separate one-handed mode button is gone; a floating button does the same. If it was on,
     * it becomes the first unused floating button (its colour and place kept, always visible) and is switched off. Without a
     * free floating button it is just switched off (the menu and bar actions still have one-handed mode).
     */
    @JvmStatic
    fun moveHandButton(context: Context) {
        if (!ch.opumlabs.opumbrowser.pref.store.ZtriSettings.handIcon.value) return
        val handColor = ch.opumlabs.opumbrowser.pref.store.EditorSettings.handColor.value
        val handAlpha = ch.opumlabs.opumbrowser.pref.store.EditorSettings.handAlpha.value
        val handPos = ch.opumlabs.opumbrowser.pref.store.EditorSettings.handPos.value
        val ztri = ch.opumlabs.opumbrowser.pref.store.ZtriSettings
        val place = floatArrayOf(ztri.handLtX.value, ztri.handRtX.value, ztri.handUpY.value, ztri.handDnY.value)
        val slots = listOf(FloatSettings.flt1Icon, FloatSettings.flt2Icon, FloatSettings.flt3Icon)
        val used = slots.any { it.value == ONE_HAND }
        val free = slots.indexOfFirst { it.value == 0 }
        if (!used && free >= 0) {
            FloatSettings.edit(context) {
                when (free) {
                    0 -> { set(FloatSettings.flt1Icon, ONE_HAND); set(FloatSettings.flt1Show, true); set(FloatSettings.flt1Color, handColor); set(FloatSettings.flt1Alpha, handAlpha); set(FloatSettings.flt1Pos, handPos); set(FloatSettings.flt1LtX, place[0]); set(FloatSettings.flt1RtX, place[1]); set(FloatSettings.flt1UpY, place[2]); set(FloatSettings.flt1DnY, place[3]) }
                    1 -> { set(FloatSettings.flt2Icon, ONE_HAND); set(FloatSettings.flt2Show, true); set(FloatSettings.flt2Color, handColor); set(FloatSettings.flt2Alpha, handAlpha); set(FloatSettings.flt2Pos, handPos); set(FloatSettings.flt2LtX, place[0]); set(FloatSettings.flt2RtX, place[1]); set(FloatSettings.flt2UpY, place[2]); set(FloatSettings.flt2DnY, place[3]) }
                    else -> { set(FloatSettings.flt3Icon, ONE_HAND); set(FloatSettings.flt3Show, true); set(FloatSettings.flt3Color, handColor); set(FloatSettings.flt3Alpha, handAlpha); set(FloatSettings.flt3Pos, handPos); set(FloatSettings.flt3LtX, place[0]); set(FloatSettings.flt3RtX, place[1]); set(FloatSettings.flt3UpY, place[2]); set(FloatSettings.flt3DnY, place[3]) }
                }
            }
            when (free) {
                0 -> PrefFloat.flt1Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(handColor, handAlpha)
                1 -> PrefFloat.flt2Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(handColor, handAlpha)
                else -> PrefFloat.flt3Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(handColor, handAlpha)
            }
        }
        ch.opumlabs.opumbrowser.pref.store.ZtriSettings.edit(context) { set(ch.opumlabs.opumbrowser.pref.store.ZtriSettings.handIcon, false) }
    }

    /** Restores the defaults of this page; also used by the reset of the Custom page. */
    @JvmStatic
    fun resetToDefaults(context: Context) {
        val color = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
        val pos = MainConst.presetPositions[5]
        if (ch.opumlabs.opumbrowser.pref.store.TtsSettings.handTop.value != 60) {
            ch.opumlabs.opumbrowser.pref.store.TtsSettings.reset(context, listOf(ch.opumlabs.opumbrowser.pref.store.TtsSettings.handTop))
        }
        if (FloatSettings.flt1Icon.value != 0) FloatSettings.reset(context, listOf(FloatSettings.flt1Icon))
        if (FloatSettings.flt2Icon.value != 0) FloatSettings.reset(context, listOf(FloatSettings.flt2Icon))
        if (FloatSettings.flt3Icon.value != 0) FloatSettings.reset(context, listOf(FloatSettings.flt3Icon))
        if (FloatSettings.flt1Alpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || FloatSettings.flt1Color.value != color || FloatSettings.flt1Pos.value.compareTo(pos) != 0) {
            FloatSettings.editLocal { set(FloatSettings.flt1Alpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }; FloatSettings.editLocal { set(FloatSettings.flt1Color, color) }; FloatSettings.editLocal { set(FloatSettings.flt1Pos, pos) }; PrefFloat.flt1Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            val p = PrefFloat.get(context)
            p.removeKey("mFlt1Alpha"); p.removeKey("mFlt1Color"); p.removeKey("mFlt1Pos"); p.save()
        }
        if (FloatSettings.flt2Alpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || FloatSettings.flt2Color.value != color || FloatSettings.flt2Pos.value.compareTo(pos) != 0) {
            FloatSettings.editLocal { set(FloatSettings.flt2Alpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }; FloatSettings.editLocal { set(FloatSettings.flt2Color, color) }; FloatSettings.editLocal { set(FloatSettings.flt2Pos, pos) }; PrefFloat.flt2Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            val p = PrefFloat.get(context)
            p.removeKey("mFlt2Alpha"); p.removeKey("mFlt2Color"); p.removeKey("mFlt2Pos"); p.save()
        }
        if (FloatSettings.flt3Alpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || FloatSettings.flt3Color.value != color || FloatSettings.flt3Pos.value.compareTo(pos) != 0) {
            FloatSettings.editLocal { set(FloatSettings.flt3Alpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }; FloatSettings.editLocal { set(FloatSettings.flt3Color, color) }; FloatSettings.editLocal { set(FloatSettings.flt3Pos, pos) }; PrefFloat.flt3Argb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            val p = PrefFloat.get(context)
            p.removeKey("mFlt3Alpha"); p.removeKey("mFlt3Color"); p.removeKey("mFlt3Pos"); p.save()
        }
        FloatSettings.reset(context, listOf(FloatSettings.flt1Last, FloatSettings.flt2Last, FloatSettings.flt3Last, FloatSettings.fltSize))
        if (FloatSettings.flt1Show.value) FloatSettings.reset(context, listOf(FloatSettings.flt1Show))
        if (FloatSettings.flt2Show.value) FloatSettings.reset(context, listOf(FloatSettings.flt2Show))
        if (FloatSettings.flt3Show.value) FloatSettings.reset(context, listOf(FloatSettings.flt3Show))
    }
    }
}
