plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Versions exist only as git tags (vX.Y.Z), never in files: CI passes its fresh
// tag as -PradioVersion, local builds use the latest tag. The self-update compares
// the versionCode with the one of the latest release.
val radioVersion: String = providers.gradleProperty("radioVersion").orNull
    ?: providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().takeIf { it.isNotEmpty() }
    ?: "0.0.0"

fun versionCodeOf(v: String): Int {
    val (major, minor, patch) = v.removePrefix("v").split('.').map(String::toInt)
    // 0.0.0 without a tag (shallow checkout in CI), but Android requires at least 1
    return (major * 1_000_000 + minor * 1_000 + patch).coerceAtLeast(1)
}

android {
    namespace = "com.krisper.radio"
    // Compose 1.13 requires at least 37.1.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.krisper.radio"
        // Android 17 is the oldest supported version.
        minSdk = 37
        targetSdk = 37
        versionCode = versionCodeOf(radioVersion)
        versionName = radioVersion.removePrefix("v")
        androidResources { localeFilters += listOf("en") }
    }

    packaging {
        resources {
            excludes += setOf(
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "META-INF/*.version",
                "META-INF/**.kotlin_module",
                "META-INF/INDEX.LIST",
            )
        }
    }

    buildFeatures { compose = true }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The same key as every installation, otherwise Android rejects the update.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        warningsAsErrors = true
        lintConfig = file("lint.xml")
    }
}

kotlin {
    compilerOptions {
        // With CI=true every warning is an error.
        allWarningsAsErrors = providers.environmentVariable("CI").isPresent
    }
}

// Every direct dependency in its latest stable version ("+"). A pre-release
// that a third-party library strictly requires remains allowed.
val unstable = Regex("(?i).*[.-](alpha|beta|rc|dev|eap|snapshot|m\\d).*")
configurations.configureEach {
    val conf = this
    resolutionStrategy.componentSelection.all {
        val ours = conf.allDependencies.any {
            it.group == candidate.group && it.name == candidate.module && it.version == "+"
        }
        if (ours && unstable.matches(candidate.version)) reject("not a stable version")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:+"))
    implementation("androidx.activity:activity-compose:+")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.core:core-ktx:+")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:+")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:+")
    implementation("androidx.media3:media3-exoplayer:+")
    implementation("androidx.media3:media3-session:+")

    testImplementation("junit:junit:+")
    // Part of Android on the device, only stubs in unit tests otherwise.
    testImplementation("org.json:json:+")
}
