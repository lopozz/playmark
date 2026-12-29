package com.example.playmark

import java.net.URI
import java.net.URISyntaxException

// Reads YouTube links and builds the links that go into the notes.
// This follows section 12 of docs/ANDROID_APP_GUIDE.md: the video URL must be the canonical
// "https://www.youtube.com/watch?v=VIDEO_ID", so that adding "&t=" is valid. A shared link can
// be in many forms and can carry other parameters (an old "t=", a playlist, ...), which we drop.

// A video id is 11 characters: letters, digits, "-" and "_".
private const val VIDEO_ID_LENGTH = 11

/**
 * Finds the video id in a shared text, or returns null if there is none.
 * The text can be just a link, or a sentence that contains a link (the share sheet of the
 * YouTube app can send the title and the link together). The first link in it is used.
 */
fun extractVideoId(sharedText: String): String? {
    val link = firstLink(sharedText) ?: return null
    val uri = try {
        URI(link)
    } catch (error: URISyntaxException) {
        return null
    }

    val host = uri.host?.lowercase() ?: return null
    val pathParts = (uri.path ?: "").split("/").filter { it.isNotEmpty() }

    val candidate = when {
        // https://youtu.be/VIDEO_ID
        host == "youtu.be" -> pathParts.firstOrNull()
        host == "youtube.com" || host.endsWith(".youtube.com") -> when (pathParts.firstOrNull()) {
            // https://www.youtube.com/watch?v=VIDEO_ID
            "watch" -> queryValue(uri.rawQuery, "v")
            // https://www.youtube.com/shorts/VIDEO_ID, /embed/..., /live/..., /v/...
            "shorts", "embed", "live", "v" -> pathParts.getOrNull(1)
            else -> null
        }
        else -> null
    }
    return candidate?.takeIf { isVideoId(it) }
}

/** The canonical link of a video: this is the only form used in the notes. */
fun canonicalVideoUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

/** A link that opens the video at the given second. */
fun videoLinkAt(videoId: String, seconds: Int): String = canonicalVideoUrl(videoId) + "&t=${seconds}s"

/**
 * Converts "HH:MM:SS.mmm" to whole seconds, cutting the milliseconds off (23.9 s becomes 23):
 * links use whole seconds only.
 */
fun timeToSeconds(time: String): Int {
    val parts = time.substringBefore('.').split(":")
    require(parts.size == 3 && parts.all { it.toIntOrNull() != null }) { "Not a time like HH:MM:SS.mmm: $time" }
    val (hours, minutes, seconds) = parts.map { it.toInt() }
    return hours * 3600 + minutes * 60 + seconds
}

private fun isVideoId(text: String): Boolean {
    return text.length == VIDEO_ID_LENGTH && text.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }
}

/** The first "http://" or "https://" link inside a text. */
private fun firstLink(text: String): String? {
    return Regex("""https?://\S+""", RegexOption.IGNORE_CASE).find(text)?.value
}

/** The value of one parameter of a query like "v=abc&t=10", or null if it is not there. */
private fun queryValue(rawQuery: String?, name: String): String? {
    if (rawQuery == null) return null
    for (parameter in rawQuery.split("&")) {
        if (parameter.substringBefore("=") == name) {
            return parameter.substringAfter("=", "")
        }
    }
    return null
}
