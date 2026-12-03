package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Filter
import android.widget.ListPopupWindow
import androidx.appcompat.widget.AppCompatEditText
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ScreenUtil.editTextValue
import ch.opumlabs.opumbrowser.main.TextFormat.trimSpaceSlash
import ch.opumlabs.opumbrowser.main.ScreenUtil.disablePersonalizedIme
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject

class MyEditAuto(mainActivity: MainActivity) : AppCompatEditText(mainActivity, null, 0) {
    var lastFilterText: String? = null
    var requestText: String? = null
    var requestPos: Int = 0
    var pendingText: String? = null
    var pendingPos: Int = 0
    var stepText: String? = null
    var stepPos: Int = 0
    var selectText: String? = null
    var selectPos: Int = 0
    var completeRunnable: Runnable?
    var restoreText: String? = null
    var alive: Boolean = true
    var autoListener: EditAutoListener? = null
    var backListener: KeyBackListener? = null
    var suggestions: MutableList<String?>? = null
    var typedText: String? = null
    var prefixStripped: Boolean = false
    var appendText: String? = null
    var appendPaint: Paint? = null
    var appendRect: Rect? = null
    var appendRight: Int = 0
    var appendHalfHeight: Int = 0
    var appendTextHalf: Int = 0
    var appendBaseline: Int = 0
    var lastTextColor: Int = 0
    var halfHeight: Int = 0
    var hostActivity: MainActivity? = null
    var dropDown: ListPopupWindow? = null
    var dropFilter: Filter? = null
    /** Gets the typed text (the search panel's suggestions), after the same checks as [dropFilter]. */
    var onTyped: ((String?) -> Unit)? = null

    private fun noOpClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    internal inner class SameObjectTextWatcher : TextWatcher {
        var wasShowing: Boolean = false

        override fun afterTextChanged(editable: Editable?) {
            val listener = autoListener
            if (listener != null) {
                val filterText = if (editable != null) editable.toString() else null
                if (listener.onText(filterText)) {
                    return
                }
                if (dropDown != null && wasShowing && !isDropDownShowing()) {
                    lastFilterText = null
                    return
                }
                if (ZtwoSettings.autoComp.value) {
                    if (MainUtil.sameObject(filterText, lastFilterText)) {
                        return
                    } else {
                        lastFilterText = filterText
                    }
                }
                (this@MyEditAuto.dropFilter)?.let { filter ->
                    filter.filter(editable)
                }
                onTyped?.invoke(filterText)
            }
        }

        override fun beforeTextChanged(charSequence: CharSequence?, start: Int, count: Int, after: Int) {
            if (dropDown != null) {
                wasShowing = isDropDownShowing()
            }
        }

        override fun onTextChanged(charSequence: CharSequence?, start: Int, before: Int, count: Int) {
        }
    }

    private fun applyPendingTextNow() {
        applyPendingText()
    }

    private fun sameObjectTask(): Runnable {
        return Runnable {
            val stepText = this.stepText
            val stepPos = this.stepPos
            this.stepText = null
            val requestText = this.requestText
            if (alive && requestPos == stepPos && MainUtil.sameObject(requestText, stepText)) {
                setText(stepText)
                if (stepPos < 0 || stepText.isNullOrEmpty()) {
                    return@Runnable
                }
                selectText = stepText
                selectPos = stepPos
                post { setSelection() }
            }
        }
    }

    private fun setSelection() {
        val selectText = this.selectText
        val selectPos = this.selectPos
        this.selectText = null
        val requestText = this.requestText
        this.requestText = null
        if (alive && requestPos == selectPos && MainUtil.sameObject(
                requestText,
                selectText
            ) && selectPos >= 0 && !selectText.isNullOrEmpty()
        ) {
            try {
                setSelection(selectPos)
            } catch (e: Exception) {
                AppLog.skipped("MyEditAuto.setSelection", e)
            }
        }
    }

