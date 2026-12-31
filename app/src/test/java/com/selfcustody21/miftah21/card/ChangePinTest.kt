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

/** Change PIN, from the card commands to the final answer. */
class ChangePinTest {
    private var reader = testReader()
    private val versions = listOf(AppletVersion(0, 12, 0, 3), V12, V12_5, V15, V16)

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity
    private fun FakeCard.change(
        identity: CardIdentity, old: String = "1234", new: String = "my new PIN", lastTry: Boolean = false,
    ) = reader.changePin(newTap(), identity, old.toByteArray(), new.toByteArray(), lastTry)

    private fun FakeCard.hasPin(value: String) = pin.contentEquals(value.toByteArray())

    @Test
    fun everyVersion() {
        for (version in versions) for (hasSeed in listOf(true, false)) for (new in listOf("5678", "a B|~!z {4567890")) {
            val card = FakeCard(version, hasSeed = hasSeed, pinTries = 3)
            val done = card.change(card.identity(), new = new) as ChangeResult.Done
            assertTrue("$version", done.overview.isUnlocked)
            assertEquals(5, done.overview.pinTriesLeft)
            assertTrue(card.hasPin(new))
            assertEquals(listOf("1234 $new"), card.changesSent)
            assertEquals("Only the new PIN is checked", listOf(new), card.pinsSent)
        }
    }

    @Test
    fun aWrongOldPinUsesOneTry() {
        for (version in versions) {
            val card = FakeCard(version)
            val identity = card.identity()
            assertEquals(ChangeResult.WrongOld(4), card.change(identity, old = "9999"))
            assertEquals(4, card.pinTries)
            card.pinTries = 1
            assertEquals(ChangeResult.ConfirmLastTry, card.change(identity, old = "9999"))
            assertEquals(1, card.changesSent.size)
            assertEquals(ChangeResult.WrongOld(0), card.change(identity, old = "9999", lastTry = true))
            assertEquals(ChangeResult.Locked, card.change(identity))
            assertEquals(2, card.changesSent.size)
            assertEquals(0, card.pinsSent.size)
            assertTrue(card.hasPin("1234"))
        }
    }

    @Test
    fun onlyTheSameCard() {
        for (version in versions) {
            val identity = FakeCard(version).identity()
            val other = FakeCard(version, name = "card B")
            assertEquals(ChangeResult.NotSent(CardError.DIFFERENT_CARD), other.change(identity))
            val new = FakeCard(version, isSetUp = false, hasSeed = false)
            assertEquals(ChangeResult.NotSent(CardError.BAD_REPLY), new.change(new.identity()))
            assertEquals(0, other.changesSent.size + new.changesSent.size)
        }
        val old = FakeCard(AppletVersion(0, 11, 0, 5))
        assertEquals(ChangeResult.NotSent(CardError.TOO_OLD), old.change(old.identity()))
    }

    @Test
    fun badCodesAreNotSent() {
        val card = FakeCard(V16)
        val identity = card.identity()
        for ((old, new) in listOf("123" to "5678", "1234" to "567", "1234" to "12345678901234567", "1234" to "56\u00e978")) {
            assertEquals(ChangeResult.Refused, card.change(identity, old, new))
        }
        assertEquals(0, card.changesSent.size)
    }

    @Test
    fun bothPinsAreAlwaysWiped() {
        val card = FakeCard(V16)
        val identity = card.identity()
        for (transport in listOf(card.newTap(), FakeCard(V16, name = "card B"), FakeCard(V16, isSatochip = false))) {
            val old = "1234".toByteArray()
            val new = "5678".toByteArray()
            reader.changePin(transport, identity, old, new)
            assertTrue((old + new).all { it == 0.toByte() })
        }
    }

    @Test
    fun neverWithoutEncryption() {
        for (version in versions) {
            val card = FakeCard(version)
            val identity = card.identity()
            card.saysNoSecureChannel = true
            assertEquals(ChangeResult.NotSent(CardError.NOT_ENCRYPTED), card.change(identity))
            card.saysNoSecureChannel = false
            // The library would open a new channel and send everything again.
            card.answerWith = { if (it == "CHANGE") 0x9C21 else null }
            assertEquals(ChangeResult.Unknown, card.change(identity))
            card.answerWith = { if (it == "CHANGE") 0x9C06 else null }
            assertEquals(ChangeResult.Unknown, card.change(identity))
            assertEquals(listOf("1234 my new PIN", "1234 my new PIN"), card.changesSent)
        }
    }

    /** The card says "changed" but the new PIN does not work. */
    @Test
    fun aLieIsNotASuccess() {
        for (version in versions) {
            val card = FakeCard(version)
            card.liesAboutChange = true
            val result = card.change(card.identity()) as ChangeResult.NewNotAccepted
            assertEquals(4, result.overview.pinTriesLeft)
            assertEquals(1, card.pinsSent.size)
        }
        // With one try left, the check itself could lock the card.
        val card = FakeCard(V16, pinTries = 1)
        val identity = card.identity()
        card.faultAt = { _, command -> Fault.BARE_OK.takeIf { command == "CHANGE" } }
        assertEquals(ChangeResult.Unknown, card.change(identity, lastTry = true))
        assertEquals(1, card.pinTries)
        assertEquals(0, card.pinsSent.size)
    }

    /** Lost or damaged at every command, with the right and with a wrong old PIN. */
    @Test
    fun everyFaultAtEveryStage() {
        for (version in versions) for (old in listOf("1234", "9999")) {
            reader = testReader()
            val healthy = FakeCard(version)
            healthy.change(healthy.identity(), old)
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                // A new one, so that nothing is known about the card.
                reader = testReader()
                val card = FakeCard(version)
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.change(identity, old)
                val where = "$version $old $fault at $stage $command -> $result"
                assertTrue(where, card.changesSent.size <= 1)
                // Before v0.16 the certificate needs the old PIN first.
                assertTrue(where, card.pinsSent.count { it == old } <= 1 && card.pinsSent.count { it != old } <= 1)
                assertTrue(where, card.pinTries >= 4)
                when (result) {
                    is ChangeResult.Done -> assertTrue(where, card.hasPin("my new PIN") && card.pinsSent.last() == "my new PIN")
                    is ChangeResult.NotSent -> assertTrue(where, card.changesSent.isEmpty() && card.hasPin("1234"))
                    is ChangeResult.WrongOld -> assertTrue(where, card.hasPin("1234") && old == "9999")
                    is ChangeResult.NewNotAccepted -> assertTrue(where, fault == Fault.BARE_OK && card.hasPin("1234"))
                    ChangeResult.Unknown -> assertEquals(where, 1, card.changesSent.size)
                    ChangeResult.MayHaveUsedATry -> assertTrue(where, card.changesSent.isEmpty() && card.hasPin("1234"))
                    is ChangeResult.FalseCertificate, ChangeResult.Refused, ChangeResult.Locked, ChangeResult.ConfirmLastTry -> throw AssertionError(where)
                }
            }
        }
    }

    /** The card said "OK" to the new PIN, but nothing after that shows it. That is not a sure success. */
    @Test
    fun detailsNotRead() {
        val card = FakeCard(V16)
        val identity = card.identity()
        card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "LABEL" } }
        assertEquals(ChangeResult.Unknown, card.change(identity))
        card.faultAt = { _, _ -> null }
        assertNotNull(card.change(identity, "my new PIN", "1234") as? ChangeResult.Done)
        assertFalse(card.hasPin("my new PIN"))
    }
}
