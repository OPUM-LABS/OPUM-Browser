package ch.opumlabs.opumbrowser.web.filter

import java.util.TreeMap

/**
 * What the web filter did on each of the last days (2026-12-03, the "Privacy this week" home tile): requests blocked
 * and tracking parameters removed from links. Kept as "day:blocked:cleaned;…" ([format]), days as
 * [java.time.LocalDate.toEpochDay]; older days drop out ([KEPT]).
 */
class WeekCounts private constructor(private val days: TreeMap<Long, LongArray>) {
    class Day(val day: Long, val blocked: Long, val cleaned: Long)

    fun has(day: Long): Boolean = days.containsKey(day)

    fun add(day: Long, blocked: Long = 0L, cleaned: Long = 0L) {
        val counts = days.getOrPut(day) { LongArray(2) }
        counts[0] += blocked
        counts[1] += cleaned
        while (days.size > KEPT) days.pollFirstEntry()
    }

    /** The [count] days up to [today], oldest first; days without numbers count 0. */
    fun last(count: Int, today: Long): List<Day> = (today - count + 1..today).map { d ->
        val counts = days[d]
        Day(d, counts?.get(0) ?: 0L, counts?.get(1) ?: 0L)
    }

    fun format(): String = days.entries.joinToString(";") { "${it.key}:${it.value[0]}:${it.value[1]}" }

    companion object {
        /** Days kept: a week and today. */
        const val KEPT = 8

        fun parse(raw: String?): WeekCounts {
            val map = TreeMap<Long, LongArray>()
            for (part in raw.orEmpty().split(';')) {
                val bits = part.split(':')
                if (bits.size != 3) continue
                val day = bits[0].toLongOrNull() ?: continue
                map[day] = longArrayOf(bits[1].toLongOrNull() ?: 0L, bits[2].toLongOrNull() ?: 0L)
            }
            while (map.size > KEPT) map.pollFirstEntry()
            return WeekCounts(map)
        }
    }
}
