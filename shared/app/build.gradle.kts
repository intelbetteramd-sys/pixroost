// App shell: Koin setup, the navigation model and the root screen that apps/* host.
// Feature modules (shared/feature/*) do not know each other; this module will connect them.
plugins {
    alias(libs.plugins.pixroost.kmp.library)
    alias(libs.plugins.pixroost.compose)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared:core"))
            api(project(":shared:library"))
            api(project(":shared:sources:previews"))
            implementation(project(":shared:designsystem"))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.navigation3.ui)
            implementation(libs.lifecycle.viewmodel.navigation3)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.serialization.json)
        }
        getByName("desktopTest").dependencies {
            implementation(project(":shared:sources:testing"))
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
        }
    }
}

compose.resources {
    packageOfResClass = "app.pixroost.app.resources"
    publicResClass = false
}
