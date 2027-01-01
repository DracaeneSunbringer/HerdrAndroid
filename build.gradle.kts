import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt) apply false
}

spotless {
    kotlin {
        ratchetFrom("origin/main")
        target(
            "app/src/**/*.kt",
            "connection/src/**/*.kt",
            "hc-protocol/src/**/*.kt",
            "zerotier-android/src/**/*.kt",
        )
        ktlint("1.5.0").setEditorConfigPath(rootProject.file(".editorconfig"))
    }
    kotlinGradle {
        target(
            "*.gradle.kts",
            "app/*.gradle.kts",
            "connection/*.gradle.kts",
            "hc-protocol/*.gradle.kts",
            "zerotier-android/*.gradle.kts",
        )
        ktlint("1.5.0").setEditorConfigPath(rootProject.file(".editorconfig"))
    }
}

subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        allRules = false
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        baseline = file("detekt-baseline.xml")
        parallel = true
    }

    tasks.withType<Detekt>().configureEach {
        jvmTarget = "17"
        reports {
            html.required.set(true)
            xml.required.set(true)
            sarif.required.set(false)
        }
    }
}
