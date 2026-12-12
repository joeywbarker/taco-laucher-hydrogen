plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.pockettaco.salsa"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pockettaco.salsa"
        minSdk = 29
        targetSdk = 35
        // GitHub passes in its build number so every build gets a new version (1.0.<number>).
        // The +300 offset is from the Dec 2026 overhaul merge: the old taco-launcher repo
        // shipped up to v1.0.272 while this code base was at v1.0.37, and Android refuses
        // to install a lower version over a higher one. Offset keeps every update
        // installable over either old build, settings intact. Do not remove it.
        val build = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionCode = 300 + build
        versionName = "1.0.${300 + build}"
    }

    // A fixed signing key kept in the repo. Without it, GitHub makes a new
    // random key on every build, Android refuses to install the update over
    // the old app, and you'd have to uninstall (losing all settings) each time.
    //
    // For public releases, a private key is used instead when GitHub provides it (the
    // RELEASE_KEYSTORE_* secrets). Without those secrets, builds keep using the debug key.
    val releaseStore = System.getenv("RELEASE_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseStore != null) create("private") {
            storeFile = releaseStore
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            keyAlias = "taco"
            keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        debug {
            signingConfig = if (releaseStore != null) signingConfigs.getByName("private") else signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // For the Play Store bundle: the private key when GitHub provides it.
            signingConfig = if (releaseStore != null) signingConfigs.getByName("private") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.android.billingclient:billing-ktx:8.0.0")
    implementation("com.google.android.play:app-update:2.1.0")
    implementation("com.google.android.play:app-update-ktx:2.1.0")

    // Plain JVM unit tests for the pure logic (names, ROM sorting, placement maths,
    // backup format, settings defaults). org.json is stubbed in the Android jar used
    // by unit tests, so the real library is added for the backup round-trip test.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
