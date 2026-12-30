// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("miftah21.permission-check")
}

android {
    namespace = "com.selfcustody21.miftah21"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.selfcustody21.miftah21"
        minSdk = 26
        targetSdk = 37
        // Goes up with every build that is given out. Never down.
        versionCode = 12
        versionName = "0.1.0-beta.1"
        // Android's own test tools, without another library.
        testInstrumentationRunner = "com.selfcustody21.miftah21.TapScreensOnEmulator"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The made-up card and phone, for the tests on the computer and in an emulator.
    sourceSets {
        getByName("test").kotlin.directories.add("src/testShared/java")
        getByName("androidTest").kotlin.directories.add("src/testShared/java")
    }

    // The license texts, for the screen "Third-party licenses".
    sourceSets.getByName("main").assets.directories.add("../licenses")

    // The card library brings certificates, also test ones. Miftah21 uses only its own list, KnownMakers.
    packaging {
        resources.excludes += "cert/**"
    }

    // A release is built without a signature. It is signed later, on another computer. Nothing about the key belongs here.
    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
        }
    }

    // A list of libraries that only Google can read. Not needed, and nobody else could check it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(project(":satochip-lib"))
    // Puts the parts of an animated QR code together. Plain Java, works offline, and needs no permission.
    implementation(project(":hummingbird"))
    // Draws QR codes. Plain Java, works offline, and needs no permission.
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
}
