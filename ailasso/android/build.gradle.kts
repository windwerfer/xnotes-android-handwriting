plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ktlint)
}

// Toolchain mirrors :app (compileSdk, minSdk, JVM 17).
android {
    namespace = "com.xnotes.ailasso"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":ailasso:core"))
    // ORT Android (same ai.onnxruntime API the core compiles against). Debug only for now: the F-Droid release
    // build stays free of the ~20 MB native library until the feature ships (docs/agents/decisions.md D6).
    debugImplementation(libs.onnxruntime.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
}

ktlint {
    version.set("1.5.0")
}
