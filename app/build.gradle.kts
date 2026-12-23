plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.nopethedev.riftsolo"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nopethedev.riftsolo"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "1.3.0-beta"
    }

    // One fixed key for every build (local and GitHub Actions), so a new APK installs over the old one. Without it each
    // machine signs with its own random debug key and Android refuses the update ("conflicts with an existing package").
    signingConfigs {
        getByName("debug") {
            storeFile = file("signing/rift-solo-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipe Extractor uses newer java.* APIs than old Android versions ship. It needs the "nio" flavour of the
        // library: the plain one leaves out URLEncoder/URLDecoder, which crashes Android 12 and older (most TVs).
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures { compose = true }
    // The website-style Watch screens, shared with the desktop app (both compile the same Compose sources).
    sourceSets { getByName("main") { java.srcDir("../watch-ui/kotlin") } }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core"))
    implementation(libs.liquidglass)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.newpipe.extractor)
    implementation(libs.media3.hls)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}

// Robolectric downloads the Android framework jar at test time; use the same Maven Central mirror as the build.
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
    maxHeapSize = "3g"
    // Opt-in test against the real public Lavalink nodes: -PliveNodes
    if (project.hasProperty("liveNodes")) systemProperty("liveNodes", "true")
}
