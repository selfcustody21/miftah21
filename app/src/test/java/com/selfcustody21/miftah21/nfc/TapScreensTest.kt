// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.nfc

import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.NotKnown
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.TapWays
import com.selfcustody21.miftah21.flow.WaitsForCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every tap screen, from the opening screen, on a phone that forgets the app when the camera was open. The same ways
 * run in the real app in an emulator: see TapScreensOnEmulator.
 */
class TapScreensTest {
    /** The app in front. It asks for cards again on each tap screen, like MiftahApp does. */
    private class App(private val asksAgain: Boolean = true) {
        var now = 0L
        val phone = FakePhone()
        val flow = CardFlow(testReader(), clock = { now })
        val states = mutableListOf<NfcState>()
        val reader = NfcCardReader(phone, { now }, { now += it }).apply { start(onState = states::add, onCard = flow::onCard) }

        fun screen() {
            if (asksAgain && flow.step is WaitsForCard) reader.keepListening()
        }

        fun tap(card: FakeCard) {
            now += 10_000
            screen()
            val before = flow.tapsFinished
            assertTrue("The phone does not look for cards: ${flow.step}", phone.hold(card.newTap()))
            assertEquals("Not used: ${flow.step}", before + 1, flow.tapsFinished)
            assertNull(flow.work)
        }

        val ways = TapWays(
            flow,
            press = {
                it()
                screen()
            },
            tap = ::tap,
            scan = {
                phone.camera(isOpen = true)
                flow.onScanned(QrFound.Seed(IntArray(12).also { it[11] = 3 }))
                phone.camera(isOpen = false)
            },
        )
    }

    private val events: Map<String, (App) -> Unit> = mapOf(
        "nothing" to {},
        "the camera of another app" to {
            it.phone.camera(isOpen = true)
            it.screen()
            it.phone.camera(isOpen = false)
        },
        "NFC off and on" to {
            it.phone.switchNfc(on = false)
            assertEquals(NfcState.OFF, it.states.last())
            it.phone.switchNfc(on = true)
            assertEquals(NfcState.ON, it.states.last())
        },
        "a question of Android" to {
            it.reader.stop()
            assertFalse(it.phone.isLooking)
            it.reader.start(onState = it.states::add, onCard = it.flow::onCard)
        },
        "a long wait" to { app -> repeat(200) { app.screen() } },
    )

    @Test
    fun everyTapScreenFindsTheCard() {
        val seen = mutableSetOf<Class<*>>()
        for (name in App().ways.all.keys) for ((event, happens) in events) {
            val app = App()
            val card = app.ways.all.getValue(name)()
            assertTrue("$name is not a tap screen: ${app.flow.step}", app.flow.step is WaitsForCard)
            seen += app.flow.step.javaClass
            happens(app)
            app.tap(card)
        }
        val all = Step::class.java.declaredClasses.filter { WaitsForCard::class.java.isAssignableFrom(it) }
        assertEquals("Tap screens that are not tested", emptySet<Class<*>>(), all.toSet() - seen)
    }

    /** The bug of the first phone test: the app asked only once, when it came to the front. */
    @Test
    fun withoutAskingAgainTheCardIsNotFoundAfterTheCamera() {
        for (name in App().ways.withCamera.keys) {
            val app = App(asksAgain = false)
            val card = app.ways.withCamera.getValue(name)()
            assertFalse(app.phone.hold(card.newTap()))
            app.reader.keepListening()
            assertTrue(app.phone.hold(card.newTap()))
            assertTrue(app.flow.step is Step.ImportResult)
        }
    }

    @Test
    fun aWaitingScreenNeverDisturbsACard() {
        var asked = 0
        val phone = object : NfcPhone {
            var use: ((CardTransport?) -> Unit)? = null
            override val state = NfcState.ON
            override fun listen(onCard: (CardTransport?) -> Unit) {
                asked++
                use = onCard
            }
            override fun stopListening() = Unit
            override fun watchSwitch(onChange: () -> Unit) = Unit
            override fun stopWatching() = Unit
        }
        val reader = NfcCardReader(phone)
        var used = 0
        reader.start(onState = {}, onCard = {
            used++
            reader.keepListening()
            assertEquals("Asked while a card is used", 1, asked)
            false
        })
        phone.use!!(null)
        assertEquals(1, used)
        reader.keepListening()
        assertEquals(2, asked)
        // In the background it never asks, and a card that comes late is not used.
        reader.stop()
        reader.keepListening()
        phone.use!!(null)
        assertEquals(2, asked)
        assertEquals(1, used)
    }

    @Test
    fun aRefusedCardIsAlwaysExplained() {
        val app = App()
        val card = FakeCard(V12_5)
        app.tap(card)
        assertTrue(app.flow.step is Step.Overview)
        // The same card, found again while it is lifted: the result is on the screen already.
        app.now += 1_000
        app.phone.hold(card.newTap())
        assertEquals(0, app.flow.cardsNotNeeded)
        app.now += 5_000
        app.phone.hold(card.newTap())
        assertEquals(1, app.flow.cardsNotNeeded)
        assertEquals(0, card.sent.size)
        // On a tap screen the reason is on the screen itself.
        app.flow.back()
        app.phone.hold(null)
        assertEquals(CardError.NOT_SATOCHIP, (app.flow.step as Step.FirstTap).problem)
    }

    /** Android hides an error on the NFC thread. The app must not wait forever, and must not say that all is well. */
    @Test
    fun anUnexpectedErrorIsShown() {
        val app = App()
        val card = app.ways.all.getValue("Import seed, typed")()
        val before = app.flow.tapsFinished
        card.newTap()
        app.phone.hold(object : CardTransport by card {
            override val fixedNfcNumber get() = throw IllegalArgumentException("made up")
        })
        assertNull(app.flow.work)
        assertEquals(before + 1, app.flow.tapsFinished)
        val opening = app.flow.step as Step.FirstTap
        assertEquals(CardError.BAD_REPLY, opening.problem)
        // The seed may have been on its way, so the app does not say that nothing happened.
        assertEquals(NotKnown.IMPORTED, opening.notKnown)
        assertEquals(0, app.flow.pin.length)
    }
}
