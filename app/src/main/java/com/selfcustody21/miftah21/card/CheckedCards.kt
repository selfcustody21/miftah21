// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

/**
 * Finished certificate checks. Only in memory, until the app is closed, and never saved.
 *
 * A result counts only for the card that signs the encrypted connection with the same key. A check that was not finished
 * is not kept, so it is done again.
 */
class CheckedCards {
    /** [key]: the one in the certificate. The card proved that it has it. Null when there is no readable certificate. */
    private class Checked(val card: CardIdentity, val key: String?, val result: CertificateCheck) {
        fun isAbout(other: CardIdentity) = if (key != null) other.has(key) else card.isSameCardAs(other)
    }

    private val all = mutableListOf<Checked>()

    @Synchronized
    fun find(card: CardIdentity): CertificateCheck? = all.find { it.isAbout(card) }?.result

    /** A certificate that does not match stays so. */
    @Synchronized
    internal fun remember(card: CardIdentity, key: String?, result: CertificateCheck) {
        if (find(card) == CertificateCheck.Mismatch) return
        all.removeAll { it.isAbout(card) }
        all += Checked(card, key, result)
    }

    override fun toString() = "CheckedCards"

    companion object {
        /** One for the whole app: Android can make the screen again while the app goes on. */
        val ofThisApp = CheckedCards()
    }
}
