package ch.opumlabs.opumbrowser.ui.settings

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.app.Activity
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import ch.opumlabs.opumbrowser.main.MainApp
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.AddrIconAdapter
import ch.opumlabs.opumbrowser.main.AddrIconAdapter.AddrHolder
import ch.opumlabs.opumbrowser.main.AddrIconAdapter.AddrListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ColorUtil.themeColorAt
import ch.opumlabs.opumbrowser.pref.PrefMain
import ch.opumlabs.opumbrowser.quick.MenuDragHelper
import ch.opumlabs.opumbrowser.quick.MenuDragHelper.MenuDragListener
import androidx.compose.runtime.Composable
import ch.opumlabs.opumbrowser.view.MyManagerLinear
import ch.opumlabs.opumbrowser.view.MyRecyclerView
import androidx.recyclerview.widget.ItemTouchHelper
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * The address-bar buttons editor of Settings › Toolbars & controls › Address bar › Search bar button ([AddrIconSettingsActivity];
 * a dialog until 2026-11-25): the bar preview with its icons, which can be dragged into a new order or tapped (x) to take
 * them off, and the icons not in use below (tap to put one back), or the short guide when all are in use. Every change
 * is stored at once; [reset] goes back to the default order.
 * The preview (the rounded address pill) and the draggable icon row are `AddrIconAdapter` / `MenuDragHelper` in an
 * `AndroidView`; the rest is Compose.
 */
// the icon list is three items at most; a full refresh is the simple way (as before, when this was a dialog)
@android.annotation.SuppressLint("NotifyDataSetChanged")
class AddrIconEditor(activity: Activity) {
    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var hostActivity: Activity? = activity
    var appContext: Context? = activity
    var listView: MyRecyclerView? = null
    var iconAdapter: AddrIconAdapter? = null
    var layoutManager: MyManagerLinear? = null
    var dragHelper: MenuDragHelper? = null
    var touchHelper: ItemTouchHelper? = null
    var applying: Boolean = false
    var originalIds: IntArray? = MainSettings.addrIds()
    var mainBusy: Boolean = false

    private var preview: FrameLayout? = null
    /** Ids of the icons not on the bar. */
    private var unused by mutableStateOf<List<Pair<Int, Int>>>(emptyList())

    init {
        buildViews()
    }

