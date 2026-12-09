plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.pispark.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.pispark.app"
        minSdk = 30
        targetSdk = 37
        // Releases number themselves from CI (release.yml); a local build is 1, so any release updates it.
        versionCode = providers.environmentVariable("VERSION_CODE").orNull?.toInt() ?: 1
        versionName = providers.environmentVariable("VERSION_NAME").orNull ?: "${rootProject.file("../VERSION").readText().trim()}-dev"
    }

    // The release key lives only in CI secrets and with the owner, never in the repository (SECURITY.md).
    // Without it, a release build stays unsigned.
    val keystore = providers.environmentVariable("ANDROID_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storeType = "PKCS12"
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        debug {
            // Only a debug build opens plain-HTTP loopback addresses: a PiSpark on this computer, through `adb reverse`.
            buildConfigField("boolean", "LOOPBACK_HTTP", "true")
        }
        release {
            buildConfigField("boolean", "LOOPBACK_HTTP", "false")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = true
        // Dependabot brings new versions as reviewed pull requests; lint shouldn't fail a build because one exists.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.biometric)
    implementation(libs.webkit)
    implementation(libs.serialization.json)
    // Scanning a pairing code: CameraX for the camera, ZXing to read the QR code. Neither needs Google services.
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    // App and agent icons are SVG or PNG from each server: Coil draws both (its SVG decoder), fetched by the app itself.
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    // The home-screen widget, in Compose like the rest of the app (the person chose Glance).
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    // Glance pulls in WorkManager 2.7, whose old database is stripped from a shrunk release build and crashes it
    // at start: the current WorkManager keeps what it needs.
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
}
