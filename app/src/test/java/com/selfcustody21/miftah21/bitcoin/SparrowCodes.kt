// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import com.sparrowwallet.hummingbird.registry.CryptoCoinInfo
import com.sparrowwallet.hummingbird.registry.CryptoHDKey
import com.sparrowwallet.hummingbird.registry.CryptoKeypath
import com.sparrowwallet.hummingbird.registry.CryptoOutput
import com.sparrowwallet.hummingbird.registry.MultiKey
import com.sparrowwallet.hummingbird.registry.ScriptExpression
import com.sparrowwallet.hummingbird.registry.pathcomponent.IndexPathComponent

/**
 * Animated codes made with Sparrow's own library, with the same steps as Sparrow's "Show descriptor QR"
 * (SettingsController.getUROutputDescriptor and QRDisplayDialog, commit 26c6e19).
 */
object SparrowCodes {
    /** The largest part for the low, medium and high density in Sparrow. */
    val DENSITIES = listOf(80, 400, 1000)
    private const val SMALLEST_PART = 10
    private val SCRIPTS = mapOf(
        VaultScript.NATIVE_SEGWIT to listOf(ScriptExpression.WITNESS_SCRIPT_HASH),
        VaultScript.NESTED_SEGWIT to listOf(ScriptExpression.SCRIPT_HASH, ScriptExpression.WITNESS_SCRIPT_HASH),
        VaultScript.LEGACY to listOf(ScriptExpression.SCRIPT_HASH),
    )

    /** Sparrow sorts the keys by the first receive address key, writes labels, and leaves out the last part of the path. */
    fun output(vault: Vault, network: CryptoCoinInfo.Network = CryptoCoinInfo.Network.MAINNET): CryptoOutput {
        val order = Multisig.sort(vault.keys.map(::firstKey)).map { it.toList() }
        val keys = if (vault.isSorted) vault.keys.sortedBy { order.indexOf(firstKey(it).toList()) } else vault.keys
        val kind = if (vault.isSorted) ScriptExpression.SORTED_MULTISIG else ScriptExpression.MULTISIG
        val all = keys.mapIndexed { at, key -> key(key, network, "Key ${at + 1}") }
        return CryptoOutput(SCRIPTS.getValue(vault.script) + kind, MultiKey(vault.threshold, null, all))
    }

    private fun firstKey(key: VaultKey) = key.node.child(0)!!.child(0)!!.publicKey

    fun key(
        key: VaultKey, network: CryptoCoinInfo.Network = CryptoCoinInfo.Network.MAINNET, label: String? = null,
        isPrivate: Boolean = false, children: CryptoKeypath? = null,
    ): CryptoHDKey {
        val data = Base58.decode(key.xpub)!!
        val steps = key.path.steps.map { IndexPathComponent(it.number, it.hardened) }
        val origin = CryptoKeypath(steps, PublishedKeys.hex(key.fingerprint), steps.size)
        val inside = if (isPrivate) byteArrayOf(0) + ByteArray(32) { 7 } else data.copyOfRange(45, 78)
        return CryptoHDKey(
            isPrivate, inside, data.copyOfRange(13, 45), CryptoCoinInfo(CryptoCoinInfo.Type.BITCOIN, network),
            origin, children, data.copyOfRange(5, 9), label, null,
        )
    }

    fun parts(ur: UR, density: Int) = generateSequence(UREncoder(ur, density, SMALLEST_PART, 0)) { it }.map { it.nextPart() }
}
