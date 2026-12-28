// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.text.Normalizer
import java.util.Locale

/** For the names of saved vaults and cards. They are not secrets, and may be in any language. */
object NameRules {
    /** Fewer words of the list can be a normal name, such as "Family gift card". */
    private const val SEED_WORDS = 6
    private const val MAX_SUGGESTED = 100

    private val NOT_A_LETTER = Regex("[^\\p{L}]+")
    private val SECRETS = listOf(
        // A private key for one address, also with a password (BIP38).
        Regex("\\b([5KL][1-9A-HJ-NP-Za-km-z]{50,51}|6P[1-9A-HJ-NP-Za-km-z]{56})\\b"),
        Regex("\\b[0-9a-fA-F]{64}\\b"),
        // The numbers of a SeedQR code.
        Regex("[0-9]{48}"),
    )

    /** One line, without hidden characters. They could make two different names look the same. */
    fun visible(text: String): String = text
        .map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }
        .filterNot { it.category == CharCategory.FORMAT }
        .joinToString("")

    /** How a name is kept. The same letters are always the same bytes. */
    fun clean(text: String): String = Normalizer.normalize(visible(text), Normalizer.Form.NFC).trim()

    /** A seed phrase, or a part of one, or a private key. It cannot find everything. */
    fun looksSecret(text: String): Boolean {
        var inARow = 0
        for (word in text.lowercase(Locale.ROOT).split(NOT_A_LETTER)) {
            if (word.isEmpty()) continue
            inARow = if (EnglishWords.all.binarySearch(word) >= 0) inARow + 1 else 0
            if (inARow == SEED_WORDS) return true
        }
        return Vault.hasPrivateKey(text) || SECRETS.any { it.containsMatchIn(text) }
    }

    /** The name in a QR code, when it is good enough to start with. The user can change it, and must when it is too long. */
    fun suggestion(text: String): String? =
        clean(text).takeIf { it.isNotEmpty() && it.length <= MAX_SUGGESTED && '\uFFFD' !in it && !looksSecret(it) }
}
