package ch.opumlabs.opumbrowser.highlight

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.readlater.ReadLaterText
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Highlights on an open page (a browser page or the reader): marking the selection ([saveSelection]) and showing the
 * page's passages ([show]). The page's text is read by its script ([HighlightJs.TEXT]), placed here
 * ([HighlightText.place]) and marked by the script again. Called on the main thread.
 */
object HighlightPage {
    private val main = Handler(Looper.getMainLooper())

    /** The colour of the last new passage: the next one takes it too. */
    @Volatile
    var lastColor = 0

    /** Whether [web] still shows [url] (a page may have moved on while its text was being placed). */
    private fun same(web: WebView, url: String, reader: Boolean): Boolean =
        reader || web.url?.let { ReadLaterText.key(it) == ReadLaterText.key(url) } == true

    /** A JavaScript value as a Kotlin string ("" for none). */
    private fun jsString(value: String?): String = try {
        if (value.isNullOrEmpty() || value == "null") "" else JSONTokener(value).nextValue() as? String ?: ""
    } catch (_: Exception) {
        ""
    }

    /**
     * Marks the passages of [url] on [web]; [focus] (an id) scrolls into view. Passages not found are tried again a little
     * later (pages that build their text after loading); only the last try records them as not on the page, and the
     * reader ([reader]: its text is only the article) never does.
     */
    fun show(context: Context, web: WebView, url: String?, reader: Boolean = false, focus: Long = -1L, tries: Int = 0) {
        if (url.isNullOrEmpty()) return
        val app = context.applicationContext
        Background.run(app) {
            val list = Highlights.forPage(app, url)
            main.post {
                if (list.isEmpty()) {
                    // nothing (any more): marks of a passage just deleted go
                    if (tries == 0) web.evaluateJavascript(HighlightJs.apply(-1, "[]", -1L), null)
                    return@post
                }
                if (!same(web, url, reader)) return@post
                web.evaluateJavascript(HighlightJs.TEXT) { value ->
                    val text = jsString(value)
                    if (text.isEmpty()) return@evaluateJavascript
                    Background.run(app) {
                        val (places, missing) = HighlightText.place(text, list)
                        main.post {
                            if (!same(web, url, reader)) return@post
                            web.evaluateJavascript(HighlightJs.apply(text.length, HighlightText.placesJson(places), focus)) { done ->
                                val retry = (done == "-1" || missing.isNotEmpty()) && tries < RETRIES.size
                                if (retry) {
                                    main.postDelayed({ show(app, web, url, reader, focus, tries + 1) }, RETRIES[tries])
                                } else if (!reader && done != "-1") {
                                    Background.run(app) { Highlights.setMissing(app, places.map { it.id }, missing) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Waits before trying a page again whose passages were not all found. */
    private val RETRIES = longArrayOf(1_500L, 4_000L)

    /** Keeps the selection on [web] as a new passage of [url] and marks it; a toast tells. [onSaved] runs after. */
    fun saveSelection(context: Context, web: WebView, url: String?, title: String?, reader: Boolean = false, onSaved: (() -> Unit)? = null) {
        val app = context.applicationContext
        if (url.isNullOrEmpty()) return
        web.evaluateJavascript(HighlightJs.selection(HighlightText.CONTEXT * 2)) { value ->
            val json = jsString(value)
            val anchor = try {
                if (json.isEmpty()) null else JSONObject(json).let { HighlightText.anchor(it.optString("q"), it.optString("b"), it.optString("a")) }
            } catch (e: Exception) {
                AppLog.skipped("HighlightPage.saveSelection", e)
                null
            }
            if (anchor == null) {
                showToast(app, AppR.string.highlight_none)
                return@evaluateJavascript
            }
            Background.run(app) {
                val id = Highlights.add(app, url, title, anchor.first, anchor.second, anchor.third, lastColor)
                main.post {
                    if (id < 0) {
                        showToast(app, AppR.string.highlight_failed)
                    } else {
                        showToast(app, AppR.string.highlight_saved)
                        show(app, web, url, reader)
                        onSaved?.invoke()
                    }
                }
            }
        }
    }

    /** A tap on a mark: its passage, when it belongs to [url] (a page cannot open another page's notes). */
    fun tapped(context: Context, id: String?, url: String?, open: (Highlight) -> Unit) {
        val number = id?.toLongOrNull() ?: return
        if (url.isNullOrEmpty()) return
        val app = context.applicationContext
        Background.run(app) {
            val item = Highlights.item(app, number) ?: return@run
            if (Highlights.forPage(app, url).none { it.id == item.id }) return@run
            main.post { open(item) }
        }
    }
}
