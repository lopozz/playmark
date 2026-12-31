package com.example.playmark

import androidx.test.platform.app.InstrumentationRegistry
import android.database.sqlite.SQLiteDatabase
import android.content.Intent
import java.io.File
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ExampleStoreTest {
    @Test fun countsIndividualItemsAcrossRunsOfOneVideo() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "totals-test")
        dir.mkdirs()
        val store = ExampleStore(dir)
        fun save(run: String, index: Int?, output: String) {
            store.append(run, "video", "en", index, "prompt", "model", LlmSettings(), LlmReply(output, "stop", 1, 1))
        }
        try {
            val chapters = List(15) { """{"title":"Chapter $it","start":$it}""" }
            save("second", null, """{"chapters":[${chapters.joinToString()}]}""")
            for ((run, count) in listOf("first" to 50, "second" to 49)) {
                repeat(15) { index ->
                    val ideas = List(if (index < count % 15) 4 else 3) { """{"title":"Title","description":"Text"}""" }
                    save(run, index, """{"ideas":[${ideas.joinToString()}]}""")
                }
            }
            save("third", 0, """{"ideas":[]}""")
            val stats = store.stats()
            assertEquals(1L, stats.videos)
            assertEquals(99L, stats.ideas)
            assertEquals(15L, stats.chapters)
            assertTrue(stats.bytes >= File(dir, "examples.db").length())
            assertTrue(stats.bytes > 0)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun exportsBothSourcesForOneVideoAndMigratesLegacyRows() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.cacheDir, "migration-test").apply { mkdirs() }
        val store = ExampleStore(dir)
        try {
            SQLiteDatabase.openOrCreateDatabase(File(dir, "examples.db"), null).use { db ->
                db.execSQL("""CREATE TABLE examples (
                    id INTEGER PRIMARY KEY, run_id TEXT, video_id TEXT, language TEXT, task TEXT,
                    chapter_index INTEGER, input TEXT, output TEXT, model TEXT, temperature REAL,
                    reasoning_effort TEXT, input_tokens INTEGER, output_tokens INTEGER,
                    finish_reason TEXT, created_at_ms INTEGER)""")
                db.execSQL("""INSERT INTO examples (run_id, video_id, task, chapter_index, output)
                    VALUES ('old','vid','ideas',0,'unchanged'), ('first','vid','chapters',NULL,'raw'),
                    ('first','vid','ideas',0,'text')""")
            }
            val sentences = listOf(
                Sentence("A question.", "00:00:00.000", "00:00:01.000"),
                Sentence("An answer.", "00:00:02.000", "00:00:03.000"),
            )
            val chapters = youtubeChapters(listOf(VideoMarker("Intro", 0), VideoMarker("Answer", 1750)), sentences)!!
            store.appendYouTubeChapters("second", "vid", "en", sentences, chapters)
            store.append("second", "vid", "en", 0, "prompt", "model", LlmSettings(),
                LlmReply("ideas", "stop", 1, 1), "youtube")
            assertFalse(store.writeFailed)
            val stats = store.stats()
            assertEquals(1L, stats.videos)
            assertEquals(2L, stats.chapters)
            assertEquals(0L, stats.ideas) // The legacy fixture contains invalid model text.
            ZipFile(store.export(dir)).use { zip ->
                fun rows(task: String) = zip.getInputStream(zip.getEntry("$task.jsonl")).bufferedReader()
                    .useLines { lines -> lines.map { JSONObject(it) }.toList() }
                val ideas = rows("ideas")
                assertEquals(listOf("unknown", "gemini", "youtube"), ideas.map { it.getString("chapter_source") })
                assertEquals("unchanged", ideas.first().getString("output"))
                val sets = rows("chapters")
                assertEquals("raw", sets.first().getString("output"))
                assertEquals("gemini", sets.first().getString("chapter_source"))
                val yt = sets.last()
                assertEquals("youtube", yt.getString("chapter_source"))
                assertEquals(ideas.last().getString("run_id"), yt.getString("run_id"))
                assertEquals("[0] A question.\n[1] An answer.", yt.getString("input"))
                val chapter = JSONObject(yt.getString("output")).getJSONArray("chapters").getJSONObject(1)
                assertEquals("Answer", chapter.getString("title"))
                assertEquals(1, chapter.getInt("start"))
                assertFalse(chapter.has("start_ms"))
                val last = JSONArray(yt.getString("segments")).getJSONObject(1)
                assertEquals(1, last.getInt("start"))
                assertEquals(1, last.getInt("end"))
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun repeatedExamplesSurviveReopeningAndStaySeparateFromNotes() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "example-test")
        dir.mkdirs()
        val store = ExampleStore(dir)
        val note = File(dir, "note.md")
        note.writeText("keep")
        val raw = "  *Unedited*.\n✓ "
        val reply = LlmReply(raw, "stop", 10, 5)
        try {
            repeat(2) {
                store.append("run$it", "video", "it", 0, "same prompt", "model", LlmSettings(), reply)
            }
            store.append("run0", "video", "it", null, "chapters", "model", LlmSettings(), reply)
            assertFalse(store.writeFailed)
            val stats = ExampleStore(dir).stats()
            assertEquals(1L, stats.videos)
            assertEquals(0L, stats.ideas)
            assertEquals(0L, stats.chapters)
            SQLiteDatabase.openDatabase(File(dir, "examples.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("SELECT input, output, run_id FROM examples WHERE task='ideas' ORDER BY id", null).use {
                    repeat(2) { index ->
                        assertTrue(it.moveToNext())
                        assertEquals("same prompt", it.getString(0))
                        assertEquals(raw, it.getString(1))
                        assertEquals("run$index", it.getString(2))
                    }
                }
            }
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val archive = store.export(context.cacheDir)
            try {
                val share = datasetShareIntent(context, archive)
                assertEquals(Intent.ACTION_SEND, share.action)
                assertEquals("application/zip", share.type)
                assertTrue(share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                val uri = share.clipData!!.getItemAt(0).uri
                assertEquals("content", uri.scheme)
                assertArrayEquals(archive.readBytes(), context.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
                ZipFile(archive).use { zip ->
                    fun rows(task: String) = zip.getInputStream(zip.getEntry("$task.jsonl")).bufferedReader()
                        .useLines { lines -> lines.map { JSONObject(it) }.toList() }
                    val ideas = rows("ideas")
                    assertEquals(listOf("run0", "run1"), ideas.map { it.getString("run_id") })
                    assertTrue(ideas.all { it.getString("output") == raw && it.get("input_tokens") == 10 })
                    assertTrue(rows("chapters").single().isNull("chapter_index"))
                    val copy = File(dir, "snapshot.db")
                    zip.getInputStream(zip.getEntry("examples.db")).use { input ->
                        copy.outputStream().use { input.copyTo(it) }
                    }
                    SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                        db.rawQuery("SELECT count(*) FROM examples", null).use {
                            assertTrue(it.moveToFirst())
                            assertEquals(3, it.getInt(0))
                        }
                    }
                }
                assertEquals(stats.ideas, store.stats().ideas)
            } finally {
                archive.delete()
            }
            store.append("run2", "another-video", "it", null, "chapters", "model", LlmSettings(), reply)
            assertEquals(2L, store.stats().videos)
            store.delete()
            assertEquals(0L, store.stats().videos)
            assertEquals(0L, store.stats().bytes)
            assertEquals("keep", note.readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}
