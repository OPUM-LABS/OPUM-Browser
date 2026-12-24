package ch.opumlabs.opumbrowser.main

import android.text.SpannableString
import android.text.format.DateFormat
import android.text.style.UnderlineSpan
import android.util.Base64
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.regex.Pattern
import kotlin.Array
import kotlin.Boolean
import kotlin.ByteArray
import kotlin.Char
import kotlin.Exception
import kotlin.Int
import kotlin.IntArray
import kotlin.Long
import kotlin.String
import kotlin.code
import kotlin.plus
import kotlin.times
import kotlin.toString

object TextFormat {
    /** "1 hour", "3 hours", "30 days" in the app's language, with that language's own plural forms ([unit] of [android.icu.util.MeasureUnit]). */
    fun timeSpan(context: android.content.Context, amount: Int, unit: android.icu.util.TimeUnit): String =
        android.icu.text.MeasureFormat.getInstance(context.resources.configuration.locales[0], android.icu.text.MeasureFormat.FormatWidth.WIDE)
            .format(android.icu.util.Measure(amount, unit))

    /** Punctuation, built once (it was compiled on every call). */
    val PUNCT: Pattern = Pattern.compile("\\p{Punct}")

    @JvmStatic
    fun parseFloatOr(eventValue: String?, fallback: Float): Float {
        if (!eventValue.isNullOrEmpty()) {
            try {
                return eventValue.toFloat()
            } catch (e: Exception) {
                AppLog.skipped("TextFormat.parseFloatOr", e)
            }
        }
        return fallback
    }

