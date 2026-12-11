plugins {
    alias(libs.plugins.pixroost.kmp.library)
}

// Coil supplies skiko-awt, while the test JVM also needs the matching host native library.
val skikoTestOs = when {
    System.getProperty("os.name").startsWith("Windows", ignoreCase = true) -> "windows"
    System.getProperty("os.name").startsWith("Mac", ignoreCase = true) -> "macos"
    else -> "linux"
}
val skikoTestArch = when (System.getProperty("os.arch")) {
    "aarch64", "arm64" -> "arm64"
    else -> "x64"
}

kotlin {
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:sources:api"))
        }
        val previewRuntimeMain = create("previewRuntimeMain") {
            dependsOn(commonMain.get())
            dependencies {
                api(libs.coil.core)
            }
        }
        androidMain.get().dependsOn(previewRuntimeMain)
        getByName("desktopMain").dependsOn(previewRuntimeMain)
        getByName("desktopTest").dependencies {
            implementation(libs.kotlinx.coroutines.test)
            runtimeOnly(
                "org.jetbrains.skiko:skiko-awt-runtime-$skikoTestOs-$skikoTestArch:${libs.versions.skikoForCoil.get()}",
            )
        }
    }
}
