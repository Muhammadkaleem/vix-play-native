import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.baselineprofile)
}

// Release signing credentials are read from keystore.properties (git-ignored) so no
// passwords live in tracked files. If the file is absent (e.g. debug-only work or CI
// without secrets), the release signingConfig is simply not created and release builds
// fall back to unsigned — nothing breaks.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.devbytes.vixplayer.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.devbytes.vixplayer.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 90
        versionName = "3.6.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // AdMob test devices: team phones get test ads even on release builds, so nobody
        // generates invalid traffic on the live units. Comma-separated hashed IDs (logcat prints
        // the hash on first ad request) under `admob.testDeviceIds` in the untracked
        // local.properties; empty when absent.
        val localProps = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        buildConfigField(
            "String",
            "AD_TEST_DEVICE_IDS",
            "\"${localProps.getProperty("admob.testDeviceIds", "")}\"",
        )
        // Debug builds only: `ump.debugGeography=eea` (or `us`) in local.properties makes Google's
        // consent service treat this device as in the EEA (or a regulated US state), so those
        // privacy messages can be checked from elsewhere.
        buildConfigField("String", "UMP_DEBUG_GEOGRAPHY", "\"${localProps.getProperty("ump.debugGeography", "")}\"")
        // OpenSubtitles.com API key for online subtitle search (`opensubtitles.apiKey` in the
        // untracked local.properties). Blank → the "Search online" row isn't shown.
        buildConfigField("String", "OPENSUBTITLES_API_KEY", "\"${localProps.getProperty("opensubtitles.apiKey", "")}\"")
    }

    // Where the build is sold. Play carries AdMob and the rewarded "Pro" tier; the Amazon
    // Appstore rejects apps with ad-network libraries, so that build has no ads, no consent SDK
    // and no Pro (Pro only removes ads). Ad code lives in src/play; src/amazon has no-op twins.
    flavorDimensions += "store"
    productFlavors {
        create("play") {
            dimension = "store"
            isDefault = true
            buildConfigField("boolean", "HAS_ADS", "true")
        }
        create("amazon") {
            dimension = "store"
            buildConfigField("boolean", "HAS_ADS", "false")
        }
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Signed only when keystore.properties is present; otherwise unsigned. -PciDebugSigning
            // (CI's smoke test, or checking a release build over a debug install) signs with the
            // debug key instead. Never used for an upload.
            signingConfig = if (project.hasProperty("ciDebugSigning")) signingConfigs.getByName("debug")
                else signingConfigs.findByName("release")
            // R8 shrinks and optimises (renaming is off — see proguard-rules.pro). A smaller
            // download and faster code; scripts/release/check_dex.py still runs on the result.
            // -PnoR8 builds without it, to tell an R8 problem from any other release-only one.
            isMinifyEnabled = !project.hasProperty("noR8")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Bundle native debug symbols (mmkv/BouncyCastle/etc.) so Play can symbolicate
            // native crashes/ANRs. Lives in bundle metadata — does not affect user download size.
            ndk {
                debugSymbolLevel = "FULL"
            }
            configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
                // Names aren't obfuscated, but R8 inlines and merges code, so line numbers need
                // the mapping file to be exact. Upload it when building on a machine with a
                // network (-PuploadMapping); off by default so offline release builds work.
                mappingFileUploadEnabled = project.hasProperty("uploadMapping")
                // Native crashes are captured by firebase-crashlytics-ndk. Symbol upload for
                // precise native symbolication can be turned on later (it adds a network step to
                // release assembly); Play already receives FULL debug symbols for Android vitals.
                nativeSymbolUploadEnabled = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // SMBJ uses java.time / java.nio APIs that need desugaring below API 26.
        isCoreLibraryDesugaringEnabled = true
    }
    // Room's exported schemas, readable by MigrationTest as test assets.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Lists the translated languages (values-hi, -ur, -es, -pt, -in) so Android 13+ offers
    // a per-app language under System settings › Apps › VixPlay › Language.
    androidResources {
        generateLocaleConfig = true
    }
}

// One profile for both stores (the Play-only ad classes in it are simply unused on Amazon),
// regenerated with ./gradlew :app:generatePlayReleaseBaselineProfile — see :baselineprofile.
baselineProfile {
    mergeIntoMain = true
}

