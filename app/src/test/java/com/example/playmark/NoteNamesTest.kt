package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteNamesTest {

    @Test
    fun aChapterFolderIsItsNumberAndItsTitleWithUnderscores() {
        assertEquals("0_The_Internal_Golden_Rule", chapterFolderName(0, "The Internal Golden Rule"))
        assertEquals("12_Virtue_and_Long-Term_Game_Theory", chapterFolderName(12, "Virtue and Long-Term Game Theory"))
    }

    @Test
    fun aSlashInAChapterTitleBecomesAnd() {
        assertEquals("3_Fear_and_Anger", chapterFolderName(3, "Fear/Anger"))
        assertEquals("3_Fear__and__Anger", chapterFolderName(3, "Fear / Anger"))
    }

    @Test
    fun theChapterFolderKeepsTheCapitalLettersOfTheTitle() {
        assertEquals("1_Why_Ego_Matters", chapterFolderName(1, "Why Ego Matters"))
    }

    @Test
    fun aNoteFileIsItsNumberAndItsTitleInLowerCase() {
        assertEquals("0_self-esteem_as_internal_reputation.md", noteFileName(0, "Self-esteem as internal reputation"))
        assertEquals("41_integrity.md", noteFileName(41, "Integrity"))
    }

    @Test
    fun commasAndSlashesInANoteTitleFollowTheGuideExactly() {
        // The comma becomes a space and then an underscore, next to the space that was there:
        // this gives two underscores, as the guide's formula does.
        assertEquals("8_self-esteem__as_inner__and__outer.md", noteFileName(8, "Self-esteem, as Inner / Outer"))
        assertEquals("2_fear_and_anger.md", noteFileName(2, "Fear/Anger"))
    }

    @Test
    fun charactersThatStorageRefusesBecomeUnderscores() {
        assertEquals("0_why__really_.md", noteFileName(0, "Why: really?"))
        assertEquals("0_a_b_c_d_e_f_g.md", noteFileName(0, "a\\b:c*d\"e<f>g"))
        assertEquals("4_Who_What_", chapterFolderName(4, "Who|What?"))
    }

    @Test
    fun theUnsafeCharacterStepDoesNotChangeOrdinaryNames() {
        val title = "Self-esteem (and more)! It's #1 & 100% true"

        assertEquals("0_" + title.replace(" ", "_").lowercase() + ".md", noteFileName(0, title))
    }
}
