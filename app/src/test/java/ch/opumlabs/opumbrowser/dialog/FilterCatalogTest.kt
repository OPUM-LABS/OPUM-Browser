package ch.opumlabs.opumbrowser.dialog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The filter list catalogs: saved selections are indexes, so entries must not move. */
class FilterCatalogTest {
    private val ubo = DialogSetFilter.uboFilters
    private val oisd = "https://small.oisd.nl/"

    @Test
    fun `OISD small can be picked and is not a default list`() {
        assertEquals(15, ubo.indexOfFirst { it[1] == oisd })
        assertTrue(15 >= DialogSetFilter.UBO_FUNCTIONAL_AT)
        assertFalse("15" in DialogSetFilter.uboDefaultSelection().split("/"))
        assertFalse(DialogSetFilter.missingUboDefaults(emptyList()).any { it[1] == oisd })
    }

    @Test
    fun `cookie banner lists kept their places`() {
        val names = DialogSetFilter.cookieLists().map { it[0] }
        assertEquals(listOf("uBlock filters – Cookie notices", "EasyList/uBO – Cookie Notices", "Brave Cookie Specific"), names)
    }

    @Test
    fun `every catalog entry has its own name and an https address`() {
        for (catalog in listOf(ubo, DialogSetFilter.braveFilters)) {
            assertEquals(catalog.size, catalog.map { it[0] }.toSet().size)
            assertEquals(catalog.size, catalog.map { it[1] }.toSet().size)
            assertTrue(catalog.all { it[1]!!.startsWith("https://") && it[2]!!.startsWith("https://") })
        }
    }
}
