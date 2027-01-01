plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The release workflow sets VERSION_NAME from the tag (v1.6.0 gives 1.6.0).
// Local and CI check builds fall back to a dev version.
val versionNameFromTag: String = System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.0.0-dev"

// versionCode = major * 10000 + minor * 100. Releases only bump minor and major.
fun versionCodeFor(name: String): Int {
    val parts = name.substringBefore('-').split('.')
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return maxOf(1, major * 10000 + minor * 100)
}

android {
    namespace = "io.github.nullangst.corkcam"
    // Current AndroidX releases (Compose 1.13) need compileSdk 37.1, a minor SDK level.
    // targetSdk stays at 36 until the app has been checked against Android 17's behavior changes.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.nullangst.corkcam"
        minSdk = 34
        targetSdk = 36
        versionName = versionNameFromTag
        versionCode = versionCodeFor(versionNameFromTag)
    }

    signingConfigs {
        create("release") {
            // Filled from repo secrets in the release workflow. Absent locally.
            val storePath = System.getenv("SIGNING_STORE_FILE")
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (System.getenv("SIGNING_STORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // The camera screen's tests need its fonts and icons.
        unitTests.isIncludeAndroidResources = true
        // Puts the reason next to a failed test's name in the log, since the full report is a download.
        unitTests.all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)

    testImplementation(libs.junit)
    // Android's org.json is a stub in JVM unit tests; this is the real one.
    testImplementation(libs.org.json)
    // Draws and presses the camera screen without a phone. Nothing here ends up in the app.
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
}
