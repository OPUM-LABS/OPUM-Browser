package ch.opumlabs.opumbrowser.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** A small phone showing the tab overview in [layout]: 0 grid, 1 list, 2 simple, 3 stack, 4 carousel. */
@Composable
internal fun OverviewSketch(layout: Int) {
    val outline = MaterialTheme.colorScheme.outline
    val card = MaterialTheme.colorScheme.secondaryContainer
    val page = MaterialTheme.colorScheme.surfaceContainerHighest
    val line = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.5f)
    val small = RoundedCornerShape(4.dp)
    @Composable
    fun Card(modifier: Modifier) = Box(modifier.clip(small).background(card).padding(3.dp)) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp)).background(page))
    }
    Box(
        Modifier.width(68.dp).aspectRatio(0.55f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).border(2.dp, outline, RoundedCornerShape(12.dp)).padding(6.dp),
    ) {
        when (layout) {
            0 -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { Card(Modifier.weight(1f).aspectRatio(0.8f)) }
                    }
                }
            }
            1 -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(6) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Card(Modifier.size(16.dp, 12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(line))
                            Box(Modifier.fillMaxWidth(0.6f).height(3.dp).clip(CircleShape).background(line))
                        }
                    }
                }
            }
            2 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(9) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(line))
                        Box(Modifier.fillMaxWidth(if (it % 3 == 1) 0.6f else 0.85f).height(3.dp).clip(CircleShape).background(line))
                    }
                }
            }
            3 -> Box(Modifier.fillMaxSize()) {
                // as in the overview: a large front card with its title strip, the neighbouring cards (a bit
                // narrower) peeking out above and below it
                for (top in listOf(true, false)) {
                    Card(
                        Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).padding(horizontal = 4.dp)
                            .fillMaxWidth().fillMaxHeight(0.3f).border(1.dp, outline, small),
                    )
                }
                Column(
                    Modifier.align(Alignment.Center).fillMaxWidth().fillMaxHeight(0.66f).clip(small).background(card)
                        .border(1.dp, outline, small).padding(3.dp),
                ) {
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(page))
                    Box(Modifier.padding(top = 3.dp).fillMaxWidth(0.7f).height(3.dp).clip(CircleShape).background(line))
                }
            }
            else -> Row(
                Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Card(Modifier.width(10.dp).fillMaxHeight(0.62f))
                Card(Modifier.weight(1f).fillMaxHeight(0.8f))
                Card(Modifier.width(10.dp).fillMaxHeight(0.62f))
            }
        }
    }
}

