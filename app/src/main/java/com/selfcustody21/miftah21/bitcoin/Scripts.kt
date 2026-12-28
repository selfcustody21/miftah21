// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Everything about one address of the user's own wallet. */
class OwnScript internal constructor(
    /** What a payment to this address says. */
    internal val output: ByteArray,
    /** In the order of the wallet's own list. A sorted vault can have another order in the script. */
    internal val keys: List<ByteArray>,
    val threshold: Int = 1,
    /** The script behind an address that starts with 3. */
    internal val redeem: ByteArray? = null,
    /** The script behind a SegWit script address. */
    internal val witness: ByteArray? = null,
) {
    private val segwit get() = OutputScript.read(redeem ?: output) as? OutputTarget.Segwit

    /** The signature then covers the amount. */
    val isSegwit get() = segwit != null

    /** The script that a signature is about (BIP143 for SegWit). */
    internal val signed: ByteArray
        get() = witness ?: segwit?.let { OutputScript.ofKeyHash(it.program) } ?: redeem ?: output
}

/** What a payment pays to. */
internal sealed interface OutputTarget {
    class KeyHash(val hash: ByteArray) : OutputTarget
    class ScriptHash(val hash: ByteArray) : OutputTarget
    class Segwit(val program: ByteArray) : OutputTarget
    class Taproot(val key: ByteArray) : OutputTarget

    /** Nobody can ever spend it. */
    data object Data : OutputTarget
}

internal object OutputScript {
    private val KEY_HASH = byteArrayOf(0x76, 0xA9.toByte(), 20) to byteArrayOf(0x88.toByte(), 0xAC.toByte())
    private val SCRIPT_HASH = byteArrayOf(0xA9.toByte(), 20) to byteArrayOf(0x87.toByte())
    private const val RETURN = 0x6A.toByte()

    fun ofKeyHash(hash: ByteArray) = KEY_HASH.first + hash + KEY_HASH.second

    fun ofScript(script: ByteArray) = SCRIPT_HASH.first + Hashes.hash160(script) + SCRIPT_HASH.second

    /** Version 0. */
    fun ofSegwit(program: ByteArray) = byteArrayOf(0, program.size.toByte()) + program

    /** Null for every other script. */
    fun read(script: ByteArray): OutputTarget? {
        between(script, KEY_HASH, 20)?.let { return OutputTarget.KeyHash(it) }
        between(script, SCRIPT_HASH, 20)?.let { return OutputTarget.ScriptHash(it) }
        for (size in listOf(20, 32)) {
            between(script, byteArrayOf(0, size.toByte()) to ByteArray(0), size)?.let { return OutputTarget.Segwit(it) }
        }
        between(script, byteArrayOf(0x51, 32) to ByteArray(0), 32)?.let { return OutputTarget.Taproot(it) }
        return if (script.firstOrNull() == RETURN) OutputTarget.Data else null
    }

    private fun between(script: ByteArray, cover: Pair<ByteArray, ByteArray>, size: Int): ByteArray? {
        val (start, end) = cover
        val content = script.drop(start.size).take(size).toByteArray()
        return content.takeIf { it.size == size && script.contentEquals(start + it + end) }
    }
}
