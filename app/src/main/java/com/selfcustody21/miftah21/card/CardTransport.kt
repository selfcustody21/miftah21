// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.io.IOException

/** Sends one command to the card and returns its raw reply. */
fun interface CardTransport {
    @Throws(IOException::class)
    fun transceive(command: ByteArray): ByteArray

    /**
     * The card's NFC number, which the phone gets without sending a command. Null when it is not known,
     * or when the card makes up a new one for each tap.
     */
    val fixedNfcNumber: String? get() = null

    /** The card is still on the phone. It gets no command for this. */
    val isHere: Boolean get() = false
}

/** Why a card could not be read. The screens turn these into clear messages. */
enum class CardError {
    /** Another kind of card. */
    NOT_SATOCHIP,

    /** The card refused to open over NFC. Its owner may have turned NFC off on the card. */
    NFC_OFF_ON_CARD,

    /** The card moved away, or it started a new session. Tap again. */
    CARD_LOST,

    /** The card says encryption is not needed. Secrets are only ever sent encrypted, so refuse it. */
    NOT_ENCRYPTED,

    /** The reply was empty, damaged or unexpected. */
    BAD_REPLY,

    /** Not the card from the first tap. */
    DIFFERENT_CARD,

    /** The card asked for the PIN again. Only the user can enter it. */
    PIN_NEEDED,

    /** The applet is older than v0.12. Miftah21 can show its status but does not send it a PIN. */
    TOO_OLD,

    /** This path may not be exported. The screens already stop it, so this is only a second guard. */
    PATH_NOT_ALLOWED,

    /** Another card operation is still running. */
    BUSY,
}

/**
 * [id] as text, only if it stays the same in every tap. By the NFC standard, a random number of a type A
 * card has 4 bytes and starts with 08. Type B cards have no fixed number.
 */
fun fixedNfcNumber(id: ByteArray?, isTypeA: Boolean): String? = when {
    id == null || !isTypeA || id.size !in listOf(4, 7, 10) -> null
    id.size == 4 && id[0] == 0x08.toByte() -> null
    else -> id.joinToString("") { "%02x".format(it) }
}
