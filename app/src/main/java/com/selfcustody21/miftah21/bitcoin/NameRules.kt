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

    private val SPACES = Regex("[\\s\\p{Z}]+")
    private val NOT_A_LETTER = Regex("[^\\p{L}]+")
    private val SECRETS = listOf(
        // A private key for one address, also with a password (BIP38).
        Regex("\\b([5KL][1-9A-HJ-NP-Za-km-z]{50,51}|6P[1-9A-HJ-NP-Za-km-z]{56})\\b"),
        Regex("\\b[0-9a-fA-F]{64}\\b"),
        // The numbers of a SeedQR code.
        Regex("[0-9]{48}"),
    )

    /** Nothing is drawn for them, but Unicode calls them letters, marks or symbols, or did not use them yet. */
    private val HIDDEN = listOf(
        0x00AD..0x00AD, 0x034F..0x034F, 0x115F..0x1160, 0x17B4..0x17B5, 0x180B..0x180F, 0x2060..0x206F, 0x2800..0x2800,
        0x3164..0x3164, 0xFE00..0xFE0F, 0xFFA0..0xFFA0, 0xFFF0..0xFFFB, 0xE0000..0xE0FFF,
    )
    private const val EMOJI_STYLE = 0xFE0F
    private const val KEYCAP = 0x20E3

    /** One line, without hidden characters. They could make two different names look the same. */
    fun visible(text: String): String {
        val line = visibleBefore(text).codePoints().toArray()
        val shown = StringBuilder()
        for ((at, character) in line.withIndex()) {
            if (!isHidden(character) || (character == EMOJI_STYLE && isEmojiStyle(line, at))) shown.appendCodePoint(character)
        }
        return shown.toString()
    }

    /** The rule of the first versions. Files with such names must open for ever, so it never changes. */
    fun visibleBefore(text: String): String = text
        .map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }
        .filterNot { it.category == CharCategory.FORMAT }
        .joinToString("")

    private fun isHidden(character: Int) = when (Character.getType(character).toByte()) {
        // Half of a character that needs two.
        Character.FORMAT, Character.SURROGATE -> true
        else -> HIDDEN.any { character in it }
    }

    /** After a symbol, or between a number and its box, this one makes an emoji colorful. */
    private fun isEmojiStyle(line: IntArray, at: Int): Boolean {
        val before = line.getOrNull(at - 1) ?: return false
        return line.getOrNull(at + 1) == KEYCAP ||
            !(Character.isLetterOrDigit(before) || Character.isWhitespace(before) || Character.isSpaceChar(before) || isHidden(before))
    }

    /** True when people would read the same name. Letters of two alphabets can still look alike, as in Latin and Cyrillic. */
    fun isSame(one: String, other: String) = compared(one) == compared(other)

    private fun compared(name: String): String {
        val text = visible(Normalizer.normalize(name, Normalizer.Form.NFKC)).filterNot { it.code == EMOJI_STYLE }
        return text.uppercase(Locale.ROOT).lowercase(Locale.ROOT).split(SPACES).filter { it.isNotEmpty() }.joinToString(" ")
    }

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
