plugins {
    alias(libs.plugins.pixroost.kmp.library)
    alias(libs.plugins.pixroost.compose)
}

kotlin {
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:library"))
            implementation(project(":shared:designsystem"))
            implementation(libs.compose.components.resources)
        }
        val previewRuntimeMain = create("previewRuntimeMain") {
            dependsOn(commonMain.get())
            dependencies {
                api(project(":shared:sources:previews"))
                implementation(libs.coil.compose.core)
            }
        }
        androidMain.get().dependsOn(previewRuntimeMain)
        getByName("desktopMain").dependsOn(previewRuntimeMain)
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.robolectric)
            implementation(libs.junit)
        }
        getByName("desktopTest").dependencies {
            implementation(project(":shared:app"))
            implementation(libs.compose.ui.test)
            implementation(libs.androidx.sqlite.bundled)
            implementation(compose.desktop.currentOs)
        }
    }
}

compose.resources {
    packageOfResClass = "app.pixroost.feature.library.resources"
    publicResClass = false
}
