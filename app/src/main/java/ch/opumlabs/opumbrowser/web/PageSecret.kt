package ch.opumlabs.opumbrowser.web

import java.security.SecureRandom

/**
 * Names the browser leaves on web pages, made new at each app start (2026-12-10).
 *
 * The page bridge was `window.android` and the Web Filter's bridge `window.opumUbo`; our scripts also left
 * `window.__opum…` flags, `data-opum-…` attributes and `opum-…` style ids. Any site (and every ad frame) could look for
 * them: to recognise OPUM Browser (fingerprinting) and to call the bridge. The scripts keep their readable names in the
 * source; [rewrite] swaps them for this run's random ones when a script goes into a page ([WebNestView] evaluates,
 * the document-start scripts), and the bridges are added under [BRIDGE] / [FILTER_BRIDGE].
 *
 * Every WebNestView (tabs and helpers) and MyWebSafe (background loaders: translation, news, pages read in the
 * background) use it; only the reader keeps `android` (it shows the app's own HTML).
 */
object PageSecret {
    private val random = SecureRandom()

    /** [length] lowercase letters, the first never a digit (a valid name anywhere). */
    internal fun word(length: Int): String = buildString { repeat(length) { append('a' + random.nextInt(26)) } }

    /** This run's name of the page bridge (`android` in the scripts' source). */
    @JvmField
    val BRIDGE: String = word(11)

    /** This run's name of the Web Filter's bridge (`opumUbo` in the scripts' source). */
    @JvmField
    val FILTER_BRIDGE: String = word(10)

    /** This run's word in place of `opum` in flags, attributes and style ids. */
    @JvmField
    val MARK: String = word(7)

    /** The page bridge's name in the scripts' source. */
    const val SOURCE_BRIDGE = "android"

    private val BRIDGE_USE = Regex("""\bandroid(?=\.on[A-Z])|(?<=typeof )android\b|\bandroid(?=\s*(?:&&|\|\|))""")

    /** `opum` as part of a flag (`__opumX`), an attribute or id (`data-opum-x`, `opum-x`); not "opumlabs" and the like. */
    private val MARK_USE = Regex("""opum(?=[A-Z\-_"'\]=\s])""")

    /**
     * Takes the page bridge away from every frame but the top page (ads and other sites' frames), before the frame's own
     * scripts run. Our scripts only run in the top page ([WebNestView] evaluates there).
     */
    @JvmStatic
    fun attachFrameGuard(view: android.webkit.WebView) {
        if (!androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) return
        try {
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(
                view, "(function(){if(window.top!==window){try{delete window.$BRIDGE;}catch(e){}}})();", setOf("*"),
            )
        } catch (e: Throwable) {
            ch.opumlabs.opumbrowser.main.AppLog.skipped("PageSecret.attachFrameGuard", e)
        }
    }

    /** The name a bridge really goes in under: `android` becomes [BRIDGE], others stay. */
    @JvmStatic
    fun bridgeName(name: String): String = if (name == SOURCE_BRIDGE) BRIDGE else name

    /** [script] with this run's names. */
    @JvmStatic
    fun rewrite(script: String): String {
        var js = script
        if (js.contains("android")) js = BRIDGE_USE.replace(js, BRIDGE)
        if (js.contains("opum")) {
            js = js.replace("opumUbo", FILTER_BRIDGE)
            js = MARK_USE.replace(js, MARK)
        }
        return js
    }
}