dependencies {
    // Installs the Baseline Profile on devices without Play's cloud profiles (sideloads, Amazon).
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.exoplayer.rtsp)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    // FFmpeg audio-decoder extension, built by scripts/build-ffmpeg-aar.sh (LGPL, audio
    // only, AC3/DTS excluded — see app/libs/media3-decoder-ffmpeg-BUILD-INFO.txt). Must be
    // rebuilt whenever the media3 version changes.
    implementation(files("libs/media3-decoder-ffmpeg-1.6.1.aar"))
    implementation(libs.androidx.media3.decoder)
    // Styled ASS/SSA subtitles through libass (see player/subtitle/AssSupport.kt). ass-media asks
    // for media3-effect 1.6.0; pinning it to our Media3 version keeps every module in step.
    implementation(libs.ass.media)
    implementation(libs.ass.kt)
    implementation(libs.androidx.media3.effect)
    // Home-screen widget (Continue watching), drawn with Glance.
    implementation(libs.androidx.glance.appwidget)
    // Chromecast (Default Media Receiver) + the on-phone HTTP server that feeds it local files.
    implementation(libs.androidx.media3.cast)
    implementation(libs.androidx.mediarouter)
    implementation(libs.nanohttpd)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // DataStore
    implementation(libs.datastore.preferences)

    // MMKV
    implementation(libs.mmkv)

    // Lifecycle
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)

    // Splash screen
    implementation(libs.core.splashscreen)

    // Coil
    implementation(libs.coil.compose)
    implementation(libs.coil.video)

    // Ads (AdMob) + EEA consent — Google Play build only
    "playImplementation"(libs.play.services.ads)
    "playImplementation"(libs.user.messaging.platform)
    // AdMob mediation: AppLovin, Meta Audience Network and Liftoff Monetize fill what AdMob alone
    // can't. Keys and placements are set in AdMob → Mediation, not in code.
    "playImplementation"(libs.admob.mediation.applovin)
    "playImplementation"(libs.admob.mediation.facebook)
    "playImplementation"(libs.admob.mediation.vungle)

    // Play In-App Review (post-positive-signal review prompt)
    implementation(libs.play.review)
    implementation(libs.play.review.ktx)
    // Play In-App Updates (flexible / immediate update flows)
    implementation(libs.play.app.update)
    implementation(libs.play.app.update.ktx)

    // Firebase Crashlytics — crash, ANR, and native-crash reporting
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.crashlytics.ndk)
    // Other free Firebase products
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.config)
    implementation(libs.firebase.perf)
    implementation(libs.firebase.inappmessaging.display)

    // WorkManager + Hilt worker injection (Library Pulse notifications)
    implementation(libs.work.runtime.ktx)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Network shares (SMB + FTP)
    implementation(libs.smbj)
    implementation(libs.commons.net)
    runtimeOnly(libs.slf4j.nop)
    implementation(libs.security.crypto)
    implementation(libs.kotlinx.serialization.core)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    // Android's org.json is a stub in JVM tests; the real one for parsing tests.
    testImplementation(libs.json)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    // MigrationTest: builds each old schema from app/schemas and runs the migrations on it.
    androidTestImplementation(libs.room.testing)
    // Compose UI tests (gesture tests inject multi-touch with exact timing). The manifest
    // artifact adds the empty test activity to debug builds only.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Amazon build: Firebase Analytics would still bring in the advertising-ID client
// (com.google.android.gms.ads.identifier) and the Privacy Sandbox ads APIs. Amazon's review
// flags ad libraries by package, and with ID collection off (src/amazon manifest) neither is
// used, so they are left out — Firebase documents this exclusion for apps that must not read
// the advertising ID.
configurations.configureEach {
    if (name.startsWith("amazon")) {
        exclude(group = "com.google.android.gms", module = "play-services-ads-identifier")
        exclude(group = "androidx.privacysandbox.ads")
    }
}
// Release bundles: fail the build if D8 may have miscompiled a method — one that takes arguments
// and uses more than 256 registers (3.4.7 (85) shipped such a PlayerScreen; the verifier rejected
// it on devices and the player crashed). Runs after every bundle<Flavour>Release.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val bundle = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.BUNDLE)
        val suffix = variant.name.replaceFirstChar { it.uppercase() }
        val script = rootProject.file("scripts/release/check_dex.py")
        val check = tasks.register<Exec>("checkDex$suffix") {
            group = "verification"
            description = "Checks the $suffix bundle for methods D8 may have miscompiled."
            inputs.file(bundle)
            inputs.file(script)
            commandLine("python3", "-I", script.absolutePath)
            argumentProviders.add(CommandLineArgumentProvider { listOf(bundle.get().asFile.absolutePath) })
        }
        tasks.matching { it.name == "bundle$suffix" }.configureEach { finalizedBy(check) }
    }
    // Firebase reporting (Analytics, Crashlytics, Performance) only from the builds people install
    // from the stores. Debug builds, test-signed release builds (-PciDebugSigning: the release
    // smoke test, CI's emulator, checking a release build over a debug install) and the Baseline
    // Profile builds send nothing, so test runs don't show up as users, ad loads or crashes.
    // Read by VixPlayApp (BuildConfig) and by the manifest, so it's off from the very first start.
    onVariants { variant ->
        val reporting = variant.buildType == "release" && !project.hasProperty("ciDebugSigning")
        variant.buildConfigFields?.put(
            "REPORTING_ENABLED",
            com.android.build.api.variant.BuildConfigField("boolean", reporting.toString(), "Firebase reporting"),
        )
        variant.manifestPlaceholders.put("firebaseReporting", reporting.toString())
    }
}
