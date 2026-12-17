package ch.opumlabs.opumbrowser.quick.tiles

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * The unit converter tile's sums (2026-12-03): length, weight, temperature, volume, speed and data sizes (2026-12-04,
 * decimal kB / MB and binary KiB / MiB, bytes and bits) on the phone alone;
 * currencies with the European Central Bank's rates ([TileData.rates], the exchange rates tile's source). Units are
 * keyed by their symbol; volumes in cups, pints and gallons are US ones. Time (2026-12-17): milliseconds to years, a month
 * and a year as the calendar's averages (365.2425 days a year, a twelfth of it a month); the tile shows days, weeks,
 * months and years in the user's language.
 */
object Convert {
    enum class Kind(val key: String) {
        LENGTH("length"), WEIGHT("weight"), TEMPERATURE("temperature"), VOLUME("volume"), SPEED("speed"), TIME("time"), DATA("data"), CURRENCY("currency");

        companion object {
            fun of(key: String?): Kind = entries.firstOrNull { it.key == key } ?: LENGTH
        }
    }

    /** Each unit's size in the kind's base unit (metre, kilogram, litre, metre per second, second, byte). */
    private val SIZES: Map<Kind, LinkedHashMap<String, Double>> = mapOf(
        Kind.LENGTH to linkedMapOf("mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0, "in" to 0.0254, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344),
        Kind.WEIGHT to linkedMapOf("mg" to 1e-6, "g" to 0.001, "kg" to 1.0, "t" to 1000.0, "oz" to 0.028349523125, "lb" to 0.45359237, "st" to 6.35029318),
        Kind.VOLUME to linkedMapOf(
            "ml" to 0.001, "l" to 1.0, "m³" to 1000.0, "tsp" to 0.00492892159375, "tbsp" to 0.01478676478125,
            "fl oz" to 0.0295735295625, "cup" to 0.2365882365, "pt" to 0.473176473, "gal" to 3.785411784,
        ),
        Kind.SPEED to linkedMapOf("km/h" to 1 / 3.6, "m/s" to 1.0, "mph" to 0.44704, "kn" to 1852.0 / 3600.0),
        Kind.TIME to linkedMapOf(
            "ms" to 0.001, "s" to 1.0, "min" to 60.0, "h" to 3600.0, "d" to 86400.0, "wk" to 604800.0,
            "mo" to YEAR / 12, "yr" to YEAR,
        ),
        Kind.DATA to linkedMapOf(
            "B" to 1.0, "kB" to 1e3, "MB" to 1e6, "GB" to 1e9, "TB" to 1e12,
            "KiB" to 1024.0, "MiB" to 1048576.0, "GiB" to 1073741824.0, "TiB" to 1099511627776.0,
            "bit" to 0.125, "kbit" to 125.0, "Mbit" to 125e3, "Gbit" to 125e6,
        ),
    )

    /** The calendar's average year in seconds (Gregorian: 365.2425 days). */
    private const val YEAR = 365.2425 * 86400

    private val TEMPERATURES = listOf("°C", "°F", "K")

    /** The units of [kind] in the order they are offered. */
    fun units(kind: Kind): List<String> = when (kind) {
        Kind.TEMPERATURE -> TEMPERATURES
        Kind.CURRENCY -> TileData.CURRENCIES
        else -> SIZES[kind]?.keys?.toList().orEmpty()
    }

    /** The pair a new converter of [kind] starts with: metric to imperial, or the region's currency to the euro / dollar. */
    fun defaults(kind: Kind): Pair<String, String> = when (kind) {
        Kind.LENGTH -> "km" to "mi"
        Kind.WEIGHT -> "kg" to "lb"
        Kind.TEMPERATURE -> "°C" to "°F"
        Kind.VOLUME -> "l" to "gal"
        Kind.SPEED -> "km/h" to "mph"
        Kind.TIME -> "h" to "min"
        Kind.DATA -> "GB" to "GiB"
        Kind.CURRENCY -> {
            val base = TileData.defaultBase()
            base to if (base == "EUR") "USD" else "EUR"
        }
    }

    /**
     * [value] in [from] as [to]; null when a unit is unknown (or, for currencies, [rates] has no rate: rates for one
     * euro, the euro itself counting 1).
     */
    fun convert(kind: Kind, value: Double, from: String, to: String, rates: Map<String, Double>? = null): Double? = when (kind) {
        Kind.TEMPERATURE -> {
            val kelvin = when (from) {
                "°C" -> value + 273.15
                "°F" -> (value - 32) * 5 / 9 + 273.15
                "K" -> value
                else -> null
            }
            kelvin?.let {
                when (to) {
                    "°C" -> it - 273.15
                    "°F" -> (it - 273.15) * 9 / 5 + 32
                    "K" -> it
                    else -> null
                }
            }
        }
        Kind.CURRENCY -> {
            fun rate(code: String) = if (code == "EUR") 1.0 else rates?.get(code)
            val a = rate(from)
            val b = rate(to)
            if (a == null || b == null || a == 0.0) null else value / a * b
        }
        else -> {
            val sizes = SIZES[kind]
            val a = sizes?.get(from)
            val b = sizes?.get(to)
            if (a == null || b == null) null else value * a / b
        }
    }

    /**
     * [value] in [from] in up to [count] more units of [kind] besides [from] and [to], for a large tile: the units
     * whose numbers read best (nearest to 1–1000, so not "1,000,000 mm" for a kilometre), in the kind's order.
     * Currencies keep their order (the common ones first).
     */
    fun others(kind: Kind, value: Double, from: String, to: String, rates: Map<String, Double>? = null, count: Int = 3): List<Pair<String, Double>> {
        val all = units(kind).filter { it != from && it != to }.mapNotNull { unit -> convert(kind, value, from, unit, rates)?.let { unit to it } }
        if (kind == Kind.CURRENCY || kind == Kind.TEMPERATURE) return all.take(count)
        fun distance(v: Double): Double {
            val size = Math.abs(v)
            if (size == 0.0) return 0.0
            val log = Math.log10(size)
            return if (log < 0) -log else (log - 3).coerceAtLeast(0.0)
        }
        val best = all.sortedBy { distance(it.second) }.take(count).map { it.first }.toSet()
        return all.filter { it.first in best }
    }

    /** A typed number ("1,5" or "1.5"); null when it is none. */
    fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

    /** [value] with up to 6 significant digits (2 decimals for money) in the [locale]'s way. */
    fun format(value: Double, money: Boolean = false, locale: Locale = Locale.getDefault()): String {
        if (value.isNaN() || value.isInfinite()) return "–"
        val format = NumberFormat.getNumberInstance(locale)
        if (money) {
            format.minimumFractionDigits = 2
            format.maximumFractionDigits = 2
            return format.format(value)
        }
        val rounded = BigDecimal(value).round(MathContext(6, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        format.maximumFractionDigits = rounded.scale().coerceIn(0, 10)
        return format.format(rounded)
    }
}
