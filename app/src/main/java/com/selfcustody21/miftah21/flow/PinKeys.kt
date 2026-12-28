// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

/** The characters on the PIN keyboard, row by row. The space has its own key. */
object PinKeys {
    val Letters = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
    val Capitals = Letters.map { it.uppercase(java.util.Locale.ROOT) }

    // Eight in a row, so each key is wider than a letter key.
    val Symbols = listOf("!\"#$%&'(", ")*+,-./:", ";<=>?@[\\", "]^_`{|}~")
    const val SPACE = ' '
}
