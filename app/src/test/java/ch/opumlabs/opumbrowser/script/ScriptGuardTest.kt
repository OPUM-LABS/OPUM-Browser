package ch.opumlabs.opumbrowser.script

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL

class ScriptGuardTest {

    @Test
    fun scriptOnlyOnTheSiteItWasPutInOn() {
        val run = ScriptsRun()
        assertFalse(run.mayUse("a", "ns"))
        run.pageAt("bank.example")
        run.ran("a", "ns", "bank.example")
        assertTrue(run.mayUse("a", "ns"))
        // another script, or the same name in another namespace, was not put in
        assertFalse(run.mayUse("b", "ns"))
        assertFalse(run.mayUse("a", "other"))
        assertFalse(run.mayUse(null, "ns"))
        // the page moved on to another site: the script's calls stop there
        run.pageAt("evil.example")
        assertFalse(run.mayUse("a", "ns"))
        // back on its site (or put in again) it works again
        run.pageAt("bank.example")
        assertTrue(run.mayUse("a", "ns"))
    }

    @Test
    fun requestsStayOffThePhoneAndTheLocalNetwork() {
        fun ok(url: String, page: String? = "site.example") = WebViewXmlHttpRequest.reachable(URL(url), page)
        assertFalse(ok("http://localhost:8080/"))
        assertFalse(ok("http://127.0.0.1/"))
        assertFalse(ok("http://192.168.1.1/admin"))
        assertFalse(ok("http://10.0.0.2/"))
        assertFalse(ok("http://[fd00::1]/"))
        assertFalse(ok("http://169.254.1.1/"))
        assertFalse(ok("http://nas.local/"))
        assertFalse(ok("http://router/"))
        assertFalse(ok("ftp://8.8.8.8/"))
        assertFalse(ok("file:///sdcard/x"))
        assertTrue(ok("https://8.8.8.8/"))
        // a script on a local page may reach the local network
        assertTrue(ok("http://192.168.1.1/admin", "192.168.1.1"))
        assertTrue(ok("http://nas.local/", "nas.local"))
    }
}
