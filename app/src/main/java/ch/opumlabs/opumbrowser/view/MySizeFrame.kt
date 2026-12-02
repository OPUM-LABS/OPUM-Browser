package ch.opumlabs.opumbrowser.view

import android.content.Context
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.image.ImageSizeListener

class MySizeFrame(context: Context) : FrameLayout(context) {
    var sizeCallback: ImageSizeListener? = null

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        sizeCallback?.onSize(this, width, height)
    }

    fun setListener(imageSizeListener: ImageSizeListener?) {
        sizeCallback = imageSizeListener
    }
}
