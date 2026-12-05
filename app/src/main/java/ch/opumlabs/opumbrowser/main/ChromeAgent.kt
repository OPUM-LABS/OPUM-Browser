package ch.opumlabs.opumbrowser.main

/**
 * The default user agent: exactly what Chrome on Android sends, so pages see the most common browser and nothing that
 * tells one install from another. Chrome reduces its agent to a fixed "Android 10; K" with only the major version;
 * the web engine's own agent names the phone model and build and marks itself as a web view ("; wv", "Version/4.0"),
 * so only its Chrome major version and whether it is a phone (" Mobile", missing on tablets) are taken from it.
 */
object ChromeAgent {
    private const val MAJOR_FALLBACK = "131"
    private val chromeMajor = Regex("""Chrome/(\d+)""")

    /** The Chrome-style agent for [engineAgent] (the web engine's own agent; null = unknown, a phone is assumed). */
    fun from(engineAgent: String?): String {
        val major = engineAgent?.let { chromeMajor.find(it)?.groupValues?.get(1) } ?: MAJOR_FALLBACK
        val mobile = engineAgent == null || engineAgent.contains(" Mobile")
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0" +
            (if (mobile) " Mobile" else "") + " Safari/537.36"
    }

    /** Used before the web engine could be asked. */
    val FALLBACK: String = from(null)
}