    private fun setTextAppendNow() {
        var shortText: String?
        val typedText = this.typedText
        if (typedText.isNullOrEmpty()) {
            setTextAppend(null)
            return
        }
        val list: MutableList<String?>? = (suggestions)
        if (list.isNullOrEmpty()) {
            setTextAppend(null)
            return
        }
        for (strSubstring in list) {
            if (suggestions == null || (typedText != this.typedText) || strSubstring.isNullOrEmpty()) {
                break
            }
            prefixStripped = false
            val length = strSubstring.length
            if (length == 0) {
                shortText = strSubstring
            } else if (length > 4 && strSubstring.startsWith("www.")) {
                prefixStripped = true
                shortText = strSubstring.substring(4)
            } else if (length > 2 && strSubstring.startsWith(".", 1)) {
                prefixStripped = true
                shortText = strSubstring.substring(2)
            } else if (length <= 7 || !strSubstring.startsWith("mobile.")) {
                shortText = strSubstring
            } else {
                prefixStripped = true
                shortText = strSubstring.substring(7)
            }
            if (!shortText.isNullOrEmpty() && shortText.startsWith(typedText)) {
                setTextAppend(shortText)
                return
            } else if (prefixStripped && strSubstring.startsWith(typedText)) {
                setTextAppend(strSubstring)
                return
            }
        }
        setTextAppend(null)
    }

    private fun setText() {
        try {
            val restoreText = this.restoreText
            this.restoreText = null
            val length = if (restoreText == null) 0 else restoreText.length
            if (restoreText == null || length == 0 || (restoreText != typedText)) {
                return
            }
            setText(restoreText)
            setSelection(length)
        } catch (e: Exception) {
            AppLog.skipped("MyEditAuto.setText", e)
        }
    }

    interface EditAutoListener {
        fun onText(input: String?): Boolean
    }

    interface KeyBackListener {
        fun onBackKey(isShown: Boolean, isEditing: Boolean): Boolean
    }

    init {
        completeRunnable = Runnable { setTextAppendNow() }
        disablePersonalizedIme(this)
        val inputType = getInputType()
        if ((inputType and 15) == 1) {
            setRawInputType(inputType or 65536)
        }
        setFocusable(true)
        setOnClickListener(noOpClick())
        addTextChangedListener(SameObjectTextWatcher())
    }

    // landscape: keep the keyboard below the app instead of Android's full-screen typing box, which hides the
    // suggestions and the page (Compose fields do the same by default)
    override fun onCreateInputConnection(outAttrs: android.view.inputmethod.EditorInfo): android.view.inputmethod.InputConnection? {
        val connection = super.onCreateInputConnection(outAttrs)
        outAttrs.imeOptions = outAttrs.imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN
        return connection
    }

    fun setTextAppend(appendText: String?) {
        if (appendText.isNullOrEmpty() || this.typedText.isNullOrEmpty()) {
            if (this.appendText != null) {
                this.appendText = null
                postInvalidate()
                return
            }
            return
        }
        val paint = getPaint() ?: return
        if (this.appendPaint == null) {
            val appendPaint = Paint()
            this.appendPaint = appendPaint
            appendPaint.setAntiAlias(true)
            this.appendPaint?.setColor(0x8090CAF9.toInt())
        }
        val rect = this.appendRect ?: Rect().also { this.appendRect = it }
        val typedText = this.typedText ?: return
        paint.getTextBounds(typedText, 0, typedText.length, rect)
        val right = rect.right
        if (appendText != this.appendText) {
            this.appendText = appendText
            if (paint.color != getCurrentTextColor()) {
                paint.setColor(getCurrentTextColor())
            }
            paint.getTextBounds(appendText, 0, appendText.length, rect)
            appendRight = rect.right
        }
        rect.left = right
        rect.right = appendRight
        if (this.appendHalfHeight == 0) {
            this.appendHalfHeight = MainApp.dp16 - MainApp.dp4
        }
        val textCenter = Math.round((paint.ascent() + paint.descent()) / 2.0f)
        appendTextHalf = textCenter
        val appendRect = this.appendRect
        val top = if (appendRect != null) halfHeight else 0
        if (appendRect != null && top != 0) {
            val appendHalfHeight = this.appendHalfHeight
            appendRect.top = top - appendHalfHeight
            appendRect.bottom = appendHalfHeight + top
            appendBaseline = top - textCenter
        }
        postInvalidate()
    }

    fun dismissDropDown() {
        if (dropDown != null) {
            hostActivity?.activeEditAuto = null
            if (isDropDownShowing()) {
                dropDown?.dismiss()
            }
        }
    }

