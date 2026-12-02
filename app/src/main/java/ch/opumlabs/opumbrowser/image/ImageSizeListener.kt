package ch.opumlabs.opumbrowser.image

import android.view.View

interface ImageSizeListener {
    fun onSize(view: View?, width: Int, height: Int)
}
