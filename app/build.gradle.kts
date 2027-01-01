import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Where the debug app sends the shared training data. It is written in local.properties (not in
// Git) as "playmark.uploadUrl=https://...". Without it, and in release builds, nothing is shared.
val uploadUrl: String = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}.getProperty("playmark.uploadUrl", "")

android {
    namespace = "com.example.playmark"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.playmark"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // The native library is built for real phones (arm64-v8a) and for the emulator on a PC (x86_64).
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    // Always optimize the C++ code: without this a debug app would run llama.cpp
                    // without optimizations, which is many times slower.
                    "-DCMAKE_BUILD_TYPE=Release",
                    "-DLLAMA_CPP_DIR=${rootDir}/third_party/llama.cpp",
                )
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "UPLOAD_URL", "\"$uploadUrl\"")
        }
        release {
            buildConfigField("String", "UPLOAD_URL", "\"\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        // NewPipe Extractor uses newer Java classes; this lets them work on phones below Android 13.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The C++ part of the app: llama.cpp plus our bridge (see app/src/main/cpp).
    ndkVersion = "29.0.13113456"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    // Sends the shared data in the background, and tries again until it arrives.
    implementation(libs.androidx.work.runtime.ktx)
    // Finds the captions of a YouTube video. Licensed GPL v3 or later: see the notes in the guide.
    implementation(libs.newpipe.extractor)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}