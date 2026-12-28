// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.about

/** Someone else's work inside Miftah21. [file] is its license text, a copy of the same file in the folder "licenses". */
enum class OtherWork(val title: String, val license: String, val file: String) {
    SATOCHIP("satochip-lib", APACHE, "satochip-lib/LICENSE"),
    BOUNCY_CASTLE("Bouncy Castle", "Bouncy Castle License (MIT)", "bouncycastle/LICENSE"),
    HUMMINGBIRD("Hummingbird", APACHE, "hummingbird/LICENSE"),
    UR_KIT("URKit", "BSD-2-Clause Plus Patent", "hummingbird/LICENSE (URKit)"),
    CBOR("cbor-java", APACHE, "cbor/LICENSE"),
    ZXING("ZXing", APACHE, "zxing/LICENSE"),
    ANDROID_X("AndroidX and Jetpack Compose", APACHE, APACHE_FILE),
    KOTLIN("Kotlin and coroutines", APACHE, APACHE_FILE),
    SMALL_PARTS("Guava ListenableFuture and JSpecify", APACHE, APACHE_FILE),
    WORD_LIST("BIP39 English word list", "MIT License", "bip39/LICENSE"),
    INTER("Inter font", OFL, "fonts/Inter-OFL.txt"),
    ALMARAI("Almarai font", OFL, "fonts/Almarai-OFL.txt"),
    JET_BRAINS_MONO("JetBrains Mono font", OFL, "fonts/JetBrainsMono-OFL.txt"),
}

/** The license of Miftah21 itself, its full text, and the notice with the terms about names, logos and icon. */
const val OWN_LICENSE = "GNU GPL, version 3"
const val OWN_LICENSE_FILE = "miftah21/GPL-3.0.txt"
const val OWN_NOTICE_FILE = "miftah21/NOTICE.txt"

private const val APACHE = "Apache License 2.0"
private const val APACHE_FILE = "Apache-2.0.txt"
private const val OFL = "SIL Open Font License 1.1"
