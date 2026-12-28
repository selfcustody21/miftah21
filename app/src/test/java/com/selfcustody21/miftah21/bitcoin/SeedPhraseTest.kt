// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.security.MessageDigest
import java.text.Normalizer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The official BIP39 test vectors with 12 and 24 words. Published phrases: never use them for money. */
class SeedPhraseTest {
    private val vectors = checkNotNull(javaClass.getResourceAsStream("/bip39/vectors.txt")).bufferedReader()
        .readLines().map { it.split("|") }.map { (words, seed) -> numbers(words) to PublishedKeys.hex(seed) }

    private fun numbers(words: String) = words.split(" ").map(EnglishWords.all::indexOf).toIntArray()

    @Test
    fun theWordListIsTheOfficialOne() {
        val file = checkNotNull(javaClass.getResourceAsStream("/bip39/english.txt")).readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(file).joinToString("") { "%02x".format(it) }
        assertEquals("2f5eed53a4727b4bf8880d8f3f199efc90e58503646d9ff8eff3a2ed3b24dbda", hash)
        assertEquals("Sorted, for the search", EnglishWords.all.sorted(), EnglishWords.all)
        assertEquals(EnglishWords.LONGEST, EnglishWords.all.maxOf { it.length })
        assertTrue(EnglishWords.all.all { word -> word.all { it in 'a'..'z' } })
    }

    @Test
    fun officialVectors() {
        assertEquals(16, vectors.size)
        assertEquals(setOf(12, 24), vectors.map { it.first.size }.toSet())
        for ((words, seed) in vectors) {
            assertTrue(SeedPhrase.hasRightChecksum(words))
            assertArrayEquals(seed, SeedPhrase.toSeed(words, "TREZOR".toByteArray()))
        }
    }

    @Test
    fun withoutPassphrase() {
        val seed = SeedPhrase.toSeed(numbers("abandon ".repeat(11) + "about"), ByteArray(0))
        assertArrayEquals(PublishedKeys.ABANDON_SEED, seed)
        assertEquals("73C5DA0A", SeedPhrase.fingerprint(seed))
    }

    /** The fingerprint of the first BIP32 vector is part of its published child key. */
    @Test
    fun bip32Fingerprint() =
        assertEquals("3442193E", SeedPhrase.fingerprint(PublishedKeys.hex("000102030405060708090a0b0c0d0e0f")))

    @Test
    fun wrongWords() {
        for ((words, _) in vectors) {
            // With one word changed, only about 1 in 16 (12 words) or 1 in 256 (24 words) can be right by chance.
            val right = (0..2047).count { SeedPhrase.hasRightChecksum(words.copyOf().apply { this[3] = it }) }
            assertTrue("$right", right in if (words.size == 12) 80..180 else 1..25)
        }
        val swapped = vectors.first { it.first.toSet().size == 12 }.first.reversedArray()
        assertFalse(SeedPhrase.hasRightChecksum(swapped))
        assertFalse(SeedPhrase.hasRightChecksum(IntArray(12) { -1 }))
        assertFalse(SeedPhrase.hasRightChecksum(IntArray(12) { 2048 }))
        for (size in listOf(0, 11, 13, 15, 18, 21)) assertFalse(SeedPhrase.hasRightChecksum(IntArray(size)))
    }

    /** BIP39 needs NFKD. For everything that can be typed, it changes nothing. */
    @Test
    fun allowedCharactersAreAlreadyNfkd() {
        val all = (0x20..0x7E).map { it.toChar() }.joinToString("")
        assertEquals(all, Normalizer.normalize(all, Normalizer.Form.NFKD))
        assertTrue(EnglishWords.all.all { Normalizer.normalize(it, Normalizer.Form.NFKD) == it })
    }

    @Test(expected = IllegalArgumentException::class)
    fun otherCharactersAreRefused() {
        SeedPhrase.toSeed(vectors[0].first, "\u00e9".toByteArray())
    }

    /** Capitals, spaces and length all count. */
    @Test
    fun everyPassphraseIsAnotherWallet() {
        val passphrases = listOf("", " ", "a", "A", "a ", " a", "x".repeat(100), "x".repeat(99))
        val seeds = passphrases.map { SeedPhrase.fingerprint(SeedPhrase.toSeed(vectors[0].first, it.toByteArray())) }
        assertEquals(passphrases.size, seeds.toSet().size)
    }
}
