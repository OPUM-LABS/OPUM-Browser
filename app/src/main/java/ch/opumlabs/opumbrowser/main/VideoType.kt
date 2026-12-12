package ch.opumlabs.opumbrowser.main

/**
 * Which addresses the video player ([ch.opumlabs.opumbrowser.ui.viewer.VideoPlayerActivity]) opens instead of the
 * preview window: every known video or stream. Android's own player, which the preview window uses, can't read all
 * streams (HLS made of MP4 parts stayed black, 2026-12-12). Pictures, audio, page-only (blob) media and
 * unknown types keep the preview window.
 */
object VideoType {
    /** A type that says what the content is, unlike "text/html" of a "video.html" address. */
    fun isMedia(mime: String?): Boolean =
        mime != null && (mime.startsWith("video") || mime.startsWith("audio") || mime.startsWith("image"))

    /** [mime]: the type the opener knows, if any; the address decides when it is missing or says nothing. */
    @JvmStatic
    fun opensInPlayer(url: String?, mime: String?): Boolean = opensInPlayer(url, mime, typeOfAddress(url))

    /** The type by the ending of [address], null when it is none of video, audio or picture. */
    fun typeOfAddress(address: String?): String? =
        FileNames.mimeForExt(FileNames.fileExtOf(UrlExtract.firstUrlIn(address), false))?.takeIf { isMedia(it) }

    internal fun opensInPlayer(url: String?, mime: String?, addressType: String?): Boolean {
        if (url.isNullOrEmpty() || url.startsWith("blob:") || mime == "blob:") return false
        if (UrlUtil.isFakeStream(url)) return true
        val known = mime?.lowercase()
        if (known != null) {
            if (known.contains("mpegurl") || known.contains("dash+xml")) return true
            if (isMedia(known)) return known.startsWith("video")
        }
        if (addressType != null) return addressType.startsWith("video")
        val path = url.substringBefore('#').substringBefore('?').lowercase()
        return path.endsWith(".m3u8") || path.endsWith(".mpd")
    }
}
