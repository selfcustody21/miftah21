// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressKind
import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SingleKeys
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.testReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verify address for a single wallet, from the menu to the result, with a fake card. */
class VerifyAddressTest {
    /** Slow work that waits until the test runs it. Null: it runs at once. */
    private var waiting: MutableList<() -> Unit>? = null
    private val flow = CardFlow(testReader(), inBackground = { work -> waiting?.add(work) ?: work() })

    private class Vector(line: String) {
        private val parts = line.split(" ")
        val account = parts[1].toInt()
        val place = parts[2].split("/").let { AddressPlace(it[0] == "1", it[1].toInt()) }
        val address = parts[3]
        override fun toString() = "$account $place $address"
    }

    private val vectors = javaClass.getResource("/address/single.txt")!!.readText().trim().lines()
        .filter { !it.startsWith("#") }.map(::Vector)
    private val first = vectors.first { it.account == 0 && it.place.number == 0 }.address

    private fun card(version: AppletVersion = V12_5, tries: Int = 5) =
        FakeCard(version, seed = PublishedKeys.ABANDON_SEED, pinTries = tries)

    private fun tap(card: FakeCard) = flow.onCard(card.newTap())
    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun sendPin(pin: String = "1234") {
        pin.forEach(flow.pin::add)
        flow.submitPin()
    }

    private fun open(card: FakeCard, account: Int = 0) {
        flow.leave()
        tap(card)
        flow.openPin()
        sendPin()
        tap(card)
        flow.open(CardAction.VERIFY_ADDRESS)
        flow.chooseWallet()
        if (account != 0) {
            flow.editAccount()
            typeAccount(account)
        }
        assertEquals(AddressWallet.Single(account), at<AddressStep.Start>().wallet)
    }

    private fun typeAccount(account: Int) {
        flow.entry.deleteAll()
        account.toString().forEach(flow.entry::add)
        flow.saveEntry()
    }

