package com.example.playmark

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MetricsTest {
    @Test fun keepsNumbersAsNumbersAndLeavesOutWhatIsUnknown() {
        val phone = Phone("1.0", "Phone", "15", "arm64-v8a", 8)
        val event = eventPackage("id", "run_finished", "time", "user", phone,
            mapOf("total_seconds" to 42L, "source" to "share", "video_minutes" to null))
        val details = event.getValue("details").jsonObject

        assertEquals(42, details.getValue("total_seconds").jsonPrimitive.int)
        assertEquals("share", details.getValue("source").jsonPrimitive.content)
        assertFalse("video_minutes" in details)
    }

    @Test fun roundsMemoryUpToWholeGigabytes() {
        assertEquals(8, memoryGb(7_600_000_000))
        assertEquals(8, memoryGb(8L shl 30))
    }
}
