plugins {
    alias(libs.plugins.pixroost.kmp.library)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(project(":shared:database"))
            api(project(":shared:sources:api"))
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
        }
        getByName("desktopTest").dependencies {
            implementation(project(":shared:sources:testing"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
