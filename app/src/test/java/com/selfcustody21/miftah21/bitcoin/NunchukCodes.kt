// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder

/**
 * The two kinds of animated QR codes that Nunchuk shows for a vault. Written new from what libnunchuk does (commit
 * a1551de7, bcr2.hpp and multisigconfig.hpp), not copied. They were not made by the Nunchuk app itself.
 */
object NunchukCodes {
    private val FORMATS = mapOf(
        VaultScript.NATIVE_SEGWIT to "P2WSH", VaultScript.NESTED_SEGWIT to "P2WSH-P2SH", VaultScript.LEGACY to "P2SH",
    )
    private val TAGS = mapOf(
        VaultScript.NATIVE_SEGWIT to listOf(401), VaultScript.NESTED_SEGWIT to listOf(400, 401), VaultScript.LEGACY to listOf(400),
    )

    /** What is inside "BC-UR2 (legacy)". */
    fun text(vault: Vault, name: String = "My wallet") = buildString {
        append("# Exported from Nunchuk\nName: ${name.take(20)}\nPolicy: ${vault.threshold} of ${vault.keys.size}\n")
        append("Format: ${FORMATS.getValue(vault.script)}\n\n")
        for (key in vault.keys) append("Derivation: ${key.path}\n${key.fingerprint}: ${key.xpub}\n\n")
    }

    fun legacy(vault: Vault) = UR.fromBytes(text(vault).toByteArray())

    /** "BC-UR2": other than Sparrow, it always writes "not a private key", and never where the addresses are. */
    fun output(vault: Vault): UR {
        val keys = vault.keys.map { key ->
            val data = Base58.decode(key.xpub)!!
            val path = key.path.steps.flatMap { listOf(number(it.number.toLong()), if (it.hardened) TRUE else FALSE) }
            val origin = map(1 to list(path), 2 to number(key.fingerprint.toLong(16)), 3 to number(key.path.steps.size.toLong()))
            tag(303) + map(
                2 to FALSE, 3 to bytes(data.copyOfRange(45, 78)), 4 to bytes(data.copyOfRange(13, 45)),
                5 to tag(305) + map(1 to number(0), 2 to number(0)), 6 to tag(304) + origin,
                8 to number(data.copyOfRange(5, 9).fold(0L) { sum, byte -> sum * 256 + (byte.toInt() and 0xFF) }), 9 to head(3, 0),
            )
        }
        val script = (TAGS.getValue(vault.script) + 407).map(::tag).reduce(ByteArray::plus)
        return UR("crypto-output", script + map(1 to number(vault.threshold.toLong()), 2 to list(keys)))
    }

    /** Capital letters, and twice as many pictures as needed, and one more. */
    fun parts(ur: UR, density: Int = 200): List<String> {
        val encoder = UREncoder(ur, density, 10, 0)
        return List(2 * encoder.seqLen + 1) { encoder.nextPart().uppercase() }
    }

    private val FALSE = byteArrayOf(0xF4.toByte())
    private val TRUE = byteArrayOf(0xF5.toByte())

    /** CBOR: the first three bits are the kind, the rest is the size or the number. */
    private fun head(kind: Int, value: Long): ByteArray {
        val (code, size) = when {
            value < 24 -> value.toInt() to 0
            value < 0x100 -> 24 to 1
            value < 0x10000 -> 25 to 2
            else -> 26 to 4
        }
        return byteArrayOf((kind * 32 + code).toByte()) + ByteArray(size) { (value shr (8 * (size - 1 - it))).toByte() }
    }

    private fun number(value: Long) = head(0, value)
    private fun bytes(data: ByteArray) = head(2, data.size.toLong()) + data
    private fun list(items: List<ByteArray>) = items.fold(head(4, items.size.toLong()), ByteArray::plus)
    private fun tag(value: Int) = head(6, value.toLong())
    private fun map(vararg fields: Pair<Int, ByteArray>) =
        fields.fold(head(5, fields.size.toLong())) { all, (key, value) -> all + number(key.toLong()) + value }
}
