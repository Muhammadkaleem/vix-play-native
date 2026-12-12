// Records the Baseline Profile for :app — the code run at launch, on Home, the Video tab and
// opening the player — so ART compiles it at install time instead of interpreting it on first
// use. Regenerate after big UI changes, on an emulator or phone (API 33+):
//   ./gradlew :app:generatePlayReleaseBaselineProfile
// The result is written to app/src/playRelease/generated/baselineProfiles and committed.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.devbytes.vixplayer.baselineprofile"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    targetProjectPath = ":app"

    flavorDimensions += "store"
    productFlavors {
        create("play") { dimension = "store" }
        create("amazon") { dimension = "store" }
    }
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.espresso.core)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
