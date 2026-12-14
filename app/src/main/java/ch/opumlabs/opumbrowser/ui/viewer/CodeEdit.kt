package ch.opumlabs.opumbrowser.ui.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.EditText

/**
 * A text field for code (2026-12-14, the user script editor): line numbers beside the text, the places a search found
 * drawn behind it, new lines start as far in as the one before, two fingers change the size. An [EditText] and not a
 * Compose field, as it stays quick with long scripts and brings its own undo.
 */
@SuppressLint("AppCompatCustomView", "ViewConstructor") // only made in code, on a dialog with its own theme
class CodeEdit(context: Context) : EditText(context) {
    /** Called after every change of the text. */
    var onText: () -> Unit = {}
    private var starts = intArrayOf(0)
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textAlign = Paint.Align.RIGHT }
    private val place = Paint()
    private val currentPlace = Paint()
    private val path = Path()
    private var places = IntArray(0)
    private var placeLength = 0
    private var placeNow = -1
    private val gap = resources.displayMetrics.density * 8
    private var size = SIZE
    private val scale = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            size = (size * detector.scaleFactor).coerceIn(10f, 28f)
            textSize = size
            fitGutter()
            return true
        }
    })

    init {
        typeface = Typeface.MONOSPACE
        textSize = size
        gravity = Gravity.TOP or Gravity.START
        textDirection = TEXT_DIRECTION_LTR
        background = null
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        typeface = Typeface.MONOSPACE
        isSingleLine = false
        setHorizontallyScrolling(false)
        imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
        filters = arrayOf(InputFilter { source, start, end, dest, at, _ ->
            if (end - start == 1 && source[start] == '\n') "\n" + indentBefore(dest, at) else null
        })
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                starts = lineStarts(s ?: "")
                fitGutter()
                onText()
            }
        })
    }

    fun setColors(text: Int, numbers: Int, found: Int, current: Int, cursor: Int) {
        setTextColor(text)
        highlightColor = (cursor and 0xFFFFFF) or 0x55000000
        fun tinted(drawable: android.graphics.drawable.Drawable?) = drawable?.mutate()?.also { it.setTint(cursor) }
        tinted(textCursorDrawable)?.let { textCursorDrawable = it }
        tinted(textSelectHandle)?.let { setTextSelectHandle(it) }
        tinted(textSelectHandleLeft)?.let { setTextSelectHandleLeft(it) }
        tinted(textSelectHandleRight)?.let { setTextSelectHandleRight(it) }
        number.color = numbers
        place.color = found
        currentPlace.color = current
        invalidate()
    }

    /** Puts [text] in as the start: nothing to undo before it. */
    fun start(text: String) {
        setText(text)
        setSelection(0)
    }

    fun undo() = onTextContextMenuItem(android.R.id.undo)

    fun redo() = onTextContextMenuItem(android.R.id.redo)

    /** Types [text] at the cursor. */
    fun type(text: String) {
        val from = minOf(selectionStart, selectionEnd).coerceAtLeast(0)
        val to = maxOf(selectionStart, selectionEnd).coerceAtLeast(0)
        getText().replace(from, to, text)
    }

    /** Marks the [found] places ([length] letters each) and brings number [current] into view. */
    fun showPlaces(found: IntArray, length: Int, current: Int) {
        places = found
        placeLength = length
        placeNow = current
        found.getOrNull(current)?.let { at -> if (at + length <= text.length) { setSelection(at); post { bringPointIntoView(at) } } }
        invalidate()
    }

    private fun fitGutter() {
        number.textSize = textSize * 0.85f
        val left = (number.measureText("0") * maxOf(2, starts.size.toString().length) + gap * 2).toInt()
        if (left != paddingLeft) setPadding(left, gap.toInt(), gap.toInt(), (gap * 4).toInt())
    }

    @SuppressLint("ClickableViewAccessibility") // two fingers only change the size; taps go on to the field
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scale.onTouchEvent(event)
        if (event.pointerCount > 1) {
            cancelLongPress()
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val layout = layout
        if (layout != null) {
            val top = totalPaddingTop
            val first = layout.getLineForVertical(scrollY - top)
            val last = layout.getLineForVertical(scrollY - top + height)
            val from = layout.getLineStart(first)
            val to = layout.getLineEnd(last)
            canvas.save()
            canvas.translate(totalPaddingLeft.toFloat(), top.toFloat())
            var at = places.binarySearch(from - placeLength + 1).let { if (it < 0) -it - 1 else it }
            while (at < places.size && places[at] < to) {
                if (places[at] + placeLength <= text.length) {
                    layout.getSelectionPath(places[at], places[at] + placeLength, path)
                    canvas.drawPath(path, if (at == placeNow) currentPlace else place)
                }
                at++
            }
            canvas.restore()
            var line = starts.binarySearch(from).let { if (it < 0) -it - 1 else it }
            while (line < starts.size && starts[line] <= to) {
                val row = layout.getLineForOffset(starts[line])
                if (row > last) break
                canvas.drawText((line + 1).toString(), paddingLeft - gap, (top + layout.getLineBaseline(row)).toFloat(), number)
                line++
            }
        }
        super.onDraw(canvas)
    }

    companion object {
        private const val SIZE = 14f

        /** Where each line of [text] starts. */
        fun lineStarts(text: CharSequence): IntArray {
            var count = 1
            for (c in text) if (c == '\n') count++
            val starts = IntArray(count)
            var line = 1
            for (i in text.indices) if (text[i] == '\n') starts[line++] = i + 1
            return starts
        }

        /** The spaces and tabs the line that holds [at] starts with. */
        fun indentBefore(text: CharSequence, at: Int): String {
            var start = at
            while (start > 0 && text[start - 1] != '\n') start--
            var end = start
            while (end < at && (text[end] == ' ' || text[end] == '\t')) end++
            return text.subSequence(start, end).toString()
        }
    }
}
