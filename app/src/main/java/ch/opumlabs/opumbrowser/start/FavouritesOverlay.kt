package ch.opumlabs.opumbrowser.start

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The favourites over the browser when the address bar's search panel asks for them (2026-12-03, start page rewrite,
 * stage 6; replaces the old editor screen and folder pop-up): [edit] shows the favourites alone in edit mode, [folder]
 * a folder's pop-up next to its tile. It closes itself ([closed]) once the editing ends or the pop-up closes.
 */
@android.annotation.SuppressLint("ViewConstructor") // made in code only, never from a layout file
class FavouritesOverlay(
    context: Context,
    actions: StartActions,
    private val closed: () -> Unit,
) : ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay(context) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    val model = StartPageModel(DbFavouriteStore(context), scope, Dispatchers.IO)
    private val news = StartNews(context, actions, scope)
    private var actions: StartActions? = actions

    /** A folder's pop-up (else the editor), and where the folder's tile is in this view. */
    private var folderAnchor by mutableStateOf<Rect?>(null)
    private var folderMode by mutableStateOf(false)

    /** It shows a folder's pop-up (not the editor). */
    val isFolder: Boolean get() = folderMode

    init {
        setPage({ ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(true) }) {
            val now = this.actions
            if (now != null) {
                if (folderMode) {
                    LaunchedEffect(Unit) { snapshotFlow { model.openFolder }.collect { if (it == null) close() } }
                    // the folder's tile is given in the window: in this view's coordinates for the pop-up
                    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
                        val anchor = folderAnchor?.translate(-origin)
                        if (model.openFolder != null) FolderPopup(model, now, StartStyle.plain(), anchor, FavouriteLook.current())
                    }
                } else {
                    LaunchedEffect(Unit) { snapshotFlow { model.editing }.collect { if (!it && opened) close() } }
                    StartPageScreen(model, news, now, plain = true)
                }
            }
        }
    }

    /** The editor has shown its editing once (it closes when the editing ends, not before it starts). */
    private var opened = false

    /** The favourites in edit mode, [path] checked. */
    fun edit(path: String?) {
        folderMode = false
        model.reload()
        model.startEditing(path)
        opened = true
    }

    /** The pop-up of the folder [path] whose tile is at [anchor] (in the window). */
    fun folder(path: String, anchor: Rect?) {
        folderMode = true
        folderAnchor = anchor
        model.openFolder(path)
    }

    /** The back key: true when the overlay used it. */
    fun handleBack(): Boolean {
        if (model.back()) return true
        close()
        return true
    }

    private var done = false

    private fun close() {
        if (done) return
        done = true
        closed()
    }

    /** The overlay is gone. */
    fun release() {
        actions = null
        news.close()
        scope.cancel()
    }
}
