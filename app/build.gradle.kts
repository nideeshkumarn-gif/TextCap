import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.textcap.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.textcap.app"
        minSdk = 28
        targetSdk = 35
        // Version number = minutes since 1 Jan 2025, so every build (GitHub or PC) is newer than the
        // last and installs over it as a normal update — documents and settings are kept.
        val minutes = ((System.currentTimeMillis() - 1735689600000L) / 60000L).toInt()
        versionCode = 1000 + minutes
        val fmt = SimpleDateFormat("yyyy.MM.dd-HHmm", Locale.US)
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"))
        val stamp = fmt.format(Date())
        versionName = "2.$stamp"
    }

    // One fixed signing key (app/debug.keystore) for builds on GitHub and on the PC,
    // so every new APK installs over the previous one.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Signed with the debug key so the APK installs directly on your phone.
            // Replace with your own key before publishing on the Play Store.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // On-device OCR (model bundled in the app, works offline)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Google sign-in permission for uploading to Google Drive
    implementation("com.google.android.gms:play-services-auth:21.2.0")
}
