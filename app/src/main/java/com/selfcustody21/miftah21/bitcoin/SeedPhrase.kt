// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.math.ec.FixedPointCombMultiplier

/** The official English BIP39 word list. A test checks its SHA-256. */
object EnglishWords {
    const val LONGEST = 8

    /** In alphabetical order. */
    val all: List<String> by lazy {
        checkNotNull(javaClass.getResourceAsStream("/bip39/english.txt")).bufferedReader().use { it.readLines() }
            .also { check(it.size == 2048) }
    }
}

/**
 * BIP39: words to seed. The words are given as their numbers in the [EnglishWords], so they can be wiped.
 * Nothing here is stored, and Miftah21 never makes or repairs a phrase: it only checks one.
 */
object SeedPhrase {
    val LENGTHS = listOf(12, 24)

    /** The last bits of the phrase are a checksum of the rest. */
    fun hasRightChecksum(words: IntArray): Boolean {
        if (words.size !in LENGTHS || words.any { it !in 0..2047 }) return false
        // 11 bits for each word.
        val bits = ByteArray((words.size * 11 + 7) / 8)
        for (bit in 0 until words.size * 11) {
            if (words[bit / 11] shr (10 - bit % 11) and 1 == 1) {
                bits[bit / 8] = (bits[bit / 8].toInt() or (0x80 shr bit % 8)).toByte()
            }
        }
        val dataSize = words.size * 4 / 3
        val hash = MessageDigest.getInstance("SHA-256").apply { update(bits, 0, dataSize) }.digest()
        val unused = 8 - words.size / 3
        val isRight = (hash[0].toInt() and 0xFF) shr unused == (bits[dataSize].toInt() and 0xFF) shr unused
        bits.fill(0)
        hash.fill(0)
        return isRight
    }

    /** The words for these 16 or 32 bytes. The last word gets the checksum. */
    fun fromEntropy(entropy: ByteArray): IntArray {
        val hash = MessageDigest.getInstance("SHA-256").digest(entropy)
        val count = entropy.size * 3 / 4
        fun bit(at: Int) = (if (at < entropy.size * 8) entropy[at / 8] else hash[at / 8 - entropy.size]).toInt() shr (7 - at % 8) and 1
        return IntArray(count) { word -> (0..10).fold(0) { sum, at -> sum * 2 + bit(word * 11 + at) } }.also { hash.fill(0) }
    }

    /**
     * PBKDF2 with HMAC-SHA512, 2048 rounds. BIP39 wants the words and passphrase in the NFKD form. The
     * English words and the [passphrase] characters that Miftah21 allows (printable ASCII) already have it.
     */
    fun toSeed(words: IntArray, passphrase: ByteArray): ByteArray {
        require(passphrase.all { it in 0x20..0x7E }) { "Only printable ASCII" }
        val phrase = ByteArray(words.size * (EnglishWords.LONGEST + 1))
        var size = 0
        words.forEachIndexed { index, word ->
            if (index > 0) phrase[size++] = ' '.code.toByte()
            EnglishWords.all[word].forEach { phrase[size++] = it.code.toByte() }
        }
        val key = phrase.copyOf(size)
        val mac = hmac(key)
        phrase.fill(0)
        key.fill(0)
        mac.update("mnemonic".toByteArray())
        mac.update(passphrase)
        // The seed has the size of one HMAC, so there is only block number 1.
        val round = mac.doFinal(byteArrayOf(0, 0, 0, 1))
        val seed = round.copyOf()
        repeat(ROUNDS - 1) {
            mac.update(round)
            mac.doFinal(round, 0)
            for (index in seed.indices) seed[index] = (seed[index].toInt() xor round[index].toInt()).toByte()
        }
        round.fill(0)
        return seed
    }

    /** BIP32: the fingerprint of the master key that a card makes from this [seed]. */
    fun fingerprint(seed: ByteArray): String {
        val master = hmac("Bitcoin seed".toByteArray()).doFinal(seed)
        val curve = CustomNamedCurves.getByName("secp256k1")
        val keyBytes = master.copyOf(32)
        val key = BigInteger(1, keyBytes)
        keyBytes.fill(0)
        master.fill(0)
        check(key.signum() > 0 && key < curve.n) { "Not a valid key" }
        return Fingerprint.of(FixedPointCombMultiplier().multiply(curve.g, key).normalize().getEncoded(false))
    }

    private fun hmac(key: ByteArray) = Mac.getInstance(HMAC).apply { init(SecretKeySpec(key, HMAC)) }

    private const val HMAC = "HmacSHA512"
    private const val ROUNDS = 2048
}
