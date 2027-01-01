package com.example.playmark

import kotlinx.serialization.json.*
import org.junit.Assert.assertEquals
import org.junit.Test

class UploadPackageTest {
    @Test fun carriesEveryChapterEvenWithoutIdeas() {
        val sentences = listOf(Sentence("Hi.", "00:00:00.000", "00:00:01.000"), Sentence("Buy.", "00:00:01.000", "00:00:02.000"))
        val chapters = cutIntoChapters(listOf(ChapterStart("Talk", 0), ChapterStart("Ad", 1)), sentences)
        val result = IdeasResult(sentences, "m", listOf(
            ChapterIdeas(chapters[0], listOf(Idea("T", "D")), "m"), ChapterIdeas(chapters[1], emptyList(), "m"),
        ))
        val json = Json.parseToJsonElement(uploadPackage(
            "run", "user", "ffr7wcQh8os", "A talk", "en", "youtube", PromptTemplates("cp", "ip"), result, 0,
        )).jsonObject

        assertEquals("m", json.getValue("chapters").jsonArray[0].jsonObject.getValue("model").jsonPrimitive.content)
        // YouTube wrote the chapters, not a model.
        assertEquals("", json.getValue("chapters_model").jsonPrimitive.content)
        assertEquals("A talk", json.getValue("title").jsonPrimitive.content)
        // With YouTube's chapters no chapters prompt was used.
        assertEquals("", json.getValue("chapters_prompt").jsonPrimitive.content)
        assertEquals("1970-01-01T00:00:00Z", json.getValue("date").jsonPrimitive.content)
        val sent = json.getValue("chapters").jsonArray
        assertEquals(1, sent[1].jsonObject.getValue("end").jsonPrimitive.int)
        assertEquals(0, sent[1].jsonObject.getValue("ideas").jsonArray.size)
    }
}
