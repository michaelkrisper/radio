// Nichts gepinnt: jedes Plugin und jede Bibliothek in der
// neuesten stabilen Fassung. Bricht eine neue Version etwas, wird der Code
// angepasst, nicht die Version festgehalten.
buildscript {
    configurations.classpath {
        resolutionStrategy.componentSelection.all {
            // Nur die Plugins selbst; was AGP fest mitbringt, bleibt, wie es ist.
            if (candidate.module.endsWith(".gradle.plugin") &&
                Regex("(?i).*[.-](alpha|beta|rc|dev|eap|snapshot|m\\d).*").matches(candidate.version)
            ) {
                reject("keine stabile Fassung")
            }
        }
    }
}

plugins {
    id("com.android.application") version "+" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "+" apply false
}
