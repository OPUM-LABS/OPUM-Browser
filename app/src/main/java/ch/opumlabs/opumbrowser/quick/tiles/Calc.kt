package ch.opumlabs.opumbrowser.quick.tiles

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The calculator tile's sums (owner, 2026-12-03): works on the phone alone. The input is kept as plain text with
 * `+ - * / % ( ) .` and digits; [display] turns it into what the keypad shows (×, ÷, −, the language's decimal mark).
 * Sums use decimals ([BigDecimal]), so 0.1 + 0.2 is 0.3.
 */
object Calc {
    private val MATH = MathContext(20, RoundingMode.HALF_EVEN)

    /** Digits shown in a result. */
    private const val SHOWN_DIGITS = 12

    private fun isOperator(c: Char) = c == '+' || c == '-' || c == '*' || c == '/'

    // ---- typing ----

    /** [input] after the key [key]: a digit, ".", an operator, "%", "(" or ")". Keys that make no sense are ignored. */
    fun type(input: String, key: Char): String {
        val last = input.lastOrNull()
        return when {
            key.isDigit() -> when {
                // a digit after ")" or "%" starts a product
                last == ')' || last == '%' -> "$input*$key"
                // "0" then "5" is "5", not "05"
                currentNumber(input) == "0" -> input.dropLast(1) + key
                else -> input + key
            }
            key == '.' -> when {
                currentNumber(input).contains('.') -> input
                last == null || isOperator(last) || last == '(' -> input + "0."
                last == ')' || last == '%' -> "$input*0."
                else -> input + key
            }
            isOperator(key) -> when {
                // a minus may start a number
                last == null || last == '(' -> if (key == '-') input + key else input
                // a second operator replaces the first (but not a minus that starts a number after "(")
                isOperator(last) -> if (input.length >= 2 && input[input.length - 2] == '(') input else input.dropLast(1) + key
                last == '.' -> input.dropLast(1) + key
                else -> input + key
            }
            key == '%' -> if (last != null && (last.isDigit() || last == ')')) input + key else input
            key == '(' -> if (last != null && (last.isDigit() || last == ')' || last == '%' || last == '.')) "$input*(" else "$input("
            key == ')' -> if (openBrackets(input) > 0 && last != null && (last.isDigit() || last == ')' || last == '%')) input + key else input
            else -> input
        }
    }

    /** The bracket key: closes an open bracket after a number, else opens one. */
    fun bracket(input: String): String {
        val last = input.lastOrNull()
        val closes = openBrackets(input) > 0 && last != null && (last.isDigit() || last == ')' || last == '%')
        return type(input, if (closes) ')' else '(')
    }

    /** ±: puts the number being typed in "(-" or takes it out again. */
    fun negate(input: String): String {
        val number = currentNumber(input)
        val start = input.length - number.length
        if (start >= 2 && input.substring(start - 2, start) == "(-") return input.substring(0, start - 2) + number
        if (number.isEmpty()) {
            val last = input.lastOrNull()
            return if (last == null || isOperator(last) || last == '(') "$input(-" else input
        }
        return input.substring(0, start) + "(-" + number
    }

    fun backspace(input: String): String = input.dropLast(1)

    /** The digits and point at the end of [input]. */
    private fun currentNumber(input: String): String = input.takeLastWhile { it.isDigit() || it == '.' }

    private fun openBrackets(input: String): Int = input.count { it == '(' } - input.count { it == ')' }

    // ---- working out ----

    /** The value of [input] (open brackets are closed, a trailing operator is left out); null when it has none. */
    fun evaluate(input: String): BigDecimal? {
        var text = input
        while (text.isNotEmpty() && (isOperator(text.last()) || text.last() == '(' || text.last() == '.')) text = text.dropLast(1)
        if (text.isEmpty()) return null
        text += ")".repeat(openBrackets(text).coerceAtLeast(0))
        return try {
            val parser = Parser(text)
            val value = parser.sum()
            if (parser.at != text.length) null else value.value
        } catch (_: ArithmeticException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** True when [input] is more than one plain number, so a preview of its result says something. */
    fun hasOperation(input: String): Boolean = input.drop(1).any { isOperator(it) || it == '%' }

    /** A value with a flag: it was written as a percentage ("10%"), for "200 + 10%" = 220. */
    private class Term(val value: BigDecimal, val percent: Boolean = false)

    private class Parser(val text: String) {
        var at = 0

        fun sum(): Term {
            var left = product()
            while (at < text.length && (text[at] == '+' || text[at] == '-')) {
                val plus = text[at++] == '+'
                val right = product()
                // "a + b%" adds b percent of a, as on a pocket calculator
                val amount = if (right.percent) left.value.multiply(right.value, MATH) else right.value
                left = Term(if (plus) left.value.add(amount, MATH) else left.value.subtract(amount, MATH))
            }
            return left
        }

        fun product(): Term {
            var left = factor()
            while (at < text.length && (text[at] == '*' || text[at] == '/')) {
                val times = text[at++] == '*'
                val right = factor()
                left = Term(if (times) left.value.multiply(right.value, MATH) else left.value.divide(right.value, MATH))
            }
            return left
        }

        fun factor(): Term {
            require(at < text.length)
            if (text[at] == '-') {
                at++
                return Term(factor().value.negate())
            }
            var value = if (text[at] == '(') {
                at++
                val inner = sum().value
                require(at < text.length && text[at] == ')')
                at++
                inner
            } else {
                val start = at
                while (at < text.length && (text[at].isDigit() || text[at] == '.')) at++
                require(at > start)
                BigDecimal(text.substring(start, at))
            }
            var percent = false
            while (at < text.length && text[at] == '%') {
                at++
                value = value.divide(BigDecimal(100), MATH)
                percent = true
            }
            return Term(value, percent)
        }
    }

    // ---- showing ----

    /** [input] as the keypad shows it: ×, ÷, −, the decimal mark of [locale]. */
    fun display(input: String, locale: Locale = Locale.getDefault()): String {
        val point = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val out = StringBuilder()
        for (c in input) {
            when (c) {
                '*' -> out.append(" × ")
                '/' -> out.append(" ÷ ")
                '+' -> out.append(" + ")
                '-' -> if (out.isEmpty() || out.endsWith("(") || out.endsWith(" ")) out.append('−') else out.append(" − ")
                '.' -> out.append(point)
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    /** [value] in at most [SHOWN_DIGITS] digits, with the decimal mark of [locale]; very big or small ones as 1.5E20. */
    fun format(value: BigDecimal, locale: Locale = Locale.getDefault()): String {
        val rounded = value.round(MathContext(SHOWN_DIGITS, RoundingMode.HALF_EVEN))
        if (rounded.signum() == 0) return "0"
        val size = rounded.precision() - rounded.scale() - 1
        val text = if (size >= SHOWN_DIGITS + 3 || size < -8) {
            rounded.stripTrailingZeros().toString().replace("E+", "E")
        } else {
            rounded.stripTrailingZeros().toPlainString()
        }
        val point = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        return text.replace('-', '−').replace('.', point)
    }

    /** A result as input again (for going on with it): plain digits, a minus in "(-" when negative. */
    fun asInput(value: BigDecimal): String {
        val plain = value.round(MathContext(SHOWN_DIGITS, RoundingMode.HALF_EVEN)).stripTrailingZeros().toPlainString()
        return if (plain.startsWith("-")) "(" + plain else plain
    }

    // ---- the tile's history ----

    /** Sums kept on the tile. */
    const val HISTORY_KEPT = 10

    /** One sum done: [input] and its [result] (both as input text). */
    class Entry(val input: String, val result: String)

    /** The stored history: one sum per line, input and result split by "=". */
    fun history(raw: String?): List<Entry> = raw.orEmpty().split('\n').mapNotNull { line ->
        val at = line.lastIndexOf('=')
        if (at <= 0 || at == line.length - 1) null else Entry(line.substring(0, at), line.substring(at + 1))
    }

    /** [raw] with [entry] added at the top, at most [HISTORY_KEPT] sums. */
    fun addToHistory(raw: String?, entry: Entry): String =
        (listOf(entry) + history(raw)).take(HISTORY_KEPT).joinToString("\n") { "${it.input}=${it.result}" }
}
