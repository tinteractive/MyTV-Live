plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.gitlab.arturbosch.detekt")
}
import java.util.Properties

// Release signing credentials live in ../private/keys (git-ignored) or MTL_* env vars.
val signing = Properties().apply {
    val f = rootProject.file("../private/keys/signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun sig(k: String, env: String): String? = System.getenv(env) ?: signing.getProperty(k)

android {
    namespace = "com.tinteractive.mytvlive"
    // 37.1: the Compose libraries from BOM 2026.12.00 on are compiled against it.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    defaultConfig {
        applicationId = "com.tinteractive.mytvlive"
        minSdk = 26
        targetSdk = 36
        // Version: <year>.<month>.<build>, the month in two digits and the build counted from 0 in every month
        // (2027.01.0, 2027.01.1, …, 2027.02.0); the code follows from it (2027.01.2 -> 2027010002), always increasing.
        val appVersion = "2026.12.4"
        versionName = appVersion
        versionCode = appVersion.split('.').map { it.toInt() }.let { (y, m, b) -> y * 1_000_000 + m * 10_000 + b }
        // Where updates come from: "owner/repo" of the public GitHub releases; the app's own repository unless set otherwise.
        val updateRepo = System.getenv("MTL_UPDATE_REPO") ?: (project.findProperty("mtl.updateRepo") as String?) ?: "tinteractive/MyTV-Live"
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }
    signingConfigs {
        create("release") {
            sig("storeFile", "MTL_STORE_FILE")?.let {
                storeFile = rootProject.file("../$it").takeIf { f -> f.exists() } ?: file(it)
                storePassword = sig("storePassword", "MTL_STORE_PASSWORD")
                keyAlias = sig("keyAlias", "MTL_KEY_ALIAS")
                keyPassword = sig("keyPassword", "MTL_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed only when a key is configured; without one (a fork, CI) the release APK is simply unsigned.
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
    }
    lint {
        // Everything lint reports as an error stops the build.
        abortOnError = true
        checkDependencies = false
        lintConfig = file("lint.xml")
        // Versions are kept current on purpose, not by failing a build.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources {
        // Only the app's own languages (libraries ship dozens more, which would half-translate other languages).
        // Resource-folder names, one per values-* folder with texts (LanguagesTest checks they match).
        localeFilters += listOf("en", "nl", "de", "fr", "es", "it", "pt")
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // Installs the Compose libraries' baseline profiles on sideloaded installs (no Play Store to do it).
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Live playback: ExoPlayer with HLS (MPEG-TS streams are built in).
    implementation("androidx.media3:media3-exoplayer:1.10.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.10.1")
    // QR code to the phone page (adding a subscription from a phone).
    implementation("com.google.zxing:core:3.5.4")

    testImplementation("junit:junit:4.13.2")
    // org.json in plain JVM tests (on the TV it is part of Android).
    testImplementation("org.json:json:20261213")
    // An XML pull parser in plain JVM tests (on the TV it is part of Android).
    testImplementation("net.sf.kxml:kxml2:2.3.0")
}

// Static analysis of the Kotlin sources. New findings fail the build.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("detekt.yml"))
    source.setFrom("src/main/kotlin", "src/test/kotlin")
    parallel = true
}
