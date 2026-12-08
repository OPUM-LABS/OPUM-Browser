package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.app.Activity
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.dialog.EditTextListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetButtons
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.web.SuggestEngines
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import java.net.URLEncoder
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * News search (news page > search): a "News title" field with search suggestions from the chosen search engine, as
 * in the address bar ([NewsSuggestAdapter]; none while search suggestions are off), kept as an
 * `AppCompatAutoCompleteTextView` because the suggestions are its dropdown, and Search; keyboard search, the button
 * or a suggestion pass the URL-encoded words to [EditTextListener.onText] (empty = "Empty"). Compose (on
 * [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogNewsSearch(activity: Activity?, view: View?, editTextListener: EditTextListener?) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var textListener: EditTextListener? = editTextListener
    var anchorView: View? = view
    /** The field's frame (dropdown anchor; also the top used for the suggestion height). */
    var frameView: FrameLayout? = null
    var searchField: AppCompatAutoCompleteTextView? = null
    var submitting: Boolean = false
    var searchAdapter: NewsSuggestAdapter? = null

    init {
        setSheet {
            val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
            val listColor = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
                Text(stringResource(AppR.string.news_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                AndroidView(
                    factory = { ctx -> build(ctx, textColor, listColor) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                )
                Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.primary))
            }
            SheetButtons({ go() }, mainLabel = AppR.string.search_url)
        }
        show()
    }

    private fun build(ctx: Context, textColor: Int, listColor: Int): View {
        val frame = FrameLayout(ctx)
        frame.id = AppR.id.item_frame_view
        val edit = AppCompatAutoCompleteTextView(ctx, null)
        edit.gravity = Gravity.CENTER_VERTICAL
        edit.setSingleLine(true)
        edit.textDirection = 3
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
        edit.setTextCursorDrawable(AppR.drawable.edit_cursor)
        edit.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        edit.background = null
        edit.setPadding(0, 0, 0, 0)
        edit.setTextColor(textColor)
        ch.opumlabs.opumbrowser.pref.ButtonTint.tintCursor(edit, if (ch.opumlabs.opumbrowser.ui.state.AppState.darkUi) 1 else 0, textColor)
        edit.threshold = 1
        edit.dropDownAnchor = AppR.id.item_frame_view
        // the field's real width (MATCH_PARENT inside Compose resolved to a huge popup that could not be drawn)
        frame.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> if (v.width > 0) edit.dropDownWidth = v.width }
        edit.dropDownHeight = -2
        edit.setDropDownBackgroundDrawable(ColorDrawable(listColor))
        edit.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT
        ScreenUtil.disablePersonalizedIme(edit)
        edit.setSelectAllOnFocus(true)
        edit.setOnEditorActionListener { _, _, _ -> go(); true }
        edit.setOnItemClickListener { _, _, position, _ -> pick(searchAdapter?.getItem(position)) }
        frame.addView(edit, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        frameView = frame
        searchField = edit
        // focus + keyboard, then the suggestions
        edit.post {
            val field = searchField ?: return@post
            field.requestFocus()
            field.postDelayed({ val context = appContext; val fieldValue = searchField; if (context != null && fieldValue != null) ScreenUtil.openKeyboard(context, fieldValue) }, 200L)
            val adapter = NewsSuggestAdapter(appContext ?: return@post, textColor)
            searchAdapter = adapter
            field.setAdapter(adapter)
        }
        return frame
    }

    /** Search button / keyboard. */
    private fun go() {
        val field = searchField
        if (field == null || submitting) return
        submitting = true
        field.post {
            submit(false, null)
            submitting = false
        }
    }

    /** A suggestion was tapped: search the news for it. */
    private fun pick(title: String?) {
        val field = searchField
        if (field == null || submitting || title.isNullOrEmpty()) return
        submitting = true
        field.post {
            submit(true, title)
            submitting = false
        }
    }

    /** Searches the field's text, or [picked] (a tapped suggestion) when [direct]. */
    fun submit(direct: Boolean, picked: String?) {
        var query: String?
        val field = searchField
        if (field == null || textListener == null) return
        query = if (direct) picked else ScreenUtil.editTextValue(field, true)
        if (query.isNullOrEmpty()) {
            MainUtil.showToast(appContext, AppR.string.empty)
        } else {
            try {
                query = URLEncoder.encode(query, "UTF-8")
            } catch (e: Exception) {
                AppLog.skipped("DialogNewsSearch.submit", e)
            }
            textListener?.onText(query)
        }
    }

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        searchAdapter = null
        appContext = null
        textListener = null
        anchorView = null
        frameView = null
        searchField = null
        super.dismiss()
    }
}

/**
 * The news search's suggestions: what the chosen search engine suggests for the typed words (the same services as the
 * address bar, [SuggestEngines]), search terms only; nothing while search suggestions are off or the engine has none.
 * Asked on the filter's own thread, 3 s at most.
 */
class NewsSuggestAdapter(context: Context, private val textColor: Int) : android.widget.ArrayAdapter<String>(context, 0) {
    private val shown = ArrayList<String>()

    override fun getCount(): Int = shown.size

    override fun getItem(position: Int): String? = shown.getOrNull(position)

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView as? android.widget.TextView ?: android.widget.TextView(context).apply {
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            val side = Math.round(16 * resources.displayMetrics.density)
            val vertical = Math.round(12 * resources.displayMetrics.density)
            setPadding(side, vertical, side, vertical)
        }
        row.text = getItem(position)
        return row
    }

    private val suggestFilter = object : android.widget.Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val list = fetch(constraint?.toString()?.trim())
            return FilterResults().apply { values = list; count = list.size }
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
            shown.clear()
            @Suppress("UNCHECKED_CAST")
            (results?.values as? List<String>)?.let { shown.addAll(it) }
            if (shown.isEmpty()) notifyDataSetInvalidated() else notifyDataSetChanged()
        }

        override fun convertResultToString(resultValue: Any?): CharSequence = resultValue as? String ?: ""
    }

    override fun getFilter(): android.widget.Filter = suggestFilter

    private fun fetch(query: String?): List<String> {
        if (query.isNullOrEmpty() || BrowserSettings.sugEngine.value == 0) return emptyList()
        val url = SuggestEngines.url(ZtwoSettings.searchType.value, query, MainUtil.appLocaleTag()) ?: return emptyList()
        val connection = StreamUtil.openHttpConnection(3000, 3000, context, url, null, false) ?: return emptyList()
        return try {
            val response = FileNames.readTextFile(null, connection.inputStream, false)
            // web site suggestions (Google) have no place in a news search
            SuggestEngines.parse(response, query).filter { it.url == null }.map { it.title }
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { connection.disconnect() } catch (_: Exception) {}
        }
    }
}
