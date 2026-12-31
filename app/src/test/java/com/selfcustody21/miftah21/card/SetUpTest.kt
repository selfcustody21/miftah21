// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Set up, from the card commands to the final answer. */
class SetUpTest {
    private var reader = testReader()
    private val versions = listOf(AppletVersion(0, 12, 0, 3), V12, V12_5, V15, V16)

    private var made = 0

    /** Every card has its own identity, because Miftah21 remembers which cards refused. */
    private fun new(version: AppletVersion, startTries: Int = 3) = FakeCard(
        version, isSetUp = false, hasSeed = false, pinTries = startTries, label = ByteArray(0), name = "new ${made++}",
    )

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity
    private fun FakeCard.setUp(identity: CardIdentity, pin: String = "my PIN", puk: String = PUK, name: String = "") =
        reader.setUp(newTap(), identity, pin.toByteArray(), puk.toByteArray(), name)

    @Test
    fun everyVersion() {
        for (version in versions) {
            val card = new(version)
            val overview = (card.setUp(card.identity()) as SetUpResult.Done).overview
            assertTrue("$version", overview.isSetUp && overview.isUnlocked && !overview.hasSeed)
            assertEquals(MAX_TRIES, overview.pinTriesLeft)
            assertEquals(MAX_TRIES, overview.pukTriesLeft)
            assertEquals(listOf("my PIN $PUK"), card.setUpsSent)
            assertArrayEquals(PUK.toByteArray(), card.puk)
            assertEquals("The new PIN is checked", listOf("my PIN"), card.pinsSent)
        }
    }

    @Test
    fun longestAndShortestCodes() {
        for (version in versions) for (pin in listOf("1234", "0123456789abcdef")) {
            val card = new(version)
            assertTrue(card.setUp(card.identity(), pin) is SetUpResult.Done)
        }
    }

    @Test
    fun wrongCodesNeverLeaveThePhone() {
        val card = new(V16)
        val identity = card.identity()
        for ((pin, puk) in listOf("123" to PUK, "1".repeat(17) to PUK, "1234" to "abc", "12\n4" to PUK)) {
            assertTrue(card.setUp(identity, pin, puk) is SetUpResult.NotSent)
        }
        assertEquals(0, card.setUpsSent.size)
    }

    @Test
    fun bothCodesAreWiped() {
        val card = new(V15)
        val identity = card.identity()
        for (fault in listOf(null, Fault.LOST_BEFORE)) {
            card.faultAt = { _, _ -> fault }
            val pin = "1234".toByteArray()
            val puk = PUK.toByteArray()
            reader.setUp(card.newTap(), identity, pin, puk)
            assertTrue((pin + puk).all { it == 0.toByte() })
        }
    }

    @Test
    fun onlyTheNewCardFromTheFirstTap() {
        for (version in versions) {
            val card = new(version)
            val identity = card.identity()
            val other = FakeCard(version, isSetUp = false, hasSeed = false, name = "card B")
            assertEquals(SetUpResult.NotSent(CardError.DIFFERENT_CARD), other.setUp(identity))
            val used = FakeCard(version)
            assertTrue(used.setUp(used.identity()) is SetUpResult.AlreadySetUp)
            assertEquals(0, other.setUpsSent.size + used.setUpsSent.size)
        }
        val old = new(AppletVersion(0, 11, 0, 5))
        assertEquals(SetUpResult.NotSent(CardError.TOO_OLD), old.setUp(old.identity()))
    }

    @Test
    fun neverWithoutEncryption() {
        for (version in versions) {
            val card = new(version)
            val identity = card.identity()
            card.saysNoSecureChannel = true
            assertEquals(SetUpResult.NotSent(CardError.NOT_ENCRYPTED), card.setUp(identity))
            card.saysNoSecureChannel = false
            // The card forgets the channel. The library would open a new one and send everything again.
            card.answerWith = { if (it == "SETUP") 0x9C21 else null }
            assertEquals(SetUpResult.Unknown, card.setUp(identity))
            assertEquals(1, card.setUpsSent.size)
            assertFalse("unencrypted" in card.setUpsSent)
        }
    }

