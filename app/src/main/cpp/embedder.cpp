// The bridge between Kotlin and llama.cpp (JNI): loads an embedding model and turns texts into
// vectors. The Kotlin side is app/src/main/java/com/example/playmark/NativeEmbedder.kt.
//
// A Kotlin function declared with "external fun" has its body here. Its C++ name is
// "Java_" + the package with "_" instead of "." + "_" + the class + "_" + the function name.
//
// Rules of this file:
//  - Nothing here may let a C++ exception reach Java: every function catches errors and turns
//    them into a Java exception (IllegalStateException) with a readable message.
//  - An Embedder must be used by ONE thread at a time (the Kotlin side takes care of that).

#include <jni.h>
#include <android/log.h>

#include <cstdint>
#include <exception>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>

#include "llama.h"

namespace {

constexpr const char* kLogTag = "PlaymarkNative";

// llama.cpp prints its messages through this function; we send them to Android's logcat.
void forward_llama_log(enum ggml_log_level level, const char* text, void* /* user_data */) {
    int priority = ANDROID_LOG_DEBUG;
    switch (level) {
        case GGML_LOG_LEVEL_ERROR: priority = ANDROID_LOG_ERROR; break;
        case GGML_LOG_LEVEL_WARN:  priority = ANDROID_LOG_WARN;  break;
        case GGML_LOG_LEVEL_INFO:  priority = ANDROID_LOG_INFO;  break;
        default: break;
    }
    __android_log_write(priority, kLogTag, text);
}

// Everything that belongs to one loaded model.
struct Embedder {
    llama_model* model = nullptr;
    llama_context* context = nullptr;
    const llama_vocab* vocab = nullptr;
    int context_size = 0;   // the most tokens one text can have
    int dimension = 0;      // the size of the vectors (768 for EmbeddingGemma)

    ~Embedder() {
        // The context must be freed before the model it was made from.
        if (context != nullptr) llama_free(context);
        if (model != nullptr) llama_model_free(model);
    }
};

Embedder* embedder_from(jlong handle) {
    if (handle == 0) throw std::runtime_error("The model is not loaded (or was already closed).");
    return reinterpret_cast<Embedder*>(handle);
}

void throw_java(JNIEnv* env, const std::string& message) {
    jclass exception_class = env->FindClass("java/lang/IllegalStateException");
    if (exception_class != nullptr) env->ThrowNew(exception_class, message.c_str());
}

// The bytes of a Java ByteArray, as a C++ string (the text, in UTF-8).
std::string text_from(JNIEnv* env, jbyteArray bytes) {
    const jsize length = env->GetArrayLength(bytes);
    std::string text(static_cast<size_t>(length), '\0');
    if (length > 0) env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte*>(text.data()));
    return text;
}

// Turns the text into token numbers (the pieces the model reads). The model's own start and end
// markers are added. Text that looks like a special marker, for example "<bos>", is NOT treated
// as one: it stays ordinary text.
std::vector<llama_token> tokenize(const Embedder& embedder, const std::string& text) {
    const auto size = static_cast<int32_t>(text.size());

    // With no room for the result, llama_tokenize returns minus the number of tokens it needs.
    const int32_t first = llama_tokenize(embedder.vocab, text.data(), size, nullptr, 0, true, false);
    if (first == INT32_MIN) throw std::runtime_error("The text is too long to be tokenized.");
    const int32_t needed = first < 0 ? -first : first;
    if (needed == 0) throw std::runtime_error("The text has no tokens.");

    std::vector<llama_token> tokens(static_cast<size_t>(needed));
    const int32_t got = llama_tokenize(embedder.vocab, text.data(), size, tokens.data(), needed, true, false);
    if (got <= 0) throw std::runtime_error("Tokenization failed.");
    tokens.resize(static_cast<size_t>(got));
    return tokens;
}

