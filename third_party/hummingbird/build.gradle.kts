// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

// Miftah21's own build file. The upstream one needs plugins for publishing and does not work with this Gradle.
// Everything in "src" is unchanged. See third_party/README.md.
plugins {
    `java-library`
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 11
    options.encoding = "UTF-8"
}

dependencies {
    // "api": the parts of an animated QR code can throw an exception of this library.
    api(libs.cbor)
    testImplementation(libs.junit)
}
