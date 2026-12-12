# VixPlay release build: R8 shrinks and optimises, but does NOT rename (-dontobfuscate).
#  - Settings, analytics and saved state use enum and class names (ThemeMode.valueOf(…),
#    "creditsalways_…" keys built from names, etc.); renaming would silently reset them.
#  - Crash reports stay readable without a mapping file in most frames.
# Libraries ship their own rules (Media3, FFmpeg extension, libass, MMKV, Firebase, Hilt, Room,
# WorkManager); what's here is only what they miss.
-dontobfuscate

# Line numbers in Crashlytics and Play vitals.
-keepattributes SourceFile,LineNumberTable

# ass-media reads two private fields of Media3's MatroskaExtractor by reflection
# (AssMatroskaExtractor.extractorOutput / subtitleSample). Keep them so the lookup finds them.
-keepclassmembers class androidx.media3.extractor.mkv.MatroskaExtractor {
    *** extractorOutput;
    *** subtitleSample;
}
-keep class io.github.peerless2012.ass.media.** { *; }

# SMBJ (network shares): its event bus (mbassador) finds handlers by annotation at runtime,
# and BouncyCastle registers algorithms by class name.
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn org.slf4j.impl.**
-dontwarn org.apache.commons.net.**

# NanoHTTPD (local server for casting).
-keep class fi.iki.elonen.** { *; }

# Annotation referenced by Play Core KTX that ships with Play services (not on the classpath).
-dontwarn com.google.android.gms.common.annotation.NoNullnessRewrite

# The Amazon build leaves out the advertising-ID client on purpose (no ad libraries); Firebase
# Analytics looks it up at runtime and copes when it is missing.
-dontwarn com.google.android.gms.ads.identifier.**
-dontwarn androidx.privacysandbox.ads.**

# Firebase finds its components through manifest metadata and creates them by reflection; in
# R8 full mode a kept class still loses an unused no-argument constructor, so keep those too
# (without it, Crashlytics and the rest are missing at startup and the app crashes).
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