// A text longer than the context is cut: the first tokens are kept, and so is the last one,
// which is the end marker.
void truncate_to_context(std::vector<llama_token>& tokens, int context_size) {
    if (static_cast<int>(tokens.size()) <= context_size) return;
    const llama_token last = tokens.back();
    tokens.resize(static_cast<size_t>(context_size) - 1);
    tokens.push_back(last);
}

// Process independent sequences together in one physical batch.
void compute_embeddings(Embedder& embedder, const std::vector<std::vector<llama_token>>& sequences) {
    llama_context* context = embedder.context;

    // Forget everything from the previous text.
    if (llama_memory_t memory = llama_get_memory(context)) llama_memory_clear(memory, true);

    llama_batch_ext* batch = llama_batch_ext_init(context);
    if (batch == nullptr) throw std::runtime_error("Could not create the batch.");

    int status = 0;
    try {
        for (size_t seq = 0; seq < sequences.size(); ++seq) {
            const auto& tokens = sequences[seq];
            for (size_t i = 0; i < tokens.size(); ++i) {
                const int32_t index = llama_batch_ext_add_token(batch, static_cast<llama_seq_id>(seq), tokens[i]);
                if (index < 0) throw std::runtime_error("Could not add a token to the batch (error " + std::to_string(index) + ").");

                // The position of the token in the text. A text token needs only the first number.
                const llama_pos position[4] = {static_cast<llama_pos>(i), 0, 0, 0};
                llama_batch_ext_set_pos(batch, index, position);

                // The vector of the whole text is made from the output of every token, so all of them
                // must be asked for.
                llama_batch_ext_set_output_embd(batch, index, true);
            }
        }
        status = llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch);
    } catch (...) {
        llama_batch_ext_free(batch);
        throw;
    }
    llama_batch_ext_free(batch);

    if (status != 0) throw std::runtime_error("The model failed to process the text (code " + std::to_string(status) + ").");

}

}  // namespace

