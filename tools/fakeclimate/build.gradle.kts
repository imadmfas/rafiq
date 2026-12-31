plugins { alias(libs.plugins.android.application) }

// For the emulator test only: a stand-in for the car's climate screen, with the same package and button names, that logs what is pressed.
android {
    namespace = "com.byd.airconditioning"
    compileSdk { version = release(37) }
    defaultConfig { applicationId = "com.byd.airconditioning"; minSdk = 24; targetSdk = 28; versionCode = 1; versionName = "fake" }
    lint { checkReleaseBuilds = false }
}
