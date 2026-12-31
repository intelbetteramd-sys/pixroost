import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJLinkTask
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    alias(libs.plugins.pixroost.desktop.application)
}

dependencies {
    implementation(project(":shared:app"))
    implementation(project(":shared:designsystem"))
    implementation(project(":shared:core"))
    implementation(project(":shared:database"))
    implementation(project(":shared:feature:library"))
    implementation(project(":shared:sources:folder"))
    implementation(project(":shared:sources:previews"))
    implementation(compose.desktop.currentOs)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.serialization.json)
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

tasks.named<Jar>("jar") {
    exclude("app/pixroost/desktop/video/worker/**")
}

// A worker contains only JDK classes and the small FFM boundary. No app, database, or UI classpath.
val decoderJar by tasks.registering(Jar::class) {
    archiveFileName.set("pixroost-decoder.jar")
    from(tasks.named<JavaCompile>("compileJava").flatMap { it.destinationDirectory }) {
        include("app/pixroost/desktop/video/worker/**")
    }
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

// Exercise the exact packaged runtime in QA without shipping a new executable in ordinary builds.
if (providers.gradleProperty("pixroost.verifyDecoderPackage").orNull == "true") {
    dependencies { runtimeOnly(files(decoderJar)) }
    tasks.withType<AbstractJLinkTask>().configureEach {
        val launcher = if (System.getProperty("os.name").startsWith("Windows")) "java.exe" else "java"
        val image = destinationDir
        val command = javaHome.map { File(it, "bin/$launcher") }
        inputs.file(command)
        doLast {
            val bin = image.get().asFile.toPath().resolve("bin")
            Files.createDirectories(bin)
            Files.copy(command.get().toPath(), bin.resolve(launcher), StandardCopyOption.COPY_ATTRIBUTES)
        }
    }
}

tasks.named<Test>("test") {
    dependsOn(decoderJar)
    inputs.file(decoderJar.flatMap { it.archiveFile })
    systemProperty("pixroost.decoder.jar", decoderJar.get().archiveFile.get().asFile.absolutePath)
    if (providers.gradleProperty("pixroost.videoFixture").isPresent) {
        systemProperty("pixroost.videoFixture", providers.gradleProperty("pixroost.videoFixture").get())
        outputs.upToDateWhen { false }
    }
}
