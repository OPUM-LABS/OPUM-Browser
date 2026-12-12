package ch.opumlabs.opumbrowser.down

import java.net.URI

/** What one address of the media list turned out to be: a list of qualities, one stream, or a file. No Android in here. */
class StreamInfo(
    /** The qualities of a master playlist; empty for a single stream or a file. */
    val variants: List<Variant> = emptyList(),
    /** Separate sound tracks a master playlist names. */
    val audio: List<String> = emptyList(),
    val seconds: Double = 0.0,
    val live: Boolean = false,
    /** The files a single stream plays. */
    val files: Set<String> = emptySet(),
    val size: Long = 0,
    /** Guessed to be a playlist, but it is something else (a web page). */
    val nothing: Boolean = false,
) {
    class Variant(val url: String, val height: Int)

    val master: Boolean get() = variants.isNotEmpty()

    companion object {
        private val ATTR = Regex("([A-Z0-9-]+)=(\"[^\"]*\"|[^,]*)")

        /** Reads an HLS playlist; null when [text] is not one. Addresses in it are relative to [url]. */
        fun parse(text: String, url: String): StreamInfo? {
            val lines = text.lineSequence().map { it.trim().removePrefix("﻿") }.filter { it.isNotEmpty() }.toList()
            if (lines.firstOrNull()?.startsWith("#EXTM3U") != true) return null
            val variants = ArrayList<Variant>()
            val audio = ArrayList<String>()
            val files = LinkedHashSet<String>()
            var seconds = 0.0
            var ended = false
            var streamLine: String? = null
            for (line in lines) {
                when {
                    line.startsWith("#EXT-X-STREAM-INF") -> streamLine = line
                    line.startsWith("#EXT-X-MEDIA:") -> {
                        val attrs = attrs(line)
                        if (attrs["TYPE"] == "AUDIO") attrs["URI"]?.let { audio.add(resolve(url, it)) }
                    }
                    line.startsWith("#EXT-X-MAP") -> attrs(line)["URI"]?.let { files.add(resolve(url, it)) }
                    line.startsWith("#EXTINF:") -> seconds += line.substring(8).substringBefore(',').trim().toDoubleOrNull() ?: 0.0
                    line.startsWith("#EXT-X-ENDLIST") || line == "#EXT-X-PLAYLIST-TYPE:VOD" -> ended = true
                    line.startsWith("#") -> {}
                    streamLine != null -> {
                        variants.add(Variant(resolve(url, line), height(attrs(streamLine)["RESOLUTION"])))
                        streamLine = null
                    }
                    else -> files.add(resolve(url, line))
                }
            }
            if (variants.isEmpty() && files.isEmpty()) return null
            return StreamInfo(variants, audio, seconds, variants.isEmpty() && !ended, files)
        }

        private fun attrs(line: String): Map<String, String> =
            ATTR.findAll(line.substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }

        /** "1920x1080" and the portrait "1080x1920" are both 1080. */
        private fun height(resolution: String?): Int {
            val sides = resolution?.lowercase()?.split('x')?.mapNotNull { it.trim().toIntOrNull() } ?: return 0
            return if (sides.size == 2) minOf(sides[0], sides[1]) else 0
        }

        private fun resolve(base: String, address: String): String =
            try { URI(base).resolve(address).toString() } catch (_: Exception) { address }
    }
}

/** Orders the media list and finds out which entries are only parts of another one. No Android in here. */
object MediaArrange {
    /** An entry as the page named it; [audio] a sound file, [other] a subtitle (both stay below the videos, in their order). */
    class Entry(val url: String, val info: StreamInfo?, val audio: Boolean = false, val other: Boolean = false)

    /** [from]: the entry's place in the list given to [arrange]. [height] 0, [seconds] 0 and [size] 0: not known. */
    class Row(
        val from: Int, val allQualities: Boolean, val height: Int, val seconds: Int, val live: Boolean, val size: Long,
        /** Already in another row (one of its qualities, its sound, its files, the same once more), or no video at all. */
        val part: Boolean,
    )

