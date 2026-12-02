package ch.opumlabs.opumbrowser.editor.core

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.editor.core.PhotoEffectView.PhotoSaveListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

class PhotoEditorView(context: Context?) : RelativeLayout(context) {
    var imageViewId: Int = 0
    var imageView: ImageView? = null
    var effectView: PhotoEffectView? = null
    var drawView: PhotoDrawView? = null
    var effectKind: Int = 0
    var effectBitmap: Bitmap? = null

    /**
     * Applies the selected photo effect to the image before a save: renders the effect, shows the result in the image
     * view, hides the effect layer, then reports to [listener]. Without an effect it reports right away.
     */
    fun saveEffect(listener: PhotoSaveListener) {
        val photoEffectView = effectView ?: return
        if (effectKind == 0) {
            listener.onSaved(null)
            return
        }
        if (photoEffectView.saveListener != null) {
            return
        }
        photoEffectView.saveListener = object : PhotoSaveListener {
            override fun onSaved(bitmap: Bitmap?) {
                val shownView = imageView ?: return
                shownView.post {
                    val target = imageView ?: return@post
                    effectBitmap = imageBitmap
                    target.setImageBitmap(bitmap)
                    target.post {
                        val effect = effectView ?: return@post
                        effect.setVisibility(View.GONE)
                        listener.onSaved(null)
                    }
                }
            }

            override fun onFailed() {
                listener.onFailed()
            }
        }
        photoEffectView.requestRender()
    }

    var imageBitmap: Bitmap?

        get() {
            val imageView = this.imageView
            val drawable: Drawable? = imageView?.drawable
            if (drawable == null || (drawable !is BitmapDrawable)) {
                return null
            }
            return drawable.bitmap
        }
        set(bitmap) {
            val imageView = this.imageView ?: return
            if (bitmap != null && ImageUtil.isBitmapOk(bitmap)) {
                val view = getParent() as View?
                var tallerThanParent = false
                if (view != null) {
                    val measuredWidth = view.measuredWidth
                    val measuredHeight = view.measuredHeight
                    if (measuredWidth > 0 && measuredHeight > 0 && bitmap.height.toFloat() / bitmap.width > measuredHeight.toFloat() / measuredWidth) {
                        tallerThanParent = true
                    }
                }
                val layoutParams = getLayoutParams()
                if (layoutParams != null) {
                    if (tallerThanParent) {
                        layoutParams.width = WRAP_CONTENT
                        layoutParams.height = MATCH_PARENT
                    } else {
                        layoutParams.width = MATCH_PARENT
                        layoutParams.height = WRAP_CONTENT
                    }
                }
                imageView.layoutParams?.let { layoutParams2 ->
                    if (tallerThanParent) {
                        layoutParams2.width = WRAP_CONTENT
                        layoutParams2.height = MATCH_PARENT
                    } else {
                        layoutParams2.width = MATCH_PARENT
                        layoutParams2.height = WRAP_CONTENT
                    }
                }
            }
            imageView.setImageBitmap(bitmap)
            if (bitmap != null) this.effectView?.setImageBitmap(bitmap)
        }

    fun childParams(wrap: Boolean): LayoutParams {
        val layoutParams = ch.opumlabs.opumbrowser.outline.LegacyViews.relativeParams(MATCH_PARENT, WRAP_CONTENT, RelativeLayout.CENTER_IN_PARENT)
        if (!wrap) {
            layoutParams.addRule(RelativeLayout.ALIGN_START, imageViewId)
            layoutParams.addRule(RelativeLayout.ALIGN_END, imageViewId)
            layoutParams.addRule(RelativeLayout.ALIGN_TOP, imageViewId)
            layoutParams.addRule(RelativeLayout.ALIGN_BOTTOM, imageViewId)
        }
        return layoutParams
    }

    fun setEffectType(effectKind: Int) {
        val photoEffectView = this.effectView
        if (photoEffectView == null || this.effectKind == effectKind) {
            return
        }
        this.effectKind = effectKind
        photoEffectView.setEffectType(effectKind)
        val effectKindNow = this.effectKind
        val effectView = photoEffectView
        if (effectKindNow == 0) {
            effectView.setVisibility(View.GONE)
        } else {
            effectView.setVisibility(View.VISIBLE)
        }
    }
}
