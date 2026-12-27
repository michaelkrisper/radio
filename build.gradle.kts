// Nothing is pinned: every plugin and library in its latest stable version. If a
// new version breaks something, the code is adapted instead of holding it back.
buildscript {
    configurations.classpath {
        resolutionStrategy.componentSelection.all {
            // Only the plugins themselves; what AGP brings along stays as it is.
            if (candidate.module.endsWith(".gradle.plugin") &&
                Regex("(?i).*[.-](alpha|beta|rc|dev|eap|snapshot|m\\d).*").matches(candidate.version)
            ) {
                reject("not a stable version")
            }
        }
    }
}

plugins {
    id("com.android.application") version "+" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "+" apply false
}
