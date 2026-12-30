// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.Base58
import com.selfcustody21.miftah21.bitcoin.Hashes
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.PathResult
import com.selfcustody21.miftah21.bitcoin.PathStep
import java.math.BigInteger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.params.ECPrivateKeyParameters
import org.bouncycastle.crypto.signers.ECDSASigner
import org.bouncycastle.crypto.signers.HMacDSAKCalculator

/** The private side of a wallet (BIP32), as it is inside a card. Only for published or made-up seeds. */
class TestSeed(seed: ByteArray) {
    private val master = hmac("Bitcoin seed".toByteArray(), seed)

    val fingerprint: String get() = Hashes.hash160(publicKey(derive(emptyList()).first)).take(4).joinToString("") { "%02x".format(it) }

    /** The private key and the chain code. */
    fun derive(path: List<PathStep>): Pair<BigInteger, ByteArray> {
        var key = BigInteger(1, master.copyOf(32))
        var chain = master.copyOfRange(32, 64)
        for (step in path) {
            val number = if (step.hardened) step.number or Int.MIN_VALUE else step.number
            val start = if (step.hardened) fixed32(key) else publicKey(key)
            val next = hmac(chain, start + ByteArray(4) { (number ushr (24 - 8 * it)).toByte() })
            key = key.add(BigInteger(1, next.copyOf(32))).mod(FakeCard.CURVE.n)
            chain = next.copyOfRange(32, 64)
        }
        return key to chain
    }

    fun publicKey(key: BigInteger): ByteArray = FakeCard.CURVE.g.multiply(key).getEncoded(true)

    /** "[fingerprint/path]xpub", as a card shows it. */
    fun account(path: String) = account((KeyPath.parse(path) as PathResult.Valid).path)

    /** Also for a path that Miftah21 does not accept. */
    fun account(path: KeyPath): String {
        val steps = path.steps
        val (key, chain) = derive(steps)
        val parent = Hashes.hash160(publicKey(derive(steps.dropLast(1)).first)).copyOf(4)
        val last = steps.last().let { if (it.hardened) it.number or Int.MIN_VALUE else it.number }
        val number = ByteArray(4) { (last ushr (24 - 8 * it)).toByte() }
        val version = byteArrayOf(0x04, 0x88.toByte(), 0xB2.toByte(), 0x1E)
        val xpub = Base58.encode(version + steps.size.toByte() + parent + number + chain + publicKey(key))
        return "[$fingerprint/${steps.joinToString("/") { "${it.number}${if (it.hardened) "'" else ""}" }}]$xpub"
    }

    fun sign(path: List<PathStep>, hash: ByteArray, isHigh: Boolean = false) = sign(derive(path).first, hash, isHigh)

    companion object {
        /** [isHigh]: the other form of the same signature, which Bitcoin nodes do not accept. Real cards can give it. */
        fun sign(key: BigInteger, hash: ByteArray, isHigh: Boolean = false): ByteArray {
            val curve = FakeCard.CURVE
            val domain = org.bouncycastle.crypto.params.ECDomainParameters(curve.curve, curve.g, curve.n, curve.h)
            val signer = ECDSASigner(HMacDSAKCalculator(SHA256Digest())).apply { init(true, ECPrivateKeyParameters(key, domain)) }
            val (r, s) = signer.generateSignature(hash)
            val low = s.min(curve.n - s)
            return DERSequence(arrayOf(ASN1Integer(r), ASN1Integer(if (isHigh) curve.n - low else low))).encoded
        }

        /** A zero, then the key in exactly 32 bytes. */
        private fun fixed32(key: BigInteger) = key.toByteArray().let { ByteArray(33 - it.size) + it }

        private fun hmac(key: ByteArray, data: ByteArray) =
            Mac.getInstance("HmacSHA512").run { init(SecretKeySpec(key, "HmacSHA512")); doFinal(data) }
    }
}