    @Composable
    fun Content() {
        run {
            preview?.let { frame ->
                AndroidView(factory = { frame }, modifier = Modifier.fillMaxWidth().height(80.dp))
            }
            val list = unused
            if (list.isNotEmpty()) {
                Text(
                    stringResource(AppR.string.not_used), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((index, id) in list) {
                        FilledTonalIconButton(onClick = { addBack(index) }, modifier = Modifier.size(56.dp)) {
                            Icon(painterResource(themeColorAt(id, ColorUtil.barTint(0, false))), null)
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
                    Text(stringResource(AppR.string.quick_guide_1), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(AppR.string.addr_icon_info), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    /** The bar preview and the draggable icon row on top of it. */
    private fun buildViews() {
        val context = appContext ?: return
        val frame = FrameLayout(context)
        val height = dpToPx(context, 80.0f).toInt()
        // the address pill behind the icons (was MyAddrView: a rounded rectangle, inset from the sides, centred,
        // in the bar's setting colour)
        val bar = View(context)
        bar.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(ch.opumlabs.opumbrowser.ui.browser.BarFace.bgColorFor(ColorUtil.barTint(0, false), 0, true))
            // a full pill, like the address bar itself
            cornerRadius = (MainApp.dp48 - 2 * MainApp.dp8) / 2f
        }
        val pill = FrameLayout.LayoutParams(MATCH_PARENT, MainApp.dp48 - 2 * MainApp.dp8)
        pill.gravity = android.view.Gravity.CENTER_VERTICAL
        pill.leftMargin = MainApp.dp4
        pill.rightMargin = MainApp.dp4
        frame.addView(bar, pill)
        val list = ch.opumlabs.opumbrowser.outline.LegacyViews.recyclerView(context, false, false)
        frame.addView(list, ViewGroup.LayoutParams(MATCH_PARENT, height))
        listView = list
        preview = frame
        layoutManager = MyManagerLinear(0)
        val adapter = AddrIconAdapter()
        adapter.hasBack = true
        adapter.listView = list
        adapter.itemListener = updateUnusedStep()
        adapter.buildItems(false, false)
        adapter.notiMode = ZoneSettings.notiAddr.value
        iconAdapter = adapter
        val drag = MenuDragHelper(iconDragListener())
        dragHelper = drag
        val touch = ItemTouchHelper(drag)
        touchHelper = touch
        touch.attachToRecyclerView(list)
        list.layoutManager = layoutManager
        list.setAdapter(adapter)
        list.setSizeListener(iconListSizeListener())
        updateUnused()
    }

    /** One of the unused icons tapped: back onto the bar. */
    private fun addBack(index: Int) {
        val adapter = iconAdapter ?: return
        val spare = if (adapter.menuItems != null) adapter.spareItems else null
        if (adapter.menuItems != null && spare != null && index >= 0 && index < spare.size) {
            spare.removeAt(index)?.let { item ->
                adapter.menuItems?.add(item)
                adapter.notifyDataSetChanged()
            }
        }
        updateUnused()
        save()
    }

    /** Stores the order shown now. */
    private fun save() {
        if (iconAdapter == null || mainBusy) return
        mainBusy = true
        mainHandler?.post {
            applyItems(true)
            mainBusy = false
        }
    }

    /** Back to the default order (the page asked first). */
    fun reset() {
        val adapter = iconAdapter ?: return
        adapter.buildItems(true, true)
        updateUnused()
        applyItems(false)
    }

    private fun updateUnusedStep(): AddrListener {
        return object : AddrListener {
            override fun onItemClick(position: Int) {
                val adapter = iconAdapter
                if (applying || adapter == null) {
                    return
                }
                val menuItems = adapter.menuItems
                if (menuItems != null && position >= (if (adapter.hasBack) 1 else 0) && position < menuItems.size) {
                    (adapter.menuItems?.removeAt(position))?.let { removed ->
                        if (adapter.spareItems == null) {
                            adapter.spareItems = ArrayList()
                        }
                        adapter.spareItems?.add(removed)
                        adapter.notifyDataSetChanged()
                    }
                }
                updateUnused()
                save()
            }

            override fun onStartDrag(addrHolder: AddrHolder?) {
                val touch = if (applying || iconAdapter == null) null else touchHelper
                if (addrHolder == null) {
                    return
                }
                touch?.startDrag(addrHolder)
            }
        }
    }

    private fun iconDragListener(): MenuDragListener {
        return object : MenuDragListener {
            override fun onDragState(state: Int) {
                val wasDragging = applying
                applying = state == 2
                // a drag ended: the new order is stored
                if (wasDragging && !applying) save()
            }

            override fun onMove(from: Int, to: Int) {
                val adapter = iconAdapter ?: return
                val items = adapter.menuItems ?: return
                val first = if (adapter.hasBack) 1 else 0
                if (from < first || to < first || from >= items.size || to >= items.size) return
                val item = items.removeAt(from) ?: return
                items.add(to, item)
                adapter.notifyItemMoved(from, to)
            }
        }
    }

    private fun iconListSizeListener(): ImageSizeListener {
        return object : ImageSizeListener {
            override fun onSize(view: View?, width: Int, height: Int) {
                iconAdapter?.notifyDataSetChanged()
            }
        }
    }

    /** Saves the address-bar icon order if it changed (`refresh`: save it explicitly; otherwise reset to default).  */
    fun applyItems(refresh: Boolean) {
        val adapter = iconAdapter ?: return
        val offset = if (adapter.hasBack) 1 else 0
        val original = originalIds
        val originalCount = if (original != null) original.size else 0
        val count = adapter.menuItems?.let { max(it.size - offset, 0) } ?: 0
        var changed = originalCount != count
        run {
            var k = 0
            while (!changed && k < count) {
                val item = adapter.menuItems?.get(k + offset)
                if (item != null && original?.get(k) != item.id) {
                    changed = true
                }
                k++
            }
        }
        if (changed) {
            var icons: IntArray? = null
            if (count != 0) {
                icons = IntArray(count)
                for (k in 0..<count) {
                    val item = adapter.menuItems?.get(k + offset)
                    if (item != null && item.id >= 1 && item.id < 3) {
                        icons[k] = item.id
                    }
                }
            }
            MainSettings.editLocal { set(MainSettings.addrItems, TextFormat.joinIntList(icons)) }
            val pref = PrefMain.get(appContext, false)
            if (refresh) {
                pref.putString("mAddrItems2", MainSettings.addrItems.value)
            } else {
                pref.removeKey("mAddrItems2")
            }
            pref.saveAsync()
            // compared with this order from now on
            originalIds = icons ?: IntArray(0)
        }
    }

    /** Refreshes the "not used" icons. */
    fun updateUnused() {
        val adapter = iconAdapter ?: return
        val spare = adapter.spareItems
        if (spare.isNullOrEmpty()) {
            unused = emptyList()
            return
        }
        val ids = ArrayList<Pair<Int, Int>>()
        for (k in 0..<minOf(spare.size, 3)) {
            val item = spare[k]
            val id = item?.id ?: -1
            if (id in 1..2) ids.add(k to id)
        }
        unused = ids
    }

    /** The page is closed. */
    fun release() {
        if (appContext != null) {
            listView?.release()
            listView = null
            iconAdapter?.let { adapter ->
                adapter.lastCount = adapter.itemCount
                adapter.listView = null
                adapter.itemListener = null
                adapter.menuItems = null
                adapter.spareItems = null
                iconAdapter = null
            }
            dragHelper?.menuDragListener = null
            dragHelper = null
            hostActivity = null
            appContext = null
            layoutManager = null
            touchHelper = null
            originalIds = null
            preview = null
        }
    }
}
