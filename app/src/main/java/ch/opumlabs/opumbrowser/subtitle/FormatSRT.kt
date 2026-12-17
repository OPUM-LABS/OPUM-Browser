package ch.opumlabs.opumbrowser.subtitle

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.subtitle.FormatVTT.restTrimmed
import java.io.InputStream

/** SubRip SRT: numbered blocks of `start --> end` and text lines. */
internal object FormatSRT {
    @JvmStatic
    fun parse(input: InputStream, charset: String, listener: Subtitle.SubtitleListener): CueLists? {
        val reader = Subtitle.open(input, charset) ?: return null
        val result = Subtitle.newResult()
        val starts = HashSet<Int>()
        try {
            var line = reader.readLine()?.replace("\uFEFF", "")
            while (line != null && !listener.isCancelled()) {
                var lineText = line.trim()
                if (lineText.isNotEmpty()) {
                    // any number (files skip or repeat numbers), then the timing line; a missing number is tolerated
                    if (lineText.toIntOrNull() != null) lineText = reader.restTrimmed()
                    val caption = FormatVTT.timing(lineText.replace(',', '.'))
                    if (caption != null) {
                        lineText = reader.restTrimmed()
                        val body = StringBuilder()
                        while (lineText.isNotEmpty()) {
                            if (body.isNotEmpty()) body.append("<br />")
                            body.append(lineText)
                            lineText = reader.restTrimmed()
                        }
                        caption.text = body.toString()
                        Subtitle.uniqueStart(caption, starts)
                        Subtitle.addCue(caption, result)
                    }
                    while (lineText.isNotEmpty()) lineText = reader.restTrimmed()
                }
                line = reader.readLine()
            }
        } catch (e: Exception) {
            AppLog.skipped("FormatSRT.parse", e)
        }
        Subtitle.close(reader)
        return result
    }
}
