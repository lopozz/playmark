package com.example.playmark

import kotlinx.serialization.json.*

/** What one run made: sent to the server if the user agreed. See backend/pb_hooks/upload.pb.js. */
fun uploadPackage(
    runId: String,
    userId: String,
    videoId: String,
    title: String,
    language: String,
    chapterSource: String,
    templates: PromptTemplates,
    result: IdeasResult,
    createdAtMillis: Long,
): String = buildJsonObject {
    put("run_id", runId)
    put("user_id", userId)
    put("video_id", videoId)
    put("title", title)
    put("language", language)
    // A busy model is replaced by another one: a run can have more than one.
    put("model", result.chapterIdeas.map { it.model }.distinct().joinToString(", "))
    put("chapter_source", chapterSource)
    put("chapters_prompt", if (chapterSource == "gemini") templates.chapters else "")
    put("ideas_prompt", templates.ideas)
    put("date", java.time.Instant.ofEpochMilli(createdAtMillis).toString())
    putJsonArray("sentences") {
        for (s in result.sentences) addJsonObject {
            put("text", s.text)
            put("start", s.start)
            put("end", s.end)
        }
    }
    putJsonArray("chapters") {
        for (item in result.chapterIdeas) addJsonObject {
            put("title", item.chapter.title)
            put("start", item.chapter.start)
            put("end", item.chapter.end)
            putJsonArray("ideas") {
                for (idea in item.ideas) addJsonObject {
                    put("title", idea.title)
                    put("description", idea.description)
                }
            }
        }
    }
}.toString()
