package ch.opumlabs.opumbrowser.ui.settings

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.TickSwitch
import ch.opumlabs.opumbrowser.ui.components.focusBackground
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.discover.Feature
import ch.opumlabs.opumbrowser.ui.discover.FeatureControl
import ch.opumlabs.opumbrowser.ui.discover.FeatureGroup
import ch.opumlabs.opumbrowser.ui.discover.FeatureSketch
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.web.TryIt

/**
 * Settings › Discover (2026-12-12): what the app can do, as cards with a drawing, one sentence and a switch or a button
 * ([Feature]). Many features are off by default and the settings search only helps who knows what to look for.
 */
class DiscoverSettingsActivity : OpumComposeActivity() {
    private val opener = PageOpener(this)
    private var leaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        opener.path = intent.getStringExtra(EXTRA_PATH)
        opener.onLeave = { leaving = true; finish() }
        super.onCreate(savedInstanceState)
    }

    override fun finish() {
        val changes = opener.result()
        if (changes != null || leaving) setResult(RESULT_OK, (changes ?: Intent()).putExtra(PageOpener.EXTRA_LEAVE, leaving))
        super.finish()
    }

    /** Whether the user came from a web page (the start page's address is no web address). */
    private fun hasWebPage() = opener.path?.startsWith("http") == true

    private fun run(control: FeatureControl) {
        when (control) {
            is FeatureControl.OnOff -> openPage(control.page, control.row)
            is FeatureControl.SetUp -> openPage(control.page, control.row)
            is FeatureControl.ItsList -> startActivity(Intent(this, control.screen))
            is FeatureControl.Try -> if (control.needsPage && !hasWebPage()) {
                MainUtil.showToast(this, R.string.discover_needs_page)
            } else {
                TryIt.leave(control.action)
                leaving = true
                finish()
            }
        }
    }

    private fun openPage(page: Int, row: Int) {
        opener.open(page, fromSearch = row != 0, focus = if (row != 0) getString(row) else null)
    }

    @Composable
    override fun Content() {
        val inUse = remember { mutableStateMapOf<Feature, Boolean>() }
        fun read() = Feature.entries.forEach { inUse[it] = it.inUse(this) }
        remember { read() }
        // Android's "remove animations" and its battery saver keep the drawings still
        var moving by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
        // a settings page opened from here may have changed it
        OnScreenResume { read(); moving = ValueAnimator.areAnimatorsEnabled() }
        // what the user knew before this visit: the labels stay until the page closes
        val seen by rememberSaveable { mutableIntStateOf(ReadSettings.featuresSeen.value) }
        LaunchedEffect(Unit) { Feature.opened(this@DiscoverSettingsActivity) }
        val width = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
        val columns = if (width >= TWO_COLUMNS) 2 else 1

        SettingsScaffold(title = stringResource(R.string.discover), onBack = { finish() }, cards = false) {
            for (group in FeatureGroup.entries) {
                settingsHeader(getString(group.title))
                Feature.entries.filter { it.group == group }.chunked(columns).forEach { row ->
                    item(key = row.first().name) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (feature in row) {
                                FeatureCard(feature, inUse[feature] == true, feature.isNew(seen), moving, Modifier.weight(1f).fillMaxHeight()) { on ->
                                    feature.turn(this@DiscoverSettingsActivity, on)
                                    inUse[feature] = on
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            settingsFooter(getString(R.string.discover_footer))
        }
    }

    @Composable
    private fun FeatureCard(feature: Feature, inUse: Boolean, isNew: Boolean, moving: Boolean, modifier: Modifier, onTurn: (Boolean) -> Unit) {
        val control = feature.control
        val title = stringResource(feature.title)
        Row(
            modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .background(focusBackground(title)).clickable { run(control) }.padding(14.dp),
        ) {
            Box {
                FeatureSketch(feature, moving)
                if (inUse) InUseTick(Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 6.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (isNew) NewLabel()
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    stringResource(feature.text), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    when (control) {
                        is FeatureControl.OnOff -> {
                            TextButton(onClick = { openPage(control.page, control.row) }) { Text(stringResource(R.string.setting)) }
                            TickSwitch(inUse, onTurn, Modifier.semantics { contentDescription = title })
                        }
                        is FeatureControl.Try -> {
                            if (control.page != 0) TextButton(onClick = { openPage(control.page, control.row) }) { Text(stringResource(R.string.setting)) }
                            FilledTonalButton(onClick = { run(control) }) { Text(stringResource(R.string.discover_try)) }
                        }
                        is FeatureControl.ItsList -> FilledTonalButton(onClick = { run(control) }) { Text(stringResource(R.string.read_later_open)) }
                        is FeatureControl.SetUp -> FilledTonalButton(onClick = { run(control) }) { Text(stringResource(R.string.discover_set_up)) }
                    }
                }
            }
        }
    }

    /** This card came with an update since the last visit. */
    @Composable
    private fun NewLabel() = Text(
        stringResource(R.string.discover_new), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.padding(bottom = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
    )

    /** A tick on the drawing: this is on already. */
    @Composable
    private fun InUseTick(modifier: Modifier) {
        val label = stringResource(R.string.discover_in_use)
        Box(
            modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer).padding(2.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.primary).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.outline_check_black_24), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }

    private companion object {
        /** From this width on the cards stand in two columns. */
        val TWO_COLUMNS = 720.dp
    }
}
