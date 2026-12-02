package ch.opumlabs.opumbrowser.main

object InitialSearch {
    val initials: CharArray = charArrayOf(
        '\u3131',
        '\u3132',
        '\u3134',
        '\u3137',
        '\u3138',
        '\u3139',
        '\u3141',
        '\u3142',
        '\u3143',
        '\u3145',
        '\u3146',
        '\u3147',
        '\u3148',
        '\u3149',
        '\u314a',
        '\u314b',
        '\u314c',
        '\u314d',
        '\u314e'
    )

    /**
     * Finds `str3` in `str2`, where a Hangul initial consonant in `str3` also matches
     * any syllable starting with it. Returns the matched part of `str` (same indices), or null.
     */
    @JvmStatic
    fun initialMatch(title: String?, lowerTitle: String?, query: String?): String? {
        if (title == null || lowerTitle == null || query == null) {
            return null
        }
        val length = query.length
        val spare = lowerTitle.length - length
        if (spare < 0) {
            return null
        }
        var sb: StringBuilder? = null
        for (i in 0..spare) {
            var index = 0
            while (index < length) {
                val titlePos = index + i
                val cCharAt = lowerTitle[titlePos]
                val queryChar = query[index]
                val match: Boolean
                var isInitial = false
                if (44032 <= cCharAt.code && cCharAt.code <= 55203) {
                    for (j in 0..18) {
                        if (initials[j] == queryChar) {
                            isInitial = true
                            break
                        }
                    }
                }
                if (isInitial) {
                    val initialIndex = (cCharAt.code - 44032) / 588
                    match = (if (initialIndex < 0 || initialIndex >= 19) '\u0000' else initials[initialIndex]) == queryChar
                } else {
                    match = cCharAt == queryChar
                }
                if (!match) {
                    sb = null
                    break
                }
                if (sb == null) {
                    sb = StringBuilder()
                }
                sb.append(title[titlePos])
                index++
            }
            if (index == length) {
                return if (sb != null) sb.toString() else null
            }
        }
        return null
    }
}
