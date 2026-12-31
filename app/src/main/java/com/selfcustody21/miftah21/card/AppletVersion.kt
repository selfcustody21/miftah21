// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

/** The four version bytes in the card status, shown in full, such as 0.16-0.2. */
data class AppletVersion(
    val protocolMajor: Int,
    val protocolMinor: Int,
    val appletMajor: Int,
    val appletMinor: Int,
) {
    /** Compares the protocol version only: the part that decides what a card can do. */
    fun isAtLeast(major: Int, minor: Int): Boolean =
        protocolMajor > major || (protocolMajor == major && protocolMinor >= minor)

    /**
     * True when removing or importing a seed may give the card a new identity. From the applet source:
     * 0.12-0.1 to 0.12-0.4 and an early 0.12-0.5 make a new key each time. The released 0.12-0.5 keeps
     * its key, but it reports the same version. Newer cards always keep it.
     */
    val mayChangeIdentity: Boolean
        get() = protocolMajor == 0 && protocolMinor == 12 && appletMajor == 0 && appletMinor <= 5

    /** From the applet source: certificates came with 0.12-0.5. */
    val hasCertificates: Boolean
        get() = isAtLeast(0, 13) || (isAtLeast(0, 12) && (appletMajor > 0 || appletMinor >= 5))

    /** From the applet source: the five-tap reset came with 0.12-0.4, and 0.16 replaced it with one command. */
    val resetWay: ResetWay
        get() = when {
            isAtLeast(0, 16) -> ResetWay.ONE_TAP
            isAtLeast(0, 13) -> ResetWay.FIVE_TAPS
            isAtLeast(0, 12) && (appletMajor > 0 || appletMinor >= 4) -> ResetWay.FIVE_TAPS
            else -> ResetWay.NOT_SUPPORTED
        }

    /**
     * From the applet source: up to 0.15 the card gets only the PUK, and the old PIN works again. From 0.16-0.1
     * it gets the PUK and a new PIN, in another format. 0.16-0.0 was a test version that may want either one.
     * A wrong format could use a PUK try, so Miftah21 sends nothing to it.
     */
    val unblockWay: UnblockWay
        get() = when {
            !isAtLeast(0, 12) -> UnblockWay.NOT_SUPPORTED
            !isAtLeast(0, 16) -> UnblockWay.OLD_PIN
            this == AppletVersion(0, 16, 0, 0) -> UnblockWay.NOT_SUPPORTED
            else -> UnblockWay.NEW_PIN
        }

    override fun toString() = "$protocolMajor.$protocolMinor-$appletMajor.$appletMinor"
}

/** What the PUK does on a locked card. */
enum class UnblockWay {
    NOT_SUPPORTED,

    /** The PIN from before works again. */
    OLD_PIN,

    /** The card gets a new PIN in the same step. */
    NEW_PIN,
}

/** How a card is reset to factory settings. */
enum class ResetWay(val taps: Int) { NOT_SUPPORTED(0), ONE_TAP(1), FIVE_TAPS(5) }
