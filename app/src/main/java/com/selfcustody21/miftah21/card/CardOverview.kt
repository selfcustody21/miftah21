// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

/** What the card told us. Plain data: no Android and no screen code here. */
data class CardOverview(
    val version: AppletVersion,
    val isSetUp: Boolean,
    val hasSeed: Boolean,
    /** The card reports what is left, never the maximum. */
    val pinTriesLeft: Int,
    val pukTriesLeft: Int,
    /** Two-factor confirmation is on. This version of Miftah21 does not support it. */
    val has2FA: Boolean = false,
    /**
     * This card looks new, but it refused set up since the app was started. Each new try can use one of the
     * hidden PIN tries, so set up is not offered again. A factory reset may help.
     */
    val refusedSetUp: Boolean = false,
    /** True only after the right PIN was entered in this session. */
    val pinEntered: Boolean = false,
    /** Result of the certificate check, or null when it was not finished. */
    val certificate: CertificateCheck? = null,
    val label: String? = null,
    val masterFingerprint: String? = null,
) {
    val state: CardState
        get() = when {
            isTooOld -> CardState.NOT_SUPPORTED
            !isSetUp -> CardState.NEW
            pinTriesLeft == 0 -> CardState.PIN_LOCKED
            !pinEntered -> CardState.PIN_NEEDED
            !hasSeed -> CardState.NO_SEED
            else -> CardState.READY
        }

    /** Set up, not locked, and the PIN was entered. */
    val isUnlocked: Boolean
        get() = isSetUp && pinTriesLeft > 0 && pinEntered

    /** Really new: no PIN and no seed. The only state that counts as a finished factory reset. */
    val isNew: Boolean
        get() = !isSetUp && !hasSeed

    /**
     * On v0.15 and older, the reset may leave a locked PIN locked, and then set up refuses the card.
     * The card looks new in both cases, so this must be asked before the reset.
     */
    val resetIsRisky: Boolean
        get() = isSetUp && pinTriesLeft == 0 && version.resetWay == ResetWay.FIVE_TAPS

    /** The PIN is locked, the PUK is not, and Miftah21 knows how this version unblocks. */
    val canUnblock: Boolean
        get() = isSetUp && pinTriesLeft == 0 && pukTriesLeft > 0 && version.unblockWay != UnblockWay.NOT_SUPPORTED

    /** Set up and not locked, but still waiting for the PIN. */
    val isWaitingForPin: Boolean
        get() = isSetUp && pinTriesLeft > 0 && !pinEntered

    /** The certificate does not match the card. It stays so, also when the card is new or locked. */
    val isRed: Boolean
        get() = certificate == CertificateCheck.Mismatch && !isTooOld

    /** This card can show its maker, but only after the PIN. Up to 0.12-0.4 there are no certificates. */
    val showsMakerAfterPin: Boolean
        get() = authenticity == Authenticity.NEEDS_PIN && version.hasCertificates

    /** The maker's name from Miftah21's own list, only when the card is verified. */
    val maker: String?
        get() = (certificate as? CertificateCheck.Verified)?.maker.takeIf { authenticity == Authenticity.VERIFIED }

    /** The certificate check is missing, but another tap can finish it. */
    val canCheckAgain: Boolean
        get() = authenticity == Authenticity.NOT_CHECKED && isSetUp && !isTooOld &&
            (version.isAtLeast(0, 16) || isUnlocked)

    /** Below v0.12 there is no card name and no authenticity check, so Miftah21 does not ask for the PIN. */
    val isTooOld: Boolean
        get() = !version.isAtLeast(0, 12)

    val canEnterPin: Boolean
        get() = isWaitingForPin && !isTooOld

    /** The card gives its name only after the PIN. */
    val title: CardTitle
        get() = when {
            !isUnlocked -> CardTitle.Hidden
            label.isNullOrBlank() -> CardTitle.Unnamed
            else -> CardTitle.Named(label)
        }

    /** The fingerprint, only when the card has a seed and the PIN was entered. */
    val visibleFingerprint: String?
        get() = masterFingerprint.takeIf { state == CardState.READY }

    /**
     * What we can honestly say about authenticity. From the applet source:
     * - before set up, every version refuses the check
     * - below v0.12, Miftah21 does not use the card
     * - up to 0.12-0.4 the applet knows no certificates, and says so
     * - v0.12 to v0.15 need the PIN
     * - v0.16 and newer do not need the PIN, so the check also works on a locked card
     */
    val authenticity: Authenticity
        get() {
            val possible = isSetUp && version.isAtLeast(0, 12)
            val needsPin = !version.isAtLeast(0, 16)
            return when {
                isRed -> Authenticity.MISMATCH
                !possible -> Authenticity.NOT_CHECKED
                needsPin && isWaitingForPin -> Authenticity.NEEDS_PIN
                needsPin && !isUnlocked -> Authenticity.NOT_CHECKED
                else -> when (certificate) {
                    null -> Authenticity.NOT_CHECKED
                    is CertificateCheck.Verified -> Authenticity.VERIFIED
                    CertificateCheck.UnknownMaker -> Authenticity.UNKNOWN_MAKER
                    CertificateCheck.None -> Authenticity.NO_CERTIFICATE
                    CertificateCheck.Mismatch -> Authenticity.MISMATCH
                }
            }
        }
}

enum class CardState { NOT_SUPPORTED, NEW, NO_SEED, PIN_NEEDED, READY, PIN_LOCKED }

/** Only [MISMATCH] is alarming. [UNKNOWN_MAKER] and [NO_CERTIFICATE] are normal for DIY cards and cards from another maker. */
enum class Authenticity { VERIFIED, UNKNOWN_MAKER, NO_CERTIFICATE, MISMATCH, NOT_CHECKED, NEEDS_PIN }

sealed interface CardTitle {
    /** The name is not known yet. */
    data object Hidden : CardTitle

    /** The PIN was entered, and the card has no name. */
    data object Unnamed : CardTitle

    data class Named(val name: String) : CardTitle
}
