// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.math.BigInteger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.math.ec.ECPoint
import org.bouncycastle.math.ec.FixedPointCombMultiplier

/** A public key that can make the public keys below it (BIP32). It cannot spend, but it shows a whole wallet. */
class PublicNode private constructor(private val chainCode: ByteArray, private val point: ECPoint) {
    /** 33 bytes. */
    val publicKey: ByteArray get() = point.getEncoded(true)

    /** Null for the rare numbers that have no key. BIP32 says that wallets skip them. */
    fun child(number: Int): PublicNode? {
        require(number >= 0) { "A public key cannot make hardened keys" }
        val mac = Mac.getInstance("HmacSHA512").apply { init(SecretKeySpec(chainCode, "HmacSHA512")) }
        mac.update(publicKey)
        val result = mac.doFinal(ByteArray(4) { (number shr (24 - 8 * it)).toByte() })
        val add = BigInteger(1, result.copyOf(32))
        if (add >= CURVE.n) return null
        val next = FixedPointCombMultiplier().multiply(CURVE.g, add).add(point).normalize()
        return if (next.isInfinity) null else PublicNode(result.copyOfRange(32, 64), next)
    }

    /** Never the key itself, so it cannot end up in a log by mistake. */
    override fun toString() = "PublicNode"

    companion object {
        private val CURVE = CustomNamedCurves.getByName("secp256k1")

        /** Null when [publicKey] is not a point on the curve. */
        fun of(chainCode: ByteArray, publicKey: ByteArray): PublicNode? = try {
            PublicNode(chainCode, CURVE.curve.decodePoint(publicKey)).takeIf { publicKey.size == 33 && !it.point.isInfinity }
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
