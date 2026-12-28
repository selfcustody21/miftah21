// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.NameRules

/** The name on a card. Any language, as UTF-8. Empty means: no name. */
object LabelRules {
    /** What the card has room for. Many letters need more than one byte. */
    const val MAX_BYTES = 64

    fun bytes(label: String): ByteArray = label.toByteArray(Charsets.UTF_8)

    fun isValid(label: String) =
        bytes(label).size <= MAX_BYTES && label == NameRules.visible(label) && !NameRules.looksSecret(label)
}

object PinRules {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 16

    /** 4 to 16 printable ASCII characters. A wiped PIN is all zeros, so it is never valid. */
    fun isValid(pin: ByteArray): Boolean =
        pin.size in MIN_LENGTH..MAX_LENGTH && pin.all { it in 0x20..0x7E }
}
