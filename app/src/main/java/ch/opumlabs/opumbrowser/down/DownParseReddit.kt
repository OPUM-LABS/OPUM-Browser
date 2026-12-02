package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item

object DownParseReddit {
    @JvmStatic
    fun parseRedditItem(url: String?): M3u8Item? {
        val urlText = UrlExtract.urlFromText(url)
        val parts = urlText?.split("<,>".toRegex())?.dropLastWhile { it.isEmpty() }
        if (parts == null || parts.size != 2) return null
        val src = parts[0]
        val audioPart = parts[1]
        val audioUrl = if ("isNull" == audioPart) null else audioPart
        val m3u8Item = M3u8Item()
        m3u8Item.src = src
        m3u8Item.audioUrl = audioUrl
        return m3u8Item
    }

    @JvmStatic
    fun redditSegments(src: String?): ArrayList<String?>? {
        if (src.isNullOrEmpty()) {
            return null
        }
        val srcs: ArrayList<String?> = ArrayList()
        srcs.add(src)
        return srcs
    }
}
