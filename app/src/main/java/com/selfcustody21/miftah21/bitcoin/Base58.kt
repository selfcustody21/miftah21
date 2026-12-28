// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.math.BigInteger
import java.security.MessageDigest

/** Base58Check: the text form of extended keys and older addresses. The last 4 bytes are a checksum. */
object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val BASE = BigInteger.valueOf(58)

    /** Longer than any key or address. This keeps huge texts away. */
    private const val MAX_LENGTH = 120

    /** The data without the checksum. Null when a character or the checksum is wrong. */
    fun decode(text: String): ByteArray? {
        if (text.isEmpty() || text.length > MAX_LENGTH) return null
        val value = text.fold(BigInteger.ZERO) { sum, char ->
            val digit = ALPHABET.indexOf(char)
            if (digit < 0) return null
            sum * BASE + BigInteger.valueOf(digit.toLong())
        }
        // Each "1" at the start is one zero byte.
        val bytes = ByteArray(text.takeWhile { it == '1' }.length) + value.toByteArray().dropWhile { it == 0.toByte() }
        if (bytes.size <= CHECKSUM) return null
        val data = bytes.copyOf(bytes.size - CHECKSUM)
        return data.takeIf { checksum(it).contentEquals(bytes.copyOfRange(data.size, bytes.size)) }
    }

    fun encode(data: ByteArray): String {
        val bytes = data + checksum(data)
        val text = StringBuilder()
        var value = BigInteger(1, bytes)
        while (value.signum() > 0) {
            val (rest, digit) = value.divideAndRemainder(BASE)
            text.append(ALPHABET[digit.toInt()])
            value = rest
        }
        repeat(bytes.takeWhile { it == 0.toByte() }.size) { text.append(ALPHABET[0]) }
        return text.reverse().toString()
    }

    private const val CHECKSUM = 4

    private fun checksum(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run { digest(digest(data)) }.copyOf(CHECKSUM)
}
