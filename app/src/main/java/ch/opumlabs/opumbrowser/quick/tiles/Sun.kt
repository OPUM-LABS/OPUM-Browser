package ch.opumlabs.opumbrowser.quick.tiles

import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/**
 * Sunrise and sunset for the sunrise tile (2026-12-03), worked out on the phone (the sunrise equation with the sun's
 * orbit; about a minute off at most, the sun's upper edge at the horizon with the usual refraction).
 */
object Sun {
    sealed class Day {
        /** Times in ms since 1970 (UTC). */
        class Normal(val rise: Long, val set: Long) : Day()
        /** The sun stays up (midnight sun). */
        object Up : Day()
        /** The sun stays down (polar night). */
        object Down : Day()
    }

    private fun rad(deg: Double) = Math.toRadians(deg)
    private fun deg(rad: Double) = Math.toDegrees(rad)

    /** The sun on [date] at latitude [lat], longitude [lon] (east positive). */
    fun day(date: LocalDate, lat: Double, lon: Double): Day {
        // days since noon of 1 January 2000
        val n = (date.toEpochDay() - 10957L).toDouble()
        val mean = n - lon / 360.0
        val anomaly = (357.5291 + 0.98560028 * mean).mod(360.0)
        val m = rad(anomaly)
        val centre = 1.9148 * sin(m) + 0.0200 * sin(2 * m) + 0.0003 * sin(3 * m)
        val longitude = rad((anomaly + centre + 180.0 + 102.9372).mod(360.0))
        val transit = 2451545.0 + mean + 0.0053 * sin(m) - 0.0069 * sin(2 * longitude)
        val declination = asin(sin(longitude) * sin(rad(23.4397)))
        val cosHour = (sin(rad(-0.833)) - sin(rad(lat)) * sin(declination)) / (cos(rad(lat)) * cos(declination))
        if (cosHour < -1.0) return Day.Up
        if (cosHour > 1.0) return Day.Down
        val hour = deg(acos(cosHour)) / 360.0
        fun millis(julian: Double) = Math.round((julian - 2440587.5) * 86_400_000.0)
        return Day.Normal(millis(transit - hour), millis(transit + hour))
    }
}
