// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

plugins {
    `java-gradle-plugin`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    compileOnly(libs.agp.api)
    testImplementation(libs.junit)
}

gradlePlugin {
    plugins.create("permissionCheck") {
        id = "miftah21.permission-check"
        implementationClass = "com.selfcustody21.build.PermissionCheckPlugin"
    }
}
