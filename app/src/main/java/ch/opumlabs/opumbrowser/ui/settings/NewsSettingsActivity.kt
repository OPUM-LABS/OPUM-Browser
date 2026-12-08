package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import androidx.compose.runtime.LaunchedEffect
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.dialog.DialogNewsLocale
import ch.opumlabs.opumbrowser.dialog.DialogTransLang
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransLangListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransNotiListener
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainSelectAdapter.MainSelectListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref

/**
 * News settings (one page for news and RSS since 2026-11-20): the News button on the start page, how articles open,
 * Top stories from Google News (on / off, language & region, headline translation), the feed list, and the news
 * search button. The custom news address is gone (it was a feed; it moves into the feed list), and so are the two
 * "recent languages" limits (the language lists keep their current limit). The locale list, translation language dialogs need the legacy activity type and go
 * through `DialogShow.direct`; the URL dialog and the number picker take a plain Activity.
 */
class NewsSettingsActivity : OpumComposeActivity() {
    private var useAtStart = false
    private var urlAtStart: String? = null
    private var langAtStart = 0

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        useAtStart = ZtwoSettings.newsUse.value
        urlAtStart = ZtwoSettings.newsUrl.value
        langAtStart = ZtwoSettings.newsLang.value
        super.onCreate(savedInstanceState)
    }

    override fun finish() {
        if (useAtStart != ZtwoSettings.newsUse.value || langAtStart != ZtwoSettings.newsLang.value || !MainUtil.sameObject(urlAtStart, ZtwoSettings.newsUrl.value)) {
            // changed: drop the cached news pick and the news data when the feature is now off
            if (ZtwoSettings.newsTopic.value == 9) {
                ZtwoSettings.editLocal { set(ZtwoSettings.newsTopic, 0) }
                ZtwoSettings.editLocal { set(ZtwoSettings.newsSearch, "") }
                PrefZtwo.saveNews(this)
            }
            if (!ZtwoSettings.newsUse.value) DataNews.instance(this).setItems(null)
            useAtStart = ZtwoSettings.newsUse.value; langAtStart = ZtwoSettings.newsLang.value; urlAtStart = ZtwoSettings.newsUrl.value
        }
        super.finish()
    }

    @Composable
    override fun Content() {
        val context: Context = this
        val langNames = remember { resources.getStringArray(R.array.news_lang) }
        remember { ch.opumlabs.opumbrowser.quick.RssFeeds.migrateCustomNews(context); true }
        val use = rememberPref({ ZtwoSettings.newsUse.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.newsUse, it) } }
        val homeButton = rememberPref({ ZtwoSettings.newsButton.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.newsButton, it) } }
        val openWith = rememberPref({ ZtwoSettings.newsOpen.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.newsOpen, it) } }
        val icon = rememberPref({ ZtriSettings.newsIcon.value }) { ZtriSettings.edit(context) { set(ZtriSettings.newsIcon, it) } }
        var tick by remember { mutableIntStateOf(0) } // values changed by dialogs / read from the legacy statics
        val color = rememberPref({ EditorSettings.newsColor.value }) { c ->
            val at = MainConst.gradientColors.indexOf(c)
            EditorSettings.edit(context) {
                set(EditorSettings.newsColor, c)
                if (at >= 0) set(EditorSettings.newsPos, MainConst.presetPositions[at])
            }
            PrefEditor.newsArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.newsColor.value, EditorSettings.newsAlpha.value)
        }
        val alpha = rememberPref({ EditorSettings.newsAlpha.value }) {
            EditorSettings.edit(context) { set(EditorSettings.newsAlpha, it) }
            PrefEditor.newsArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.newsColor.value, EditorSettings.newsAlpha.value)
        }
        var liveAlpha by remember { mutableIntStateOf(ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alpha.value)) }
        var choosing by remember { mutableIntStateOf(0) } // 2 url, 3 open with, 6 local recent, 8 title language, 9 title recent
        var resetting by remember { mutableStateOf(false) }

        OnScreenResume { tick++ }

        SettingsScaffold(
            title = stringResource(R.string.news_title),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            // News & RSS are one page since 2026-11-20 (Top stories from Google News, My feeds, each feed)
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.news_home_button),
                    checked = homeButton.value,
                    onCheckedChange = homeButton::set,
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.news_open_in),
                    value = stringResource(openLabels[openWith.value]),
                    onClick = { choosing = 3 },
                )
            }
            settingsHeader(getString(R.string.news_top))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.news_google_top),
                    summary = stringResource(R.string.news_google_info),
                    checked = use.value,
                    onCheckedChange = use::set,
                )
            }
            if (use.value) {
                item {
                    SettingRow(
                        title = stringResource(R.string.news_locale),
                        summary = "$tick".let { (langNames.getOrNull(ZtwoSettings.newsLang.value) ?: "") + "\n" + getString(R.string.not_support_locale) },
                        onClick = {
                            ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(context as android.app.Activity) { host ->
                                var dialog: DialogNewsLocale? = null
                                dialog = DialogNewsLocale(host, langNames.map { it }.toTypedArray(), object : MainSelectListener {
                                    override fun onPick(id: Int) {
                                        dialog?.dismiss()
                                        if (ZtwoSettings.newsLang.value != id) { ZtwoSettings.edit(context) { set(ZtwoSettings.newsLang, id) } }
                                        tick++
                                    }
                                })
                                dialog.transListener = object : TransNotiListener { override fun onDone() { dialog.dismiss() } }
                                dialog
                            }
                        },
                    )
                }
                item {
                    SettingChoiceRow(
                        title = stringResource(R.string.news_trans),
                        value = "$tick".let { if (ZtwoSettings.newsTitle.value) ZtwoSettings.newsPick.value ?: "" else getString(R.string.not_used) },
                        onClick = { choosing = 8 },
                    )
                }
            }
            settingsHeader(getString(R.string.news_my_feeds))
            item {
                SettingRow(
                    title = stringResource(R.string.rss_feeds),
                    summary = "$tick".let { ch.opumlabs.opumbrowser.quick.RssFeeds.feeds().size.let { resources.getQuantityString(R.plurals.news_feeds_count, it, it) } },
                    onClick = { ch.opumlabs.opumbrowser.quick.RssFeedsDialog(context) { tick++ } },
                )
            }
            settingsHeader(getString(R.string.news_search_button))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.search_icon),
                    checked = icon.value,
                    onCheckedChange = icon::set,
                )
            }
            item {
                ButtonColorCircles(
                    title = stringResource(R.string.icon_color), enabled = icon.value, reason = stringResource(R.string.btn_off_reason),
                    selected = color.value, transparency = liveAlpha, onPick = color::set,
                )
            }
            item {
                ButtonAlphaRow(
                    title = stringResource(R.string.color_alpha),
                    alpha.value, enabled = icon.value,
                    onSet = { alpha.set(it); liveAlpha = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(it) }, onLive = { liveAlpha = it },
                )
            }
            settingsFooter(getString(R.string.drag_move_guide))
        }

        when (choosing) {
            3 -> ChoiceDialog(
                title = stringResource(R.string.open_with),
                options = openLabels.map { stringResource(it) },
                selectedIndex = openWith.value,
                onSelect = { openWith.set(it) },
                onDismiss = { choosing = 0 },
            )
            8 -> ChoiceDialog(
                title = stringResource(R.string.news_trans),
                options = listOf(stringResource(R.string.locale), stringResource(R.string.not_used)),
                selectedIndex = if (ZtwoSettings.newsTitle.value) 0 else 1,
                onSelect = { index ->
                    if (index == 0) {
                        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(context as android.app.Activity) { host ->
                            var dialog: DialogTransLang? = null
                            dialog = DialogTransLang(host, true, object : TransLangListener {
                                override fun onLanguage(lang: String?) { dialog?.dismiss() }
                            })
                            dialog.transListener = object : TransNotiListener { override fun onDone() { dialog.dismiss() } }
                            dialog
                        }
                    } else if (ZtwoSettings.newsTitle.value || !ZtwoSettings.newsPick.value.isNullOrEmpty()) {
                        ZtwoSettings.editLocal { set(ZtwoSettings.newsTitle, false) }
                        ZtwoSettings.editLocal { set(ZtwoSettings.newsPick, "") }
                        val prefs = PrefZtwo.get(context, false)
                        prefs.putBool("mNewsTitle", ZtwoSettings.newsTitle.value)
                        prefs.putString("mNewsPick", ZtwoSettings.newsPick.value)
                        prefs.saveAsync()
                    
                        tick++
                    }
                },
                onDismiss = { choosing = 0 },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    use.reload(ZtwoSettings.newsUse.value); homeButton.reload(ZtwoSettings.newsButton.value); openWith.reload(ZtwoSettings.newsOpen.value); icon.reload(ZtriSettings.newsIcon.value)
                    color.reload(EditorSettings.newsColor.value); alpha.reload(EditorSettings.newsAlpha.value); liveAlpha = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alpha.value)
                    tick++
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Labels of "open with" (index = value). Used by the settings search index. */
        val openLabels: IntArray = intArrayOf(
            R.string.reader_mode, R.string.preview, R.string.open_url, R.string.new_url,
            R.string.group_url, R.string.back_url, R.string.secret_tab,
        )

        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            val color = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
            val pos = MainConst.presetPositions[5]
            if (ZtwoSettings.newsUse.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.newsUse))
            if (!ZtwoSettings.newsButton.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.newsButton))
            if (!ZtwoSettings.newsUrl.value.isNullOrEmpty()) ZtwoSettings.reset(context, listOf(ZtwoSettings.newsUrl))
            if (ZtwoSettings.recentLocal.value != 5) ZtwoSettings.reset(context, listOf(ZtwoSettings.recentLocal))
            if (ZtwoSettings.recentTitle.value != 5) ZtwoSettings.reset(context, listOf(ZtwoSettings.recentTitle))
            if (!ZtwoSettings.newsTitle.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.newsTitle))
            if (ZtwoSettings.newsOpen.value != 0) ZtwoSettings.reset(context, listOf(ZtwoSettings.newsOpen))
            if (!ZtriSettings.newsIcon.value) ZtriSettings.reset(context, listOf(ZtriSettings.newsIcon))
            if (EditorSettings.newsAlpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || EditorSettings.newsColor.value != color || EditorSettings.newsPos.value.compareTo(pos) != 0) {
                EditorSettings.editLocal { set(EditorSettings.newsAlpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }; EditorSettings.editLocal { set(EditorSettings.newsColor, color) }; EditorSettings.editLocal { set(EditorSettings.newsPos, pos) }; PrefEditor.newsArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
                val p = PrefEditor.get(context)
                p.removeKey("mNewsAlpha"); p.removeKey("mNewsColor"); p.removeKey("mNewsPos"); p.save()
            }
        }
    }
}
