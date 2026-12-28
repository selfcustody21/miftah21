// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Factory reset, from the card commands to the final answer. */
class FactoryResetTest {
    private val reader = testReader()

    private val fiveTaps: Map<String, () -> FakeCard> = mapOf(
        "0.12-0.4" to { FakeCard(V12, changesIdentity = true) },
        "early 0.12-0.5" to { FakeCard(V12_5, changesIdentity = true) },
        "0.12-0.5" to { FakeCard(V12_5) },
        "0.15" to { FakeCard(V15) },
    )

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity
    private fun FakeCard.count(identity: CardIdentity, left: Int) =
        reader.countReset(newTap(), identity, version, left)

    @Test
    fun whichVersionsCanBeReset() {
        val expected = mapOf(
            AppletVersion(0, 11, 0, 9) to ResetWay.NOT_SUPPORTED,
            AppletVersion(0, 12, 0, 3) to ResetWay.NOT_SUPPORTED,
            V12 to ResetWay.FIVE_TAPS, V12_5 to ResetWay.FIVE_TAPS, AppletVersion(0, 12, 0, 6) to ResetWay.FIVE_TAPS,
            AppletVersion(0, 14, 0, 1) to ResetWay.FIVE_TAPS, V15 to ResetWay.FIVE_TAPS,
            AppletVersion(0, 16, 0, 0) to ResetWay.ONE_TAP, V16 to ResetWay.ONE_TAP,
        )
        for ((version, way) in expected) assertEquals("$version", way, version.resetWay)
    }

    /** SELECT and the reset command, nothing else: any other command would cancel the count. */
    @Test
    fun onlyTheResetCommandIsSentWhileCounting() {
        for ((kind, make) in fiveTaps) {
            val card = make()
            val identity = card.identity()
            for (left in 4 downTo 1) {
                assertEquals(kind, ResetTapResult.Counted, card.count(identity, left))
                assertEquals(kind, listOf("SELECT", "COUNT"), card.sent)
            }
            val done = card.count(identity, 0) as ResetTapResult.Done
            assertTrue(kind, done.overview.isNew)
            val changes = kind == "0.12-0.4" || kind == "early 0.12-0.5"
            assertEquals(kind, if (changes) ResetCard.NOT_CONFIRMED else ResetCard.SAME, done.whose)
        }
    }

    /** The card's number counts, whatever the app expects. */
    @Test
    fun anyOtherNumberStops() {
        for ((kind, make) in fiveTaps) for (left in 4 downTo 0) {
            val answers = (0xFF01..0xFF05) + listOf(0xFFFF, 0x9000, 0x6D00, 0x6E00, 0x9C20, 0x6F00)
            for (answer in answers - (0xFF00 + left)) {
                val card = make()
                val identity = card.identity()
                card.answerWith = { if (it == "COUNT") answer else null }
                val expected = ResetTapResult.Stopped(ResetStop.WRONG_NUMBER, mayBeReset = left == 0)
                assertEquals("$kind $left %04X".format(answer), expected, card.count(identity, left))
                assertEquals(1, card.resetsSent)
            }
        }
    }

    @Test
    fun aCardThatWasNotTakenAwayStops() {
        val card = FakeCard(V12)
        val identity = card.identity()
        assertEquals(ResetTapResult.Counted, card.count(identity, 4))
        val result = reader.countReset(card.sameTapAgain(), identity, V12, 3)
        assertEquals(ResetTapResult.Stopped(ResetStop.WRONG_NUMBER, mayBeReset = false), result)
        assertTrue(card.isSetUp)
    }

    /** Only a fixed NFC number can prove that an older card with a new identity is the same card. */
    @Test
    fun aNewIdentityNeedsAFixedNfcNumber() {
        for (version in listOf(V12, V12_5)) for ((first, last) in listOf("04a1" to "04a1", "04a1" to null, null to "04a1")) {
            val card = FakeCard(version, changesIdentity = true, fixedNfcNumber = first)
            val identity = card.identity()
            card.fixedNfcNumber = last
            for (left in 4 downTo 1) card.count(identity, left)
            val expected = if (first == last) ResetCard.NEW_IDENTITY else ResetCard.NOT_CONFIRMED
            assertEquals("$version $first $last", expected, (card.count(identity, 0) as ResetTapResult.Done).whose)
        }
    }

