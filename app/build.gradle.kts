import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun prop(name: String, fallback: String) = project.findProperty(name) as String? ?: fallback

// 2.4.0 ergibt für den Play Store den Versionscode 20400
fun playCode(v: String) = v.split(".").map { it.toInt() }.let { (a, b, c) -> a * 10000 + b * 100 + c }

val play = project.hasProperty("play")

android {
    namespace = "de.onemultimedia.onestream"
    compileSdk = 36

    defaultConfig {
        // Paketname und Schlüssel müssen bleiben, sonst bekommen installierte OneStream-Apps kein Update
        applicationId = "de.onemultimedia.onestream"
        minSdk = 26
        targetSdk = 36
        versionCode = prop("appVersionCode", if (play) "${playCode(rootProject.file("VERSION").readText().trim())}" else "1").toInt()
        versionName = prop("appVersionName", rootProject.file("VERSION").readText().trim())
        // Nur für den automatischen Test: eigener Server für Anmeldung und Updates
        val loginApi = prop("loginApi", "https://oneberlinmedia.de/wp-json/oneberlin-app/v1/")
        val updateApi = prop("updateApi", "https://api.github.com/repos/mbverlagberlin-afk/onestream-app1/releases/latest")
        buildConfigField("String", "LOGIN_API", "\"$loginApi\"")
        buildConfigField("String", "UPDATE_API", "\"$updateApi\"")
        manifestPlaceholders["cleartext"] = updateApi.startsWith("http://").toString()
    }

    // gradle bundleRelease -Pplay baut die Fassung für den Play Store
    sourceSets.getByName("main").java.srcDir(if (play) "src/play/java" else "src/web/java")
    if (!play) for (t in listOf("debug", "release")) sourceSets.getByName(t).manifest.srcFile("src/web/AndroidManifest.xml")

    signingConfigs {
        create("play") {
            // Eigener Hochlade-Schlüssel für die Play Console, liegt nie im Repository
            val p = Properties().apply { rootProject.file("play-key.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
            if (p.isNotEmpty()) {
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
        create("release") {
            storeFile = rootProject.file("release.keystore")
            storePassword = "oneclean-release"
            keyAlias = "oneclean"
            keyPassword = "oneclean-release"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = if (play) signingConfigs.getByName("play").takeIf { it.storeFile != null } else signingConfigs.getByName("release")
        }
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    if (play) implementation("com.google.android.play:app-update:2.1.0")
}
