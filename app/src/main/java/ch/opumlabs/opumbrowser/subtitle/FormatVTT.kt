package ch.opumlabs.opumbrowser.subtitle

import ch.opumlabs.opumbrowser.main.AppLog
import java.io.BufferedReader
import java.io.InputStream

/** WebVTT: a `WEBVTT` header, then blocks of an optional cue identifier, `start --> end [settings]` and text lines. */
internal object FormatVTT {
    @JvmStatic
    fun parse(input: InputStream, charset: String, listener: Subtitle.SubtitleListener): CueLists? {
        val reader = Subtitle.open(input, charset) ?: return null
        val result = Subtitle.newResult()
        val starts = HashSet<Int>()
        try {
            var header = true
            var line = reader.readLine()?.replace("﻿", "")
            while (line != null && !listener.isCancelled()) {
                var lineText = line.trim()
                if (lineText.isNotEmpty()) {
                    if (header) {
                        if (lineText.contains("WEBVTT")) header = false
                        // The original skips the line after the one checked here as well.
                        line = reader.readLine()
                    } else {
                        // a cue may start with an identifier line (a number or any name) before its timing line
                        if (!lineText.contains("-->")) lineText = reader.restTrimmed()
                        val caption = timing(lineText)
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
                }
                line = reader.readLine()
            }
        } catch (e: Exception) {
            AppLog.skipped("FormatVTT.parse", e)
        }
        Subtitle.close(reader)
        return result
    }

    /** Next line, trimmed; at the end of the file an empty line, so the last cue is kept without a closing empty line. */
    internal fun BufferedReader.restTrimmed(): String = readLine()?.trim().orEmpty()

    /**
     * A timing line `start --> end [settings]`, or null. Split at the arrow, not by fixed widths: cue settings may
     * follow the end time and times may leave out the hours.
     */
    internal fun timing(line: String): Caption? {
        val arrow = line.indexOf("-->")
        if (arrow < 0) return null
        val start = time(line.substring(0, arrow).trim()) ?: return null
        val end = time(line.substring(arrow + 3).trim().split(' ', '\t').first()) ?: return null
        return Caption(start, end)
    }

    /** `hh:mm:ss.ttt` or `mm:ss.ttt` (the hours may have more digits), or null. */
    internal fun time(text: String): Time? {
        val dot = text.lastIndexOf('.')
        if (dot <= 0 || dot + 1 >= text.length) return null
        val ms = text.substring(dot + 1).toIntOrNull() ?: return null
        val p = text.substring(0, dot).split(':').map { it.toIntOrNull() ?: return null }
        return when (p.size) {
            3 -> Time(p[0] * 3600000 + p[1] * 60000 + p[2] * 1000 + ms)
            2 -> Time(p[0] * 60000 + p[1] * 1000 + ms)
            else -> null
        }
    }
}
