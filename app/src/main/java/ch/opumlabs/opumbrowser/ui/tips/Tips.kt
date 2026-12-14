package ch.opumlabs.opumbrowser.ui.tips

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings

/**
 * One tip: a short title and sentence, optionally with one or two action buttons ([action], [action2] their labels).
 * [ambient] tips come on their own while browsing (at most one per app start); the others answer something the user
 * just did (the first edge swipe) and may come any time.
 */
enum class Tip(val id: String, val title: Int, val text: Int, val action: Int = 0, val ambient: Boolean = true, val action2: Int = 0) {
    EDGE_SWIPE("edge", R.string.tip_edge_title, R.string.tip_edge_text, R.string.setting, ambient = false),
    HOLD_BUTTONS("hold", R.string.tip_hold_title, R.string.tip_hold_text),
    TABS("tabs", R.string.tip_tabs_title, R.string.tip_tabs_text),
    CUSTOMIZE("layout", R.string.tip_layout_title, R.string.tip_layout_text, R.string.tip_open),
    INCOGNITO("incognito", R.string.tip_incognito_title, R.string.tip_incognito_text),
    SETTINGS_SEARCH("search", R.string.tip_search_title, R.string.tip_search_text, ambient = false),
    /** The translate icon came up in the address bar for the first time (2026-11-26; a red dot on it before). */
    TRANSLATE("translate", R.string.tip_translate_title, R.string.tip_translate_text, ambient = false),
    /** After the menu was first closed: hold a button to change it (2026-11-26; an "Edit menu" button sat in its top row). */
    MENU("menu", R.string.tip_menu_title, R.string.tip_menu_text, ambient = false),
    /** The Discover page (Settings): once, unless it was opened before. */
    DISCOVER("discover", R.string.tip_discover_title, R.string.tip_discover_text, R.string.tip_open),
    /**
     * Rate or recommend OPUM (2026-12-05, after the closed test): once, after two weeks and a few starts; "Rate" only
     * in copies the Play Store installed.
     */
    RATE("rate", R.string.tip_rate_title, R.string.tip_rate_text, R.string.tip_rate, action2 = R.string.tip_recommend),
}

/**
 * When tips show (2026-11-20, replaces the green one-time guides): each tip once, never during the setup wizard,
 * ambient tips at most one per app start and only after a few pages, spread over the first sessions:
 * [Tip.HOLD_BUTTONS] from the first start, [Tip.TABS] once two tabs are open, [Tip.CUSTOMIZE] from the second start,
 * [Tip.INCOGNITO] from the third, [Tip.DISCOVER] from the fourth once the app is [DISCOVER_DAYS] days installed, [Tip.RATE] from the fifth once the app is [RATE_DAYS] days installed. Everything can
 * be turned off (Settings > General > Show tips) and shown again.
 */
object TipManager {
    /** For tests: forget this app start's state (a new process). */
    internal fun newProcessForTest() {
        sessionCounted = false
        shownThisSession = false
        pagesThisSession = 0
        lastPage = null
        eventPending = false
    }

    /** Pages finished before an ambient tip may come in a session. */
    private const val PAGES_BEFORE_TIP = 3

    /** Days since installing, and app starts, before the rate tip may come. */
    const val RATE_DAYS = 14
    private const val RATE_SESSIONS = 5

    /** The same for the Discover tip. */
    const val DISCOVER_DAYS = 3
    private const val DISCOVER_SESSIONS = 4

    private var sessionCounted = false
    private var shownThisSession = false
    private var pagesThisSession = 0
    private var lastPage: String? = null
    /** An event tip is waiting to be shown: no ambient tip meanwhile. */
    private var eventPending = false

    private fun seenList(): List<String> = (ReadSettings.tipsSeen.value ?: "").split(',')

    fun enabled(): Boolean = ReadSettings.tipsOn.value && !SyncSettings.splash.value

    fun seen(tip: Tip): Boolean = seenList().contains(tip.id)

    private fun seenMarker(id: String): Boolean = seenList().contains(id)

    private fun mark(context: Context?, id: String) {
        val list = seenList().filter { it.isNotEmpty() }
        if (id in list) return
        ReadSettings.edit(context) { set(ReadSettings.tipsSeen, (list + id).joinToString(",")) }
    }

    fun markSeen(context: Context?, tip: Tip) = mark(context, tip.id)

    /** All tips come again (Settings > General > Show tips again). */
    fun reset(context: Context?) {
        ReadSettings.edit(context) { set(ReadSettings.tipsSeen, ""); set(ReadSettings.tipsOn, true) }
        shownThisSession = false
    }

