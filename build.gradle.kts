// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    id("miftah21.permission-check") apply false
}

// satochip-lib asks for an older version. Its files stay unchanged, so the version is set here, for everything.
val bouncyCastle = libs.bouncycastle.get().toString()
allprojects {
    configurations.configureEach { resolutionStrategy.force(bouncyCastle) }
}
