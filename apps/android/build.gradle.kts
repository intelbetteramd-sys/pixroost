plugins {
    alias(libs.plugins.pixroost.android.application)
}

base {
    // APK files are named pixroost-debug.apk and so on, which is easier to find in Telegram.
    archivesName = "pixroost"
}

android {
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    defaultConfig {
        applicationId = "app.pixroost"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":shared:app"))
    implementation(project(":shared:core"))
    implementation(project(":shared:designsystem"))
    implementation(project(":shared:database"))
    implementation(project(":shared:feature:library"))
    implementation(project(":shared:sources:gallery"))
    implementation(project(":shared:sources:previews"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation("androidx.lifecycle:lifecycle-viewmodel:${libs.versions.androidxLifecycle.get()}")
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.sqlite.framework)
}
