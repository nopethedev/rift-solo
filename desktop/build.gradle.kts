import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Rift Solo for Windows, macOS and Linux: the same engines, cache, taste and sync as the phone (:core), a desktop UI,
// Lavaplayer for audio (pure Java + its bundled natives) and Discord "Listening to" presence.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.mp)
    alias(libs.plugins.kotlin.serialization)
}

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    // The website-style Watch screens, shared with the Android TV app (both compile the same Compose sources).
    sourceSets.named("main") { kotlin.srcDir("../watch-ui/kotlin") }
}

val appVersion = "1.3.0-beta"

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.coil.compose.mp)
    implementation(libs.coil.network)
    implementation(libs.json)
    implementation(libs.lavaplayer)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.nopethedev.riftsolo.desktop.MainKt"
        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")
        nativeDistributions {
            // Files shipped beside the app: CI puts mpv in resources/windows before packaging (see build.yml).
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "Rift Solo"
            // Installers need plain numbers with MAJOR >= 1 (macOS refuses 0.x); the app shows [appVersion]. The 0.x builds were
            // packaged as 1.x, so 1.x is packaged as 2.x to keep upgrading over them (installers refuse a lower version).
            packageVersion = appVersion.substringBefore('-').split('.').map(String::toInt).let { v -> listOf(v[0] + 1, v.getOrElse(1) { 0 }, v.getOrElse(2) { 0 }) }.joinToString(".")
            description = "Music player: search through Lavalink nodes, play straight from the source"
            vendor = "nopethedev"
            licenseFile.set(rootProject.file("LICENSE"))
            // java.net.http and jdk.unsupported are used by OkHttp/NewPipe and Lavaplayer; java.sql by Lavaplayer's deps.
            modules("java.net.http", "jdk.unsupported", "java.sql", "java.naming", "java.management", "jdk.crypto.ec")
            linux { packageName = "rift-solo"; shortcut = true; menuGroup = "AudioVideo"; iconFile.set(project.file("icons/icon.png")) }
            windows { menu = true; shortcut = true; dirChooser = true; upgradeUuid = "8c0f3f3a-2e8b-4f0e-9b1e-5d7a3b9f6c21"; iconFile.set(project.file("icons/icon.ico")) }
            macOS { bundleID = "com.nopethedev.riftsolo"; iconFile.set(project.file("icons/icon.icns")) }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}

tasks.named<ProcessResources>("processResources") {
    // Discord application id for Rich Presence (the "Rift Solo" app); -PdiscordAppId=... or DISCORD_APP_ID override it.
    val discordAppId = listOf(findProperty("discordAppId") as String?, System.getenv("DISCORD_APP_ID"))
        .firstOrNull { !it.isNullOrBlank() } ?: "1574476128092168213"
    inputs.property("discordAppId", discordAppId)
    inputs.property("version", appVersion)
    filesMatching("rift-solo.properties") { expand("version" to appVersion, "discordAppId" to discordAppId) }
}
