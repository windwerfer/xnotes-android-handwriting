plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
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

    buildFeatures {
        compose = true
        // BuildConfig.DEBUG gates the "Get AI model directly" button (debug builds only, D14).
        buildConfig = true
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

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)
    implementation(libs.kotlinx.coroutines.android)
    // The same LaTeX renderer the app already ships, for the result preview.
    implementation(libs.latex.renderer)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.core)
}

ktlint {
    version.set("1.5.0")
}