    private fun scan(text: String) {
        flow.scanAddress()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(text)))
    }

    private fun verify(card: FakeCard, text: String, account: Int = 0): AddressStep.Done {
        open(card, account)
        scan(text)
        sendPin()
        tap(card)
        return at()
    }

    @Test
    fun everyTypeAccountAndPlaceOnEveryVersion() {
        assertEquals(48, vectors.size)
        for (version in VERSIONS) for (vector in vectors) {
            val done = verify(card(version), vector.address, vector.account)
            assertEquals(100, done.searched)
            if (vector.place.number < 100) {
                assertEquals("$version $vector", vector.place, done.place)
                assertEquals(AddressOutcome.FOUND, done.outcome)
                assertEquals(vector.address, done.check.address.text)
                assertEquals("73C5DA0A", done.card.masterFingerprint)
            } else {
                assertEquals("$version $vector", AddressOutcome.NOT_FOUND, done.outcome)
            }
        }
    }

    @Test
    fun theCardIsOnlyReadAndTheKeyIsNotKept() {
        for (version in VERSIONS) {
            val card = card(version)
            open(card)
            scan(first)
            sendPin()
            card.sent.clear()
            card.pathsRead.clear()
            tap(card)
            at<AddressStep.Done>()
            val allowed = setOf("SELECT", "STATUS", "CHANNEL", "PIN", "KEY", "CERTIFICATE", "CHALLENGE")
            assertTrue("${card.sent}", allowed.containsAll(card.sent))
            assertEquals(1, card.sent.count { it == "PIN" })
            assertEquals("only the key that is needed", 1, card.pathsRead.size)
            assertNull(flow.exported)
            assertEquals(0, flow.pin.length)
            assertFalse("${flow.step}".contains("xpub"))
        }
    }

    @Test
    fun notFoundThenFurther() {
        val card = card()
        verify(card, vectors.first { it.account == 0 && it.place.number == 700 }.address)
        val taps = card.sent.size
        flow.searchFurther()
        at<AddressStep.Done>().let {
            assertEquals(500, it.searched)
            assertNull(it.place)
        }
        flow.searchFurther()
        at<AddressStep.Done>().let {
            assertEquals(1000, it.searched)
            assertEquals(AddressPlace(false, 700), it.place)
        }
        // Without the card, and not again after it was found.
        assertEquals(taps, card.sent.size)
        val done = flow.step
        flow.searchFurther()
        assertSame(done, flow.step)
    }

    @Test
    fun theLastNumberOfEachSearchIsIncluded() {
        verify(card(), vectors.first { it.account == 0 && it.place == AddressPlace(true, 499) }.address)
        flow.searchFurther()
        assertEquals(AddressPlace(true, 499), at<AddressStep.Done>().place)
    }

    @Test
    fun notFoundThenAnotherAccount() {
        val card = card()
        val vector = vectors.first { it.account == 5 }
        assertEquals(AddressOutcome.NOT_FOUND, verify(card, vector.address).outcome)
        flow.editAccount()
        typeAccount(5)
        // The same address, but another key: that needs the PIN and the card again.
        at<Step.EnterPin>()
        sendPin()
        tap(card)
        val done = at<AddressStep.Done>()
        assertEquals(vector.place, done.place)
        assertEquals(AddressWallet.Single(5), done.wallet)
        flow.checkAnotherAddress()
        assertEquals(AddressWallet.Single(5), at<AddressStep.Start>().wallet)
    }

    /** The key of another seed: a valid address, but not from this card. */
    @Test
    fun anAddressOfSomebodyElseIsNotFound() {
        for (version in VERSIONS) {
            val done = verify(FakeCard(version), first)
            assertEquals(AddressOutcome.NOT_FOUND, done.outcome)
            flow.searchFurther()
            assertEquals(AddressOutcome.NOT_FOUND, at<AddressStep.Done>().outcome)
        }
    }

    @Test
    fun addressesThatCannotBeUsedNeverAskForThePin() {
        val script = "bc1qrgc6p3kylfztu06ysl752gwwuekhvtfh9vr7zg43jvu60mutamcsv948ej"
        for ((text, problem) in mapOf(
            first.dropLast(1) + "v" to AddressProblem.NOT_VALID,
            "2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2" to AddressProblem.TESTNET,
            "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0" to AddressProblem.TAPROOT,
            script to AddressProblem.ONLY_VAULTS,
        )) {
            open(card())
            scan(text)
            val scan = at<AddressStep.Scan>()
            assertEquals(problem, scan.problem)
            assertFalse(scan.isScanning)
            // A late second picture changes nothing.
            flow.onScanned(QrFound.Address(BitcoinAddress.parse(first)))
            assertSame(scan, flow.step)
            flow.scanAddress()
            assertTrue(at<AddressStep.Scan>().isScanning)
            flow.typeAddress()
            text.forEach(flow.typedAddress::add)
            flow.continueAddress()
            assertEquals(problem, at<AddressStep.Type>().problem)
            repeat(text.length) { flow.typedAddress.deleteLast() }
            first.forEach(flow.typedAddress::add)
            flow.continueAddress()
            at<Step.EnterPin>()
            assertEquals(0, flow.typedAddress.length)
        }
    }

    /** Each scanner takes only what it asked for. */
    @Test
    fun aSeedIsNotTakenHereAndAnAddressIsNotTakenForASeed() {
        open(card())
        flow.scanAddress()
        val words = IntArray(12)
        flow.onScanned(QrFound.Seed(words))
        assertTrue(at<AddressStep.Scan>().isScanning)
        flow.leave()
        val empty = FakeCard(V12_5, hasSeed = false)
        tap(empty)
        flow.openPin()
        sendPin()
        tap(empty)
        flow.open(CardAction.IMPORT_SEED)
        flow.scanSeed()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(first)))
        assertTrue(at<Step.ScanSeed>().isOther)
    }

    @Test
    fun samePinRulesAsEverywhere() {
        for (version in VERSIONS) {
            val card = card(version)
            open(card)
            scan(first)
            sendPin("9999")
            tap(card)
            assertEquals(PinProblem.WRONG, at<Step.EnterPin>().problem)
            assertEquals(4, card.pinTries)
            sendPin()
            // Another card, or a card that is lost before the PIN is sent: the same PIN waits.
            tap(FakeCard(version, name = "another"))
            assertEquals(CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
            tap(card)
            assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
        }
        for (command in listOf("PIN", "KEY")) {
            val card = card()
            open(card)
            scan(first)
            sendPin()
            card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == command } }
            tap(card)
            card.faultAt = { _, _ -> null }
            if (command == "PIN") {
                assertEquals(0, flow.pin.length)
                assertEquals(Reason.TRY_MAY_BE_USED, at<Step.CheckAgain>().reason)
                tap(card)
                at<Step.EnterPin>()
                sendPin()
            } else {
                assertTrue(at<Step.PinTap>().isPinRight)
            }
            tap(card)
            assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
            assertEquals(0, flow.pin.length)
        }
        val last = card(tries = 1)
        open(card())
        flow.leave()
        tap(last)
        assertEquals(1, (flow.step as Step.Overview).card.pinTriesLeft)
    }

    /** Leaving, or "Cancel", while the phone calculates: the result is dropped. */
    @Test
    fun aSearchCanBeStopped() {
        for (stop in listOf<() -> Unit>({ flow.leave() }, { flow.back() })) {
            waiting = null
            val card = card()
            open(card)
            scan(first)
            sendPin()
            val work = mutableListOf<() -> Unit>().also { waiting = it }
            tap(card)
            // The card is finished, so it may be taken away.
            at<AddressStep.Search>()
            assertNull(flow.work)
            stop()
            val now = flow.step
            assertTrue(now is Step.FirstTap || now is AddressStep.Start)
            work.single()()
            assertSame(now, flow.step)
        }
    }

    @Test
    fun back() {
        val card = card()
        open(card, account = 5)
        flow.scanAddress()
        flow.back()
        assertEquals(AddressWallet.Single(5), at<AddressStep.Start>().wallet)
        flow.typeAddress()
        "bc1q".forEach(flow.typedAddress::add)
        flow.back()
        assertEquals(0, flow.typedAddress.length)
        flow.editAccount()
        flow.back()
        assertEquals(AddressWallet.Single(5), at<AddressStep.Start>().wallet)
        scan(first)
        flow.back()
        assertEquals(AddressWallet.Single(5), at<AddressStep.Start>().wallet)
        flow.back()
        assertEquals(AddressWallet.Automatic, at<AddressStep.Start>().wallet)
        flow.back()
        at<Step.Overview>()
        verify(card, first)
        flow.back()
        at<Step.Overview>()
        verify(card, first)
        flow.leave()
        assertEquals(Step.FirstTap(), flow.step)
    }

    @Test
    fun vaultAndTaprootAddressesHaveNoSingleType() {
        val without = AddressKind.entries.filter { SingleKeys.typeFor(it) == null }
        assertEquals(listOf(AddressKind.SEGWIT_SCRIPT, AddressKind.TAPROOT), without)
    }
}
