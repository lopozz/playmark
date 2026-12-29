package com.example.playmark

// The names of the chapter folders and of the note files.
// This follows section 12 of docs/ANDROID_APP_GUIDE.md.
//
// The guide's own rules come first. After them, one more step replaces the characters that
// storage on Android (and on other systems) refuses in a file name, as section 16 asks. For
// titles without such characters the result is exactly what the guide's rules give.

// Characters that are not allowed in file names on common storage: \ : * ? " < > |
private const val CHARACTERS_NOT_ALLOWED = "\\:*?\"<>|"

/**
 * The folder of a chapter: "{i}_{title}", where i counts the chapters from 0, spaces in the
 * title become "_" and "/" becomes "_and_".
 */
fun chapterFolderName(chapterIndex: Int, title: String): String {
    val name = title.replace(" ", "_").replace("/", "_and_")
    return "${chapterIndex}_" + makeFileNameSafe(name)
}

/**
 * The file of a note: "{c}_{file_title}.md". `c` counts the notes of the WHOLE video from 0
 * (it does not restart in each chapter). The file title is the idea title with "," and
 * spaces turned into "_", "/" turned into "_and_", and in lower case.
 */
fun noteFileName(noteNumber: Int, ideaTitle: String): String {
    val fileTitle = ideaTitle
        .replace(",", " ")
        .replace(" ", "_")
        .replace("/", "_and_")
        .lowercase()
    return "${noteNumber}_" + makeFileNameSafe(fileTitle) + ".md"
}

/** Replaces each character that file names cannot hold (and control characters) with "_". */
private fun makeFileNameSafe(name: String): String {
    return name.map { character ->
        if (character in CHARACTERS_NOT_ALLOWED || character.code < 32) '_' else character
    }.joinToString("")
}
