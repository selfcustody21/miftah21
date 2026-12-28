// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.math.BigInteger
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.params.ECDomainParameters
import org.bouncycastle.crypto.params.ECPublicKeyParameters
import org.bouncycastle.crypto.signers.ECDSASigner

/** A signature in the only form that Bitcoin nodes accept: strict DER (BIP66), with the lower of the two possible "s". */
internal class Signature private constructor(private val r: BigInteger, private val s: BigInteger) {
    fun isRight(publicKey: ByteArray, hash: ByteArray): Boolean = try {
        val key = ECPublicKeyParameters(DOMAIN.curve.decodePoint(publicKey), DOMAIN)
        hash.size == 32 && ECDSASigner().apply { init(false, key) }.verifySignature(hash, r, s)
    } catch (_: IllegalArgumentException) {
        // Not a point on the curve.
        false
    }

    /** With the byte that says SIGHASH_ALL, as a PSBT wants it. */
    val bytes: ByteArray
        get() {
            val content = number(r) + number(s)
            return byteArrayOf(0x30, content.size.toByte()) + content + SigHash.ALL.toByte()
        }

    companion object {
        private val DOMAIN = CustomNamedCurves.getByName("secp256k1").let { ECDomainParameters(it.curve, it.g, it.n, it.h) }
        private val HALF = DOMAIN.n.shiftRight(1)

        private fun number(value: BigInteger) = value.toByteArray().let { byteArrayOf(2, it.size.toByte()) + it }

        /**
         * A card can give the higher "s". The lower one is the same signature, so that is changed here. Null when
         * [der] is anything else than one exact signature, without the byte for the hash type.
         */
        fun read(der: ByteArray): Signature? = try {
            val reader = ByteReader(der)
            if (reader.byte() != 0x30 || reader.byte() != reader.left) throw BadData()
            val r = readNumber(reader)
            val s = readNumber(reader)
            reader.end()
            Signature(r, if (s > HALF) DOMAIN.n - s else s)
        } catch (_: BadData) {
            null
        }

        private fun readNumber(reader: ByteReader): BigInteger {
            if (reader.byte() != 2) throw BadData()
            val size = reader.byte()
            if (size !in 1..33) throw BadData()
            val bytes = reader.bytes(size.toLong())
            val value = BigInteger(bytes)
            // Only the shortest form, and only numbers that a signature can have.
            if (!value.toByteArray().contentEquals(bytes) || value.signum() <= 0 || value >= DOMAIN.n) throw BadData()
            return value
        }
    }
}
