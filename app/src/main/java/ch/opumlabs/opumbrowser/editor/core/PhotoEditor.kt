package ch.opumlabs.opumbrowser.editor.core

import ch.opumlabs.opumbrowser.main.Background
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.util.TypedValue
import android.widget.RelativeLayout
import android.view.Gravity
import android.graphics.Color
import android.content.Context
import android.graphics.Bitmap
import android.view.GestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ImageView.ScaleType
import androidx.appcompat.widget.AppCompatTextView
import ch.opumlabs.opumbrowser.editor.core.PhotoDrawView.PhotoDrawListener
import ch.opumlabs.opumbrowser.editor.core.PhotoEffectView.PhotoSaveListener
import ch.opumlabs.opumbrowser.editor.core.PhotoTouchListener.ObjHolder
import ch.opumlabs.opumbrowser.editor.core.PhotoTouchListener.PhotoObjectListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ImageUtil

class PhotoEditor(var context: Context?, var photoEditorView: PhotoEditorView?, var listener: PhotoListener) {
    var sourceImage: ImageView? = null
    var brushView: PhotoDrawView? = null
    var addedViews: ArrayList<View?> = ArrayList()
    var redoViews: ArrayList<View?> = ArrayList()
    var editMode: Int = 0

    private fun drawListener(): PhotoDrawListener {
        return object : PhotoDrawListener {
            override fun onDrawing(isDrawing: Boolean) {
                val editMode = this@PhotoEditor.editMode
                if (isDrawing) {
                    if (editMode != 1) {
                        this@PhotoEditor.editMode = 1
                        clearSelection(null)
                        return
                    }
                    return
                }
                if (editMode != 1) {
                    return
                }
                this@PhotoEditor.editMode = 0
                this@PhotoEditor.redoViews.clear()
                this@PhotoEditor.addedViews.add(this@PhotoEditor.brushView)
                updateUndoRedo()
            }

            override fun isDrawMode(): Boolean {
                (this@PhotoEditor.photoEditorView)?.let { photoEditorView ->
                    val childCount = photoEditorView.childCount
                    for (index in 0..<childCount) {
                        val childAt = photoEditorView.getChildAt(index)
                        if (childAt != null && (childAt is FrameLayout)) {
                            val tag = childAt.tag
                            val holder = if (tag == null || tag !is ObjHolder) null else tag
                            val imageView: ImageView? = holder?.imageView
                            if (holder != null && imageView != null && imageView.visibility == View.VISIBLE) {
                                return true
                            }
                        }
                    }
                }
                return false
            }

            override fun canDraw(): Boolean {
                return this@PhotoEditor.editMode != 0
            }
        }
    }

