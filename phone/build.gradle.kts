plugins {
    alias(libs.plugins.android.application)
}

// «عماد بي واي دي» for the phone: scans the car's QR code and controls the car over the same Wi-Fi or the internet.
android {
    namespace = "com.imadbyd.phone"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        applicationId = "com.imadbyd.phone"
        minSdk = 24
        targetSdk = 35
        versionCode = 110
        versionName = "1.1.0"
    }
    signingConfigs {
        // The car app's key, so that builds from here install over each other.
        create("shared") {
            storeFile = file("../app/signing/bydmosul.jks")
            storePassword = "bydmosul"
            keyAlias = "byd"
            keyPassword = "bydmosul"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("shared")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { buildConfig = true }
    defaultConfig {
        // Another relay for a test on an emulator: -Pimadbyd.relays=tcp:10.0.2.2:18831
        buildConfigField("String", "RELAYS", "\"${findProperty("imadbyd.relays") ?: ""}\"")
    }
    sourceSets.getByName("main").java.directories.add("../link/src")
    lint { checkReleaseBuilds = false }
}

dependencies {
    // Reads the car's QR code with the camera (Apache-2.0).
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // The scanner uses it and does not bring it along: without it the scan screen crashes.
    implementation("androidx.core:core:1.15.0")
}
