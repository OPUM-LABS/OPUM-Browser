package ch.opumlabs.opumbrowser.script

import java.util.Locale

object CriterionMatcher {
    @JvmStatic
    fun matches(criterion: String?, text: String?): Boolean {
        if (criterion.isNullOrEmpty() || text.isNullOrEmpty()) {
            return true
        }
        val locale = Locale.US
        val lowerCase = criterion.lowercase(locale)
        val lowerText = text.lowercase(locale)
        if (lowerCase.length < 2 || !lowerCase.startsWith("/") || !lowerCase.endsWith("/")) {
            return globMatch(lowerCase, 0, 0, lowerText)
        }
        var pattern: String? = null
        if (criterion.length >= 3) {
            // the pattern as written: lower-casing would turn `\D`, `\W`, `\S`, `\B` into their opposites
            val regexBody = criterion.substring(1, criterion.length - 1)
            if (regexBody.isNotEmpty()) {
                val sb = StringBuilder()
                if (!regexBody.startsWith("^")) {
                    sb.append("^.*")
                }
                sb.append(regexBody)
                if (!regexBody.endsWith("$")) {
                    sb.append(".*$")
                }
                pattern = sb.toString()
            }
        }
        if (pattern.isNullOrEmpty()) {
            return false
        }
        // a broken pattern matches nothing, and the page's other scripts still run
        val regex = try { Regex(pattern, RegexOption.IGNORE_CASE) } catch (_: Exception) { return false }
        return regex.matches(text)
    }

    /**
     * Glob match of pattern from index p against text from index t: '*' matches any run (a trailing '*' matches
     * the rest), '\\' escapes the next character; a successful '*' match returns true at once.
     */
    @JvmStatic
    fun globMatch(pattern: String, patternIndex: Int, textIndex: Int, lowerCase: String): Boolean {
        var patternIndex = patternIndex
        var textIndex = textIndex
        val plen = pattern.length
        val tlen = lowerCase.length
        while (patternIndex != plen) {
            var c = pattern[patternIndex]
            if (c == '*') {
                val next = patternIndex + 1
                if (next >= plen) {
                    return true
                }
                while (!globMatch(pattern, next, textIndex, lowerCase)) {
                    if (textIndex == tlen) {
                        return false
                    }
                    textIndex++
                }
                return true
            }
            if (textIndex == tlen) {
                return false
            }
            if (c == '\\') {
                patternIndex++
                if (patternIndex >= plen) {
                    return false
                }
                c = pattern[patternIndex]
            }
            if (c != lowerCase[textIndex]) {
                return false
            }
            patternIndex++
            textIndex++
        }
        return textIndex == tlen
    }
}
