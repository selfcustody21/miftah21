// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.ui.Doubt
import com.selfcustody21.miftah21.ui.confirmedTexts
import com.selfcustody21.miftah21.ui.doubt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verify address for a multisig vault, from the menu to the result, with a fake card. */
class VerifyVaultTest {
    private val flow = CardFlow(testReader(), inBackground = { it() })
    private val vaults = javaClass.getResource("/address/vaults.txt")!!.readText().trim().lines()
        .filter { !it.startsWith("#") }.map { it.split("|") }
    private val places = listOf("0/0", "0/1", "1/0", "1/99", "0/99")
        .map { it.split("/").let { (chain, number) -> AddressPlace(chain == "1", number.toInt()) } }
    private val text = vaults[0][0]
    private val body = text.substringBefore("#")
    private val first = vaults[0][1]

    private fun card(version: AppletVersion = V12_5) = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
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

    private fun open(card: FakeCard) {
        flow.leave()
        tap(card)
        flow.openPin()
        sendPin()
        tap(card)
        flow.open(CardAction.VERIFY_ADDRESS)
        flow.chooseWallet()
    }

    private fun scanVault(text: String) {
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(Vault.parse(text)))
    }

    private fun scan(address: String) {
        flow.scanAddress()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(address)))
    }

    private fun verify(card: FakeCard, vault: String, address: String) {
        open(card)
        scanVault(vault)
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Shared)
        scan(address)
        sendPin()
        tap(card)
    }

    @Test
    fun everyVaultAndPlace() {
        for (line in vaults) for ((place, address) in places.zip(line.drop(1))) {
            verify(card(), line[0], address)
            assertEquals("${line[0].take(24)} $place", place, at<AddressStep.Done>().place)
        }
    }

    @Test
    fun everyVersionAndOnlyReading() {
        for (version in VERSIONS) for (line in listOf(vaults[0], vaults[4], vaults[8], vaults[17])) {
            val card = card(version)
            open(card)
            scanVault(line[0])
            scan(line[3])
            sendPin()
            card.sent.clear()
            tap(card)
            val done = at<AddressStep.Done>()
            assertEquals(AddressPlace(true, 0), done.place)
            assertEquals("73C5DA0A", done.card.masterFingerprint)
            assertEquals(1, done.cardPaths.size)
            val allowed = setOf("SELECT", "STATUS", "CHANNEL", "PIN", "KEY", "CERTIFICATE", "CHALLENGE")
            assertTrue("${card.sent}", allowed.containsAll(card.sent))
            assertEquals(1, card.sent.count { it == "PIN" })
            assertFalse("${flow.step}".contains("xpub"))
        }
    }

    @Test
    fun aCardWithSeveralKeys() {
        val line = vaults.last()
        verify(card(), line[0], line[1])
        assertEquals(listOf("m/48'/0'/0'/2'", "m/48'/0'/1'/2'"), at<AddressStep.Done>().cardPaths.map { it.toString() })
    }

    @Test
    fun notFoundThenFurther() {
        val card = card()
        verify(card, text, vaults[0][6])
        assertEquals(AddressOutcome.NOT_FOUND, at<AddressStep.Done>().outcome)
        assertEquals(100, at<AddressStep.Done>().searched)
        val sent = card.sent.size
        flow.searchFurther()
        assertEquals(AddressPlace(false, 100), at<AddressStep.Done>().place)
        assertEquals(1, at<AddressStep.Done>().cardPaths.size)
        assertEquals(sent, card.sent.size)
        // The account belongs to a single wallet only.
        val done = flow.step
        flow.editAccount()
        assertSame(done, flow.step)
        // The same vault waits for the next address, until the user goes back.
        flow.checkAnotherAddress()
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Shared)
    }

    @Test
    fun aCardThatIsNotPartOfTheVault() {
        for (version in VERSIONS) {
            // Another seed.
            verify(FakeCard(version, seed = "another seed".toByteArray()), text, first)
            assertEquals(5, at<AddressStep.NotInVault>().card.pinTriesLeft)
            flow.scanVault()
            assertTrue(at<AddressStep.ScanVault>().wallet is AddressWallet.Single)
        }
        // The vault has the fingerprint and path of this card, but the key of an attacker.
        val attacker = vaults[4][0].substringAfter("]").substringBefore("/<")
        val own = body.substringAfter("]").substringBefore("/<")
        val swapped = body.replace(own, attacker).replace("(2,", "(1,").substringBefore(",[3442193e") + "))"
        verify(card(), swapped, first)
        at<AddressStep.NotInVault>()
        // The right key, but another fingerprint.
        verify(card(), body.replace("73c5da0a", "73c5da0b"), first)
        at<AddressStep.NotInVault>()
        // One right key, and one that only pretends to be from this card.
        verify(card(), body.replace("3442193e", "73c5da0a"), first)
        at<AddressStep.NotInVault>()
        flow.back()
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Shared)
    }

    /** The attacker changes the key of another signer. The card is still part of it, but the real address is not found. */
    @Test
    fun aSwappedKeyOfSomebodyElse() {
        val attacker = vaults[4][0].substringAfter("73c5da0a").substringAfter(",[").substringAfter("]").substringBefore("/<")
        val other = body.substringAfter("3442193e").substringAfter("]").substringBefore("/<")
        for (address in vaults[0].drop(1)) {
            verify(card(), body.replace(other, attacker), address)
            assertEquals(AddressOutcome.NOT_FOUND, at<AddressStep.Done>().outcome)
        }
    }

    /** The card proves only its own key. */
    @Test
    fun aVaultThatNobodyConfirmedIsNotGreen() {
        verify(card(), text, first)
        assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
        assertNull(at<AddressStep.Done>().confirmedTexts())
        assertEquals(Doubt.NOT_CONFIRMED, at<AddressStep.Done>().doubt)
        // Without another tap of the card.
        flow.toggleKeysCompared()
        assertEquals(R.string.address_in_vault, at<AddressStep.Done>().confirmedTexts()?.confirmed)
        flow.toggleKeysCompared()
        assertNull(at<AddressStep.Done>().confirmedTexts())
    }

    private val isConfirmed get() = ((flow.step as AddressStep).wallet as AddressWallet.Shared).isConfirmed

    /** Exactly this vault, from this scan, while the app is open. */
    @Test
    fun theTickIsForOneScanOfOneVault() {
        val card = card()
        open(card)
        scanVault(text)
        assertFalse(isConfirmed)
        flow.toggleKeysCompared()
        assertTrue(isConfirmed)
        scan(first)
        sendPin()
        tap(card)
        assertEquals(R.string.address_in_vault, flow.step.confirmedTexts()?.confirmed)
        // Another address of the same vault.
        flow.checkAnotherAddress()
        assertTrue(isConfirmed)
        scan(vaults[0][2])
        flow.back()
        assertTrue(isConfirmed)
        // Another vault, and then the first one again.
        for (next in listOf(vaults[4][0], text, text)) {
            scanVault(next)
            assertFalse(isConfirmed)
            flow.toggleKeysCompared()
            assertTrue(isConfirmed)
        }
        open(card)
        scanVault(text)
        assertFalse(isConfirmed)
    }

    @Test
    fun aVaultThatCannotBeUsed() {
        open(card())
        scanVault("ur:bytes/1-2/abc")
        val scan = at<AddressStep.ScanVault>()
        assertEquals(VaultProblem.ANIMATED, scan.problem)
        assertFalse(scan.isScanning)
        flow.onScanned(QrFound.OfVault(Vault.parse(text)))
        assertSame(scan, flow.step)
        flow.scanVault()
        // Another kind of QR code is not taken here.
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(first)))
        assertTrue(at<AddressStep.ScanVault>().isScanning)
        flow.back()
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Single)
    }

    @Test
    fun theProgressOfAnAnimatedVault() {
        open(card())
        flow.scanVault()
        flow.onScanned(QrFound.Parts(1, 3))
        flow.onScanned(QrFound.Parts(2, 3))
        assertEquals(QrFound.Parts(2, 3), at<AddressStep.ScanVault>().parts)
        assertTrue(at<AddressStep.ScanVault>().isScanning)
        // The app was in the background: the camera has forgotten everything.
        flow.onCameraOpened()
        assertNull(at<AddressStep.ScanVault>().parts)
        flow.onScanned(QrFound.Parts(1, 3))
        flow.onScanned(QrFound.OfVault(VaultResult.Invalid(VaultProblem.MIXED)))
        assertEquals(VaultProblem.MIXED, at<AddressStep.ScanVault>().problem)
        // A late picture changes nothing.
        flow.onScanned(QrFound.Parts(3, 3))
        assertNull(at<AddressStep.ScanVault>().parts)
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(Vault.parse(text)))
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Shared)
        flow.onScanned(QrFound.Parts(1, 3))
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Shared)
    }

    @Test
    fun anAddressOfAnotherTypeNeverAsksForThePin() {
        for ((vault, address) in listOf(vaults[0] to vaults[6][1], vaults[6] to vaults[0][1], vaults[0] to "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu")) {
            open(card())
            scanVault(vault[0])
            scan(address)
            assertEquals(AddressProblem.OTHER_VAULT_TYPE, at<AddressStep.Scan>().problem)
        }
        // One wrong character.
        flow.scanAddress()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(first.dropLast(1) + "q")))
        assertEquals(AddressProblem.NOT_VALID, at<AddressStep.Scan>().problem)
    }

    @Test
    fun samePinRulesAsEverywhere() {
        for (version in VERSIONS) {
            val card = card(version)
            open(card)
            scanVault(text)
            scan(first)
            sendPin("9999")
            tap(card)
            assertEquals(PinProblem.WRONG, at<Step.EnterPin>().problem)
            assertEquals(4, card.pinTries)
            sendPin()
            tap(FakeCard(version, name = "another"))
            assertEquals(CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
            tap(card)
            assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
        }
    }

    /** Lost or damaged at any command: never a result, and never the PIN twice. */
    @Test
    fun aBadConnectionNeverGivesAResult() {
        for (fault in Fault.entries) for (place in 0..40) {
            val card = card()
            open(card)
            scanVault(text)
            scan(first)
            sendPin()
            card.sent.clear()
            var hit = false
            card.faultAt = { at, _ -> fault.takeIf { at == place }?.also { hit = true } }
            tap(card)
            assertTrue("$fault $place ${card.sent}", card.sent.count { it == "PIN" } <= 1)
            val done = flow.step as? AddressStep.Done
            if (done != null) assertEquals(AddressPlace(false, 0), done.place)
            if (!hit) break
            assertFalse("$fault $place", flow.step is AddressStep.NotInVault)
        }
    }

    @Test
    fun theVaultIsForgotten() {
        open(card())
        scanVault(text)
        flow.back()
        assertEquals(AddressWallet.Single(), at<AddressStep.Start>().wallet)
        scanVault(text)
        flow.leave()
        assertEquals(Step.FirstTap(), flow.step)
        verify(card(), text, first)
        flow.leave()
        assertEquals(Step.FirstTap(), flow.step)
    }
}
