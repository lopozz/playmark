package com.example.playmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddingModelTest {

    @Test
    fun theDownloadAddressPointsToTheExactRevisionAndFile() {
        assertEquals(
            "https://huggingface.co/unsloth/embeddinggemma-2-GGUF/resolve/" +
                "031f0d4b35536f69ab3509d4893c923264fcf253/embeddinggemma-2-UD-Q4_K_XL.gguf",
            EmbeddingModels.gemma2Q4.downloadUrl,
        )
    }

    @Test
    fun everyModelHasEverythingNeededToDownloadAndCheckIt() {
        for (model in EmbeddingModels.all) {
            assertTrue("${model.id}: size", model.sizeBytes > 0)
            assertTrue("${model.id}: sha256 is 64 hex characters", Regex("[0-9a-f]{64}").matches(model.sha256))
            assertTrue("${model.id}: a GGUF file", model.fileName.endsWith(".gguf"))
            assertTrue("${model.id}: a full commit, not a branch name", Regex("[0-9a-f]{40}").matches(model.revision))
            assertTrue("${model.id}: has a name", model.displayName.isNotBlank())
        }
    }

    @Test
    fun idsAndFileNamesAreUnique() {
        assertEquals(EmbeddingModels.all.size, EmbeddingModels.all.map { it.id }.toSet().size)
        assertEquals(EmbeddingModels.all.size, EmbeddingModels.all.map { it.fileName }.toSet().size)
    }

    @Test
    fun theDefaultIsOneOfTheModelsAndCanBeFoundById() {
        assertTrue(EmbeddingModels.default in EmbeddingModels.all)
        assertEquals(EmbeddingModels.gemma2Q8, EmbeddingModels.byId("embeddinggemma-2-q8_0"))
        assertNull(EmbeddingModels.byId("no-such-model"))
    }

    @Test
    fun theSizesAndChecksumsAreThoseReadFromTheServer() {
        // Read from the Hugging Face API and confirmed with the server's own headers on 2026-12-07.
        assertEquals(175_673_856L, EmbeddingModels.gemma2Q4.sizeBytes)
        assertEquals(309_855_520L, EmbeddingModels.gemma2Q8.sizeBytes)
        assertEquals("6f1bd4ac6c5df7444f9cca7ca36cafe6cfa34cd6f49fefb1e0b4be8143aed8bc", EmbeddingModels.gemma2Q8.sha256)
    }
}
