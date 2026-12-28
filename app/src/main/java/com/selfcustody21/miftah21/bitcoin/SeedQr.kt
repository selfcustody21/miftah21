// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/**
 * Finds a seed phrase in a scanned QR code: plain words, SeedQR or CompactSeedQR, with 12 or 24 words.
 * Gives the numbers of the words, or null when it is any other QR code. Whoever takes them must wipe them.
 * Never guesses: each word must be in the list, written in full. The checksum is checked later, like for typed words.
 */
object SeedQr {
    /** [codewords]: the data of the QR code before it is made into text. */
    fun read(text: String, codewords: ByteArray?): IntArray? = compact(codewords) ?: digits(text) ?: words(text)

    /** SeedQR: four digits for each word. */
    private fun digits(text: String): IntArray? {
        if (text.length % 4 != 0 || text.length / 4 !in SeedPhrase.LENGTHS || text.any { it !in '0'..'9' }) return null
        val numbers = IntArray(text.length / 4) { word -> (0..3).fold(0) { sum, at -> sum * 10 + (text[word * 4 + at] - '0') } }
        return numbers.orWiped { it < 2048 }
    }

    /** Null when a word is wrong. The others may still be most of a real seed. */
    private fun IntArray.orWiped(isWord: (Int) -> Boolean): IntArray? = if (all(isWord)) this else null.also { fill(0) }

    private fun words(text: String): IntArray? {
        val parts = text.trim().split(' ', '\n', '\r', '\t').filter { it.isNotEmpty() }
        if (parts.size !in SeedPhrase.LENGTHS) return null
        val numbers = IntArray(parts.size) { EnglishWords.all.binarySearch(parts[it].lowercase(java.util.Locale.ROOT)) }
        return numbers.orWiped { it >= 0 }
    }

    /**
     * CompactSeedQR: only the 16 or 32 bytes that the words are made from. They are not text, so they are
     * taken from the [codewords]: 4 bits "bytes", 8 bits size, the bytes, and 4 zero bits as the end.
     */
    private fun compact(codewords: ByteArray?): IntArray? {
        if (codewords == null || codewords.size < 2) return null
        fun half(at: Int) = (codewords[at / 2].toInt() shr (if (at % 2 == 0) 4 else 0)) and 0xF
        val size = half(1) * 16 + half(2)
        if (half(0) != 4 || size !in listOf(16, 32) || codewords.size < size + 2 || half(3 + size * 2) != 0) return null
        val entropy = ByteArray(size) { (half(3 + it * 2) * 16 + half(4 + it * 2)).toByte() }
        // Any short text of this length would also be a "seed". Real ones are random, so they are never plain text.
        val isText = entropy.all { it in 0x20..0x7E }
        val numbers = if (isText) null else SeedPhrase.fromEntropy(entropy)
        entropy.fill(0)
        return numbers
    }
}
