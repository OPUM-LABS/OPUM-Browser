package ch.opumlabs.opumbrowser.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ChromeAgentTest {

    @Test
    fun phoneEngineAgentBecomesChromeOnAndroid() {
        val engine = "Mozilla/5.0 (Linux; Android 14; sdk_gphone64_arm64 Build/UE1A.230829.036; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/138.0.7204.179 Mobile Safari/537.36"
        assertEquals(
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Mobile Safari/537.36",
            ChromeAgent.from(engine),
        )
    }

    @Test
    fun tabletKeepsNoMobileAndNothingIdentifyingIsLeft() {
        val engine = "Mozilla/5.0 (Linux; Android 13; SM-X710 Build/TP1A.220624.014; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Safari/537.36"
        val agent = ChromeAgent.from(engine)
        assertEquals(
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            agent,
        )
        for (part in listOf("SM-X710", "Build/", "; wv", "Version/")) assertFalse(part, agent.contains(part))
    }

    @Test
    fun unknownEngineAgentGivesAPhoneChrome() {
        assertEquals(
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            ChromeAgent.FALLBACK,
        )
        assertEquals(ChromeAgent.FALLBACK, ChromeAgent.from("something else Mobile"))
    }

    @Test
    fun sameEngineSameAgentEveryTime() {
        val engine = "Mozilla/5.0 (Linux; Android 15; Pixel 7; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            "Chrome/140.0.1.2 Mobile Safari/537.36"
        assertEquals(ChromeAgent.from(engine), ChromeAgent.from(engine))
    }
}