extern "C" {

// Returns a text that lists the CPU features llama.cpp was built with and can use
// (for example "NEON = 1" on a phone). It needs no model.
JNIEXPORT jstring JNICALL
Java_com_example_playmark_NativeEmbedder_nativeSystemInfo(JNIEnv* env, jobject /* this */) {
    return env->NewStringUTF(llama_print_system_info());
}

// Loads the model file and prepares it for computing vectors. Returns a handle (a number that
// stands for the loaded model) to give to the other functions.
JNIEXPORT jlong JNICALL
Java_com_example_playmark_NativeEmbedder_nativeLoad(
        JNIEnv* env, jobject /* this */, jstring model_path, jint context_size, jint threads, jint batch_size, jint capacity) {
    try {
        static std::once_flag backend_started;
        std::call_once(backend_started, [] {
            llama_log_set(forward_llama_log, nullptr);
            llama_backend_init();
        });

        const char* path_chars = env->GetStringUTFChars(model_path, nullptr);
        const std::string path(path_chars);
        env->ReleaseStringUTFChars(model_path, path_chars);

        auto embedder = std::make_unique<Embedder>();

        llama_model_params model_params = llama_model_default_params();
        embedder->model = llama_model_load_from_file(path.c_str(), model_params);
        if (embedder->model == nullptr) throw std::runtime_error("Could not load the model file: " + path);

        if (llama_model_has_encoder(embedder->model) && llama_model_has_decoder(embedder->model)) {
            throw std::runtime_error("Models with both an encoder and a decoder are not supported.");
        }

        llama_context_params context_params = llama_context_default_params();
        context_params.n_ctx = static_cast<uint32_t>(capacity);
        // For this kind of model the whole text must fit in one batch, in one physical batch.
        context_params.n_batch = static_cast<uint32_t>(capacity);
        context_params.n_ubatch = static_cast<uint32_t>(capacity);
        context_params.n_seq_max = batch_size;
        context_params.kv_unified = true;
        context_params.n_threads = threads;
        context_params.n_threads_batch = threads;
        context_params.embeddings = true;  // we want vectors, not generated text

        embedder->context = llama_init_from_model(embedder->model, context_params);
        if (embedder->context == nullptr) throw std::runtime_error("Could not create the model context.");

        if (llama_pooling_type(embedder->context) == LLAMA_POOLING_TYPE_NONE) {
            throw std::runtime_error("This model does not pool its output into one vector per text.");
        }

        embedder->vocab = llama_model_get_vocab(embedder->model);
        embedder->context_size = context_size;
        embedder->dimension = llama_model_n_embd_out(embedder->model);

        __android_log_print(ANDROID_LOG_INFO, kLogTag, "Model loaded: dimension %d, context %d tokens",
                            embedder->dimension, embedder->context_size);
        return reinterpret_cast<jlong>(embedder.release());
    } catch (const std::exception& error) {
        throw_java(env, error.what());
    } catch (...) {
        throw_java(env, "Unknown native error while loading the model.");
    }
    return 0;
}

// The size of the vectors this model makes.
JNIEXPORT jint JNICALL
Java_com_example_playmark_NativeEmbedder_nativeDimension(JNIEnv* env, jobject /* this */, jlong handle) {
    try {
        return embedder_from(handle)->dimension;
    } catch (const std::exception& error) {
        throw_java(env, error.what());
    }
    return 0;
}

// How many tokens the text has, before any cutting. It tells the caller whether a text is too long.
JNIEXPORT jint JNICALL
Java_com_example_playmark_NativeEmbedder_nativeCountTokens(
        JNIEnv* env, jobject /* this */, jlong handle, jbyteArray text_utf8) {
    try {
        Embedder* embedder = embedder_from(handle);
        return static_cast<jint>(tokenize(*embedder, text_from(env, text_utf8)).size());
    } catch (const std::exception& error) {
        throw_java(env, error.what());
    }
    return 0;
}

// Each window has its own sequence ID, positions and pooled output.
JNIEXPORT jobjectArray JNICALL
Java_com_example_playmark_NativeEmbedder_nativeEmbedBatch(
        JNIEnv* env, jobject, jlong handle, jobjectArray texts) {
    try {
        Embedder* embedder = embedder_from(handle);
        const jsize count = env->GetArrayLength(texts);
        std::vector<std::vector<llama_token>> sequences;
        for (jsize i = 0; i < count; ++i) {
            auto bytes = static_cast<jbyteArray>(env->GetObjectArrayElement(texts, i));
            sequences.push_back(tokenize(*embedder, text_from(env, bytes)));
            env->DeleteLocalRef(bytes);
            truncate_to_context(sequences.back(), embedder->context_size);
        }
        compute_embeddings(*embedder, sequences);
        auto result = env->NewObjectArray(count, env->FindClass("[F"), nullptr);
        if (!result) return nullptr;
        for (jsize i = 0; i < count; ++i) {
            const float* pooled = llama_get_embeddings_seq(embedder->context, i);
            if (!pooled) throw std::runtime_error("Missing vector for window " + std::to_string(i));
            auto vector = env->NewFloatArray(embedder->dimension);
            if (!vector) return nullptr;
            env->SetFloatArrayRegion(vector, 0, embedder->dimension, pooled);
            env->SetObjectArrayElement(result, i, vector);
            env->DeleteLocalRef(vector);
        }
        return result;
    } catch (const std::exception& error) {
        throw_java(env, error.what());
    } catch (...) {
        throw_java(env, "Unknown native error while computing a vector.");
    }
    return nullptr;
}

// Frees the model. The handle must not be used afterwards.
JNIEXPORT void JNICALL
Java_com_example_playmark_NativeEmbedder_nativeFree(JNIEnv* /* env */, jobject /* this */, jlong handle) {
    delete reinterpret_cast<Embedder*>(handle);
}

}  // extern "C"
