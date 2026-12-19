plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "tv.glass.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "tv.glass.launcher"
        minSdk = 26
        targetSdk = 30          // Android 11 behaviour on the ZTE B866F
        versionCode = 1
        versionName = "1.0.0"
        // Pure Kotlin/Java, no native code: one APK runs on armeabi-v7a, arm64 and x86.
    }

    signingConfigs {
        create("release") {
            // Self-signed key shipped for convenience. Replace for any public distribution.
            storeFile = file("../keystore/release.jks")
            storePassword = "glasslauncher"
            keyAlias = "glass"
            keyPassword = "glasslauncher"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { abortOnError = false }
}

dependencies {
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
