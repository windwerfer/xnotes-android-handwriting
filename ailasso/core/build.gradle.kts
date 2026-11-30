plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
}

// Same JVM target as :app.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// The CLI (`:ailasso:core:recognize`) is its own source set so java.awt/ImageIO never reach the Android dex.
sourceSets {
    create("cli") {
        compileClasspath += sourceSets.main.get().output + configurations.compileClasspath.get()
        runtimeClasspath += output + compileClasspath
    }
}

// The ai.onnxruntime Java API is the same on desktop and Android: compile against the desktop jar, the consumer
// provides its platform artifact at runtime (docs/agents/decisions.md D6).
dependencies {
    compileOnly(libs.onnxruntime.desktop)

    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.onnxruntime.desktop)

    "cliImplementation"(libs.onnxruntime.desktop)
}

tasks.register<JavaExec>("recognize") {
    group = "application"
    description =
        "Render strokes.json to the model's colour PNG; with a model dir also print LaTeX + confidence. --args=\"strokes.json out.png [modelDir]\""
    val cli = sourceSets["cli"]
    classpath = cli.runtimeClasspath
    workingDir = rootProject.projectDir // relative paths in --args resolve from the repo root
    mainClass.set("com.xnotes.ailasso.core.cli.MainKt")
}

tasks.test {
    useJUnit()
    // Optional end-to-end test: -Pailasso.model.dir=... (or env AILASSO_MODEL_DIR); skipped when absent.
    providers.gradleProperty("ailasso.model.dir").orNull?.let { systemProperty("ailasso.model.dir", it) }
}

ktlint {
    version.set("1.5.0")
}
