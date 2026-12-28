// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "miftah21"
include(":app")

// Unchanged upstream source. See third_party/README.md.
include(":satochip-lib")
project(":satochip-lib").projectDir = file("third_party/satochip-lib")
include(":hummingbird")
project(":hummingbird").projectDir = file("third_party/hummingbird")
