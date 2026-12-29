// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unblock PIN, from the card commands to the final answer. */
class UnblockPinTest {
    private val reader = testReader()
    private val oldVersions = listOf(AppletVersion(0, 12, 0, 3), V12, V12_5, V15)
    private val newVersions = listOf(AppletVersion(0, 16, 0, 1), V16)

    private fun locked(version: AppletVersion, pukTries: Int = 5) = FakeCard(version, pinTries = 0, pukTries = pukTries)
    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity
    private fun FakeCard.hasPin(value: String) = pin.contentEquals(value.toByteArray())
    private fun FakeCard.newPin() = if (version in oldVersions) null else "5678"
    private fun FakeCard.unblock(
        identity: CardIdentity, puk: String = "87654321", new: String? = newPin(), lastTry: Boolean = false,
    ) = reader.unblock(newTap(), identity, puk.toByteArray(), new?.toByteArray(), lastTry)

    @Test
    fun olderCardsGetOnlyThePukAndKeepTheOldPin() {
        for (version in oldVersions) {
            val card = locked(version)
            val done = card.unblock(card.identity()) as UnblockResult.OldPinWorks
            assertEquals(5, done.overview.pinTriesLeft)
            assertEquals(listOf("87654321"), card.unblocksSent)
            assertTrue(card.hasPin("1234"))
            assertEquals("No PIN is sent", 0, card.pinsSent.size)
        }
    }

    @Test
    fun newerCardsGetANewPin() {
        for (version in newVersions) {
            val card = locked(version)
            val result = card.unblock(card.identity()) as UnblockResult.NewPin
            assertTrue((result.change as ChangeResult.Done).overview.isUnlocked)
            assertEquals(listOf("87654321 5678"), card.unblocksSent)
            assertEquals(listOf("5678"), card.pinsSent)
            assertTrue(card.hasPin("5678"))
        }
    }

    /** A wrong format could use a PUK try, so nothing is sent. */
    @Test
    fun theWrongFormatIsNeverSent() {
        for (version in oldVersions + newVersions + AppletVersion(0, 16, 0, 0)) {
            val card = locked(version)
            val identity = card.identity()
            val wrong = if (version in oldVersions) listOf("5678") else listOf(null)
            for (new in if (version == AppletVersion(0, 16, 0, 0)) listOf(null, "5678") else wrong) {
                assertTrue("$version", card.unblock(identity, new = new) is UnblockResult.NotSent)
            }
            assertEquals(0, card.unblocksSent.size)
            assertEquals(5, card.pukTries)
        }
    }

    @Test
    fun aWrongPukUsesOneTry() {
        for (version in oldVersions + newVersions) {
            val card = locked(version, pukTries = 2)
            val identity = card.identity()
            assertEquals(UnblockResult.WrongPuk(1), card.unblock(identity, "11111111"))
            assertEquals(UnblockResult.ConfirmLastTry, card.unblock(identity, "11111111"))
            assertEquals(1, card.unblocksSent.size)
            assertEquals(UnblockResult.WrongPuk(0), card.unblock(identity, "11111111", lastTry = true))
            assertEquals(UnblockResult.PukLocked, card.unblock(identity))
            assertEquals(2, card.unblocksSent.size)
            assertTrue(card.hasPin("1234"))
        }
    }

    @Test
    fun onlyTheSameLockedCard() {
        for (version in oldVersions + newVersions) {
            val identity = locked(version).identity()
            val other = FakeCard(version, name = "card B", pinTries = 0)
            assertEquals(UnblockResult.NotSent(CardError.DIFFERENT_CARD), other.unblock(identity))
            val open = FakeCard(version, pinTries = 1)
            assertTrue(open.unblock(open.identity()) is UnblockResult.NotLocked)
            val new = FakeCard(version, isSetUp = false, hasSeed = false)
            assertEquals(UnblockResult.NotSent(CardError.BAD_REPLY), new.unblock(new.identity()))
            assertEquals(0, other.unblocksSent.size + open.unblocksSent.size + new.unblocksSent.size)
        }
    }

