package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ThumbnailsTest {
    @Test
    fun `the picture of a video is at a fixed YouTube address`() {
        assertEquals("https://i.ytimg.com/vi/LZlkYPlS5s0/mqdefault.jpg", thumbnailUrl("LZlkYPlS5s0"))
    }

    @Test
    fun `the file of a picture is named after the video`() {
        assertEquals("LZlkYPlS5s0.jpg", thumbnailFileName("LZlkYPlS5s0"))
    }

    @Test
    fun `an id that could build another path is refused`() {
        assertThrows(IllegalArgumentException::class.java) { thumbnailFileName("../../etc/pas") }
        assertThrows(IllegalArgumentException::class.java) { thumbnailFileName("short") }
        assertThrows(IllegalArgumentException::class.java) { thumbnailFileName("LZlkYPlS5s0/x") }
    }
}
