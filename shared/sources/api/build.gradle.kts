plugins {
    alias(libs.plugins.pixroost.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:core"))
            api(libs.kotlinx.io.core)
        }
    }
}
