// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.nfc

import com.selfcustody21.miftah21.about.TestNotes
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.TapStep
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.PinTask
import com.selfcustody21.miftah21.flow.Reason
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.TapWays
import com.selfcustody21.miftah21.flow.WaitsForCard
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A tap that fails must never lose what the user did before, never use a PIN try, and never read without an end. */
class BrokenTapsTest {
    private class App {
        var now = 0L
        val phone = FakePhone()
        val flow = CardFlow(testReader(), clock = { now }, inBackground = { it() })
        val lifts = mutableListOf<Boolean>()

        /** What happens while the app waits for the card to be taken away. */
        var onPause: () -> Unit = {}
        val reader = NfcCardReader(phone, { now }, { now += it; onPause() })
            .apply { start(onState = {}, onMustLift = lifts::add, onCard = flow::onCard) }

        fun tap(card: FakeCard, after: Long = 10_000) {
            now += after
            reader.keepListening()
            assertTrue(phone.hold(card.newTap()))
        }

        val ways = TapWays(flow, press = { it() }, tap = ::tap, scan = {})
        inline fun <reified T : Step> at(): T = flow.step as? T ?: error("At ${flow.step}")
    }

    private val address = "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"

    private fun lostAt(app: App, card: FakeCard, stage: Int, fault: Fault = Fault.LOST_AFTER) {
        card.faultAt = { index, _ -> fault.takeIf { index == stage } }
        app.tap(card)
        card.faultAt = { _, _ -> null }
    }

    private fun isStillThere(step: Step): Boolean {
        val task = when (step) {
            is Step.PinTap -> step.task
            is Step.CheckAgain -> step.task
            is Step.EnterPin -> step.task
            else -> null
        }
        return (task as? PinTask.VerifyAddress)?.check?.address?.text == address
    }

