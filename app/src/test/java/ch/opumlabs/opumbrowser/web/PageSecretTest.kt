package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Our scripts leave no fixed names on pages (2026-12-10): the bridge, flags, attributes and ids get this run's words. */
class PageSecretTest {
    @Test
    fun bridgeCallsGetTheSecretName() {
        val js = PageSecret.rewrite("if(typeof android==='undefined'||!android.onHighlightTap)return;android.onAddrResult(s);")
        assertFalse(js, js.contains("android"))
        assertTrue(js.contains("typeof ${PageSecret.BRIDGE}==="))
        assertTrue(js.contains("${PageSecret.BRIDGE}.onAddrResult(s)"))
    }

    @Test
    fun guardsGetTheSecretName() {
        val js = PageSecret.rewrite("if(android&&android.onJsResult){}function s(){if(!android||!android.onPageState){return false;}}")
        assertFalse(js, js.contains("android"))
    }

    @Test
    fun marksGetTheRunsWord() {
        val js = PageSecret.rewrite(
            "window.__opumSelR=1;m.setAttribute('data-opum-hl',h);document.querySelector('style[data-opum]');" +
                "st.id='opum-hl-style';var b=window.opumUbo;window.__opumUboDone=true;",
        )
        assertFalse(js, js.contains("opum"))
        assertTrue(js.contains("window.${PageSecret.FILTER_BRIDGE};"))
        assertTrue(js.contains("data-${PageSecret.MARK}-hl"))
    }

    @Test
    fun sensitiveCallsGetThePageToken() {
        val js = PageSecret.rewrite("android.onPassResult(user,pass);android.onPassClick();if(android.onTextDet){}", "tok")
        assertTrue(js, js.contains("${PageSecret.BRIDGE}.onPassResult('tok',user,pass)"))
        assertTrue(js, js.contains("${PageSecret.BRIDGE}.onPassClick()"))
        assertTrue(js, js.contains("${PageSecret.BRIDGE}.onTextDet)"))
        // no token (views with other bridges): the calls stay as they are
        assertTrue(PageSecret.rewrite("android.onObserDet(t,1);").contains("${PageSecret.BRIDGE}.onObserDet(t,1)"))
    }

    @Test
    fun otherTextStays() {
        val js = "location.href='https://opumlabs.ch';var p='android.permission.CAMERA';var x=androidVersion;"
        assertEquals(js, PageSecret.rewrite(js))
    }
}
