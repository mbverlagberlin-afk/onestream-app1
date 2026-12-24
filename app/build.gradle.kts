plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun prop(name: String, fallback: String) = project.findProperty(name) as String? ?: fallback

android {
    namespace = "de.onemultimedia.onestream"
    compileSdk = 36

    defaultConfig {
        // Paketname und Schlüssel müssen bleiben, sonst bekommen installierte OneStream-Apps kein Update
        applicationId = "de.onemultimedia.onestream"
        minSdk = 26
        targetSdk = 36
        versionCode = prop("appVersionCode", "1").toInt()
        versionName = prop("appVersionName", rootProject.file("VERSION").readText().trim())
        // Nur für den automatischen Test: eigener Server für Anmeldung und Updates
        val loginApi = prop("loginApi", "https://oneberlinmedia.de/wp-json/oneberlin-app/v1/")
        val updateApi = prop("updateApi", "https://api.github.com/repos/mbverlagberlin-afk/onestream-app1/releases/latest")
        buildConfigField("String", "LOGIN_API", "\"$loginApi\"")
        buildConfigField("String", "UPDATE_API", "\"$updateApi\"")
        manifestPlaceholders["cleartext"] = updateApi.startsWith("http://").toString()
    }

    signingConfigs {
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
            signingConfig = signingConfigs.getByName("release")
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
}
