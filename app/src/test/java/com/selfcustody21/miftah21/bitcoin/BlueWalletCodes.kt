// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.URDecoder
import com.sparrowwallet.hummingbird.UREncoder

/**
 * The animated QR codes of BlueWallet, and how it reads one. Written new from what its code does (commit aa6a8f6b,
 * multisig-hd-wallet.ts and blue_modules/ur), not copied. They were not made by the BlueWallet app itself.
 */
object BlueWalletCodes {
    private val FORMATS = mapOf(
        VaultScript.NATIVE_SEGWIT to "P2WSH", VaultScript.NESTED_SEGWIT to "P2SH-P2WSH", VaultScript.LEGACY to "P2SH",
    )
    private val TYPES = mapOf(
        VaultScript.NATIVE_SEGWIT to KeyType.NATIVE_SEGWIT_VAULT, VaultScript.NESTED_SEGWIT to KeyType.NESTED_SEGWIT_VAULT,
    )

    /**
     * "Export Coordination Setup". [shared]: the path for all keys. The other keys have theirs in a comment, and
     * without [shared] all have. [isTyped]: keys as Zpub or Ypub, otherwise as xpub.
     */
    fun text(vault: Vault, isTyped: Boolean = true, shared: KeyPath? = vault.keys.map { it.path }.toSet().singleOrNull()) = buildString {
        append("# BlueWallet Multisig setup file\n# this file contains only public keys and is safe to\n# distribute among cosigners\n#\n")
        append("Name: Multisig Vault\nPolicy: ${vault.threshold} of ${vault.keys.size}\n")
        if (shared != null) append("Derivation: $shared\n")
        append("Format: ${FORMATS.getValue(vault.script)}\n\n")
        for (key in vault.keys) {
            if (key.path != shared) append("# derivation: ${key.path}\n")
            val type = TYPES[vault.script].takeIf { isTyped }
            append("${key.fingerprint.uppercase()}: ${if (type == null) key.xpub else typed(key.xpub, type.version)}\n\n")
        }
    }

    /** The same key, with another start. */
    fun typed(xpub: String, version: Int) =
        Base58.encode(ByteArray(4) { (version shr (24 - 8 * it)).toByte() } + Base58.decode(xpub)!!.drop(4))

    fun setup(vault: Vault) = parts(UR.fromBytes(text(vault).toByteArray()))
    fun payment(psbt: ByteArray) = parts(UR.fromBytes("crypto-psbt", psbt))

    /** Every part once, in small letters. */
    fun parts(ur: UR): List<String> = UREncoder(ur, 175, 10, 0).run { List(seqLen) { nextPart() } }

    /** Only "ur:crypto-psbt" is taken as a payment. Null when it is not complete. */
    fun read(codes: List<String>): ByteArray? {
        val decoder = URDecoder()
        for (code in codes) if (code.uppercase().startsWith("UR:CRYPTO-PSBT/")) decoder.receivePart(code.lowercase())
        return decoder.result?.ur?.toBytes()
    }
}
