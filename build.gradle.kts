// Plugins are declared here once, so every module and build-logic share one version of each.
plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room3) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
}

// Style and static analysis run once over the whole repository, so a new module is covered
// without extra setup. `check` depends on both.
// Spotless reads .editorconfig but not ktlint_code_style from it, so the style is repeated here.
val ktlintStyle = mapOf("ktlint_code_style" to "intellij_idea")

spotless {
    kotlin {
        // Exclude generated directories during traversal, before KSP can recreate them in parallel.
        target(
            fileTree(rootDir) {
                include("**/*.kt")
                exclude("**/build/**", "**/.gradle/**")
            },
        )
        ktlint(libs.versions.ktlint.get())
            .editorConfigOverride(ktlintStyle)
            .customRuleSets(listOf("io.nlopez.compose.rules:ktlint:${libs.versions.composeRules.get()}"))
    }
    kotlinGradle {
        target(
            fileTree(rootDir) {
                include("**/*.kts")
                exclude("**/build/**", "**/.gradle/**")
            },
        )
        ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintStyle)
    }
}

detekt {
    source.setFrom(
        fileTree(rootDir) {
            include("apps/*/src/**/*.kt", "shared/**/src/**/*.kt", "build-logic/*/src/**/*.kt")
            exclude("**/build/**")
        },
    )
    config.setFrom("config/detekt.yml")
    buildUponDefaultConfig = true
    parallel = true
}

// One coverage report for all shared modules: ./gradlew koverHtmlReport
dependencies {
    // Nested module groups such as :shared:sources have no build script or coverage variant.
    subprojects.filter { it.path.startsWith(":shared:") && it.buildFile.isFile }.forEach { kover(project(it.path)) }
}
