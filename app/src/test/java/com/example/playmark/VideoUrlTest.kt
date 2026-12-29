package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class VideoUrlTest {

    private val id = "ffr7wcQh8os"

    @Test
    fun findsTheIdInTheCommonFormsOfALink() {
        val links = listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://www.youtube.com/watch?v=$id&t=120s&list=PL123",
            "https://www.youtube.com/watch?list=PL123&v=$id",
            "https://youtu.be/$id",
            "https://youtu.be/$id?si=abc&t=30",
            "https://m.youtube.com/watch?v=$id",
            "https://music.youtube.com/watch?v=$id",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube.com/live/$id?feature=share",
            "HTTPS://WWW.YOUTUBE.COM/watch?v=$id",
        )

        for (link in links) {
            assertEquals("for $link", id, extractVideoId(link))
        }
    }

    @Test
    fun findsTheLinkInsideASharedText() {
        val shared = "Imagine You Liked Yourself - Naval Ravikant https://youtu.be/$id"

        assertEquals(id, extractVideoId(shared))
    }

    @Test
    fun idsMayContainDashesAndUnderscores() {
        assertEquals("ab-_CD12345", extractVideoId("https://youtu.be/ab-_CD12345"))
    }

    @Test
    fun givesNothingWhenThereIsNoVideoId() {
        val notVideos = listOf(
            "hello",
            "",
            "https://example.com/watch?v=$id",
            "https://notyoutube.com/watch?v=$id",
            "https://evil.com/?u=youtube.com",
            "https://www.youtube.com/",
            "https://www.youtube.com/watch",
            "https://www.youtube.com/watch?v=short",
            "https://www.youtube.com/watch?v=${id}X",
            "https://www.youtube.com/watch?v=",
            "https://youtu.be/",
            "https://www.youtube.com/@somechannel",
        )

        for (text in notVideos) {
            assertNull("for '$text'", extractVideoId(text))
        }
    }

    @Test
    fun theCanonicalLinkHasNoOtherParameters() {
        assertEquals("https://www.youtube.com/watch?v=$id", canonicalVideoUrl(id))
    }

    @Test
    fun aLinkAtASecondOpensTheVideoThere() {
        assertEquals("https://www.youtube.com/watch?v=$id&t=384s", videoLinkAt(id, 384))
    }

    @Test
    fun timesBecomeWholeSecondsWithTheMillisecondsCutOff() {
        assertEquals(384, timeToSeconds("00:06:24.100"))
        assertEquals(0, timeToSeconds("00:00:00.999"))
        assertEquals(23, timeToSeconds("00:00:23.900"))
        assertEquals(3723, timeToSeconds("01:02:03.004"))
    }

    @Test
    fun aTextThatIsNotATimeIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { timeToSeconds("abc") }
        assertThrows(IllegalArgumentException::class.java) { timeToSeconds("12:30") }
    }
}