    fun clearSuggestions() {
        suggestions = null
        typedText = null
        setTextAppend(null)
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return false
        }
        val typedText: String? = if (event.actionMasked == MotionEvent.ACTION_DOWN) appendText else null
        if (event.actionMasked == MotionEvent.ACTION_DOWN && typedText != null) {
            setTextAt(-1, typedText)
        }
        try {
            return super.dispatchTouchEvent(event)
        } catch (_: Exception) {
            return true
        }
    }

    fun isDropDownShowing(): Boolean {
        val listPopupWindow = dropDown ?: return false
        return listPopupWindow.isShowing()
    }

    fun release() {
        alive = false
        autoListener = null
        backListener = null
        suggestions = null
        typedText = null
        appendText = null
        appendPaint = null
        appendRect = null
        hostActivity = null
        dropDown = null
        dropFilter = null
        onTyped = null
        lastFilterText = null
    }

    fun updateComplete(typedText: String?): Boolean {
        val list = suggestions
        if (!list.isNullOrEmpty()) {
            val current = this.typedText
            if (appendText != null && current != null) {
                val length = if (typedText == null) 0 else typedText.length
                if (length < current.length && (length <= 0 || (typedText != null && current.startsWith(typedText)))) {
                    appendText = null
                    restoreText = this.typedText
                    post(Runnable { setText() })
                    return true
                }
            }
            restoreText = null
            if (typedText.isNullOrEmpty()) {
                this.typedText = ""
                setTextAppend(null)
                return false
            }
            val shown = this.typedText ?: "".also { this.typedText = it }
            if (typedText.length < shown.length) {
                this.typedText = typedText
                setTextAppend(null)
                return false
            }
            if (typedText != this.typedText) {
                this.typedText = typedText
                val runnable = completeRunnable
                Background.run(context, runnable)
            }
        }
        return false
    }

    // a text field for screen readers (they know EditText, not this class, whose name release builds shorten)
    override fun getAccessibilityClassName(): CharSequence {
        return android.widget.EditText::class.java.name
    }

    val autoText: String?
        get() = if (!this.appendText.isNullOrEmpty()) trimSpaceSlash(this.appendText) else trimSpaceSlash(
            editTextValue(
                this,
                false
            )
        )

    var dropDownHeight: Int
        get() {
            val listPopupWindow = this.dropDown ?: return 0
            return listPopupWindow.height
        }
        set(i) {
            val listPopupWindow = this.dropDown ?: return
            listPopupWindow.height = i
        }

    var dropDownHorizontalOffset: Int
        get() {
            val listPopupWindow = this.dropDown ?: return 0
            return listPopupWindow.horizontalOffset
        }
        set(i) {
            val listPopupWindow = this.dropDown ?: return
            listPopupWindow.horizontalOffset = i
        }

    var dropDownWidth: Int
        get() {
            val listPopupWindow = this.dropDown ?: return 0
            return listPopupWindow.width
        }
        set(i) {
            val listPopupWindow = this.dropDown ?: return
            listPopupWindow.width = i
        }

    val selected: String?
        get() {
            val text = editTextValue(this, false)
            if (text.isNullOrEmpty()) {
                return null
            }
            val selectionStart = getSelectionStart()
            val selectionEnd = getSelectionEnd()
            return if (selectionStart < 0 || selectionStart >= selectionEnd || selectionEnd > text.length) text else text.substring(
                selectionStart,
                selectionEnd
            )
        }

    fun applyPendingText() {
        val pendingText = this.pendingText
        val pendingPos = this.pendingPos
        this.pendingText = null
        val requestText = this.requestText
        if (alive && requestPos == pendingPos && MainUtil.sameObject(requestText, pendingText)) {
            setTextAppend(null)
            stepText = pendingText
            stepPos = pendingPos
            post(sameObjectTask())
        }
    }

    fun setTextAt(requestPos: Int, typedText: String?) {
        this.typedText = typedText
        requestText = typedText
        this.requestPos = requestPos
        pendingText = typedText
        pendingPos = requestPos
        post(Runnable { applyPendingTextNow() })
    }

    fun showDropDown() {
        val listPopupWindow = dropDown ?: return
        hostActivity?.activeEditAuto = this
        listPopupWindow.inputMethodMode = 1
        dropDown?.show()
    }

    override fun onDetachedFromWindow() {
        dismissDropDown()
        super.onDetachedFromWindow()
    }

    public override fun onDisplayHint(hint: Int) {
        super.onDisplayHint(hint)
        if (hint == 4) {
            dismissDropDown()
        }
    }

    public override fun onDraw(canvas: Canvas) {
        val text = appendText
        val paint: Paint? = if (text != null) appendPaint else null
        val rect: Rect? = if (text != null && paint != null) appendRect else null
        if (text != null && paint != null && rect != null) {
            try {
                canvas.drawRect(rect, paint)
                canvas.drawText(text, 0.0f, appendBaseline.toFloat(), getPaint())
                return
            } catch (_: Exception) {
            }
        }
        super.onDraw(canvas)
    }

    public override fun onFocusChanged(gainFocus: Boolean, direction: Int, rect: Rect?) {
        super.onFocusChanged(gainFocus, direction, rect)
        if (isTemporarilyDetached() || gainFocus) {
            return
        }
        dismissDropDown()
    }

    override fun onKeyDown(keyCode: Int, keyEvent: KeyEvent): Boolean {
        val dropDownShowing = isDropDownShowing()
        if (dropDownShowing && dropDown?.onKeyDown(keyCode, keyEvent) == true) {
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_TAB && dropDownShowing && keyEvent.hasNoModifiers()) {
            return true
        }
        val handled = super.onKeyDown(keyCode, keyEvent)
        if (handled && dropDownShowing) {
            dropDown?.clearListSelection()
        }
        return handled
    }

    override fun onKeyPreIme(keyCode: Int, keyEvent: KeyEvent): Boolean {
        val listener = backListener
        if (listener != null && keyCode == KeyEvent.KEYCODE_BACK) {
            if (listener.onBackKey(keyEvent.action == 1, false)) {
                return true
            }
        }
        if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) && isDropDownShowing()) {
            val action = keyEvent.action
            if (action == 0) {
                if (keyEvent.repeatCount == 0) {
                    val keyDispatcherState = getKeyDispatcherState()
                    keyDispatcherState?.startTracking(keyEvent, this)
                    return true
                }
            } else if (action == 1) {
                val keyDispatcherState = getKeyDispatcherState()
                keyDispatcherState?.handleUpEvent(keyEvent)
                if (keyEvent.isTracking() && !keyEvent.isCanceled()) {
                    dismissDropDown()
                    return true
                }
            }
        }
        return super.onKeyPreIme(keyCode, keyEvent)
    }

    override fun onKeyUp(keyCode: Int, keyEvent: KeyEvent): Boolean {
        val dropDownShowing = isDropDownShowing()
        if (dropDownShowing && dropDown?.onKeyUp(keyCode, keyEvent) == true && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            if (keyEvent.hasNoModifiers()) {
                dismissDropDown()
            }
            return true
        }
        if (keyCode != KeyEvent.KEYCODE_TAB || !dropDownShowing || !keyEvent.hasNoModifiers()) {
            return super.onKeyUp(keyCode, keyEvent)
        }
        dismissDropDown()
        return true
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        val halfHeight = Math.round(height / 2.0f)
        this.halfHeight = halfHeight
        val rect = appendRect
        if (rect == null || halfHeight == 0) {
            return
        }
        val appendHalfHeight = this.appendHalfHeight
        rect.top = halfHeight - appendHalfHeight
        rect.bottom = appendHalfHeight + halfHeight
        appendBaseline = halfHeight - appendTextHalf
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            return
        }
        dismissDropDown()
    }

    fun setAutoList(list: MutableList<String?>?) {
        suggestions = list
    }

    fun setDropDownAnchor(view: View?) {
        val listPopupWindow = dropDown ?: return
        if (view != null) {
            listPopupWindow.anchorView = view
        } else {
            listPopupWindow.anchorView = this
        }
    }

    fun setDropDownBackgroundDrawable(drawable: Drawable?) {
        val listPopupWindow = dropDown ?: return
        listPopupWindow.setBackgroundDrawable(drawable)
    }

    /** Sends the typed text to [listener] from now on (null: to nobody). */
    fun setTypedListener(listener: ((String?) -> Unit)?) {
        onTyped = listener
        lastFilterText = null
    }

    fun setDropDownFilter(filter: Filter?) {
        dropFilter = filter
        lastFilterText = null
    }

    fun setEditAutoListener(editAutoListener: EditAutoListener?) {
        autoListener = editAutoListener
    }

    public override fun setFrame(left: Int, top: Int, right: Int, bottom: Int): Boolean {
        val frame = super.setFrame(left, top, right, bottom)
        if (isDropDownShowing()) {
            showDropDown()
        }
        return frame
    }

    fun setOldKeyListener(keyBackListener: KeyBackListener?) {
        if (MainConst.isApi33) {
            return
        }
        backListener = keyBackListener
    }

    override fun setTextColor(color: Int) {
        if (lastTextColor == color) {
            return
        }
        lastTextColor = color
        super.setTextColor(color)
    }

    companion object {
    }
}
