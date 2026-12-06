package ch.opumlabs.opumbrowser.search

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteSearchTest {

    private fun osd(vararg urls: String) =
        """<?xml version="1.0"?><OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
           <ShortName>Site</ShortName>${urls.joinToString("")}</OpenSearchDescription>"""

    @Test
    fun openSearchTemplateBecomesPercentS() {
        val xml = osd(
            """<Url type="application/x-suggestions+json" template="https://en.wikipedia.org/w/api.php?search={searchTerms}"/>""",
            """<Url type="text/html" method="get" template="https://en.wikipedia.org/w/index.php?title=Special:Search&amp;search={searchTerms}"/>""",
        )
        assertEquals(
            "https://en.wikipedia.org/w/index.php?title=Special:Search&search=%s",
            SiteSearch.fromOpenSearchXml(xml, "https://en.wikipedia.org/w/opensearch_desc.php"),
        )
    }

    @Test
    fun optionalFieldsGoAndRequiredOnesGetDefaults() {
        val xml = osd("""<Url type="text/html" template="https://ex.com/find?q={searchTerms}&amp;p={startPage?}&amp;ie={inputEncoding}"/>""")
        assertEquals("https://ex.com/find?q=%s&ie=UTF-8", SiteSearch.fromOpenSearchXml(xml, "https://ex.com/osd.xml"))
        val first = osd("""<Url type="text/html" template="https://ex.com/find?p={startPage?}&amp;q={searchTerms}"/>""")
        assertEquals("https://ex.com/find?q=%s", SiteSearch.fromOpenSearchXml(first, "https://ex.com/osd.xml"))
    }

    @Test
    fun relativeTemplateIsResolvedAndUnknownFieldsOrPostAreRefused() {
        val relative = osd("""<Url type="text/html" template="/search?q={searchTerms}"/>""")
        assertEquals("https://ex.com/search?q=%s", SiteSearch.fromOpenSearchXml(relative, "https://ex.com/a/osd.xml"))
        val unknown = osd("""<Url type="text/html" template="https://ex.com/s?q={searchTerms}&amp;x={custom:thing}"/>""")
        assertNull(SiteSearch.fromOpenSearchXml(unknown, "https://ex.com/osd.xml"))
        val post = osd("""<Url type="text/html" method="post" template="https://ex.com/s?q={searchTerms}"/>""")
        assertNull(SiteSearch.fromOpenSearchXml(post, "https://ex.com/osd.xml"))
        assertNull(SiteSearch.fromOpenSearchXml("not xml at all", "https://ex.com/osd.xml"))
    }

    @Test
    fun formGivesHiddenFieldsFirstAndTheSearchFieldLast() {
        val form = JSONObject()
            .put("action", "https://blog.example.org/?old=1#top")
            .put("field", "s")
            .put("hidden", JSONArray().put(JSONArray().put("lang").put("de ch")).put(JSONArray().put("s").put("dup")))
        assertEquals("https://blog.example.org/?lang=de+ch&s=%s", SiteSearch.fromForm(form))
        assertNull(SiteSearch.fromForm(JSONObject().put("action", "javascript:void(0)").put("field", "q")))
        assertNull(SiteSearch.fromForm(JSONObject().put("action", "https://ex.com/s").put("field", "")))
        assertNull(SiteSearch.fromForm(null))
    }

    @Test
    fun searchWordsAreEncoded() {
        assertEquals(
            "https://ex.com/s?q=gr%C3%BCne+%C3%84pfel+%26+Birnen",
            SiteSearch.searchUrl("https://ex.com/s?q=%s", "  grüne Äpfel & Birnen "),
        )
    }

    @Test
    fun otherHostsOnlyOverHttps() {
        assertTrue(SiteSearch.accept("http://www.ex.com/s?q=%s", "http://ex.com/page"))
        assertTrue(SiteSearch.accept("https://search.other.net/?q=%s", "https://ex.com/"))
        assertFalse(SiteSearch.accept("http://search.other.net/?q=%s", "https://ex.com/"))
        assertEquals("ex.com", SiteSearch.hostOf("https://www.EX.com/s?q=%s"))
    }

    @Test
    fun engineFormKeepsStringFormatSafe() {
        assertEquals("https://ex.com/s?a=%20b&q=", SiteSearch.engineTemplate("https://ex.com/s?a=%20b&q=%s"))
        assertEquals("https://ex.com/s?q=%s&x=1", SiteSearch.engineTemplate("https://ex.com/s?q=%s&x=1"))
        assertNull(SiteSearch.engineTemplate("https://ex.com/s?q=%s&x=%20"))
    }
}
