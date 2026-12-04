package ch.opumlabs.opumbrowser.quick.tiles

/**
 * The download time tile's sum (owner, 2026-12-04): how long a file of a given size takes at a given connection
 * speed. Sizes and speeds use the converter's data units ([Convert.Kind.DATA]); speeds are those units per second.
 */
object DownloadTime {
    val SIZE_UNITS = listOf("MB", "GB", "TB", "MiB", "GiB", "TiB")
    val SPEED_UNITS = listOf("kbit/s", "Mbit/s", "Gbit/s", "kB/s", "MB/s")

    /** A new tile: 1 GB at 100 Mbit/s. */
    const val SIZE = "1"
    const val SIZE_UNIT = "GB"
    const val SPEED = "100"
    const val SPEED_UNIT = "Mbit/s"

    /** Common connection speeds a full-width tile compares with (Mbit/s). */
    val COMMON_SPEEDS = listOf(10.0, 50.0, 250.0, 1000.0)

    /** Seconds [size] in [sizeUnit] takes at [speed] in [speedUnit]; null when a unit is unknown or the speed is not above 0. */
    fun seconds(size: Double, sizeUnit: String, speed: Double, speedUnit: String): Double? {
        if (speed <= 0 || size < 0) return null
        val bytes = Convert.convert(Convert.Kind.DATA, size, sizeUnit, "B") ?: return null
        val perSecond = Convert.convert(Convert.Kind.DATA, speed, speedUnit.removeSuffix("/s"), "B") ?: return null
        return bytes / perSecond
    }

    enum class Part { DAY, HOUR, MINUTE, SECOND }

    /**
     * [seconds] rounded up to whole seconds, in its two largest parts ("1 h 5 min", "5 min 36 s"); minutes and less are
     * dropped from a day or more. An empty list means less than a second.
     */
    fun parts(seconds: Double): List<Pair<Part, Long>> {
        if (seconds.isNaN() || seconds < 1) return emptyList()
        var left = Math.ceil(seconds).toLong()
        val all = ArrayList<Pair<Part, Long>>()
        for ((part, size) in listOf(Part.DAY to 86_400L, Part.HOUR to 3_600L, Part.MINUTE to 60L, Part.SECOND to 1L)) {
            all.add(part to left / size)
            left %= size
        }
        val first = all.indexOfFirst { it.second > 0 }
        return all.drop(first).take(2).filter { it.second > 0 }
    }
}
