package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** An answer in Android's location dialog covers the page asking again right away, and nothing else. */
class GeoOnceTest {
    private val site = "https://maps.example/"

    @Test
    fun coversOneRepeatedRequest() {
        val state = WebPermissionState()
        state.rememberGeoOnce(site, true, now = 1_000)
        assertEquals(true, state.takeGeoOnce(site, now = 2_000))
        assertNull(state.takeGeoOnce(site, now = 2_100))
    }

    @Test
    fun aNoStaysANo() {
        val state = WebPermissionState()
        state.rememberGeoOnce(site, false, now = 1_000)
        assertEquals(false, state.takeGeoOnce(site, now = 2_000))
        assertNull(state.takeGeoOnce(site, now = 2_100))
    }

    @Test
    fun isVoidAfterAWhile() {
        val state = WebPermissionState()
        state.rememberGeoOnce(site, true, now = 1_000)
        assertNull(state.takeGeoOnce(site, now = 60_000))
    }

    @Test
    fun neverCoversAnotherSite() {
        val state = WebPermissionState()
        state.rememberGeoOnce(site, true, now = 1_000)
        assertNull(state.takeGeoOnce("https://other.example/", now = 1_100))
        assertNull(state.takeGeoOnce(site, now = 1_200))
    }

    @Test
    fun nothingAllowedNothingCovered() {
        assertNull(WebPermissionState().takeGeoOnce(site, now = 0))
        assertNull(WebPermissionState().takeGeoOnce(null, now = 0))
    }
}
