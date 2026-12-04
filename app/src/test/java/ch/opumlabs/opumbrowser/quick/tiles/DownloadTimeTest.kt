package ch.opumlabs.opumbrowser.quick.tiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTimeTest {

    @Test
    fun dataUnitsConvert() {
        assertEquals(1e9 / 1073741824.0, Convert.convert(Convert.Kind.DATA, 1.0, "GB", "GiB")!!, 1e-12)
        assertEquals(1024.0, Convert.convert(Convert.Kind.DATA, 1.0, "MiB", "KiB")!!, 1e-9)
        assertEquals(8.0, Convert.convert(Convert.Kind.DATA, 1.0, "MB", "Mbit")!!, 1e-9)
        assertEquals(1000.0, Convert.convert(Convert.Kind.DATA, 1.0, "TB", "GB")!!, 1e-9)
        assertEquals(8.0, Convert.convert(Convert.Kind.DATA, 1.0, "B", "bit")!!, 1e-12)
    }

    @Test
    fun aFullConverterShowsReadableUnits() {
        // a kilometre: metres, feet and yards read well, millimetres (1,000,000) do not
        val units = Convert.others(Convert.Kind.LENGTH, 1.0, "km", "mi").map { it.first }
        assertEquals(3, units.size)
        assertTrue("mm" !in units)
        assertTrue("m" in units)
        // the kind's order is kept
        assertEquals(units, Convert.units(Convert.Kind.LENGTH).filter { it in units })
        // temperature has only one more
        assertEquals(listOf("K"), Convert.others(Convert.Kind.TEMPERATURE, 20.0, "°C", "°F").map { it.first })
    }

    @Test
    fun downloadSeconds() {
        // 1 GB at 100 Mbit/s: 8,000 Mbit / 100
        assertEquals(80.0, DownloadTime.seconds(1.0, "GB", 100.0, "Mbit/s")!!, 1e-9)
        // binary size, decimal speed: 1 GiB at 1 MB/s
        assertEquals(1073.741824, DownloadTime.seconds(1.0, "GiB", 1.0, "MB/s")!!, 1e-9)
        assertEquals(10.0, DownloadTime.seconds(100.0, "MB", 10.0, "MB/s")!!, 1e-9)
        assertNull(DownloadTime.seconds(1.0, "GB", 0.0, "Mbit/s"))
        assertNull(DownloadTime.seconds(1.0, "GB", 10.0, "parsec/s"))
    }

    @Test
    fun durationParts() {
        val p = DownloadTime.Part.entries
        assertEquals(emptyList<Pair<DownloadTime.Part, Long>>(), DownloadTime.parts(0.4))
        assertEquals(listOf(p[3] to 12L), DownloadTime.parts(11.2))
        assertEquals(listOf(p[2] to 1L, p[3] to 20L), DownloadTime.parts(80.0))
        assertEquals(listOf(p[1] to 2L), DownloadTime.parts(7200.0))
        assertEquals(listOf(p[1] to 1L, p[2] to 5L), DownloadTime.parts(3900.0))
        assertEquals(listOf(p[0] to 1L, p[1] to 3L), DownloadTime.parts(86_400.0 + 3 * 3600 + 59))
    }
}
