package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import java.net.HttpURLConnection
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

object DownParseVimeo {
    @JvmStatic
    fun trimPath(depth: Int, base: String?): String? {
        var slashIndex: Int = 0
        if (depth == 0) {
            return base
        }
        val length = if (base != null) base.length else 0
        val lastSlash = if (base != null && length != 0) ((base.lastIndexOf('/')
                .also { slashIndex = it }) - 1) else 0
        if (base != null && length != 0 && lastSlash > 0 && lastSlash < length) {
            for (level in 0..<depth) {
                slashIndex = base.lastIndexOf('/', slashIndex - 1)
                val index = slashIndex - 1
                if (index <= 0 || index >= length) {
                    return null
                }
            }
            val index = slashIndex + 1
            if (index > 0 && index < length) {
                return base.substring(0, index)
            }
        }
        return null
    }

    @JvmStatic
    fun vimeoItem(context: Context?, url: String?, referer: String?): M3u8Item? {
        val itemText = UrlExtract.urlFromText(url)
        var suffix: String? = null
        val parts: Array<String?>? = if (!itemText.isNullOrEmpty()) itemText.split("<,>".toRegex())
                .dropLastWhile { it.isEmpty() }.toTypedArray() else null
        val downUrl: String? = if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3) parts[0] else null
        val pathPart: String? = if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3 && downUrl != null) parts[1] else null
        val src: String? = if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3 && downUrl != null && pathPart != null) parts[2] else null
        val jsonObject: JsonObject? = if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3 && downUrl != null && pathPart != null && src != null) loadConfig(
                context,
                downUrl,
                referer
            ) else null
        val levels = if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3 && downUrl != null && pathPart != null && src != null && jsonObject != null) heightOf(pathPart) else 0
        if (!itemText.isNullOrEmpty() && parts != null && parts.size == 3 && downUrl != null && pathPart != null && src != null && jsonObject != null && levels != 0) {
            var baseUrl = trimPath(levels, downUrl)
            if (!baseUrl.isNullOrEmpty()) {
                if (levels == 0) {
                    suffix = pathPart
                } else {
                    val length = pathPart.length
                    val index = if (length != 0) (levels * 3) else 0
                    if (length != 0 && index < length) {
                        suffix = pathPart.substring(index)
                    }
                }
                if (!suffix.isNullOrEmpty()) {
                    baseUrl = "$baseUrl$suffix"
                }
                val m3u8Item = M3u8Item()
                m3u8Item.vimeoJson = jsonObject
                m3u8Item.base = baseUrl
                m3u8Item.src = src
                return m3u8Item
            }
        }
        return null
    }

    @JvmStatic
    fun loadConfig(context: Context?, downUrl: String?, referer: String?): JsonObject? {
        var httpURLConnection: HttpURLConnection?
        var configText: String?
        val configUrl = UrlExtract.urlFromText(downUrl)
        if (!configUrl.isNullOrEmpty()) {
            try {
                httpURLConnection = StreamUtil.openHttpConnection(0, 0, context, configUrl, referer, true)
                if (httpURLConnection != null) {
                    try {
                        configText = FileNames.readTextFile(
                            context,
                            httpURLConnection.inputStream,
                            "gzip" == httpURLConnection.contentEncoding
                        )
                    } catch (_: Exception) {
                        configText = null
                    } catch (_: OutOfMemoryError) {
                        AppIntents.restartLater(context)
                        configText = null
                    }
                    httpURLConnection.disconnect()
                    if (!configText.isNullOrEmpty()) {
                        try {
                            return JsonParser.parseString(configText).asJsonObject
                        } catch (e: Exception) {
                            AppLog.skipped("DownParseVimeo.loadConfig", e)
                        } catch (_: OutOfMemoryError) {
                            AppIntents.restartLater(context)
                        }
                    }
                }
            } catch (_: Exception) {
                httpURLConnection = null
            } catch (_: OutOfMemoryError) {
                httpURLConnection = null
            }
        }
        return null
    }

    @JvmStatic
    fun vimeoSegments(jsonObject: JsonObject?, base: String?, src: String?, audio: Boolean): ArrayList<String?>? {
        var baseUrl: String?
        if (jsonObject != null && !base.isNullOrEmpty() && (audio || !src.isNullOrEmpty())) {
            try {
                val clipId = jsonObject["clip_id"]
                if (clipId != null && !clipId.asString.isNullOrEmpty()) {
                    val jsonArray = jsonObject[if (audio) "audio" else "video"] as JsonArray?
                    val size = if (jsonArray != null) jsonArray.size() else 0
                    if (jsonArray != null && size != 0) {
                        val initSegments: ArrayList<String?> = ArrayList()
                        for (index in 0..<size) {
                            try {
                                val stream = jsonArray[index] as JsonObject?
                                val jsonElement: JsonElement? = if (stream != null) stream["id"] else null
                                if (stream != null && jsonElement != null) {
                                    val entrySrc = jsonElement.asString
                                    if (!entrySrc.isNullOrEmpty() && (audio || entrySrc == src)) {
                                        val streamBase = stream["base_url"]
                                        if (streamBase == null) {
                                            if (!audio) {
                                                break
                                            }
                                        } else {
                                            var basePath = streamBase.asString
                                            if (basePath.isNullOrEmpty()) {
                                                if (!audio) {
                                                    break
                                                }
                                            } else {
                                                val height = heightOf(basePath)
                                                if (height != 0) {
                                                    baseUrl = trimPath(height, base)
                                                    if (baseUrl.isNullOrEmpty()) {
                                                        if (!audio) {
                                                            break
                                                        }
                                                    } else {
                                                        if (height != 0) {
                                                            basePath = if (basePath.isEmpty() || height * 3 >= basePath.length) null else basePath.substring(height * 3)
                                                        }
                                                        if (basePath.isNullOrEmpty()) {
                                                            if (!audio) {
                                                                break
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    baseUrl = base
                                                }
                                                val initSegmentJson = stream["init_segment"]
                                                if (initSegmentJson == null) {
                                                    if (!audio) {
                                                        break
                                                    }
                                                } else {
                                                    val initSegment = initSegmentJson.asString
                                                    if (initSegment.isNullOrEmpty()) {
                                                        if (!audio) {
                                                            break
                                                        }
                                                    } else {
                                                        val segments =
                                                            stream["segments"] as JsonArray?
                                                        if (segments == null) {
                                                            if (!audio) {
                                                                break
                                                            }
                                                        } else {
                                                            val segmentCount = segments.size()
                                                            if (segmentCount != 0) {
                                                                initSegments.add(initSegment)
                                                                val indexSegment =
                                                                    stream["index_segment"]
                                                                if (indexSegment != null) {
                                                                    val segmentPath = indexSegment.asString
                                                                    if (!segmentPath.isNullOrEmpty()) {
                                                                        initSegments.add(baseUrl + basePath + segmentPath)
                                                                    }
                                                                }
                                                                for (part in 0..<segmentCount) {
                                                                    try {
                                                                        val segment =
                                                                            segments[part] as JsonObject?
                                                                        val segmentUrl: JsonElement? = if (segment != null) segment["url"] else null
                                                                        if (segment != null && segmentUrl != null) {
                                                                            val segmentPath =
                                                                                segmentUrl.asString
                                                                            if (!segmentPath.isNullOrEmpty()
                                                                            ) {
                                                                                initSegments.add(baseUrl + basePath + segmentPath)
                                                                            }
                                                                        }
                                                                    } catch (e: Exception) {
                                                                        AppLog.skipped("DownParseVimeo.vimeoSegments", e)
                                                                    }
                                                                }
                                                                break
                                                            }
                                                            if (!audio) {
                                                                break
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } catch (e: Exception) {
                                AppLog.skipped("DownParseVimeo.vimeoSegments", e)
                            }
                        }
                        return initSegments
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("DownParseVimeo.vimeoSegments", e)
            }
        }
        return null
    }

    @JvmStatic
    fun heightOf(path: String?): Int {
        var index = 0
        val length = if (path == null) 0 else path.length
        if (path == null || length == 0) {
            return 0
        }
        var pos = 0
        while (path.startsWith("../", index)) {
            index += 3
            pos++
            if (index >= length) {
                break
            }
        }
        return pos
    }
}
