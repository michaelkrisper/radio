plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Versionen gibt es nur als Git-Tags (vX.Y.Z), nie in Dateien: die CI reicht
// ihren frischen Tag als -PradioVersion herein, lokal gilt der letzte Tag. Am
// versionCode erkennt das Selbst-Update, ob der Server Neueres hat.
val radioVersion: String = providers.gradleProperty("radioVersion").orNull
    ?: providers.exec {
        commandLine("git", "describe", "--tags", "--abbrev=0", "--match", "v[0-9]*")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim().takeIf { it.isNotEmpty() }
    ?: "0.0.0"

fun versionCodeOf(v: String): Int {
    val (major, minor, patch) = v.removePrefix("v").split('.').map(String::toInt)
    // ohne Tag (flacher Checkout der CI) 0.0.0, aber Android verlangt mindestens 1
    return (major * 1_000_000 + minor * 1_000 + patch).coerceAtLeast(1)
}

android {
    namespace = "com.krisper.radio"
    // Compose 1.13 verlangt mindestens 37.1.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.krisper.radio"
        // Android 14 ist das aelteste unterstuetzte System.
        minSdk = 34
        targetSdk = 37
        versionCode = versionCodeOf(radioVersion)
        versionName = radioVersion.removePrefix("v")
        androidResources { localeFilters += listOf("de") }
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
            // Derselbe Schluessel wie jede Installation, sonst nimmt Android das Update nicht.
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
        // Mit CI=true ist jede Warnung ein Fehler.
        allWarningsAsErrors = providers.environmentVariable("CI").isPresent
    }
}

// Jede direkte Abhaengigkeit in der neuesten stabilen Fassung ("+"). Eine
// Vorabversion, die eine fremde Bibliothek fest verlangt, bleibt erlaubt.
val unstable = Regex("(?i).*[.-](alpha|beta|rc|dev|eap|snapshot|m\\d).*")
configurations.configureEach {
    val conf = this
    resolutionStrategy.componentSelection.all {
        val ours = conf.allDependencies.any {
            it.group == candidate.group && it.name == candidate.module && it.version == "+"
        }
        if (ours && unstable.matches(candidate.version)) reject("keine stabile Fassung")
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
    // Auf dem Geraet Teil von Android, in den Unit-Tests sonst nur Attrappen.
    testImplementation("org.json:json:+")
}
