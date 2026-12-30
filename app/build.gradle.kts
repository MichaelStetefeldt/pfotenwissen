import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // AGP 9 compiles Kotlin itself ("built-in Kotlin"); the Kotlin version comes from the root build script.
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

val contentDir: Directory = rootProject.layout.projectDirectory.dir("content")

/** Packs marked `"bundled": true` in content/index.json are shipped inside the APK (offline from the first start). */
val bundledPacks: List<Map<String, Any?>> = run {
    val index = contentDir.file("index.json").asFile
    if (!index.exists()) {
        emptyList()
    } else {
        @Suppress("UNCHECKED_CAST")
        val packs = (JsonSlurper().parse(index) as Map<String, Any?>)["packs"] as List<Map<String, Any?>>
        packs.filter { it["bundled"] == true }
    }
}
val bundledPackFiles: List<String> = bundledPacks.map { it["file"] as String }

/**
 * Changes whenever the bundled content changes (id, version, checksum). The app re-imports its bundled
 * packs when this differs from the last start - versionCode alone would not do: local builds always have 1.
 */
val bundledContentKey: String = bundledPacks.joinToString(";") { "${it["id"]}:${it["version"]}:${it["sha256"]}" }

abstract class BundleContentTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val packFiles: ConfigurableFileCollection

    /** Shown in the app under "Lizenztexte". */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val notices: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copyPacks() {
        val target = outputDir.get().asFile.resolve("content/packs")
        target.deleteRecursively()
        target.mkdirs()
        packFiles.files.forEach { it.copyTo(target.resolve(it.name), overwrite = true) }
        val source = notices.get().asFile
        source.copyTo(outputDir.get().asFile.resolve("licenses/${source.name}"), overwrite = true)
    }
}

val bundleContent = tasks.register<BundleContentTask>("bundleContent") {
    packFiles.from(bundledPackFiles.map { contentDir.file(it) })
    notices = rootProject.layout.projectDirectory.file("THIRD_PARTY_NOTICES.md")
}

android {
    namespace = "io.github.michaelstetefeldt.pfotenwissen"
    // Compose 1.13 needs Android 17 QPR (API level 37.1 or newer) to compile against.
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "io.github.michaelstetefeldt.pfotenwissen"
        minSdk = 26
        targetSdk = 36
        // CI passes -PversionCode (run number) and -PversionName (from the git tag); local builds use the defaults.
        // To install a local build over a CI build, pass a higher number: -PversionCode=1000.
        // "dev-local" is no version number on purpose: like the "dev-N" builds of main, a local build does not ask
        // GitHub for a newer app version. To try that out, pass one: -PversionName=0.0.1.
        versionCode = providers.gradleProperty("versionCode").orNull?.toIntOrNull() ?: 1
        versionName = providers.gradleProperty("versionName").orNull ?: "dev-local"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "CONTENT_INDEX_URL",
            "\"https://raw.githubusercontent.com/MichaelStetefeldt/pfotenwissen/main/content/index.json\"",
        )
        buildConfigField("String", "PROJECT_URL", "\"https://github.com/MichaelStetefeldt/pfotenwissen\"")
        buildConfigField("String", "BUNDLED_CONTENT_KEY", "\"$bundledContentKey\"")
    }

    signingConfigs {
        getByName("debug") {
            // Shared, non-secret key so that builds from every machine can update each other - as long as the
            // versionCode is higher (Android refuses downgrades; see -PversionCode below).
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            // The real release key never lives in the repository: CI passes it in via secrets.
            // Blank values count as unset (GitHub passes "" for a missing secret).
            fun env(name: String) = providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
            val storePath = env("PFOTEN_KEYSTORE")
            val keyVars = listOf("PFOTEN_KEYSTORE_PASSWORD", "PFOTEN_KEY_ALIAS", "PFOTEN_KEY_PASSWORD")
            if (storePath == null && keyVars.any { env(it) != null }) {
                // Half a configuration must not silently fall back to the public key.
                throw GradleException(
                    "Release-Signatur unvollständig: ${keyVars.filter { env(it) != null }.joinToString()} gesetzt, " +
                        "aber kein Keystore (PFOTEN_KEYSTORE bzw. Secret PFOTEN_KEYSTORE_B64).",
                )
            }
            if (storePath != null) {
                val password = env("PFOTEN_KEYSTORE_PASSWORD")
                    ?: throw GradleException("PFOTEN_KEYSTORE ist gesetzt, aber PFOTEN_KEYSTORE_PASSWORD fehlt.")
                storeFile = file(storePath)
                storePassword = password
                keyAlias = env("PFOTEN_KEY_ALIAS") ?: "pfotenwissen"
                keyPassword = env("PFOTEN_KEY_PASSWORD") ?: password
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val release = signingConfigs.getByName("release")
            signingConfig = if (release.storeFile != null) release else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The migration test reads the exported Room schemas as assets. Robolectric only sees the assets of the
    // tested variant, so they go into debug builds; release APKs (the ones handed out) do not contain them.
    sourceSets.getByName("debug").assets.directories.add("$projectDir/schemas")

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.systemProperty("robolectric.graphicsMode", "NATIVE")
                test.maxHeapSize = "3g"
                // Optional mirror for the Android framework jars Robolectric downloads (e.g. behind a rate limit).
                System.getenv("ROBOLECTRIC_REPO_URL")?.let { test.systemProperty("robolectric.dependency.repo.url", it) }
            }
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = false
        // Dependency/SDK version reminders are not errors for this project.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleContent, BundleContentTask::outputDir)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.room.testing)
}
