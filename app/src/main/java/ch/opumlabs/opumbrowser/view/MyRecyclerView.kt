package ch.opumlabs.opumbrowser.view

import android.content.Context
import androidx.recyclerview.widget.RecyclerView
import ch.opumlabs.opumbrowser.image.ImageSizeListener

/**
 * The address-icon editor's list: a RecyclerView that reports its size ([setSizeListener]) and stops drawing after
 * [release]. (Its fade, rounded clip, border, line and shadow extras had no callers left and went in the 2026-12-10
 * clean-up.)
 */
class MyRecyclerView(context: Context?) : RecyclerView(context!!) {
    private var alive = true
    private var sizeCallback: ImageSizeListener? = null

    override fun invalidate() {
        if (alive) {
            super.invalidate()
        }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        sizeCallback?.onSize(this, width, height)
    }

    fun release() {
        if (alive) {
            alive = false
            stopScroll()
            sizeCallback = null
        }
    }

    fun setSizeListener(imageSizeListener: ImageSizeListener?) {
        sizeCallback = imageSizeListener
    }
}
