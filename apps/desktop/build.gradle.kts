import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.pixroost.desktop.application)
}

dependencies {
    implementation(project(":shared:app"))
    implementation(project(":shared:core"))
    implementation(project(":shared:database"))
    implementation(project(":shared:feature:library"))
    implementation(project(":shared:sources:folder"))
    implementation(project(":shared:sources:previews"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    testImplementation(kotlin("test"))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.androidx.sqlite.bundled)
}

tasks.withType<Test>().configureEach {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

compose.desktop {
    application {
        mainClass = "app.pixroost.desktop.MainKt"
        jvmArgs += "--enable-native-access=ALL-UNNAMED"
        // Log level for developer runs: ./gradlew :apps:desktop:run -Ppixroost.logLevel=debug
        // Installers are built without it and log at Info. Read in Main.kt.
        providers.gradleProperty("pixroost.logLevel").orNull?.let { jvmArgs += "-Dpixroost.log.level=$it" }
        nativeDistributions {
            modules("java.desktop")
            // Installers are worked out in spike S-07 (step 1.10).
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Pixroost"
        }
    }
}