    private val IN_NAME = Regex("(?:^|[^0-9])(2160|1440|1080|720|576|540|480|360|240|144)(?:p|(?=[^0-9a-z]|$))", RegexOption.IGNORE_CASE)

    /** A file's typical bytes a second, to place a file of known size among streams of known length. */
    private const val BYTES_PER_SECOND = 250_000

    /** The longest video first (what one came for), then sound and subtitles. [extra]: playlists read that are not entries. */
    fun arrange(entries: List<Entry>, extra: Map<String, StreamInfo> = emptyMap()): List<Row> {
        val known = HashMap<String, StreamInfo>()
        for ((url, info) in extra) known[key(url)] = info
        for (entry in entries) entry.info?.let { known[key(entry.url)] = it }

        val heights = HashMap<String, Int>()
        val inOther = HashSet<String>()
        for (info in known.values) {
            for (variant in info.variants) {
                inOther.add(key(variant.url))
                if (variant.height > 0) heights[key(variant.url)] = variant.height
            }
            info.audio.forEach { inOther.add(key(it)) }
            info.files.forEach { inOther.add(key(it)) }
        }

        val seen = HashSet<String>()
        val rows = entries.mapIndexed { index, entry ->
            val info = entry.info
            val own = key(entry.url)
            val streams = info?.variants?.mapNotNull { known[key(it.url)] }.orEmpty()
            val seconds = (if (info?.master == true) streams.maxOfOrNull { it.seconds } ?: 0.0 else info?.seconds ?: 0.0).toInt()
            val live = info?.live == true || (info?.master == true && streams.any { it.live })
            val all = (info?.variants?.map { it.height }?.distinct()?.size ?: 0) > 1 || (info?.variants?.size ?: 0) > 1
            val height = info?.variants?.maxOfOrNull { it.height }?.takeIf { it > 0 } ?: heights[own] ?: heightInName(entry.url)
            // the same address with another ticket behind the "?" counts as the same only when the content agrees too
            val same = if (info == null) entry.url else "$own ${info.variants.size} $seconds ${info.size}"
            val again = !seen.add(same)
            Row(index, all, if (entry.audio || entry.other) 0 else height, if (live) 0 else seconds, live, info?.size ?: 0, again || info?.nothing == true || (!entry.other && own in inOther))
        }
        val safe = if (rows.any { !it.part }) rows else rows.map { Row(it.from, it.allQualities, it.height, it.seconds, it.live, it.size, false) }
        return safe.sortedWith(
            compareBy<Row> { entries[it.from].let { entry -> if (entry.other) 2 else if (entry.audio) 1 else 0 } }
                .thenByDescending { if (entries[it.from].let { entry -> entry.other || entry.audio }) 0 else weight(it) }
                .thenByDescending { if (it.allQualities) 1 else 0 }
                .thenByDescending { it.height },
        )
    }

    /** The length in steps of ten seconds (the qualities of one video differ by a moment); unknown ones sit above short clips. */
    private fun weight(row: Row): Int = when {
        row.live -> Int.MAX_VALUE
        row.seconds > 0 -> row.seconds / 10
        row.size > 0 -> (row.size / BYTES_PER_SECOND / 10).coerceAtMost(Int.MAX_VALUE.toLong() - 1).toInt()
        else -> 3
    }

    /** Compares addresses without what changes by the visit (ticket behind "?"), where the path names a file. */
    private fun key(url: String): String {
        val plain = (if (url.startsWith("m3fake:")) url.substring(7) else url).substringBefore('#')
        val path = plain.substringBefore('?')
        val name = path.substringAfterLast('/')
        return if (name.contains('.') && !name.endsWith(".php", true)) path else plain
    }

    private fun heightInName(url: String): Int =
        IN_NAME.findAll(url.substringBefore('?').substringAfterLast('/')).lastOrNull()?.groupValues?.get(1)?.toIntOrNull() ?: 0
}
