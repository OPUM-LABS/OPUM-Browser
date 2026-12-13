package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.EXTRA_FOCUS
import ch.opumlabs.opumbrowser.ui.components.LinkMark
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsDivider
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.valueOnPage
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.wview.FloatButton
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Settings › Toolbars & controls › Buttons on the page (2026-11-26): every button that sits on a web page, with what it
 * does now. Each one is set up with its feature, so a row opens that page at the button (scrolled to and flashed). Below,
 * "Put buttons back in place" forgets where they were dragged; Reset restores all of them (on / off, colour, place).
 */
class ButtonsSettingsActivity : OpumComposeActivity() {

    /** Opens [page] at the row titled [row]. */
    private fun open(page: Class<*>, row: Int) {
        startActivity(Intent(this, page).putExtra(EXTRA_FOCUS, getString(row)))
    }

    @Composable
    override fun Content() {
        val context: Context = this
        var tick by remember { mutableIntStateOf(0) } // bumped on resume: the button pages change these
        var resetting by remember { mutableStateOf(false) }
        OnScreenResume { tick++ }

        val on = stringResource(R.string.btn_on)
        val off = stringResource(R.string.btn_off)
        fun onOff(value: Boolean) = if (value) on else off

        SettingsScaffold(
            title = stringResource(R.string.page_buttons),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            item {
                val floats = "$tick".let { listOf(FloatSettings.flt1Icon.value, FloatSettings.flt2Icon.value, FloatSettings.flt3Icon.value).filter { it != 0 } }
                SettingRow(
                    title = stringResource(R.string.float_button),
                    summary = if (floats.isEmpty()) stringResource(R.string.not_used) else floats.joinToString(", ") { getString(ImageUtil.menuIconAt(it)) },
                    onClick = { startActivity(Intent(context, FloatSettingsActivity::class.java)) },
                    mark = { SubpageMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.scroll_stick),
                    summary = "$tick".let { onOff(FloatSettings.stickOn.value) },
                    onClick = { startActivity(Intent(context, StickSettingsActivity::class.java)) },
                    mark = { SubpageMark() },
                )
            }
            item {
                val place = "$tick".let { ZoneSettings.showUpPos.value.coerceIn(0, 3) }
                SettingRow(
                    title = stringResource(R.string.show_up),
                    summary = valueOnPage(stringResource(MainConst.scrollPosNames[place]), R.string.full_tool),
                    onClick = { open(FullScreenSettingsActivity::class.java, R.string.show_up) },
                    mark = { LinkMark() },
                )
            }
            item {
                val floating = "$tick".let { AlbumSettings.transPage.value }
                val hiddenNow = "$tick".let { AlbumSettings.transHide.value }
                SettingRow(
                    title = stringResource(R.string.hd_trans_button),
                    summary = valueOnPage(stringResource(if (hiddenNow) R.string.btn_hidden else if (floating) R.string.float_button else R.string.address_bar), R.string.translator),
                    onClick = { open(TransSettingsActivity::class.java, R.string.icon_pos) },
                    mark = { LinkMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.btn_read_stop),
                    summary = valueOnPage("$tick".let { onOff(TtsSettings.ttsIcon.value) }, R.string.tts_mode),
                    onClick = { open(TtsSettingsActivity::class.java, R.string.stop_icon) },
                    mark = { LinkMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.btn_text_zoom),
                    summary = valueOnPage("$tick".let { onOff(ZtriSettings.zoomIcon.value) }, R.string.appear_text_page),
                    onClick = { open(TextSettingsActivity::class.java, R.string.zoom_icon) },
                    mark = { LinkMark() },
                )
            }
            item {
                val saving = "$tick".let { SecretSettings.savePass.value }
                SettingRow(
                    title = stringResource(R.string.password_button),
                    summary = valueOnPage(if (saving) "$tick".let { onOff(ZtriSettings.passIcon.value) } else stringResource(R.string.pass_off_reason), R.string.password),
                    // always open: the password page is where saving is turned on (a greyed-out row led nowhere); while it
                    // is off the button row is not there, so the link points at "Save passwords"
                    onClick = { open(PasswordSettingsActivity::class.java, if (saving) R.string.password_button else R.string.password_save) },
                    mark = { LinkMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.news_search_button),
                    summary = valueOnPage("$tick".let { onOff(ZtriSettings.newsIcon.value) }, R.string.news_title),
                    onClick = { open(NewsSettingsActivity::class.java, R.string.search_icon) },
                    mark = { LinkMark() },
                )
            }
            item {
                val pos = "$tick".let { ZoneSettings.downPos.value.coerceIn(0, 3) }
                SettingRow(
                    title = stringResource(R.string.video_manager),
                    summary = valueOnPage(stringResource(MediaSettingsActivity.positionLabels[pos]), R.string.media),
                    onClick = { open(MediaSettingsActivity::class.java, R.string.video_manager) },
                    mark = { LinkMark() },
                )
            }
            settingsFooter(getString(R.string.page_buttons_info))
            settingsDivider()
            item {
                SettingRow(
                    title = stringResource(R.string.buttons_put_back),
                    summary = stringResource(R.string.buttons_put_back_sum),
                    onClick = {
                        putBack(context)
                        MainUtil.showToast(context, R.string.buttons_put_back_done)
                    },
                )
            }
        }

        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = { resetToDefaults(context); tick++ },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /**
         * Every start, cheap (2026-11-26): lavender is no longer a button colour. A button still in lavender follows the theme's colour,
         * and one that was also fully solid (the old default) gets the new default transparency.
         */
        @JvmStatic
        fun replaceLavender(context: Context) {
            val theme = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
            fun <S : ch.opumlabs.opumbrowser.pref.store.SettingStore> fix(
                store: S, color: ch.opumlabs.opumbrowser.pref.store.Setting<Int>, alpha: ch.opumlabs.opumbrowser.pref.store.Setting<Int>, apply: (Int) -> Unit,
            ) {
                if (color.value != MainConst.OLD_LAVENDER) return
                val solid = alpha.value == 0
                store.edit(context) { set(color, theme); if (solid) set(alpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }
                apply(ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color.value, alpha.value))
            }
            fix(EditorSettings, EditorSettings.ttsColor, EditorSettings.ttsAlpha) { PrefEditor.color = it }
            fix(EditorSettings, EditorSettings.zoomColor, EditorSettings.zoomAlpha) { PrefEditor.zoomArgb = it }
            fix(EditorSettings, EditorSettings.newsColor, EditorSettings.newsAlpha) { PrefEditor.newsArgb = it }
            fix(EditorSettings, EditorSettings.passColor, EditorSettings.passAlpha) { PrefEditor.passArgb = it }
            fix(EditorSettings, EditorSettings.trnsColor, EditorSettings.trnsAlpha) { PrefEditor.trnsArgb = it }
            fix(EditorSettings, EditorSettings.iconColor, EditorSettings.iconAlpha) { PrefEditor.iconArgb = it }
            fix(FloatSettings, FloatSettings.flt1Color, FloatSettings.flt1Alpha) { ch.opumlabs.opumbrowser.pref.PrefFloat.flt1Argb = it }
            fix(FloatSettings, FloatSettings.flt2Color, FloatSettings.flt2Alpha) { ch.opumlabs.opumbrowser.pref.PrefFloat.flt2Argb = it }
            fix(FloatSettings, FloatSettings.flt3Color, FloatSettings.flt3Alpha) { ch.opumlabs.opumbrowser.pref.PrefFloat.flt3Argb = it }
        }

        /** Forgets where every button was dragged: each goes back to its first spot (in the browser on its next look). */
        @JvmStatic
        fun putBack(context: Context) {
            FloatSettings.reset(
                context,
                listOf(
                    FloatSettings.flt1LtX, FloatSettings.flt1RtX, FloatSettings.flt1UpY, FloatSettings.flt1DnY,
                    FloatSettings.flt2LtX, FloatSettings.flt2RtX, FloatSettings.flt2UpY, FloatSettings.flt2DnY,
                    FloatSettings.flt3LtX, FloatSettings.flt3RtX, FloatSettings.flt3UpY, FloatSettings.flt3DnY,
                    FloatSettings.stickX, FloatSettings.stickY,
                ),
            )
            ZtriSettings.reset(
                context,
                listOf(
                    ZtriSettings.newsLtX, ZtriSettings.newsRtX, ZtriSettings.newsUpY, ZtriSettings.newsDnY,
                    ZtriSettings.passLtX, ZtriSettings.passRtX, ZtriSettings.passUpY, ZtriSettings.passDnY,
                    ZtriSettings.trnsLtX, ZtriSettings.trnsRtX, ZtriSettings.trnsUpY, ZtriSettings.trnsDnY,
                    ZtriSettings.zoomLtX, ZtriSettings.zoomRtX, ZtriSettings.zoomUpY, ZtriSettings.zoomDnY,
                    ZtriSettings.comicLtX, ZtriSettings.comicRtX, ZtriSettings.comicUpY, ZtriSettings.comicDnY,
                    ZtriSettings.downLtX, ZtriSettings.downRtX, ZtriSettings.downUpY, ZtriSettings.downDnY,
                ),
            )
            TtsSettings.reset(context, listOf(TtsSettings.ttsLtX, TtsSettings.ttsRtX, TtsSettings.ttsUpY, TtsSettings.ttsDnY))
            FloatButton.placeRound++
        }

        /**
         * Restores every button on the page: the floating buttons, the back to top button, and the buttons of translate,
         * read aloud, text zoom, passwords, news and the video manager (on / off, colour, transparency), and their places.
         */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            FloatSettingsActivity.resetToDefaults(context)
            StickSettingsActivity.resetToDefaults(context)
            ZoneSettings.reset(context, listOf(ZoneSettings.showUpPos, ZoneSettings.downPos))
            EditorSettings.reset(
                context,
                listOf(
                    EditorSettings.upAlpha,
                    EditorSettings.trnsAlpha, EditorSettings.trnsColor, EditorSettings.trnsPos,
                    EditorSettings.ttsAlpha, EditorSettings.ttsColor, EditorSettings.ttsPos,
                    EditorSettings.zoomAlpha, EditorSettings.zoomColor, EditorSettings.zoomPos,
                    EditorSettings.passAlpha, EditorSettings.passColor, EditorSettings.passPos,
                    EditorSettings.newsAlpha, EditorSettings.newsColor, EditorSettings.newsPos,
                    EditorSettings.iconAlpha, EditorSettings.iconColor, EditorSettings.iconPos,
                ),
            )
            PrefEditor.trnsArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.trnsColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            PrefEditor.color = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.ttsColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            PrefEditor.zoomArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.zoomColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            PrefEditor.passArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.passColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            PrefEditor.newsArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.newsColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            PrefEditor.iconArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.iconColor.value, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            AlbumSettings.reset(context, listOf(AlbumSettings.transIcon, AlbumSettings.transPage, AlbumSettings.transHide))
            TtsSettings.reset(context, listOf(TtsSettings.ttsIcon))
            ZtriSettings.reset(context, listOf(ZtriSettings.zoomIcon, ZtriSettings.passIcon, ZtriSettings.newsIcon))
            putBack(context)
        }
    }
}
