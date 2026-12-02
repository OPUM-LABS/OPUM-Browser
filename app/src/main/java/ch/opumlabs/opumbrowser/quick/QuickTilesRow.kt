package ch.opumlabs.opumbrowser.quick

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.quick.tiles.HomeTiles
import ch.opumlabs.opumbrowser.quick.tiles.HomeTilesBlock
import ch.opumlabs.opumbrowser.quick.tiles.TileHost

/**
 * The start page's tiles in a row of their own under the shortcuts (`QuickAdapter` item kind 10), used while the
 * shortcuts sit at the top, so the tiles fill the empty space below them (2026-12-02). With the shortcuts at the
 * bottom the tiles are drawn by [QuickHomeHeader] above the strip instead.
 */
class QuickTilesRow(context: Context) : QuickRowView(context) {
    var dark by mutableStateOf(false)
    var picture by mutableStateOf(false)
    var host = TileHost(open = {}, inert = { false })

    @Composable
    override fun Content() {
        HomeTilesBlock(HomeTiles.visible(), dark, host, picture = picture)
    }
}
