package com.example.playmark

import android.content.ContentValues
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import kotlinx.serialization.json.*

/** Append-only collection. Generation never reads examples back as answers. */
internal class ExampleStore(directory: File) {
    private val file = File(directory, "examples.db")
    @Volatile var writeFailed = false
        private set

    // A run can use YouTube chapters and still have Gemini generate its ideas.
    fun append(
        runId: String, videoId: String, language: String, chapterIndex: Int?,
        prompt: String, model: String, settings: LlmSettings, reply: LlmReply,
        chapterSource: String = "gemini",
    ) {
        val row = example(runId, videoId, language, chapterIndex, chapterSource, prompt, reply.content, model)
        row.apply {
            put("temperature", settings.temperature)
            put("reasoning_effort", settings.reasoningEffort)
            put("input_tokens", reply.promptTokens)
            put("output_tokens", reply.completionTokens)
            put("finish_reason", reply.finishReason)
        }
        insert(row)
    }

    fun appendYouTubeChapters(
        runId: String, videoId: String, language: String, sentences: List<Sentence>, chapters: List<Chapter>,
    ) {
        val output = buildJsonObject {
            putJsonArray("chapters") {
                for (chapter in chapters) addJsonObject {
                    put("title", chapter.title)
                    put("start", chapter.start)
                }
            }
        }
        insert(example(runId, videoId, language, null, "youtube",
            buildTranscriptForChapters(sentences), output.toString(), "YouTube"))
    }

    private fun example(
        runId: String, videoId: String, language: String, chapterIndex: Int?,
        source: String, input: String, output: String, model: String,
    ) = ContentValues().apply {
        put("run_id", runId)
        put("video_id", videoId)
        put("language", language)
        put("task", if (chapterIndex == null) "chapters" else "ideas")
        put("chapter_index", chapterIndex)
        put("chapter_source", source)
        put("input", input)
        put("output", output)
        if (chapterIndex == null) put("segments", chapterSegments(input, output))
        put("model", model)
        put("created_at_ms", System.currentTimeMillis())
    }

    private fun open(): SQLiteDatabase {
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            if (db.version == 0) {
                db.beginTransaction()
                try {
                    db.execSQL(SCHEMA)
                    db.execSQL("ALTER TABLE examples ADD COLUMN chapter_source TEXT NOT NULL DEFAULT 'unknown'")
                    // Old builds only stored chapter rows for Gemini. Missing rows alone are inconclusive.
                    db.execSQL("""UPDATE examples SET chapter_source = 'gemini'
                        WHERE run_id IN (SELECT run_id FROM examples WHERE task = 'chapters')""")
                    db.version = 1
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            if (db.version == 1) {
                db.beginTransaction()
                try {
                    db.execSQL("ALTER TABLE examples ADD COLUMN segments TEXT")
                    addMissingSegments(db)
                    db.version = 2
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
            return db
        } catch (error: Exception) {
            db.close()
            throw error
        }
    }

    // Chapter rows collected before the segments were stored.
    private fun addMissingSegments(db: SQLiteDatabase) {
        db.rawQuery("SELECT id, input, output FROM examples WHERE task = 'chapters'", null).use { rows ->
            while (rows.moveToNext()) {
                val segments = chapterSegments(rows.getString(1).orEmpty(), rows.getString(2).orEmpty()) ?: continue
                val values = ContentValues().apply { put("segments", segments) }
                db.update("examples", values, "id = ?", arrayOf(rows.getLong(0).toString()))
            }
        }
    }

    private fun insert(row: ContentValues) = synchronized(databaseLock) {
        try {
            open().use { db ->
                db.insertOrThrow("examples", null, row)
                Unit
            }
        } catch (_: SQLiteException) {
            // A collection failure must not discard the user's generated notes.
            writeFailed = true
        }
    }

    data class Stats(val videos: Long, val ideas: Long, val chapters: Long, val bytes: Long)

    fun stats(): Stats = synchronized(databaseLock) {
        if (!file.exists()) return Stats(0, 0, 0, 0)
        open().use { db ->
            val videos = DatabaseUtils.longForQuery(db, "SELECT count(DISTINCT video_id) FROM examples", null)
            var ideas = 0L
            var chapters = 0L
            db.rawQuery("SELECT task, output FROM examples", null).use { rows ->
                while (rows.moveToNext()) {
                    val output = rows.getString(1)
                    try {
                        when (rows.getString(0)) {
                            "ideas" -> ideas += parseIdeasAnswer(output).size
                            "chapters" -> chapters += parseChaptersAnswer(output).size
                        }
                    } catch (_: InvalidAnswerException) {
                        // Keep unparseable replies in the export without counting them as items.
                    }
                }
            }
            val bytes = listOf("", "-wal", "-shm", "-journal").sumOf { File(file.path + it).length() }
            Stats(videos, ideas, chapters, bytes)
        }
    }

    fun export(cacheDir: File): File = synchronized(databaseLock) {
        check(file.exists())
        open().close() // Migrate older datasets even when exporting directly.
        clearDatasetExports(cacheDir)
        writeDatasetZip(file, cacheDir)
    }

    fun delete() = synchronized(databaseLock) {
        SQLiteDatabase.deleteDatabase(file)
        if (file.exists()) throw SQLiteException("Could not delete dataset")
    }

    private companion object {
        val databaseLock = Any()
        const val SCHEMA = """CREATE TABLE IF NOT EXISTS examples (
            id INTEGER PRIMARY KEY, run_id TEXT NOT NULL, video_id TEXT NOT NULL,
            language TEXT, task TEXT NOT NULL, chapter_index INTEGER,
            input TEXT NOT NULL, output TEXT NOT NULL, model TEXT NOT NULL,
            temperature REAL, reasoning_effort TEXT, input_tokens INTEGER,
            output_tokens INTEGER, finish_reason TEXT, created_at_ms INTEGER NOT NULL
        )"""
    }
}