    /** Adds a text object ([holding]: a held, non-editable text) to the photo, selected and ready to move. */
    private fun addTextObject(label: String?, color: Int, holding: Boolean) {
        val context = this.context
        if (photoEditorView == null || context == null) {
            return
        }
        val frameLayout = FrameLayout(context)
        val borderFrame = FrameLayout(context)
        borderFrame.setBackgroundResource(R.drawable.text_border)
        val layoutParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        val padding = ScreenUtil.dpToPx(context, 20.0f).toInt()
        layoutParams.marginStart = padding
        layoutParams.topMargin = padding
        layoutParams.marginEnd = MainApp.dp8
        layoutParams.bottomMargin = MainApp.dp8
        frameLayout.addView(borderFrame, layoutParams)
        val textView = AppCompatTextView(context, null)
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24.0f)
        textView.setTextColor(Color.WHITE)
        val closeParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
        closeParams.marginStart = MainApp.dp4
        val topMargin = MainApp.dp4
        closeParams.topMargin = topMargin
        closeParams.marginEnd = topMargin
        closeParams.bottomMargin = MainApp.dp4
        borderFrame.addView(textView, closeParams)
        val imageView = ImageView(context)
        imageView.setScaleType(ScaleType.CENTER_INSIDE)
        imageView.setImageResource(R.drawable.outline_cancel_white_24)
        imageView.setBackgroundResource(R.drawable.selector_circle_close)
        val width = MainApp.dp40
        frameLayout.addView(imageView, width, width)
        if (holding) {
            textView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            textView.gravity = Gravity.CENTER
            textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 36.0f)
        } else {
            textView.setTextColor(color)
        }
        textView.setText(label)
        val holder = ObjHolder()
        holder.frame = frameLayout
        holder.borderFrame = borderFrame
        holder.appCompatTextView = textView
        holder.imageView = imageView
        frameLayout.setTag(holder)
        val photoTouchListener = PhotoTouchListener()
        photoTouchListener.touchSlop = ScreenUtil.dpToPx(context, 1.0f)
        photoTouchListener.activePointerId = -1
        photoTouchListener.deleteView = sourceImage
        photoTouchListener.heldObject = holder
        photoTouchListener.objectListener = textObjectListener(holding)
        photoTouchListener.scaleDetector = ScaleGestureDetector(photoTouchListener.ScaleListener())
        photoTouchListener.tapDetector = GestureDetector(context, photoTouchListener.AddTextViewGestures())
        frameLayout.setOnTouchListener(photoTouchListener)
        imageView.setTag(frameLayout)
        imageView.setOnClickListener(imageViewClick())
        clearSelection(null)
        photoEditorView?.addView(frameLayout, ch.opumlabs.opumbrowser.outline.LegacyViews.relativeParams(WRAP_CONTENT, WRAP_CONTENT, RelativeLayout.CENTER_IN_PARENT))
        redoViews.clear()
        addedViews.add(frameLayout)
        updateUndoRedo()
        }

    /** The touch handling's view of the editor for one text object. */
    private fun textObjectListener(isHeld: Boolean): PhotoObjectListener = object : PhotoObjectListener {
        override val holding: Boolean = isHeld

        override val editorBusy: Boolean
            get() = editMode != 0

        override fun onObjectHeld(objHolder: ObjHolder?, held: Boolean) {
            if (!held) {
                editMode = 0
            } else {
                if (objHolder == null || editMode == 2) {
                    return
                }
                editMode = 2
                clearSelection(objHolder.frame)
            }
        }

        override fun onEditText(holder: ObjHolder) {
            val textView = holder.appCompatTextView ?: return
            listener.addTextView(holder.frame, textView.text.toString(), textView.currentTextColor)
        }
    }

    private fun imageViewClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val tag: Any? = view?.tag
            if (view == null || tag == null || (tag !is FrameLayout)) {
                return@OnClickListener
            }
            val frameLayout = tag
            val photoEditorView = this.photoEditorView
            if (photoEditorView == null || photoEditorView.indexOfChild(frameLayout) == -1) {
                return@OnClickListener
            }
            this.photoEditorView?.removeView(frameLayout)
            redoViews.remove(frameLayout)
            addedViews.add(frameLayout)
            updateUndoRedo()
        }
    }

    /** Captures the editor view (effect applied) on the UI thread and reports it to [listener]. */
    private fun captureScaled(listener: PhotoSaveListener) {
        val freeMem = WebData.freeMemory(context)
        val editorView = this.photoEditorView ?: return
        editorView.post {
            val photoEditorView = this.photoEditorView ?: return@post
            var bitmap: Bitmap? = null
            if (photoEditorView.effectView != null) {
                val snapshot = ScreenUtil.viewSnapshotScaled(photoEditorView, 0, 1.0f, freeMem, null)
                if (ImageUtil.isBitmapOk(photoEditorView.effectBitmap)) {
                    photoEditorView.imageView?.setImageBitmap(photoEditorView.effectBitmap)
                    photoEditorView.effectBitmap = null
                }
                photoEditorView.effectView?.setVisibility(if (photoEditorView.effectKind == 0) View.GONE else View.VISIBLE)
                bitmap = snapshot
            }
            if (ImageUtil.isBitmapOk(bitmap)) {
                listener.onSaved(bitmap)
            } else {
                listener.onFailed()
            }
        }
    }

    interface PhotoListener {
        fun onUndoRedo(canUndo: Boolean, canRedo: Boolean)

        fun addTextView(frameLayout: FrameLayout?, label: String?, color: Int)
    }

    init {
        this.photoEditorView?.let { photoEditorView ->
            this.sourceImage = photoEditorView.imageView
            val drawView = photoEditorView.drawView
            this.brushView = drawView
            drawView?.setListener(drawListener())
        }
    }

    fun addText(color: Int, type: Int, message: String?) {
        val photoEditorView = this.photoEditorView ?: return
        photoEditorView.post { addTextObject(message, color, type != 0) }
    }

    fun clearSelection(frameLayout: FrameLayout?) {
        val photoEditorView = this.photoEditorView ?: return
        val childCount = photoEditorView.childCount
        for (index in 0..<childCount) {
            val childAt = photoEditorView.getChildAt(index)
            if (childAt != null && (childAt is FrameLayout)) {
                val child = childAt
                if (frameLayout == null || frameLayout != child) {
                    val tag = child.tag
                    (if (tag == null || tag !is ObjHolder) null else tag)?.let { holder ->
                        holder.borderFrame?.setBackgroundResource(0)
                        holder.imageView?.setVisibility(View.GONE)
                    }
                }
            }
        }
    }

    fun redo() {
        val size = redoViews.size
        if (size == 0) {
            return
        }
        val index = size - 1
        val view = redoViews[index]
        if (view is PhotoDrawView) {
            val photoDrawView = brushView ?: return
            val stack = photoDrawView.redoLines
            if (stack != null && !stack.empty()) {
                photoDrawView.drawnLines?.push(stack.pop())
                photoDrawView.invalidate()
            }
        } else {
            val photoEditorView = this.photoEditorView
            val childIndex = photoEditorView?.indexOfChild(view) ?: -1
            if (childIndex == -1) {
                photoEditorView?.addView(view)
            } else {
                photoEditorView?.removeView(view)
            }
        }
        redoViews.removeAt(index)
        addedViews.add(view)
        updateUndoRedo()
    }

    fun clearAll() {
        val addedViews = this.addedViews
        for (view in addedViews) {
            if (view !is PhotoDrawView) {
                photoEditorView?.removeView(view)
            }
        }
        val photoDrawView = brushView ?: return
        photoDrawView.drawnLines?.let { stack ->
            stack.clear()
            photoDrawView.redoLines?.clear()
            photoDrawView.invalidate()
        }
        this.addedViews.clear()
        redoViews.clear()
        updateUndoRedo()
        photoEditorView?.setEffectType(0)
    }

    /** Saves the edited photo: re-adds the drawing layer on top, applies the effect, then captures the view. */
    fun save(photoSaveListener: PhotoSaveListener) {
        val editorView = photoEditorView ?: return
        val drawView = editorView.drawView ?: return
        editorView.removeView(drawView)
        editorView.addView(drawView, 2, editorView.childParams(false))
        val afterEffect = object : PhotoSaveListener {
            override fun onSaved(bitmap: Bitmap?) {
                clearSelection(null)
                if (photoEditorView == null) {
                    return
                }
                Background.run(context) { captureScaled(photoSaveListener) }
            }

            override fun onFailed() {
                photoSaveListener.onFailed()
            }
        }
        editorView.post { editorView.saveEffect(afterEffect) }
    }

    fun updateUndoRedo() {
        val addedViews = this.addedViews
        listener.onUndoRedo(addedViews.isNotEmpty(), redoViews.isNotEmpty())
    }

    fun undo() {
        val size = addedViews.size
        if (size == 0) {
            return
        }
        val index = size - 1
        val view = addedViews[index]
        if (view is PhotoDrawView) {
            val photoDrawView = brushView ?: return
            val stack = photoDrawView.drawnLines
            if (stack != null && !stack.empty()) {
                photoDrawView.redoLines?.push(stack.pop())
                photoDrawView.invalidate()
            }
        } else {
            val photoEditorView = this.photoEditorView
            val childIndex = photoEditorView?.indexOfChild(view) ?: -1
            if (childIndex == -1) {
                photoEditorView?.addView(view)
            } else {
                photoEditorView?.removeView(view)
            }
        }
        addedViews.removeAt(index)
        redoViews.add(view)
        updateUndoRedo()
    }
}
