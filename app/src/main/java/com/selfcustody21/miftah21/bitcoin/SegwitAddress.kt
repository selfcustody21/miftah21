// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Addresses that start with bc1: Bech32 (BIP173) for version 0, and Bech32m (BIP350) for newer versions. */
class SegwitAddress private constructor(
    /** "bc" is Bitcoin. Test networks have other words. */
    val network: String,
    val version: Int,
    val program: ByteArray,
) {
    companion object {
        private const val ALPHABET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
        private val GENERATOR = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
        private const val CHECKSUM = 6
        private const val MAX_LENGTH = 90

        /** Null when anything is wrong: a character, small and capital letters together, the checksum or a length. */
        fun decode(text: String): SegwitAddress? {
            val small = text.lowercase()
            if (text.length > MAX_LENGTH || (text != small && text != text.uppercase())) return null
            val split = small.lastIndexOf('1')
            if (split < 1 || split + 1 + CHECKSUM >= small.length) return null
            val network = small.take(split)
            if (network.any { it.code !in 33..126 }) return null
            val values = small.drop(split + 1).map { ALPHABET.indexOf(it) }
            val version = values[0]
            if (values.any { it < 0 } || version > 16) return null
            if (checksum(expand(network) + values) != constant(version)) return null
            val program = toBytes(values.subList(1, values.size - CHECKSUM)) ?: return null
            if (program.size !in 2..40 || (version == 0 && program.size != 20 && program.size != 32)) return null
            return SegwitAddress(network, version, program)
        }

        /** The address of a [program] on the real network. */
        fun encode(program: ByteArray, version: Int = 0): String {
            val values = listOf(version) + toFives(program)
            val sum = checksum(expand("bc") + values + List(CHECKSUM) { 0 }) xor constant(version)
            val check = List(CHECKSUM) { (sum shr 5 * (CHECKSUM - 1 - it)) and 31 }
            return "bc1" + (values + check).joinToString("") { ALPHABET[it].toString() }
        }

        private fun constant(version: Int) = if (version == 0) 1 else 0x2bc830a3

        private fun expand(network: String) = network.map { it.code shr 5 } + 0 + network.map { it.code and 31 }

        private fun checksum(values: List<Int>) = values.fold(1) { sum, value ->
            val top = sum ushr 25
            GENERATOR.foldIndexed(((sum and 0x1ffffff) shl 5) xor value) { bit, next, part ->
                if ((top shr bit) and 1 == 1) next xor part else next
            }
        }

        private fun toFives(bytes: ByteArray): List<Int> {
            val bits = bytes.flatMap { byte -> (7 downTo 0).map { (byte.toInt() shr it) and 1 } }
            return bits.chunked(5) { part -> (0 until 5).fold(0) { sum, i -> sum * 2 + (part.getOrNull(i) ?: 0) } }
        }

        /** Null when the bits that are left over are not all zero, or too many. */
        private fun toBytes(fives: List<Int>): ByteArray? {
            val bits = fives.flatMap { five -> (4 downTo 0).map { (five shr it) and 1 } }
            val whole = bits.size / 8 * 8
            val rest = bits.drop(whole)
            if (rest.size > 4 || rest.any { it != 0 }) return null
            return bits.take(whole).chunked(8) { part -> part.fold(0) { sum, bit -> sum * 2 + bit }.toByte() }.toByteArray()
        }
    }
}
