package com.example.playmark

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import kotlinx.serialization.json.*

data class VideoMarker(val title: String, val millis: Long)

// NewPipe sometimes omits automatic chapters that the desktop player displays.
private const val CHAPTER_FIELDS = "playerOverlays/playerOverlayRenderer/" +
    "decoratedPlayerBarRenderer/decoratedPlayerBarRenderer/playerBar/" +
    "multiMarkersPlayerBarRenderer/markersMap(key,value/chapters/chapterRenderer(title,timeRangeStartMillis))"

internal fun fetchApiMarkers(videoId: String): List<VideoMarker> {
    makeSureNewPipeIsReady()
    val version = try {
        YoutubeParsingHelper.getClientVersion()
    } catch (_: ExtractionException) {
        return emptyList()
    } catch (_: IOException) {
        return emptyList()
    }
    val body = buildJsonObject {
        put("videoId", videoId)
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB")
                put("clientVersion", version)
                put("hl", "en")
                put("gl", "US")
            }
        }
    }
    val fields = URLEncoder.encode(CHAPTER_FIELDS, "UTF-8")
    val url = "https://www.youtube.com/youtubei/v1/next?prettyPrint=false&fields=$fields"
    return requestMarkers { fetchMarkerData(url, body) }
}

internal fun requestMarkers(request: () -> String): List<VideoMarker> {
    repeat(5) {
        val markers = parseMarkerData(request())
        if (markers != null) return markers
    }
    return emptyList()
}

private fun fetchMarkerData(url: String, body: JsonObject): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36")
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        connection.outputStream.use { it.write(body.toString().toByteArray()) }
        connection.inputStream.bufferedReader().use { it.readText() }
    } catch (_: IOException) {
        ""
    } finally {
        connection.disconnect()
    }
}

// Only an empty player bar signals a retry. YouTube sometimes omits automatic chapters.
internal fun parseMarkerData(data: String): List<VideoMarker>? {
    if (data.isBlank()) return emptyList()
    val root = try {
        Json.parseToJsonElement(data)
    } catch (_: IllegalArgumentException) {
        return emptyList()
    }
    fun JsonElement?.field(name: String) = (this as? JsonObject)?.get(name)
    val bar = root.field("playerOverlays").field("playerOverlayRenderer")
        .field("decoratedPlayerBarRenderer").field("decoratedPlayerBarRenderer")
        .field("playerBar").field("multiMarkersPlayerBarRenderer")
        as? JsonObject ?: return emptyList()
    if (bar.isEmpty()) return null
    val map = bar["markersMap"] as? JsonArray ?: return emptyList()
    for (key in listOf("DESCRIPTION_CHAPTERS", "AUTO_CHAPTERS")) {
        val group = map.find { it.field("key") == JsonPrimitive(key) }
        val chapters = group.field("value").field("chapters") as? JsonArray ?: continue
        val markers = chapters.mapNotNull {
            val chapter = it.field("chapterRenderer")
            val title = (chapter.field("title").field("simpleText") as? JsonPrimitive)?.contentOrNull
            val start = (chapter.field("timeRangeStartMillis") as? JsonPrimitive)?.longOrNull
            if (title.isNullOrBlank() || start == null) null else VideoMarker(title.trim(), start)
        }
        if (markers.isNotEmpty()) return markers
    }
    return emptyList()
}

// Assign sentences to the current YouTube chapter, keeping exact playback times.
internal fun youtubeChapters(markers: List<VideoMarker>, sentences: List<Sentence>): List<Chapter>? {
    if (markers.isEmpty()) return null
    val sorted = markers.sortedBy { it.millis }
    val boundaries = linkedMapOf(0 to sorted.first())
    var next = 1
    for ((index, sentence) in sentences.withIndex()) {
        if (next == sorted.size) break
        val time = sentence.start
        val millis = timeToSeconds(time) * 1000L + time.substringAfter('.').toInt()
        while (next < sorted.size && sorted[next].millis <= millis) {
            boundaries[index] = sorted[next++]
        }
    }
    val starts = boundaries.map { (index, marker) -> ChapterStart(marker.title.trim(), index) }
    return cutIntoChapters(starts, sentences).map { chapter ->
        val millis = boundaries.getValue(chapter.start).millis
        chapter.copy(startTime = formatTime(millis), youtubeStartMillis = millis)
    }
}