    @JvmStatic
    fun datePattern(skeleton: String?): String? {
        try {
            return DateFormat.getBestDateTimePattern(MainApp.currentLocale(), skeleton)
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun parseIntSafe(valueText: String?): Int {
        if (valueText.isNullOrEmpty()) {
            return 0
        }
        try {
            return valueText.toInt()
        } catch (_: Exception) {
            return 0
        }
    }

    @JvmStatic
    fun timestampName(dateText: String?, datePattern: String?): String {
        val now = System.currentTimeMillis()
        val datePart = formatDate(now, dateText, "yyyyMMdd").orEmpty()
        val timePart = formatDate(now, datePattern, "kkmmss").orEmpty()
        val patternCompile = PUNCT
        return patternCompile.matcher(datePart).replaceAll("")
            .replace(" ", "") + "_" + patternCompile.matcher(timePart).replaceAll("")
            .replace(" ", "") + "_" + String.format(
            Locale.US, "%03d", now % 1000
        )
    }

    @JvmStatic
    fun parseLongSafe(valueText: String?): Long {
        if (valueText.isNullOrEmpty()) {
            return 0L
        }
        try {
            return valueText.toLong()
        } catch (_: Exception) {
            return 0L
        }
    }

    @JvmStatic
    fun randomBetween(low: Int, size: Int): Int {
        return (Random().nextInt(size - low) + low) % (size + 1)
    }

    @JvmStatic
    fun trimTrailingSlash(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        while (length > 0 && text[length - 1] == '/') {
            length--
        }
        return if (length < text.length) text.substring(0, length) else text
    }

    @JvmStatic
    fun trimTrailingSpace(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        while (length > 0 && text[length - 1] <= ' ') {
            length--
        }
        return if (length < text.length) text.substring(0, length) else text
    }

    @JvmStatic
    fun stripMarker(text: String?): String? {
        var text = text
        if (text.isNullOrEmpty()) {
            return text
        }
        val markerIndex = text.lastIndexOf("wlrtitdb")
        if (markerIndex != -1) {
            text = text.substring(0, markerIndex)
        }
        return if (text.isNullOrEmpty()) text else text.trim { it <= ' ' }
    }

    @JvmStatic
    fun stripQuotes(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        var index = 0
        while (index < length && text[index] == '\"') {
            index++
        }
        while (index < length && text[length - 1] == '\"') {
            length--
        }
        return if (index > 0 || length < text.length) text.substring(index, length) else text
    }

    @JvmStatic
    fun trimSlashes(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        var index = 0
        while (index < length && text[index] == '/') {
            index++
        }
        while (index < length && text[length - 1] == '/') {
            length--
        }
        return if (index > 0 || length < text.length) text.substring(index, length) else text
    }

    @JvmStatic
    fun trimSpaceDash(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        var index = 0
        while (index < length && (text[index] <= ' ' || text[index] == '-')) {
            index++
        }
        while (index < length) {
            val last = length - 1
            if (text[last] > ' ' && (length <= 0 || text[last] != '-')) {
                break
            }
            length--
        }
        return if (index > 0 || length < text.length) text.substring(index, length) else text
    }

    @JvmStatic
    fun trimSpaceSlash(text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var length = text.length
        var index = 0
        while (index < length && (text[index] <= ' ' || text[index] == '/')) {
            index++
        }
        while (index < length) {
            val last = length - 1
            if (text[last] > ' ' && (length <= 0 || text[last] != '/')) {
                break
            }
            length--
        }
        return if (index > 0 || length < text.length) text.substring(index, length) else text
    }

    @JvmStatic
    fun indexOfCharIn(text: String, target: Char, from: Int, end: Int): Int {
        var from = from
        var end = end
        try {
            val length = text.length
            if (length == 0 || from >= length) {
                return -1
            }
            if (from < 0) {
                from = 0
            }
            if (end >= length) {
                end = length - 1
            }
            val endExclusive = end + 1
            while (from < endExclusive) {
                if (text[from] == target) {
                    return from
                }
                from++
            }
            return -1
        } catch (_: Exception) {
            return -1
        }
    }

    @JvmStatic
    fun indexOfWord(text: String?, fromIndex: Int, endIndex: Int, word: String?): Int {
        var fromIndex = fromIndex
        var endIndex = endIndex
        try {
            val length = (text ?: return -1).length
            if (length == 0 || fromIndex >= length) {
                return -1
            }
            if (fromIndex < 0) {
                fromIndex = 0
            }
            if (endIndex >= length) {
                endIndex = length - 1
            }
            val wordSize = (word ?: return -1).length
            if (wordSize == 0) {
                return -1
            }
            val firstChar = word[0]
            val start = (endIndex - wordSize) + 2
            while (fromIndex < start) {
                if (text[fromIndex] != firstChar) {
                    do {
                        fromIndex++
                        if (fromIndex >= start) {
                            break
                        }
                    } while (text[fromIndex] != firstChar)
                }
                if (fromIndex < start) {
                    val end = fromIndex + wordSize
                    var textPos = fromIndex + 1
                    var index = 1
                    while (textPos < end && text[textPos] == word[index]) {
                        textPos++
                        index++
                    }
                    if (textPos == end) {
                        return fromIndex
                    }
                }
                fromIndex++
            }
        } catch (e: Exception) {
            AppLog.skipped("TextFormat.indexOfWord", e)
        }
        return -1
    }

    @JvmStatic
    fun parseIntList(valueText: String?): IntArray? {
        var values: IntArray? = null
        if (valueText.isNullOrEmpty()) {
            return null
        }
        val parts: Array<String?> =
            valueText.split(",").dropLastWhile { it.isEmpty() }.toTypedArray()
        if (parts.isNotEmpty()) {
            val length = parts.size
            values = IntArray(length)
            for (index in 0..<length) {
                val value = parseIntSafe(parts[index])
                // action ids (as many as there are actions: a fixed 74 dropped Workspaces and newer ones), and button
                // groups on the bars (ui/browser/BarGroups)
                if ((value >= 0 && value < MainConst.mainMenuNames.size) || ch.opumlabs.opumbrowser.ui.browser.BarGroups.isGroup(value)) {
                    values[index] = value
                }
            }
        }
        return values
    }

    @JvmStatic
    fun joinIntList(values: IntArray?): String? {
        if (values == null) {
            return null
        }
        var sb: StringBuilder? = null
        for (index in values) {
            if ((index >= 0 && index < MainConst.mainMenuNames.size) || ch.opumlabs.opumbrowser.ui.browser.BarGroups.isGroup(index)) {
                if (sb == null) {
                    sb = StringBuilder()
                } else {
                    sb.append(",")
                }
                sb.append(index)
            }
        }
        if (sb == null) {
            return null
        }
        return sb.toString()
    }

    /**
     * Natural order for names: runs of digits compare by their value ("a2" < "a10"; with equal value the one with more
     * leading zeros is greater), whitespace is skipped, everything else compares by its (modified UTF-8) byte value, so
     * upper case comes before lower case. At equal content the longer string is greater; an empty one is greater than
     * any other.
     */
    private fun compareName(first: String?, second: String?): Int {
        val a = modifiedUtf8(first)
        val b = modifiedUtf8(second)
        if (a.isEmpty() && b.isEmpty()) return 0
        if (a.isEmpty()) return 1
        if (b.isEmpty()) return -1
        fun isSpace(c: Int) = c == 32 || c in 9..13
        fun isDigit(c: Int) = c in 48..57
        var i = 0
        var j = 0
        while (true) {
            while (i < a.size && isSpace(a[i].toInt() and 0xff)) i++
            while (j < b.size && isSpace(b[j].toInt() and 0xff)) j++
            if (i >= a.size || j >= b.size) break
            val x = a[i].toInt() and 0xff
            val y = b[j].toInt() and 0xff
            if (isDigit(x) && isDigit(y)) {
                var si = i
                while (i < a.size && isDigit(a[i].toInt())) i++
                var sj = j
                while (j < b.size && isDigit(b[j].toInt())) j++
                while (si < i && a[si] == '0'.code.toByte()) si++
                while (sj < j && b[sj] == '0'.code.toByte()) sj++
                val lenA = i - si
                val lenB = j - sj
                if (lenA != lenB) return if (lenA < lenB) -1 else 1
                for (k in 0 until lenA) {
                    val da = a[si + k].toInt()
                    val db = b[sj + k].toInt()
                    if (da != db) return if (da < db) -1 else 1
                }
                continue
            }
            if (x != y) return if (x < y) -1 else 1
            i++
            j++
        }
        val restA = a.size - i
        val restB = b.size - j
        if (restA != restB) return if (restA < restB) -1 else 1
        if (a.size != b.size) return if (a.size < b.size) -1 else 1
        return 0
    }

    /** The string as Java's modified UTF-8 (each UTF-16 unit on its own, U+0000 as two bytes). */
    private fun modifiedUtf8(text: String?): ByteArray {
        if (text.isNullOrEmpty()) return ByteArray(0)
        val out = java.io.ByteArrayOutputStream(text.length + 8)
        for (ch in text) {
            val c = ch.code
            when {
                c in 1..0x7f -> out.write(c)
                c <= 0x7ff -> { out.write(0xc0 or (c shr 6)); out.write(0x80 or (c and 0x3f)) }
                else -> { out.write(0xe0 or (c shr 12)); out.write(0x80 or ((c shr 6) and 0x3f)); out.write(0x80 or (c and 0x3f)) }
            }
        }
        return out.toByteArray()
    }

    @JvmStatic
    fun countLabel(done: Int, size: Int): String {
        return done.toString() + " / " + size
    }

    @JvmStatic
    fun base64NoWrap(bytes: ByteArray?): String? {
        if (bytes != null && bytes.isNotEmpty()) {
            try {
                val encoded = Base64.encodeToString(bytes, 0)
                if (encoded.isNullOrEmpty()) {
                    return null
                }
                val oneLine = encoded.replace("\n", "")
                if (oneLine.isNullOrEmpty()) {
                    return null
                }
                return "data:image/png;base64," + oneLine
            } catch (e: Exception) {
                AppLog.skipped("TextFormat.base64NoWrap", e)
            } catch (_: OutOfMemoryError) {
            }
        }
        return null
    }

    @JvmStatic
    fun sizeLabel(size: Long): String {
        if (size / 1024L != 0L) {
            if (size / 1048576L == 0L) {
                return String.format(Locale.US, "%.2f", size / 1024.0f) + " KB"
            }
            return if (size / 1073741824 == 0L) (String.format(
                Locale.US,
                "%.2f",
                size / 1048576.0f
            ) + " MB") else (String.format(
                Locale.US, "%.2f", size / 1.0737418E9f
            ) + " GB")
        }
        return size.toString() + ".00 B"
    }

    @JvmStatic
    fun capitalize(word: String?, locale: Locale): String? {
        val length = if (word == null) 0 else word.length
        if (word == null || length == 0) {
            return null
        }
        if (length == 1) {
            return word.uppercase(locale)
        }
        return word.substring(0, 1).uppercase(locale) + word.substring(1)
    }

    @JvmStatic
    fun sizeTextShort(readSize: Long): String {
        if (readSize / 1024L != 0L) {
            if (readSize / 1048576L == 0L) {
                return String.format(Locale.US, "%.1f", readSize / 1024.0f) + " KB"
            }
            return if (readSize / 1073741824 == 0L) (String.format(
                Locale.US,
                "%.1f",
                readSize / 1048576.0f
            ) + " MB") else (String.format(
                Locale.US, "%.1f", readSize / 1.0737418E9f
            ) + " GB")
        }
        return readSize.toString() + ".0 B"
    }

    @JvmStatic
    fun trimMemoryCaches() {
        try {
            ch.opumlabs.opumbrowser.glide.ImageCache.trim()
        } catch (e: Exception) {
            AppLog.skipped("TextFormat.trimMemoryCaches", e)
        }
    }

    @JvmStatic
    fun lastIndexOfCharIn(text: String, target: Char, slash: Int, end: Int): Int {
        var slash = slash
        var end = end
        try {
            val length = text.length
            if (length != 0 && slash < length) {
                if (slash < 0) {
                    slash = 0
                }
                if (end >= length) {
                    end = length - 1
                }
                val start = slash - 1
                while (end > start) {
                    if (text[end] == target) {
                        return end
                    }
                    end--
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("TextFormat.lastIndexOfCharIn", e)
        }
        return -1
    }

    @JvmStatic
    fun compareStrings(first: String?, second: String?, descending: Boolean): Int {
        val lowerNameEmpty = first.isNullOrEmpty()
        val lowerName2Empty = second.isNullOrEmpty()
        if (lowerNameEmpty && lowerName2Empty) {
            return 0
        }
        val sign = if (descending) -1 else 1
        if (lowerNameEmpty) {
            return sign
        }
        if (lowerName2Empty) {
            return -sign
        }
        return compareName(first, second) * sign
    }

    @JvmStatic
    fun compareStringsIgnoreCase(first: String?, second: String?, descending: Boolean): Int {
        val pathEmpty = first.isNullOrEmpty()
        val path2Empty = second.isNullOrEmpty()
        if (pathEmpty && path2Empty) {
            return 0
        }
        val sign = if (descending) -1 else 1
        if (pathEmpty) {
            return sign
        }
        return if (path2Empty) -sign else first.compareTo(second) * sign
    }

    @JvmStatic
    fun compareLongs(first: Long, second: Long, descending: Boolean): Int {
        val sign = if (descending) -1 else 1
        if (first < second) {
            return -sign
        }
        if (first > second) {
            return sign
        }
        return 0
    }

    @JvmStatic
    fun underlined(content: String?): SpannableString {
        val spannableString = SpannableString(content)
        spannableString.setSpan(UnderlineSpan(), 0, spannableString.length, 0)
        return spannableString
    }

    @JvmStatic
    fun durationTextFull(millis: Long): String {
        if (millis == 0L) {
            return "00:00"
        }
        val seconds = millis / 1000
        var hours = seconds / 3600
        val minutes = (seconds / 60) % 60
        val secs = seconds % 60
        if (hours > 999) {
            hours = 999
        }
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, secs)
    }

    @JvmStatic
    fun hasChar(code: Int, line: String?): Boolean {
        return line != null && line.indexOf(code.toChar()) >= 0
    }

    @JvmStatic
    fun durationTextLong(left: Long): String {
        if (left <= 0) {
            return "0:00:00"
        }
        val seconds = left / 1000
        var hours = seconds / 3600
        val minutes = (seconds / 60) % 60
        val secs = seconds % 60
        if (hours > 999) {
            hours = 999
        }
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    }

    @JvmStatic
    fun parseFontList(fontSpec: String?): String? {
        val chosenFont: String?
        if (fontSpec.isNullOrEmpty()) {
            return fontSpec
        }
        val fontList = fontSpec.trim { it <= ' ' }
        val fontEntries: Array<String?>? = if (!fontList.isNullOrEmpty() && hasChar(44, fontList)) fontList.split(",")
                .dropLastWhile { it.isEmpty() }.toTypedArray() else null
        if (!fontList.isNullOrEmpty() && hasChar(44, fontList) && fontEntries != null && fontEntries.isNotEmpty()) {
            var fonts: String? = null
            var start = 0
            for (entry in fontEntries) {
                if (!entry.isNullOrEmpty()) {
                    val fontEntry = entry.trim { it <= ' ' }
                    val spaceIndex = if (!fontEntry.isNullOrEmpty()) fontEntry.lastIndexOf(' ') else 0
                    val weightStart = if (!fontEntry.isNullOrEmpty() && spaceIndex != -1) (spaceIndex + 1) else 0
                    if (!fontEntry.isNullOrEmpty() && spaceIndex != -1 && weightStart < fontEntry.length - 1) {
                        var weightText = fontEntry.let { s -> s.substring(weightStart, s.length - 1) }
                        if (!weightText.isNullOrEmpty()) {
                            var length = weightText.length
                            var index = 0
                            while (index < length && (weightText[index] < '0' || weightText[index] > '9')) {
                                index++
                            }
                            while (index < length) {
                                val last = length - 1
                                if (weightText[last] >= '0' && (length <= 0 || weightText[last] <= '9')) {
                                    break
                                }
                                length--
                            }
                            if (index > 0 || length < weightText.length) {
                                weightText = weightText.substring(index, length)
                            }
                        }
                        val weight = parseIntSafe(weightText)
                        if (weight > start) {
                            val fontName = fontEntry.substring(0, spaceIndex)
                            if (!fontName.isNullOrEmpty()) {
                                start = weight
                                fonts = fontName
                            }
                        }
                    }
                }
            }
            if (fonts.isNullOrEmpty()) {
                fonts = fontEntries[fontEntries.size - 1]
                if (fonts.isNullOrEmpty()) {
                    return fontList
                }
            }
            chosenFont = fonts.trim { it <= ' ' }
            if (!chosenFont.isNullOrEmpty() && (!URLUtil.isNetworkUrl(fontList) || URLUtil.isNetworkUrl(
                    chosenFont
                ))
            ) {
                return chosenFont
            }
        }
        return fontList
    }

    @JvmStatic
    fun zeroPadFormat(index: Int): String? {
        if (index < 2) {
            return null
        }
        return "%0${index}d"
    }

    @JvmStatic
    fun zeroPadded(index: Int, digits: Int): String {
        if (digits < 2) {
            return index.toString()
        }
        return String.format(Locale.US, StringBuilder("%0").append(digits).append("d").toString(), index)
    }

    @JvmStatic
    fun signOf(size: Int): Int {
        var size = size
        var index = 0
        if (size < 0) {
            size = -size
        }
        while (size != 0) {
            size /= 10
            index++
        }
        return index
    }

    @JvmStatic
    fun formatDate(time: Long, formatter: String?, pattern: String?): String? {
        val format = formatter ?: datePattern(pattern) ?: return null
        try {
            return DateFormat.format(format, time).toString()
        } catch (_: Exception) {
            return SimpleDateFormat(format, MainApp.currentLocale()).format(Date(time))
        }
    }

    @JvmStatic
    fun stripPunctuation(text: String?, pattern: Pattern?): String? {
        var text = text
        var pattern = pattern
        val edgeChar: String?
        if (text.isNullOrEmpty()) {
            return null
        }
        if (pattern == null) {
            pattern = PUNCT
        }
        text = pattern.matcher(text).replaceAll("")
        if (text.isNullOrEmpty()) {
            return null
        }
        if (!text.isNullOrEmpty()) {
            val length = text.length
            var index = 0
            while (index < length && text[index] <= ' ') {
                index++
            }
            if (index > 0 || length < text.length) {
                text = text.substring(index, length)
            }
        }
        if (text.isNullOrEmpty()) {
            return null
        }
        if (!text.startsWith("˝")) {
            edgeChar = text.substring(0, 1)
        } else {
            if (text.length == 1) {
                return null
            }
            edgeChar = text.substring(1, 2)
        }
        if (edgeChar.isNullOrEmpty()) {
            return null
        }
        return edgeChar.uppercase()
    }

    @JvmStatic
    fun parseFloatSafe(text: String?): kotlin.Float {
        if (text.isNullOrEmpty()) {
            return 0.0f
        }
        try {
            return text.toFloat()
        } catch (_: Exception) {
            return 0.0f
        }
    }
}
