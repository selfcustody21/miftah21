// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.math.BigInteger
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.DERUTCTime
import org.bouncycastle.asn1.sec.SECObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers

/**
 * Certificates for the fake card. The keys come from the names, so everybody can make them. They must never be in the
 * app. All names start with "Test", and the release build stops when it finds that.
 */
object TestCertificates {
    fun trusted(cardKey: ByteArray) = certificate("Test card", cardKey, "Test sub CA")

    fun fromSelfCustody21(cardKey: ByteArray) = certificate("Test card", cardKey, "Test SelfCustody21 cards")

    /** Like a card from a small maker: signed, but Miftah21 does not know by whom. */
    fun fromStranger(cardKey: ByteArray) = certificate("Test card", cardKey, "Test stranger")

    /** Says that a known maker signed it, but a stranger did. */
    fun falseClaim(cardKey: ByteArray, claims: String = "Test sub CA") =
        certificate("Test card", cardKey, "Test stranger", claims)

    /** A stranger who writes a well-known name into the parts that anyone can choose. */
    fun boasting(cardKey: ByteArray) = certificate("Test card, verified by Satochip", cardKey, "Test Satochip")

    /** A genuine certificate copied from another card. */
    fun ofAnotherCard(@Suppress("UNUSED_PARAMETER") cardKey: ByteArray) =
        trusted(FakeCard.publicKey(FakeCard.privateKey("another card")))

    fun none(@Suppress("UNUSED_PARAMETER") cardKey: ByteArray) = ByteArray(0)

    fun ofSelfCustody21() = certificate(
        "Test SelfCustody21 cards", FakeCard.publicKey(FakeCard.privateKey("Test SelfCustody21 cards")), "Test SelfCustody21 root",
    )

    fun sub() = certificate("Test sub CA", FakeCard.publicKey(FakeCard.privateKey("Test sub CA")), "Test CA")

    private fun certificate(name: String, key: ByteArray, signer: String, issuer: String = signer): ByteArray {
        val signature = AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256)
        val body = V3TBSCertificateGenerator().apply {
            setSerialNumber(ASN1Integer(BigInteger.ONE))
            setSignature(signature)
            setIssuer(X500Name("CN=$issuer"))
            setSubject(X500Name("CN=${name.replace(",", "\\,")}"))
            setStartDate(Time(DERUTCTime("200101000000Z")))
            setEndDate(Time(DERUTCTime("400101000000Z")))
            val curve = AlgorithmIdentifier(X9ObjectIdentifiers.id_ecPublicKey, SECObjectIdentifiers.secp256k1)
            setSubjectPublicKeyInfo(SubjectPublicKeyInfo(curve, key))
        }.generateTBSCertificate()
        return DERSequence(
            ASN1EncodableVector().apply {
                add(body)
                add(signature)
                add(DERBitString(FakeCard.sign(FakeCard.privateKey(signer), body.encoded)))
            },
        ).encoded
    }
}
