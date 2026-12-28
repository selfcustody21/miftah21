// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.security.MessageDigest
import org.bouncycastle.crypto.digests.RIPEMD160Digest

object Hashes {
    fun sha256(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(data)

    /** SHA256 twice, as in payments. */
    fun hash256(data: ByteArray): ByteArray = sha256(sha256(data))

    /** RIPEMD160(SHA256([data])), as in addresses and fingerprints. */
    fun hash160(data: ByteArray): ByteArray {
        val sha256 = sha256(data)
        val hash = ByteArray(20)
        RIPEMD160Digest().apply { update(sha256, 0, sha256.size) }.doFinal(hash, 0)
        return hash
    }
}