    /** The bug of the phone test: after a broken tap the card page came back, and the address was lost. */
    @Test
    fun aBrokenTapInVerifyAddressLosesNothing() {
        for (version in listOf(V12_5, V16)) {
            val healthy = App()
            val stages = healthy.ways.all.getValue("Verify address")().also(healthy::tap).sent.toList()
            val expected = healthy.at<AddressStep.Done>()
            for (stage in stages.indices) for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER)) {
                val where = "$version $fault at $stage ${stages[stage]}"
                val app = App()
                val card = app.ways.all.getValue("Verify address")()
                val sent = card.pinsSent.size
                lostAt(app, card, stage, fault)
                assertTrue("$where ${app.flow.step}", isStillThere(app.flow.step))
                assertTrue(where, card.pinsSent.size <= sent + 1)
                if (stages[stage] == "PIN") {
                    // Only here nobody knows if a try was used. The tries are read first, then the PIN is asked again.
                    assertEquals(where, Reason.TRY_MAY_BE_USED, app.at<Step.CheckAgain>().reason)
                    app.tap(card)
                    assertEquals(where, sent + 1, card.pinsSent.size)
                    assertTrue(where, isStillThere(app.at<Step.EnterPin>()))
                    "1234".forEach(app.flow.pin::add)
                    app.flow.submitPin()
                } else {
                    val tap = app.at<Step.PinTap>()
                    assertEquals(where, CardError.CARD_LOST, tap.problem)
                    assertEquals(where, stage > stages.indexOf("PIN"), tap.isPinRight)
                }
                app.tap(card)
                assertEquals(where, expected.outcome, app.at<AddressStep.Done>().outcome)
                assertEquals(where, expected.cardPaths, app.at<AddressStep.Done>().cardPaths)
                assertEquals(where, address, app.at<AddressStep.Done>().check.address.text)
                assertEquals(where, 5, card.pinTries)
            }
        }
    }

    @Test
    fun tenBrokenTapsInARow() {
        for (name in listOf("Verify address", "Verify address, vault", "Export wallet", "Check PIN", "Sign transaction, read key")) {
            val app = App()
            val card = app.ways.all.getValue(name)()
            val start = app.flow.step
            repeat(10) {
                // At the start, in the middle, and at the last command.
                lostAt(app, card, listOf(0, 5, 6)[it % 3])
                val now = app.at<Step.PinTap>()
                assertEquals(name, start, now.copy(problem = null, isPinRight = false))
                assertEquals(name, 5, card.pinTries)
            }
            app.tap(card)
            assertFalse(name, app.flow.step is WaitsForCard)
            assertEquals("The PIN is not kept after that", 0, app.flow.pin.length)
        }
    }

    /** The PIN that was right is kept only for the same card, and only on this screen. */
    @Test
    fun theKeptPinGoesOnlyToTheSameCard() {
        val app = App()
        val card = app.ways.all.getValue("Verify address")()
        lostAt(app, card, 5)
        assertTrue(app.at<Step.PinTap>().isPinRight)
        val other = FakeCard(V12_5, name = "another")
        app.tap(other)
        assertEquals(CardError.DIFFERENT_CARD, app.at<Step.PinTap>().problem)
        assertEquals(0, other.pinsSent.size)
        assertTrue(isStillThere(app.flow.step))
        app.flow.onHidden()
        assertEquals(0, app.flow.pin.length)
        assertTrue(app.flow.step is Step.FirstTap)
    }

    /** Signing is an approval: after a lost card the PIN is asked again. The payment stays. */
    @Test
    fun signingAsksForThePinAgain() {
        val app = App()
        val card = app.ways.all.getValue("Sign transaction")()
        lostAt(app, card, 7)
        assertTrue(app.at<Step.EnterPin>().task is PinTask.Sign)
        assertEquals(0, app.flow.pin.length)
        "1234".forEach(app.flow.pin::add)
        app.flow.submitPin()
        app.tap(card)
        app.at<SignStep.Done>()
    }

    /** The phone finds a card that lies still again and again. After a broken tap it gets no command until it was away. */
    @Test
    fun aCardThatStaysIsNotReadAgain() {
        val app = App()
        val card = app.ways.all.getValue("Verify address")()
        card.staysHere = true
        var looks = 0
        app.onPause = {
            // A tap screen asks for cards all the time.
            app.reader.keepListening()
            if (++looks == 30) card.staysHere = false
        }
        lostAt(app, card, 5)
        assertEquals(30, looks)
        assertTrue(app.lifts.contains(true))
        assertFalse("The text goes away with the card", app.lifts.last())
        val pins = card.pinsSent.size
        // A bad connection: the same card comes back at once, many times.
        repeat(20) {
            app.tap(card, after = NfcCardReader.LIFT_MS - 100)
            assertEquals(0, card.sent.size)
        }
        assertEquals(pins, card.pinsSent.size)
        assertEquals(CardError.CARD_LOST, app.at<Step.PinTap>().problem)
        app.tap(card, after = NfcCardReader.LIFT_MS)
        app.at<AddressStep.Done>()
        // After a good tap nothing has to be lifted.
        app.flow.leave()
        app.tap(card, after = 10)
        app.at<Step.Overview>()
    }

    /** A phone that never says that the card is gone, or an app that is left. */
    @Test
    fun theWaitAlwaysEnds() {
        val app = App()
        val card = app.ways.all.getValue("Verify address")()
        card.staysHere = true
        val from = app.now
        lostAt(app, card, 5)
        assertTrue(app.now - from <= NfcCardReader.MOST_MS + 11_000)
        app.onPause = { app.reader.stop() }
        val before = app.now
        lostAt(app, card, 5)
        assertTrue(app.now - before < 11_000)
        assertFalse(app.lifts.last())
    }

    @Test
    fun slowCards() {
        for (version in listOf(V12_5, V16)) for (seconds in listOf(1, 2, 5)) for (name in listOf("Opening screen", "Verify address", "Export wallet", "Sign transaction")) {
            val app = App()
            val card = app.ways.all.getValue(name)()
            card.phoneGivesUpAfter = SmartCardTransport.TIMEOUT_MS.toLong()
            card.answersAfter = { seconds * 1_000L }
            app.tap(card)
            assertFalse("$name $seconds", app.flow.step is WaitsForCard)
            assertEquals("One secure connection in a tap", 1, card.sent.count { it == "CHANNEL" })
            assertTrue(card.waited >= seconds * 1_000L)
        }
        // A card that never answers: one clear end, and no second question.
        val app = App()
        val card = app.ways.all.getValue("Verify address")()
        card.phoneGivesUpAfter = SmartCardTransport.TIMEOUT_MS.toLong()
        card.answersAfter = { if (it == "CHANNEL") 60_000L else 0 }
        app.tap(card)
        assertEquals("CHANNEL", card.sent.last())
        assertEquals(CardError.CARD_LOST, app.at<Step.PinTap>().problem)
    }

    /** A slow card needs a long time for each key. */
    @Test
    fun noKeyIsAskedForTwice() {
        val most = mapOf(
            "Check PIN" to 1, "Verify address" to 1, "Sign transaction, read key" to 1, "Verify address, vault" to 1,
            "Export wallet" to 3, "Sign transaction" to 4, "Sign transaction, vault" to 4,
        )
        for ((name, count) in most) {
            val app = App()
            val card = app.ways.all.getValue(name)()
            app.tap(card)
            assertEquals(name, card.pathsRead.distinct(), card.pathsRead)
            assertEquals("$name ${card.pathsRead}", count, card.pathsRead.size)
        }
    }

    /** The debug app shows times. It must never show anything else. */
    @Test
    fun timesHaveOnlyNamesAndNumbers() {
        TestNotes.clear()
        val app = App()
        val card = app.ways.all.getValue("Sign transaction")()
        app.tap(card)
        lostAt(app, FakeCard(V16), 2)
        val lines = TestNotes.lines().filter { it.startsWith("Tap") }
        assertTrue(lines.isNotEmpty() && lines.size <= 4)
        val names = TapStep.entries.joinToString("|") { it.name.lowercase().replace('_', ' ') }
        val form = Regex("Tap [1-4]: (($names) [0-9]+ ms( \\(stopped\\))?(, )?)+")
        for (line in lines) assertTrue(line, form.matches(line))
        assertTrue(lines.any { "signature" in it })
        val release = java.io.File("src/release/java/com/selfcustody21/miftah21/about/TestNotes.kt").readText()
        assertTrue("fun lines(): List<String> = emptyList()" in release)
        assertFalse(Regex("\\bva[lr]\\b").containsMatchIn(release))
        TestNotes.clear()
    }

    /** The time limit is set after every new connection, before the first command. */
    @Test
    fun timeLimitComesBeforeTheFirstCommand() {
        val done = mutableListOf<String>()
        var isOpen = false
        val card = object : SmartCard {
            override val isConnected get() = isOpen
            override fun connect() {
                isOpen = true
                done += "connect"
            }
            override fun setTimeout(milliseconds: Int) {
                done += "limit $milliseconds"
            }
            override fun transceive(command: ByteArray): ByteArray {
                if (!isOpen) throw IllegalStateException()
                done += "command"
                return command
            }
            override fun close() {
                isOpen = false
            }
        }
        repeat(2) {
            done.clear()
            val transport: CardTransport = SmartCardTransport(card, null)
            repeat(2) { transport.transceive(ByteArray(2)) }
            assertEquals(listOf("connect", "limit 20000", "command", "command"), done)
            assertTrue(transport.isHere)
            card.close()
            assertFalse(transport.isHere)
            assertTrue(runCatching { transport.transceive(ByteArray(2)) }.exceptionOrNull() is IOException)
            assertEquals("Never a second connection in one tap", 4, done.size)
        }
    }

    /** Steps that change the card: after a lost card the next tap only reads. */
    @Test
    fun changesAreNeverSentAgain() {
        for ((name, command) in listOf("Remove seed" to "REMOVE", "Import seed, typed" to "IMPORT", "Change PIN" to "CHANGE", "Unblock PIN" to "UNBLOCK", "Set up card" to "SETUP", "Card name" to "SET LABEL")) {
            val app = App()
            val card = app.ways.all.getValue(name)()
            card.faultAt = { _, now -> Fault.LOST_AFTER.takeIf { now == command } }
            app.tap(card)
            card.faultAt = { _, _ -> null }
            app.tap(card)
            assertFalse("$name ${card.sent}", command in card.sent)
        }
        assertNull(App().flow.work)
    }
}
