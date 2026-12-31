// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardOverviewTest {
    private val v11 = AppletVersion(0, 11, 0, 5)
    private val v12 = AppletVersion(0, 12, 0, 4)
    private val v15 = AppletVersion(0, 15, 0, 1)
    private val v16 = AppletVersion(0, 16, 0, 2)

    private val verified = CertificateCheck.Verified("Satochip")
    private val ready = CardOverview(
        version = v16, isSetUp = true, hasSeed = true, pinTriesLeft = 5, pukTriesLeft = 5,
        pinEntered = true, certificate = verified, label = "Sample", masterFingerprint = "0A1B2C3D",
    )
    private val pinNeeded = ready.copy(pinEntered = false)
    private val locked = pinNeeded.copy(pinTriesLeft = 0)
    private val new = pinNeeded.copy(isSetUp = false, hasSeed = false, pinTriesLeft = 0, pukTriesLeft = 0)

    @Test
    fun states() {
        assertEquals(CardState.READY, ready.state)
        assertEquals(CardState.PIN_NEEDED, pinNeeded.state)
        assertEquals(CardState.PIN_LOCKED, locked.state)
        assertEquals(CardState.PIN_LOCKED, locked.copy(hasSeed = false).state)
        assertEquals(CardState.NEW, new.state)
        assertEquals(CardState.NO_SEED, ready.copy(hasSeed = false).state)
        // That there is no seed is shown after the PIN.
        assertEquals(CardState.PIN_NEEDED, pinNeeded.copy(hasSeed = false).state)
    }

    /** The name comes from Miftah21's own list, and only when it was checked now. */
    @Test
    fun onlyAVerifiedCardHasAMaker() {
        assertEquals("Satochip", ready.maker)
        assertNull(ready.copy(version = v15, pinEntered = false).maker)
        for (result in listOf(CertificateCheck.UnknownMaker, CertificateCheck.None, CertificateCheck.Mismatch, null)) {
            assertNull(ready.copy(certificate = result).maker)
        }
    }

    @Test
    fun anotherTapIsOfferedOnlyWhenItHelps() {
        val open = ready.copy(certificate = null)
        for (card in listOf(open, open.copy(version = v15), open.copy(pinEntered = false), locked.copy(certificate = null))) {
            assertTrue("$card", card.canCheckAgain)
        }
        // Finished, new, too old, waiting for the PIN anyway, or locked so that the card can not answer.
        val others = listOf(
            ready, ready.copy(certificate = CertificateCheck.None), new.copy(certificate = null), open.copy(version = v11),
            open.copy(version = v15, pinEntered = false), locked.copy(version = v15, certificate = null),
        )
        for (card in others) assertFalse("$card", card.canCheckAgain)
    }

    @Test
    fun fullVersionIsShown() {
        assertEquals("0.16-0.2", v16.toString())
        assertEquals("0.12-0.4", v12.toString())
    }

    @Test
    fun versionsCompareByNumber() {
        assertTrue(v16.isAtLeast(0, 16))
        assertFalse(v15.isAtLeast(0, 16))
        assertFalse(AppletVersion(0, 9, 0, 1).isAtLeast(0, 12))
        assertTrue(AppletVersion(1, 0, 0, 0).isAtLeast(0, 16))
    }

    @Test
    fun nameIsShownOnlyAfterThePin() {
        assertEquals(CardTitle.Named("Sample"), ready.title)
        assertEquals(CardTitle.Named("Sample"), ready.copy(hasSeed = false).title)
        assertEquals(CardTitle.Unnamed, ready.copy(label = null).title)
        assertEquals(CardTitle.Unnamed, ready.copy(label = "").title)
        for (card in listOf(pinNeeded, pinNeeded.copy(hasSeed = false), locked, new)) {
            assertEquals(CardTitle.Hidden, card.title)
        }
        assertEquals(CardTitle.Hidden, locked.copy(pinEntered = true).title)
    }

    @Test
    fun fingerprintNeedsSeedAndPin() {
        assertEquals("0A1B2C3D", ready.visibleFingerprint)
        for (card in listOf(pinNeeded, ready.copy(hasSeed = false), locked.copy(pinEntered = true), new)) {
            assertNull(card.visibleFingerprint)
        }
    }

    @Test
    fun oldCardsNeedThePinForTheAuthenticityCheck() {
        for (version in listOf(v12, v15)) for (result in listOf(verified, null)) {
            val card = pinNeeded.copy(version = version, certificate = result)
            assertEquals(Authenticity.NEEDS_PIN, card.authenticity)
            assertEquals(Authenticity.NEEDS_PIN, card.copy(hasSeed = false).authenticity)
            assertEquals(Authenticity.NOT_CHECKED, card.copy(pinTriesLeft = 0).authenticity)
            assertEquals(Authenticity.NOT_CHECKED, card.copy(pinTriesLeft = 0, pinEntered = true).authenticity)
        }
        assertEquals(Authenticity.VERIFIED, ready.copy(version = v15).authenticity)
        // A false certificate that was seen before stays known, also before the PIN and when the card is locked.
        for (version in listOf(v12, v15)) for (card in listOf(pinNeeded, locked, pinNeeded.copy(hasSeed = false))) {
            assertEquals(Authenticity.MISMATCH, card.copy(version = version, certificate = CertificateCheck.Mismatch).authenticity)
        }
        assertEquals(Authenticity.MISMATCH, ready.copy(version = v15, certificate = CertificateCheck.Mismatch).authenticity)
    }

    @Test
    fun version16IsCheckedWithoutThePin() {
        for (card in listOf(ready, pinNeeded, locked)) {
            assertEquals(Authenticity.VERIFIED, card.authenticity)
            assertEquals(Authenticity.MISMATCH, card.copy(certificate = CertificateCheck.Mismatch).authenticity)
            assertEquals(Authenticity.NOT_CHECKED, card.copy(certificate = null).authenticity)
        }
    }

    @Test
    fun newCardsAndVeryOldCardsAreNeverChecked() {
        for (version in listOf(v12, v15, v16)) {
            assertEquals(Authenticity.NOT_CHECKED, new.copy(version = version).authenticity)
        }
        for (card in listOf(ready, pinNeeded, locked)) {
            assertEquals(Authenticity.NOT_CHECKED, card.copy(version = v11).authenticity)
        }
    }

    @Test
    fun enterPinIsOfferedOnlyWhenItHelps() {
        assertTrue(pinNeeded.isWaitingForPin)
        assertTrue(pinNeeded.copy(hasSeed = false).isWaitingForPin)
        for (card in listOf(ready, locked, new)) assertFalse(card.isWaitingForPin)
    }

    /** Whatever else the card says, below v0.12 the badge is "Not supported" and nothing can be done with it. */
    @Test
    fun oldCardIsNotSupported() {
        for (card in listOf(ready, pinNeeded, locked, new)) {
            val old = card.copy(version = v11)
            assertEquals(CardState.NOT_SUPPORTED, old.state)
            assertEquals(false, old.canEnterPin)
            assertEquals(emptyList<CardAction>(), menuFor(old))
            assertEquals(card.state, card.copy(version = AppletVersion(0, 12, 0, 5)).state)
        }
    }
}
