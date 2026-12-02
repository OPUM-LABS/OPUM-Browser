package ch.opumlabs.opumbrowser.main

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.view.View.OnLongClickListener
import ch.opumlabs.opumbrowser.main.MenuIconAdapter.MainMenuItem
import java.util.ArrayList
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBool

class AddrIconAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var hasBack: Boolean = false
    var listView: View? = null
    var itemListener: AddrListener? = null
    var menuItems: ArrayList<MainMenuItem?>? = null
    var spareItems: ArrayList<MenuIconAdapter.MainMenuItem?>? = null
    var notiMode: Boolean = false
    var lastCount: Int = 0

    private fun putBoolClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (view == null) {
                return@OnClickListener
            }
            val tag = view.tag
            val addrHolder = if (tag == null || tag !is AddrHolder) null else tag
            if (addrHolder == null || addrHolder.myIconView == null) {
                return@OnClickListener
            }
            val position = addrHolder.bindingAdapterPosition
            if (itemAt(position) != null) {
                if (notiMode) {
                    if (ZoneSettings.notiAddr.value) {
                        ZoneSettings.editLocal { set(ZoneSettings.notiAddr, false) }
                        PrefSet.putBool(15, addrHolder.itemView.context, "mNotiAddr", ZoneSettings.notiAddr.value)
                    }
                    addrHolder.myIconView?.showDot(false, true)
                }
                itemListener?.onItemClick(position)
            }
        }
    }

    private fun putBoolLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                if (view == null) {
                    return false
                }
                val tag = view.tag
                val addrHolder = if (tag == null || tag !is AddrHolder) null else tag
                if (addrHolder != null && addrHolder.myIconView != null) {
                    val position = addrHolder.bindingAdapterPosition
                    if (itemAt(position) != null) {
                        if (notiMode) {
                            if (ZoneSettings.notiAddr.value) {
                                ZoneSettings.editLocal { set(ZoneSettings.notiAddr, false) }
                                PrefSet.putBool(15, addrHolder.itemView.context, "mNotiAddr", ZoneSettings.notiAddr.value)
                            }
                            addrHolder.myIconView?.showDot(false, true)
                        }
                        itemListener?.onStartDrag(addrHolder)
                    }
                }
                return true
            }
        }
    }

    class AddrHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var myIconView: ch.opumlabs.opumbrowser.ui.browser.BarIndicator? = null
    }

    interface AddrListener {
        fun onItemClick(position: Int)

        fun onStartDrag(addrHolder: AddrHolder?)
    }

    override fun getItemCount(): Int {
        val lastCount = this.lastCount
        if (lastCount != 0) {
            return lastCount
        }
        val menuItems = this.menuItems ?: return 0
        return menuItems.size
    }

    override fun getItemViewType(position: Int): Int {
        val mainMenuItem: MainMenuItem? = itemAt(position)
        return if (mainMenuItem != null && mainMenuItem.id == 1234) 1 else 0
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val newWidth: Int
        val addrHolder = holder as AddrHolder
        val view = addrHolder.itemView
        val mainMenuItem: MainMenuItem = itemAt(position) ?: return
        val isAddr = mainMenuItem.id == 1234
        val width = (listView ?: return).width
        val itemCount = getItemCount()
        if (itemCount == 0) {
            newWidth = -1
        } else {
            newWidth = if (isAddr) width - ((itemCount - 1) * MainApp.dp48) else MainApp.dp48
        }
        val layoutParams: ViewGroup.LayoutParams? = if (view.width != newWidth) view.layoutParams else null
        if (view.width != newWidth && layoutParams != null) {
            layoutParams.width = newWidth
            view.requestLayout()
        }
        if (addrHolder.myIconView == null) {
            view.setVisibility(View.INVISIBLE)
            return
        }
        view.setVisibility(View.VISIBLE)
        val tint = ColorUtil.barTint(0, false)
        view.setTag(addrHolder)
        addrHolder.myIconView?.setTag(addrHolder)
        addrHolder.myIconView?.setBgPreColor(ColorUtil.themeIconColor(tint, 0))
        addrHolder.myIconView?.setImageResource(ColorUtil.themeColorAt(mainMenuItem.id, tint))
        if (notiMode) {
            addrHolder.myIconView?.setSetting(true)
            addrHolder.myIconView?.showDot(ZoneSettings.notiAddr.value, false)
        }
        addrHolder.myIconView?.setOnClickListener(putBoolClick())
        addrHolder.myIconView?.setOnLongClickListener(putBoolLongClick())
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val width: Int
        val context = parent.context
        if (context == null) {
            throw IllegalStateException("no view holder for view type")
        }
        val measuredWidth = parent.measuredWidth
        val itemCount = getItemCount()
        if (itemCount == 0) {
            width = -1
        } else if (viewType == 1) {
            width = measuredWidth - ((itemCount - 1) * MainApp.dp48)
        } else {
            width = MainApp.dp48
        }
        if (viewType == 1) {
            val view = View(context)
            view.layoutParams = ViewGroup.LayoutParams(width, MATCH_PARENT)
            return AddrHolder(view)
        }
        val iconView = ch.opumlabs.opumbrowser.ui.browser.BarIndicator(context)
        iconView.layoutParams = ViewGroup.LayoutParams(width, MATCH_PARENT)
        val addrHolder = AddrHolder(iconView)
        addrHolder.myIconView = iconView
        return addrHolder
    }

    fun itemAt(pos: Int): MainMenuItem? {
        val menuItems = this.menuItems
        if (menuItems == null || pos < 0 || pos >= menuItems.size) {
            return null
        }
        return menuItems[pos]
    }

    fun buildItems(wide: Boolean, withAddr: Boolean) {
        val itemIds: IntArray?
        val items: ArrayList<MainMenuItem?> = ArrayList<MainMenuItem?>()
        menuItems = items
        val mainMenuItem: MainMenuItem = MainMenuItem()
        mainMenuItem.id = 1234
        items.add(mainMenuItem)
        if (wide) {
            itemIds = TextFormat.parseIntList("1,2")
            spareItems = null
        } else {
            itemIds = MainSettings.addrIds()
            spareItems = ArrayList<MainMenuItem?>()
        }
        if (itemIds != null && itemIds.isNotEmpty()) {
            val length = itemIds.size
            for (id in itemIds) {
                val copy: MainMenuItem = MainMenuItem()
                copy.id = id
                menuItems?.add(copy)
            }
            if (!wide) {
                for (newId in 1..2) {
                    var index = 0
                    while (true) {
                        if (index >= length) {
                            val otherCopy: MainMenuItem = MainMenuItem()
                            otherCopy.id = newId
                            spareItems?.add(otherCopy)
                            break
                        } else if (itemIds[index] == newId) {
                            break
                        } else {
                            index++
                        }
                    }
                }
            }
        } else if (!wide) {
            for (id in 1..2) {
                val nextCopy: MainMenuItem = MainMenuItem()
                nextCopy.id = id
                spareItems?.add(nextCopy)
            }
        }
        if (withAddr) {
            notifyDataSetChanged()
        }
    }
}
