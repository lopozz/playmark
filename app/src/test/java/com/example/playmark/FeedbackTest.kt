package com.example.playmark

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedbackTest {
    @Test fun carriesTheTrimmedMessage() {
        val json = Json.parseToJsonElement(feedbackPackage("id", "  Nice app\n", " ", "1.0", "Phone")).jsonObject

        assertEquals("Nice app", json.getValue("message").jsonPrimitive.content)
        assertEquals("", json.getValue("email").jsonPrimitive.content)
    }
}
