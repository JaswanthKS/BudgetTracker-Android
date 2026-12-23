plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

android {
    namespace = "app.budgettracker.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.budgettracker.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 17
        versionName = "1.2.0"
        // crash reports only from builds people actually use, not from Android Studio runs
        manifestPlaceholders["crashlyticsEnabled"] = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["crashlyticsEnabled"] = false
        }
        release {
            // R8: strips unused code and resources, so the Play download is much smaller and starts faster
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Same shrunk build as release, but signed with the debug key so it installs from Android Studio
        // for testing (Google sign-in works because the debug key's SHA-1 is registered in Firebase).
        create("releaseTest") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.maxHeapSize = "3g" } } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    // installs the startup profiles that Compose and other libraries ship, so first launch isn't janky
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Home-screen widget
    implementation("androidx.glance:glance-appwidget:1.1.1")

    // Firebase: Google sign-in + Firestore cloud sync (works offline, syncs when back online)
    implementation(platform("com.google.firebase:firebase-bom:33.13.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-crashlytics")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // "Sign in with Google" via Android Credential Manager
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Receipts: permission for the app's own hidden folder in the person's Google Drive (drive.appdata),
    // and reading a photo's rotation so receipts are saved upright
    implementation("com.google.android.gms:play-services-auth:21.4.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    testImplementation("junit:junit:4.13.2")
    // the real JSON and file code in unit tests, without a phone
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    // store screenshots only (StoreShots)
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
}