    /** Counts browser starts (once per app process). */
    fun sessionStarted(context: Context?) {
        if (sessionCounted) return
        sessionCounted = true
        ReadSettings.edit(context) { set(ReadSettings.tipSessions, ReadSettings.tipSessions.value + 1) }
    }

    /** A tip that answers an action, or null when it was shown already or tips are off. */
    fun forEvent(tip: Tip): Tip? {
        if (!enabled() || seen(tip)) return null
        eventPending = true
        return tip
    }

    /** [tip] is on screen: it does not come again, and an ambient one ends this start's ambient tips. */
    fun shown(context: Context?, tip: Tip) {
        if (tip.ambient) shownThisSession = true else eventPending = false
        markSeen(context, tip)
    }

    /**
     * A page finished loading ([url], [tabCount] tabs open, the app installed [daysInstalled] days ago): the ambient tip
     * that fits now, or null (call [shown] once it is on screen).
     */
    fun onPageLoaded(url: String?, tabCount: Int, daysInstalled: Long = 0): Tip? {
        if (url.isNullOrEmpty() || url == lastPage) return null
        lastPage = url
        pagesThisSession++
        if (!enabled() || shownThisSession || eventPending || pagesThisSession < PAGES_BEFORE_TIP) return null
        val session = ReadSettings.tipSessions.value
        val tip = when {
            !seen(Tip.TABS) && tabCount >= 2 -> Tip.TABS
            !seen(Tip.HOLD_BUTTONS) -> Tip.HOLD_BUTTONS
            !seen(Tip.CUSTOMIZE) && session >= 2 -> Tip.CUSTOMIZE
            !seen(Tip.INCOGNITO) && session >= 3 -> Tip.INCOGNITO
            !seen(Tip.DISCOVER) && session >= DISCOVER_SESSIONS && daysInstalled >= DISCOVER_DAYS -> Tip.DISCOVER
            !seen(Tip.RATE) && session >= RATE_SESSIONS && daysInstalled >= RATE_DAYS -> Tip.RATE
            else -> null
        }
        return tip
    }

    /** Settings opened: from the second visit on, the settings-search tip (once). */
    fun onSettingsOpened(context: Context?): Tip? {
        if (!enabled() || seen(Tip.SETTINGS_SEARCH)) return null
        if (!seenMarker("settings_visit")) {
            mark(context, "settings_visit")
            return null
        }
        markSeen(context, Tip.SETTINGS_SEARCH)
        return Tip.SETTINGS_SEARCH
    }
}

/**
 * The tip card: a bulb, title, text, up to two actions and "Got it". The buttons wrap to a second line when they do not
 * fit (large text, long words). It takes the theme's accent (owner, 2026-12-05; was the inverse colours, a near-black
 * card on light themes whatever the colour): the container colour of Own, System or Neutral, so it stands apart from the
 * page and from menus. With Glass it is a little see-through with a light edge and a softer shadow, like the menus; the
 * bar transparency slider stays with the bars (a tip is text to read over any page).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TipCard(
    tip: Tip,
    onDismiss: () -> Unit,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onAction2: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = ch.opumlabs.opumbrowser.main.Glass.on()
    val tone = scheme.primaryContainer
    // the card's own text colour for the bulb and buttons: the accent on its container is too faint with vivid colours
    val accent = scheme.onPrimaryContainer
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (glass) tone.copy(alpha = GLASS_TIP) else tone,
        // a see-through colour is not a theme colour, so the text colour is not found by itself
        contentColor = scheme.onPrimaryContainer,
        // no shadow under a see-through card: it would show through as a lighter rectangle
        shadowElevation = if (glass) 0.dp else 6.dp,
        border = if (glass) androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color(ch.opumlabs.opumbrowser.main.Glass.edgeFor(tone.toArgb()))) else null,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(painterResource(R.drawable.outline_lightbulb_24), null, Modifier.size(22.dp), tint = accent)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(stringResource(tip.title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(tip.text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (tip.action != 0 && onAction != null) {
                    TextButton(onClick = { onAction(); onDismiss() }) {
                        Text(stringResource(tip.action), color = accent)
                    }
                }
                if (tip.action2 != 0 && onAction2 != null) {
                    TextButton(onClick = { onAction2(); onDismiss() }) {
                        Text(stringResource(tip.action2), color = accent)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.tip_got_it), color = accent) }
            }
        }
    }
}

/** The glass look: the tip card's opacity, like the menus (no blur behind a card over the page). */
private const val GLASS_TIP = 0.92f
