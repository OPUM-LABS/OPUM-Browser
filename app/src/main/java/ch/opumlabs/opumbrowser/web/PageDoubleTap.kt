package ch.opumlabs.opumbrowser.web

import android.view.MotionEvent
import android.view.ViewConfiguration
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import kotlin.math.abs
import kotlin.math.hypot

/**
 * A double tap on a page zooms to the spot, the next one goes back to the normal size (2026-12-12). The web engine
 * ignores a double tap on pages made for phones, and here on others as well. Left alone are spots where the page uses
 * taps itself: a button, a link, a map, a video, a game.
 */
class PageDoubleTap(private val page: WebNestView) {
    private val slop = ViewConfiguration.get(page.context).scaledTouchSlop * 1f
    private val near = ViewConfiguration.get(page.context).scaledDoubleTapSlop * 1f
    private var downX = 0f
    private var downY = 0f
    private var clean = false
    private var tapX = 0f
    private var tapY = 0f
    private var tapAt = 0L
    private var second = false

    /** Watches the page's touches; takes none of them. */
    fun track(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                PageZoom.stop()
                second = tapAt != 0L && event.eventTime - tapAt < ViewConfiguration.getDoubleTapTimeout() &&
                    hypot(event.x - tapX, event.y - tapY) < near
                downX = event.x; downY = event.y
                clean = true
            }
            MotionEvent.ACTION_MOVE -> if (hypot(event.x - downX, event.y - downY) > slop) clean = false
            MotionEvent.ACTION_UP -> {
                val tapped = clean && event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()
                if (tapped && second) zoom(downX, downY)
                tapAt = if (tapped && !second) event.eventTime else 0L
                tapX = downX; tapY = downY
                clean = false
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> { clean = false; tapAt = 0L }
        }
    }

    private fun zoom(x: Float, y: Float) {
        if (!ZoneSettings.doubleTapZoom.value || page.coversPage() || page.width <= 0 || page.height <= 0) return
        val scale = scale()
        page.evaluateJavascript("($FREE_SPOT)(${x / page.width},${y / page.width})") { answer ->
            val size = answer?.toFloatOrNull() ?: return@evaluateJavascript
            if (size <= 0f || !page.isAttachedToWindow) return@evaluateJavascript
            val go = { if (PageZoom.zoomed(page)) PageZoom.reset(page) else PageZoom.into(page, x, y, size) }
            if (size <= PageZoom.INTO) { go(); return@evaluateJavascript }
            // a page for a desktop screen: should the engine zoom it after all, it has begun by now
            page.postDelayed({ if (abs(scale() / scale - 1f) < 0.02f) go() }, ENGINE_MS)
        }
    }

    @Suppress("DEPRECATION") // the engine tells it only here, or with each change
    private fun scale(): Float = page.scale

    private companion object {
        const val ENGINE_MS = 100L

        /**
         * How many times larger a double tap at this spot (in widths of the screen) makes the page: twice, and a page made
         * for a desktop screen as large as it was made; 0 where the page uses taps itself. "manipulation" on a whole page
         * (Wikipedia) is only there for quicker taps.
         */
        const val FREE_SPOT = """function(px,py){try{
var v=window.visualViewport,d=document.documentElement;
if(!v)return 0;
var x=v.offsetLeft+px*v.width,y=v.offsetTop+py*v.width,e=document.elementFromPoint(x,y);
while(e&&e.shadowRoot){var i=e.shadowRoot.elementFromPoint(x,y);if(!i||i===e)break;e=i}
for(;e;e=e.parentElement||(e.getRootNode&&e.getRootNode().host)){
if(e.matches('a,button,input,select,textarea,label,summary,canvas,video,audio,iframe,object,embed,[role=button],[role=slider],[role=application],[onclick],[ondblclick]')||e.isContentEditable)return 0;
var s=getComputedStyle(e);
var t=s.touchAction;if(t==='manipulation'&&(e===d||e===document.body||e.offsetHeight>v.height))t='auto';
if(s.cursor==='pointer'||s.cursor==='grab'||t!=='auto')return 0}
return Math.min(Math.max(2,d.clientWidth/screen.width),4)}catch(_){return 0}}"""
    }
}
