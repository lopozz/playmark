# Builds our native library, "libplaymark_native.so", which contains llama.cpp (compiled from
# third_party/llama.cpp) and our small bridge code in embedder.cpp.
# Gradle runs this file through the NDK; see "externalNativeBuild" in app/build.gradle.kts.

cmake_minimum_required(VERSION 3.22.1)
project(playmark_native LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Where the llama.cpp source is. Gradle passes it in; this is the fallback when it does not.
if(NOT DEFINED LLAMA_CPP_DIR)
    set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/llama.cpp")
endif()

# ---- llama.cpp options -------------------------------------------------------------------
# We only need the core library (it can load a model, tokenize and compute embeddings).
# Everything else (tools, examples, tests, the server) is left out to keep the build small.
set(LLAMA_BUILD_COMMON   OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER   OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL        OFF CACHE BOOL "" FORCE)

# Compile llama.cpp into static libraries that are linked into our single .so, so that there are
# no extra .so files to find and load.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL   OFF CACHE BOOL "" FORCE)

# Generic CPU code: do not tune the build for the computer that compiles it.
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_CCACHE OFF CACHE BOOL "" FORCE)
# llama.cpp has its own thread pool, so OpenMP (an extra runtime library) is not needed.
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)

# On the x86_64 emulator, use only the instructions that every x86_64 processor has (SSE 4.2).
# The faster ones (AVX2 and so on) would crash if the emulator did not provide them.
# Real phones are arm64, which is not affected by these settings.
if(ANDROID_ABI STREQUAL "x86_64")
    set(GGML_SSE42  ON  CACHE BOOL "" FORCE)
    set(GGML_AVX    OFF CACHE BOOL "" FORCE)
    set(GGML_AVX2   OFF CACHE BOOL "" FORCE)
    set(GGML_BMI2   OFF CACHE BOOL "" FORCE)
    set(GGML_FMA    OFF CACHE BOOL "" FORCE)
    set(GGML_F16C   OFF CACHE BOOL "" FORCE)
    set(GGML_AVX512 OFF CACHE BOOL "" FORCE)
endif()

add_subdirectory(${LLAMA_CPP_DIR} ${CMAKE_CURRENT_BINARY_DIR}/llama_cpp)

# ---- our library -------------------------------------------------------------------------
add_library(playmark_native SHARED embedder.cpp)

target_link_libraries(playmark_native
    PRIVATE
        llama   # the llama.cpp library built above
        log     # Android's logging functions
)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    add_library(playmark_features SHARED features.cpp)

    # Recompile only the CPU backend. Linking its objects directly resolves the
    # CPU symbols before the linker needs the generic static archive.
    get_target_property(cpu_dir ggml-cpu SOURCE_DIR)
    get_target_property(cpu_sources ggml-cpu SOURCES)
    list(TRANSFORM cpu_sources PREPEND "${cpu_dir}/" REGEX "^[^/]")
    add_library(cpu_dotprod OBJECT ${cpu_sources})
    foreach(prop INCLUDE_DIRECTORIES COMPILE_DEFINITIONS COMPILE_OPTIONS)
        set_property(TARGET cpu_dotprod PROPERTY ${prop} "$<TARGET_PROPERTY:ggml-cpu,${prop}>")
    endforeach()
    target_compile_options(cpu_dotprod PRIVATE -march=armv8-a+dotprod)
    add_library(playmark_dotprod SHARED embedder.cpp)
    target_link_libraries(playmark_dotprod PRIVATE cpu_dotprod llama log)
endif()