    /** An earlier count was left on the card: it says "done" too early, and its status decides. */
    @Test
    fun aCardThatIsDoneTooEarly() {
        val card = FakeCard(V12_5)
        val identity = card.identity()
        card.tapsLeft = 1
        assertEquals(ResetCard.SAME, (card.count(identity, 4) as ResetTapResult.Done).whose)
    }

    @Test
    fun doneIsNotBelievedWithoutTheStatus() {
        val card = FakeCard(V12)
        val identity = card.identity()
        card.answerWith = { if (it == "COUNT") 0xFF00 else null }
        assertTrue(card.count(identity, 0) is ResetTapResult.NotReset)
    }

    /** Lost or damaged at every command of the tap that erases. */
    @Test
    fun everyFaultAtEveryStageOfTheLastTap() {
        for ((kind, make) in fiveTaps + ("0.16" to { FakeCard(V16) })) {
            fun prepared(): Pair<FakeCard, CardIdentity> {
                val card = make()
                val identity = card.identity()
                if (card.version != V16) for (left in 4 downTo 1) card.count(identity, left)
                return card to identity
            }
            fun last(card: FakeCard, identity: CardIdentity) =
                if (card.version == V16) reader.reset(card.newTap(), identity) else card.count(identity, 0)

            val (healthy, first) = prepared()
            assertTrue(kind, last(healthy, first) is ResetTapResult.Done)
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                val (card, identity) = prepared()
                val before = card.resetsSent
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = last(card, identity)
                val where = "$kind $fault at $stage $command -> $result"
                assertTrue(where, card.resetsSent - before <= 1)
                when (result) {
                    is ResetTapResult.Done -> assertFalse(where, card.isSetUp || card.hasSeed)
                    is ResetTapResult.NotReset -> assertTrue(where, card.isSetUp)
                    is ResetTapResult.NotSent -> {
                        assertEquals(where, before, card.resetsSent)
                        assertTrue(where, card.isSetUp)
                    }
                    is ResetTapResult.Stopped -> assertTrue(where, result.mayBeReset)
                    ResetTapResult.Counted -> throw AssertionError(where)
                }
            }
        }
    }

    @Test
    fun v16OnlyResetsTheCardFromTheFirstTap() {
        val card = FakeCard(V16)
        val identity = card.identity()
        val other = FakeCard(V16, name = "card B")
        assertEquals(ResetTapResult.NotSent(CardError.DIFFERENT_CARD), reader.reset(other.newTap(), identity))
        assertEquals(0, other.resetsSent)
        // Works without a PIN and with a locked one.
        card.pinTries = 0
        assertTrue(reader.reset(card.newTap(), identity) is ResetTapResult.Done)
        assertEquals(1, card.resetsSent)
    }

    @Test
    fun eachWayOnlyForItsOwnVersions() {
        val new = FakeCard(V16)
        assertTrue(new.count(new.identity(), 4) is ResetTapResult.NotSent)
        for (version in listOf(AppletVersion(0, 12, 0, 3), V12, V15)) {
            val old = FakeCard(version)
            assertTrue(reader.reset(old.newTap(), old.identity()) is ResetTapResult.NotSent)
            assertEquals(0, old.resetsSent)
        }
    }

    @Test
    fun nfcNumbers() {
        fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
        assertEquals("04a1b2c3d4e5f6", fixedNfcNumber(bytes(4, 0xA1, 0xB2, 0xC3, 0xD4, 0xE5, 0xF6), isTypeA = true))
        assertEquals("12345678", fixedNfcNumber(bytes(0x12, 0x34, 0x56, 0x78), isTypeA = true))
        assertNull("random", fixedNfcNumber(bytes(8, 1, 2, 3), isTypeA = true))
        assertNull("type B", fixedNfcNumber(bytes(1, 2, 3, 4), isTypeA = false))
        assertNull(fixedNfcNumber(null, isTypeA = true))
        assertNull(fixedNfcNumber(ByteArray(0), isTypeA = true))
        // Unknown or random numbers prove nothing, so they never stop a reset.
        for ((first, second) in listOf("04a1" to null, null to "04a1", null to null, "04a1" to "04a1")) {
            val card = FakeCard(V12, fixedNfcNumber = first)
            val identity = card.identity()
            card.fixedNfcNumber = second
            assertEquals(ResetTapResult.Counted, card.count(identity, 4))
        }
    }
}
