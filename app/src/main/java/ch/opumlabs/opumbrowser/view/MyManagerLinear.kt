package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.util.AttributeSet
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.Recycler

open class MyManagerLinear : LinearLayoutManager {
    constructor(p0: Int) : super(null as android.content.Context?, p0, false)

    constructor(context: Context?, attributeSet: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) : super(
        context,
        attributeSet,
        defStyleAttr,
        defStyleRes
    )

    override fun onLayoutChildren(recycler: Recycler?, state: RecyclerView.State?) {
        try {
            super.onLayoutChildren(recycler, state)
        } catch (e: Exception) {
            AppLog.skipped("MyManagerLinear.onLayoutChildren", e)
        }
    }
}
