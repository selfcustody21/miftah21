// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "build-logic"
