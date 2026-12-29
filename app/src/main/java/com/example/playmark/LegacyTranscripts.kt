package com.example.playmark

import java.io.File

// Earlier versions stored transcripts here, including copies for unfinished runs.
internal fun clearLegacyTranscripts(folder: File) {
    folder.listFiles().orEmpty().forEach { file ->
        if (file.extension == "json3" && file.isFile) file.delete()
    }
}

// Only remove files with the old answer cache's exact naming convention.
internal fun clearLegacyAnswers(folder: File) {
    val oldAnswer = Regex("[0-9a-f]{16}[.]json")
    folder.listFiles().orEmpty().forEach { file ->
        if (file.isFile && oldAnswer.matches(file.name)) file.delete()
    }
}
