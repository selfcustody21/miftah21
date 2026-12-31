// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal
import org.satochip.client.BouncyCastle

/** What a finished certificate check found. When it was not finished, there is no result at all. */
sealed interface CertificateCheck {
    /** Signed by a maker from [KnownMakers]. [maker] is the name from that list. */
    data class Verified(val maker: String) : CertificateCheck

    /**
     * The certificate belongs to this card, but Miftah21 does not know who signed it. The name in it is not
     * kept, because anyone can write any name.
     */
    data object UnknownMaker : CertificateCheck

    data object None : CertificateCheck

    /** It belongs to another card, or it claims a known maker who did not sign it. */
    data object Mismatch : CertificateCheck
}

/** Why nobody but the user can say who made a card. */
enum class MakerQuestion { NO_CERTIFICATE, UNKNOWN_MAKER, NOT_CHECKED }

/**
 * What the user must answer before a seed goes into a card with this result. Null after "Verified", which needs no answer, and
 * for a false certificate, which gets no seed at all. A check that was never finished is a question too.
 */
val CertificateCheck?.question: MakerQuestion?
    get() = when (this) {
        is CertificateCheck.Verified, CertificateCheck.Mismatch -> null
        CertificateCheck.None -> MakerQuestion.NO_CERTIFICATE
        CertificateCheck.UnknownMaker -> MakerQuestion.UNKNOWN_MAKER
        null -> MakerQuestion.NOT_CHECKED
    }

/**
 * Judges the certificate of a card. [isKeyOfThisCard] must compare with the key that signed the encrypted channel:
 * a fake card could show the certificate of a genuine one, and pass questions on to it.
 */
internal fun judge(certificate: X509Certificate, makers: List<CardMaker>, isKeyOfThisCard: (ByteArray) -> Boolean): CertificateCheck {
    if (!isKeyOfThisCard(certificate.cardKey())) return CertificateCheck.Mismatch
    makers.firstOrNull { certificate.isSignedBy(it) }?.let { return CertificateCheck.Verified(it.name) }
    val claimsKnownMaker = makers.any { certificate.issuerX500Principal.isSameNameAs(it.certificate.subjectX500Principal) }
    return if (claimsKnownMaker) CertificateCheck.Mismatch else CertificateCheck.UnknownMaker
}

/** The encoding ends with the key itself, in 65 bytes. */
internal fun X509Certificate.cardKey() = publicKey.encoded.takeLast(65).toByteArray()

private fun X509Certificate.isSignedBy(maker: CardMaker) = try {
    verify(maker.certificate.publicKey, BouncyCastle.PROVIDER)
    true
} catch (_: Exception) {
    false
}

/** Upper and lower case and extra spaces make no difference. The common name alone is enough for a claim. */
private fun X500Principal.isSameNameAs(other: X500Principal): Boolean {
    val name = getName(X500Principal.CANONICAL)
    val otherName = other.getName(X500Principal.CANONICAL)
    return name == otherName || commonName(name).let { it != null && it == commonName(otherName) }
}

private fun commonName(canonical: String) = Regex("(?:^|,)cn=([^,]+)").find(canonical)?.groupValues?.get(1)
