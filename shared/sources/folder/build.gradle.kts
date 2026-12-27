plugins {
    alias(libs.plugins.pixroost.kmp.library)
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:sources:api"))
            api(project(":shared:sources:previews"))
        }
        getByName("desktopTest").dependencies {
            implementation(project(":shared:library"))
            implementation(project(":shared:sources:gallery"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