    @Test
    fun badCodesAreNotSentAndEverythingIsWiped() {
        val card = locked(V16)
        val identity = card.identity()
        for ((puk, new) in listOf("123" to "5678", "1234" to "567", "12345678901234567" to "5678", "87654321" to "5678")) {
            val codes = listOf(puk.toByteArray(), new.toByteArray())
            reader.unblock(card.newTap(), identity, codes[0], codes[1])
            assertTrue(codes.all { code -> code.all { it == 0.toByte() } })
        }
        assertEquals(listOf("87654321 5678"), card.unblocksSent)
    }

    @Test
    fun neverWithoutEncryption() {
        for (version in oldVersions + newVersions) {
            val card = locked(version)
            val identity = card.identity()
            card.saysNoSecureChannel = true
            assertEquals(UnblockResult.NotSent(CardError.NOT_ENCRYPTED), card.unblock(identity))
            card.saysNoSecureChannel = false
            // The library would open a new channel, or ask for a PIN, and send everything again.
            for (answer in listOf(0x9C21, 0x9C06, 0x9C03, 0x6F00)) {
                card.answerWith = { if (it == "UNBLOCK") answer else null }
                assertEquals(UnblockResult.Unknown, card.unblock(identity))
            }
            assertEquals(4, card.unblocksSent.size)
            assertFalse("unencrypted" in card.unblocksSent)
        }
    }

    /** Unlocked, but the card did not take the new PIN. */
    @Test
    fun aLieIsNotASuccess() {
        for (version in newVersions) {
            val card = locked(version)
            card.liesAboutChange = true
            val change = (card.unblock(card.identity()) as UnblockResult.NewPin).change as ChangeResult.NewNotAccepted
            assertEquals(4, change.overview.pinTriesLeft)
        }
        // "OK", but still locked.
        for (version in oldVersions + newVersions) {
            val card = locked(version)
            val identity = card.identity()
            card.faultAt = { _, command -> Fault.BARE_OK.takeIf { command == "UNBLOCK" } }
            val result = card.unblock(identity)
            assertTrue("$result", result == UnblockResult.Unknown || result == UnblockResult.NewPin(ChangeResult.Unknown))
            assertEquals(0, card.pinsSent.size)
        }
    }

    /** The card said "OK" to the new PIN, but nothing after that shows it. */
    @Test
    fun detailsNotRead() {
        for (version in newVersions) {
            val card = locked(version)
            val identity = card.identity()
            card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "LABEL" } }
            assertEquals(UnblockResult.NewPin(ChangeResult.Unknown), card.unblock(identity))
            assertEquals(1, card.unblocksSent.size)
        }
    }

    @Test
    fun everyFaultAtEveryStage() {
        for (version in oldVersions + newVersions) for (puk in listOf("87654321", "11111111")) {
            val healthy = locked(version)
            healthy.unblock(healthy.identity(), puk)
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                val card = locked(version)
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.unblock(identity, puk)
                val where = "$version $puk $fault at $stage $command -> $result"
                assertTrue(where, card.unblocksSent.size <= 1 && card.pinsSent.size <= 1)
                assertTrue(where, card.pukTries >= 4)
                when (result) {
                    is UnblockResult.OldPinWorks -> assertTrue(where, card.pinTries == 5 && card.hasPin("1234"))
                    is UnblockResult.NewPin -> when (result.change) {
                        is ChangeResult.Done -> assertTrue(where, card.hasPin("5678") && card.pinChecks == 1)
                        else -> assertEquals(where, 1, card.unblocksSent.size)
                    }
                    is UnblockResult.WrongPuk -> assertTrue(where, puk == "11111111" && card.pinTries == 0)
                    is UnblockResult.NotSent -> assertTrue(where, card.unblocksSent.isEmpty() && card.pukTries == 5)
                    UnblockResult.Unknown -> assertEquals(where, 1, card.unblocksSent.size)
                    else -> throw AssertionError(where)
                }
            }
        }
    }
}
