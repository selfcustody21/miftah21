// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

object Fingerprint {
    /** BIP32: the first 4 bytes of RIPEMD160(SHA256(compressed public key)). */
    fun of(publicKey: ByteArray): String {
        require(publicKey.size == 65 && publicKey[0] == 4.toByte()) { "Not an uncompressed public key" }
        val compressed = publicKey.copyOf(33)
        compressed[0] = if (publicKey[64].toInt() and 1 == 0) 2 else 3
        return Hashes.hash160(compressed).take(4).joinToString("") { "%02X".format(it) }
    }
}
