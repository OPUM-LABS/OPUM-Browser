package ch.opumlabs.opumbrowser.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetButtons

/**
 * Block-area help ([guideType]: 2 = the selector syntax `^` `$` `*` with examples, else = what block area does, in
 * four steps). OK closes. Shows itself.
 */
class DialogGuideArea(mainActivity: android.app.Activity?, private val guideType: Int) : ComposeBottomDialog(mainActivity) {
    init {
        setSheet {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(AppR.drawable.outline_wb_incandescent_2_black_24), null)
                Text(stringResource(AppR.string.tip), style = MaterialTheme.typography.titleMedium, maxLines = 2, modifier = Modifier.padding(start = 16.dp))
            }
            HorizontalDivider()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = 72.dp)) {
                when (guideType) {
                    2 -> Syntax()
                    else -> Info()
                }
            }
            SheetButtons({ dismiss() }, mainLabel = AppR.string.ok)
        }
        show()
    }

    @Composable
    private fun Body(path: String, modifier: Modifier = Modifier) {
        Text(path, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
    }

    @Composable
    private fun ColumnScope.Syntax() {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)) {
            Body(
                stringResource(AppR.string.area_filter_guide_1) + "\n" + stringResource(AppR.string.area_filter_guide_2) + "\n\n" +
                    stringResource(AppR.string.area_filter_guide_3) + "\n" + stringResource(AppR.string.area_filter_guide_4) + "\n\n<Examples>\n"
            )
            val mark = MaterialTheme.colorScheme.primary
            Text(boldPart("^ : start with\n😓  div[id=\"ads_unit_123_xyz\"]\n😄  div[id^=\"ads_unit\"]\n", "^", mark), style = MaterialTheme.typography.bodyMedium)
            Text(boldPart("$ : end with\n😓  div[id=\"123_xyz_ads_unit\"]\n😄  div[id$=\"ads_unit\"]\n", "$", mark), style = MaterialTheme.typography.bodyMedium)
            Text(
                boldPart(
                    "* : contain\n😓  div[id=\"123_xyz_ads_unit_123_xyz\"]\n😄  div[id*=\"ads_unit\"]\n\nads_unit : characters that do not change\n123_xyz : characters that change frequently",
                    "*", mark,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    /** Block area in four steps. */
    @Composable
    private fun Info() {
        val steps = listOf(
            stringResource(AppR.string.area_help_1, stringResource(AppR.string.block_area)), stringResource(AppR.string.area_help_2),
            stringResource(AppR.string.area_help_3), stringResource(AppR.string.area_help_4, stringResource(AppR.string.user_filter)),
        )
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            steps.forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 8.dp)) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 16.dp))
                    Body(step)
                }
            }
        }
    }

    companion object {
        /** [str] with the second-or-later occurrence of [str2] marked (as `MainUtil.highlightBackground` does). */
        @JvmStatic
        fun boldPart(full: String, bold: String, color: Color): AnnotatedString {
            val at = full.indexOf(bold, 1)
            if (at < 0) return AnnotatedString(full)
            return buildAnnotatedString {
                append(full.substring(0, at))
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(bold) }
                append(full.substring(at + bold.length))
            }
        }
    }
}