    /** Lost or damaged at every command. */
    @Test
    fun everyFaultAtEveryStage() {
        for (version in versions) {
            reader = testReader()
            val healthy = new(version)
            healthy.setUp(healthy.identity())
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                reader = testReader()
                val card = new(version)
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.setUp(identity)
                val where = "$version $fault at $stage $command -> $result"
                assertTrue(where, card.setUpsSent.size <= 1)
                assertTrue(where, card.pinsSent.size <= 1)
                when (result) {
                    is SetUpResult.Done -> assertTrue(where, card.isSetUp && card.pinChecks == 1)
                    is SetUpResult.NotSent -> assertTrue(where, card.setUpsSent.isEmpty() && !card.isSetUp)
                    is SetUpResult.Refused -> assertFalse(where, card.isSetUp)
                    SetUpResult.Unknown -> assertEquals(where, 1, card.setUpsSent.size)
                    is SetUpResult.PinNotAccepted, is SetUpResult.AlreadySetUp, is SetUpResult.FalseCertificate -> throw AssertionError(where)
                }
            }
        }
    }

    /** Each refusal can use a hidden PIN try, so one is the limit, whatever the user does. */
    @Test
    fun aRefusalIsNeverRepeated() {
        for (version in versions - V16) for (startTries in listOf(0, 3)) {
            val card = new(version, startTries)
            card.cutOffInSetUp = startTries > 0
            val identity = card.identity()
            if (startTries > 0) {
                assertEquals(SetUpResult.Unknown, card.setUp(identity))
                assertFalse("The card still looks new", card.isSetUp)
            }
            val sent = card.setUpsSent.size
            repeat(3) {
                val refused = card.setUp(identity) as SetUpResult.Refused
                assertTrue(refused.overview.refusedSetUp)
                assertTrue((reader.read(card.newTap()) as ReadResult.Card).overview.refusedSetUp)
            }
            assertEquals("$version $startTries", sent + 1, card.setUpsSent.size)
            assertEquals(if (startTries > 0) 4 else 0, card.pinTries)
            // Another new card is not blocked.
            val other = FakeCard(version, isSetUp = false, hasSeed = false, name = "card B", pinTries = 3)
            assertTrue(other.setUp(other.identity()) is SetUpResult.Done)
        }
    }

    /** After a set up that was cut off, the five-tap reset brings the start PIN back. */
    @Test
    fun theResetRepairsACutOffSetUp() {
        for (version in listOf(V12, V12_5, V15)) {
            val card = new(version)
            val identity = card.identity()
            card.cutOffInSetUp = true
            card.setUp(identity)
            assertTrue(card.setUp(identity) is SetUpResult.Refused)
            for (left in 4 downTo 1) reader.countReset(card.newTap(), identity, version, left)
            assertTrue((reader.read(card.newTap()) as ReadResult.Card).overview.refusedSetUp)
            for (left in 4 downTo 0) reader.countReset(card.newTap(), identity, version, left)
            assertFalse((reader.read(card.newTap()) as ReadResult.Card).overview.refusedSetUp)
            assertTrue("$version", card.setUp(identity) is SetUpResult.Done)
        }
    }

    @Test
    fun theCardSaysHowManyTriesItGives() {
        val card = FakeCard(V12_5, isSetUp = false, hasSeed = false, oldPukLimit = 2)
        assertEquals(2, (card.setUp(card.identity()) as SetUpResult.Done).overview.pukTriesLeft)
    }

    @Test
    fun aNewPinThatDoesNotWorkIsNotASuccess() {
        val card = new(V16)
        card.answerWith = { if (it == "PIN") 0x63C4 else null }
        assertTrue(card.setUp(card.identity()) is SetUpResult.PinNotAccepted)
    }

    /** Set up, then the PIN, then the name, then what the card says. */
    @Test
    fun theNameIsSavedAfterTheRest() {
        for (version in versions) for (name in listOf("Card 1", ARABIC, "x".repeat(64), "\u0628".repeat(32))) {
            reader = testReader()
            val card = new(version)
            val done = card.setUp(card.identity(), name = name) as SetUpResult.Done
            assertEquals("$version", SetUpName.SAVED, done.name)
            assertEquals(CardTitle.Named(name), done.overview.title)
            assertEquals(name, String(card.label))
            val sent = card.sent.dropWhile { it != "SETUP" }
            val checks = setOf("CERTIFICATE", "CHALLENGE")
            assertEquals(listOf("SETUP", "STATUS", "PIN", "SET LABEL", "LABEL"), sent.filter { it !in checks }.take(5))
            // A card with a false certificate gets no name.
            assertTrue("$version $sent", sent.indexOf("CERTIFICATE") in sent.indexOf("PIN")..sent.indexOf("SET LABEL"))
            assertEquals(1, card.sent.count { it == "PIN" })
        }
    }

    /** The app stops it earlier. If not, the card is set up without it. */
    @Test
    fun aNameThatIsNotAllowedNeverLeavesThePhone() {
        for (name in listOf("x".repeat(65), "\u0628".repeat(33), "abandon ".repeat(11) + "about")) {
            val card = new(V12_5)
            assertEquals(SetUpName.NOT_SAVED, (card.setUp(card.identity(), name = name) as SetUpResult.Done).name)
            assertEquals(0, card.labelsSent.size)
        }
    }

    @Test
    fun aCardWithoutNamesIsSetUp() {
        for (version in versions) {
            val card = new(version)
            card.answerWith = { if (it == "SET LABEL" || it == "LABEL") 0x6D00 else null }
            val done = card.setUp(card.identity(), name = "Card 1") as SetUpResult.Done
            assertEquals(SetUpName.NOT_SUPPORTED, done.name)
            assertTrue(done.overview.isUnlocked && card.isSetUp)
            assertEquals(CardTitle.Unnamed, done.overview.title)
        }
    }

    @Test
    fun aRefusedNameIsNotAFailedSetUp() {
        val card = new(V16)
        card.answerWith = { if (it == "SET LABEL") 0x6700 else null }
        val done = card.setUp(card.identity(), name = "Card 1") as SetUpResult.Done
        assertEquals(SetUpName.NOT_SAVED, done.name)
        assertEquals(CardTitle.Unnamed, done.overview.title)
    }

    @Test
    fun theCardMovesAway() {
        for (version in versions) {
            fun lost(fault: Fault, at: String): Pair<SetUpResult, FakeCard> {
                reader = testReader()
                val card = new(version)
                val identity = card.identity()
                card.faultAt = { _, command -> fault.takeIf { command == at } }
                val result = card.setUp(identity, name = "Card 1")
                assertTrue(card.setUpsSent.size <= 1 && card.pinsSent.size <= 1 && card.labelsSent.size <= 1)
                return result to card
            }
            // Before the set up.
            val (before, untouched) = lost(Fault.LOST_BEFORE, "CHANNEL")
            assertEquals(SetUpResult.NotSent(CardError.CARD_LOST), before)
            assertFalse(untouched.isSetUp)
            // Between the set up and the name, and during the name. Only the card knows if it has the name.
            for ((fault, at) in listOf(
                Fault.LOST_BEFORE to "SET LABEL", Fault.LOST_AFTER to "SET LABEL", Fault.LOST_BEFORE to "LABEL", Fault.LOST_AFTER to "LABEL",
            )) {
                val (result, card) = lost(fault, at)
                val done = result as SetUpResult.Done
                assertEquals("$version $fault $at", SetUpName.NOT_SAVED, done.name)
                assertEquals(CardTitle.Hidden, done.overview.title)
                assertTrue(done.overview.canEnterPin && card.isSetUp)
            }
            // Before the name, in the authenticity check. The card is set up, and the page says that the name is missing.
            if (version == V12_5 || version == V15 || version == V16) {
                val (result, card) = lost(Fault.LOST_BEFORE, "CERTIFICATE")
                val done = result as SetUpResult.Done
                assertEquals(SetUpName.NOT_SAVED, done.name)
                assertNull(done.overview.certificate)
                assertTrue(card.isSetUp && card.labelsSent.isEmpty())
            }
        }
    }

    @Test
    fun puks() {
        val made = List(2000) { buildString { Puk.make { append(it) } } }
        assertTrue(made.all { it.length == Puk.LENGTH && PinRules.isValid(it.toByteArray()) })
        assertEquals(made.size, made.toSet().size)
        assertEquals("Every character is used", Puk.CHARACTERS.toSet(), made.flatMap { it.toList() }.toSet())
        assertTrue(Puk.CHARACTERS.none { it in "0O1IL2Z5S8BUV".replace("V", "") })
        assertEquals(Puk.CHARACTERS.length, Puk.CHARACTERS.toSet().size)
    }

    private companion object {
        const val PUK = "ACDEFGHJKMNP"
        const val ARABIC = "\u0628\u0637\u0627\u0642\u062a\u064a 1"
    }
}
