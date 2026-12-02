package ch.opumlabs.opumbrowser.view

import android.content.Context
import android.graphics.Canvas
import android.widget.ImageView
import ch.opumlabs.opumbrowser.image.ImageSizeListener

class MySizeImage(context: Context?) : ImageView(context) {
    var sizeCallback: ImageSizeListener? = null

    public override fun onDraw(canvas: Canvas) {
        try {
            super.onDraw(canvas)
        } catch (_: Exception) {
        }
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        sizeCallback?.onSize(this, width, height)
    }

    fun setListener(imageSizeListener: ImageSizeListener?) {
        sizeCallback = imageSizeListener
    }
}
