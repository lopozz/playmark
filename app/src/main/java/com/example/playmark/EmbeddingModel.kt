package com.example.playmark

/**
 * An embedding model that the app knows: where to download it from, how to check the download,
 * and how texts must be prepared for it.
 *
 * `revision` is the exact commit of the Hugging Face repository, not a branch name like "main",
 * so that the file we download never changes under us. `sizeBytes` and `sha256` describe that
 * exact file; they are checked after the download.
 */
data class EmbeddingModel(
    val id: String,
    val displayName: String,
    val repository: String,
    val revision: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val prefixes: EmbeddingPrefixes,
) {
    /** The address of the file. */
    val downloadUrl: String get() = "https://huggingface.co/$repository/resolve/$revision/$fileName"
}

/**
 * The models the app can use. To add a model, add an entry here: take its size and SHA-256 from the
 * Hugging Face API (`https://huggingface.co/api/models/<repository>?blobs=true`, the `size` and
 * `lfs.sha256` of the file) and its prefixes from its README. The llama.cpp we build must know the
 * architecture of the model (see third_party/README.md).
 */
object EmbeddingModels {

    private const val GEMMA2_REPOSITORY = "unsloth/embeddinggemma-2-GGUF"
    private const val GEMMA2_REVISION = "031f0d4b35536f69ab3509d4893c923264fcf253"

    /** EmbeddingGemma 2 in the mixed 4-bit format: the smallest file. */
    val gemma2Q4 = EmbeddingModel(
        id = "embeddinggemma-2-q4_k_xl",
        displayName = "EmbeddingGemma 2 (Q4_K_XL)",
        repository = GEMMA2_REPOSITORY,
        revision = GEMMA2_REVISION,
        fileName = "embeddinggemma-2-UD-Q4_K_XL.gguf",
        sizeBytes = 175_673_856,
        sha256 = "ea905fd08e8061db77a0031cbb5096d459d7cfd2bdd0ad2ba66e483f16719493",
        prefixes = EMBEDDING_GEMMA_PREFIXES,
    )

    /** The same model in 8 bits: bigger, closer to the original, and maybe faster on ARM phones. */
    val gemma2Q8 = EmbeddingModel(
        id = "embeddinggemma-2-q8_0",
        displayName = "EmbeddingGemma 2 (Q8_0)",
        repository = GEMMA2_REPOSITORY,
        revision = GEMMA2_REVISION,
        fileName = "embeddinggemma-2-Q8_0.gguf",
        sizeBytes = 309_855_520,
        sha256 = "6f1bd4ac6c5df7444f9cca7ca36cafe6cfa34cd6f49fefb1e0b4be8143aed8bc",
        prefixes = EMBEDDING_GEMMA_PREFIXES,
    )

    val all: List<EmbeddingModel> = listOf(gemma2Q4, gemma2Q8)

    /** The model used when the user has not chosen one. */
    val default: EmbeddingModel = gemma2Q4

    fun byId(id: String): EmbeddingModel? = all.firstOrNull { it.id == id }
}
