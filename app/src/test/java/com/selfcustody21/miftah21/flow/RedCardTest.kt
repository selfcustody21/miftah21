// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.WITH_CERTIFICATE
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.MakerQuestion
import com.selfcustody21.miftah21.card.TestCertificates
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.menuFor
import com.selfcustody21.miftah21.card.testReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The certificate belongs to another card: one message, and only what empties the card. */
class RedCardTest {
    /** As after opening the app again. */
    private var flow = newFlow()
    private fun newFlow() = CardFlow(testReader(), inBackground = { it() })

    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val needsPin = CardAction.entries - setOf(CardAction.UNBLOCK_PIN, CardAction.FACTORY_RESET)

    private fun red(version: AppletVersion, hasSeed: Boolean = true, isSetUp: Boolean = true, pinTries: Int = 5) = FakeCard(
        version, isSetUp = isSetUp, hasSeed = hasSeed, pinTries = pinTries, seed = PublishedKeys.ABANDON_SEED,
        fixedNfcNumber = "04a1", certificate = TestCertificates::ofAnotherCard,
    )

    private fun tap(card: FakeCard) = flow.onCard(card.newTap())
    private fun type(pin: String) = pin.forEach(flow.pin::add)
    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun sendPin(card: FakeCard, pin: String = "1234") {
        type(pin)
        flow.submitPin()
        tap(card)
    }

    private fun unlock(card: FakeCard) {
        tap(card)
        flow.openPin()
        sendPin(card)
    }

    private fun assertRed(where: String, menu: List<CardAction>) {
        val card = at<Step.Overview>().card
        assertTrue("$where $card", card.isRed)
        assertEquals(where, menu, menuFor(card))
    }

    /** Nothing that a false card could use, and nothing that it made up. */
    private fun assertNothingSecret(where: String, card: FakeCard, pinsBefore: Int) {
        val sent = card.importsSent.size + card.hashesSigned.size + card.changesSent.size + card.labelsSent.size + card.setUpsSent.size
        assertEquals(where, 0, sent)
        assertFalse(where, "KEY" in card.sent)
        assertNull(where, flow.exported)
        assertEquals(where, 0, flow.pin.length)
        // From v0.16 the certificate comes first. Before, the card answers only after the PIN.
        assertEquals(where, if (card.version == V16) pinsBefore else pinsBefore + 1, card.pinsSent.size)
    }

    @Test
    fun onlyWhatEmptiesTheCardIsLeft() {
        for (version in WITH_CERTIFICATE) for (hasSeed in listOf(true, false)) {
            flow = newFlow()
            val card = red(version, hasSeed)
            tap(card)
            if (version == V16) assertRed("$version", listOf(CardAction.FACTORY_RESET))
            else assertFalse(at<Step.Overview>().card.isRed)
            flow.openPin()
            sendPin(card)
            val menu = listOfNotNull(CardAction.REMOVE_SEED.takeIf { hasSeed }, CardAction.FACTORY_RESET)
            assertRed("$version $hasSeed", menu)
            // Also not in another way than the menu.
            for (action in CardAction.entries - menu.toSet()) {
                flow.open(action)
                assertRed("$version $action", menu)
            }
            // The next tap still knows it, also before the PIN.
            flow.leave()
            tap(card)
            assertRed("$version again", listOf(CardAction.FACTORY_RESET))
        }
    }

    @Test
    fun theExplanationComesBackToTheCard() {
        val card = red(V16)
        tap(card)
        val before = flow.step
        flow.explainRed()
        at<Step.ExplainRed>()
        flow.back()
        assertTrue(flow.step === before)
        // There is nothing to explain for another card.
        flow = newFlow()
        tap(FakeCard(V16))
        flow.explainRed()
        at<Step.Overview>()
    }

    @Test
    fun aLockedRedCard() {
        for (version in WITH_CERTIFICATE) {
            flow = newFlow()
            val card = red(version, pinTries = 1)
            unlock(card)
            flow.confirmLastTry()
            tap(card)
            assertRed("$version", listOf(CardAction.REMOVE_SEED, CardAction.FACTORY_RESET))
            card.pinTries = 0
            flow.leave()
            tap(card)
            assertRed("$version locked", listOf(CardAction.UNBLOCK_PIN, CardAction.FACTORY_RESET))
            flow.open(CardAction.UNBLOCK_PIN)
            at<Step.ExplainUnblock>()
        }
    }

    /** The seed is not lost for the owner, but the card must get empty. */
    @Test
    fun theSeedCanBeRemoved() {
        for (version in WITH_CERTIFICATE) {
            flow = newFlow()
            val card = red(version)
            unlock(card)
            flow.open(CardAction.REMOVE_SEED)
            flow.toggleBackup()
            flow.continueRemove()
            sendPin(card)
            assertEquals("$version", RemoveOutcome.REMOVED, at<Step.RemoveResult>().outcome)
            assertFalse(card.hasSeed)
            flow.back()
            tap(card)
            assertRed("$version", listOf(CardAction.FACTORY_RESET))
        }
    }

    /** A new card gives no answer about its maker, so the app must remember it. */
    @Test
    fun redIsRememberedAfterAFactoryReset() {
        for (version in WITH_CERTIFICATE) {
            flow = newFlow()
            val card = red(version)
            unlock(card)
            flow.open(CardAction.FACTORY_RESET)
            flow.toggleBackup()
            flow.continueReset()
            "RESET".forEach(flow::typeReset)
            flow.submitReset()
            var taps = 0
            while (flow.step is Step.ResetTap && taps++ < 6) tap(card)
            at<Step.ResetResult>()
            assertFalse("$version", card.isSetUp)
            flow.back()
            tap(card)
            assertRed("$version", emptyList())
            flow.open(CardAction.SET_UP)
            assertRed("$version", emptyList())
            assertEquals(0, card.setUpsSent.size)
        }
    }

    /** The first check was not finished, so the menu is the normal one. The next tap finds it out. */
    private fun unlockUnchecked(card: FakeCard) {
        flow = newFlow()
        card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
        unlock(card)
        card.answerWith = { null }
        assertNull(at<Step.Overview>().card.certificate)
    }

    private fun assertFoundLate(where: String, card: FakeCard, pinsBefore: Int) {
        assertNothingSecret(where, card, pinsBefore)
        assertRed(where, if (card.hasSeed) listOf(CardAction.REMOVE_SEED, CardAction.FACTORY_RESET) else listOf(CardAction.FACTORY_RESET))
    }

    @Test
    fun foundOnlyWhenTheWalletIsExported() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.EXPORT_WALLET)
            flow.continueExport()
            sendPin(card)
            assertFoundLate("$version", card, 1)
        }
    }

    @Test
    fun foundOnlyWhenThePinIsChanged() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.CHANGE_PIN)
            for (pin in listOf("1234", "5678", "5678")) {
                type(pin)
                flow.continueChange()
            }
            tap(card)
            assertFoundLate("$version", card, 1)
            // The old PIN still opens it.
            assertTrue(card.pin.contentEquals("1234".toByteArray()))
        }
    }

    @Test
    fun foundOnlyWhenTheNameIsSaved() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.CARD_NAME)
            flow.name.type("Card 1")
            flow.continueName()
            sendPin(card)
            assertFoundLate("$version", card, 1)
        }
    }

    @Test
    fun foundOnlyWhenAnAddressIsVerified() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.VERIFY_ADDRESS)
            flow.scanAddress()
            flow.onScanned(QrFound.Address(BitcoinAddress.parse("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu")))
            sendPin(card)
            assertFoundLate("$version", card, 1)
        }
    }

    private fun payment(): QrFound {
        val type = WalletType.SINGLE_NATIVE_SEGWIT
        val path = type.path(0)
        val wallet = SigningWallet.of(type, WalletKey.of(anna.fingerprint, path, anna.account("$path").substringAfter("]"))!!)!!
        val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
        val psbt = PaymentMaker(wallet).input(0, 100_000).pay(friend, 40_000).change(2, 59_000).psbt()
        return QrFound.OfPayment(PsbtResult.Valid(psbt))
    }

    @Test
    fun foundOnlyWhenAPaymentIsSigned() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.SIGN)
            flow.onScanned(payment())
            // This tap reads the key that proves the change.
            at<SignStep.ReadKey>()
            flow.continueSigning()
            sendPin(card)
            assertFoundLate("$version", card, 1)
        }
    }

    /** The check is missing until the very last tap, the one that signs. */
    @Test
    fun foundOnlyInTheTapThatSigns() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.SIGN)
            flow.onScanned(payment())
            flow.continueSigning()
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            sendPin(card)
            card.answerWith = { null }
            at<SignStep.Summary>()
            flow.continueSigning()
            sendPin(card)
            assertFoundLate("$version", card, 2)
        }
    }

    @Test
    fun foundOnlyWhenASeedIsImported() {
        for (version in WITH_CERTIFICATE) {
            val card = red(version, hasSeed = false)
            unlockUnchecked(card)
            flow.open(CardAction.IMPORT_SEED)
            // This "yes" was for "could not check", and never for a red card.
            assertEquals(MakerQuestion.NOT_CHECKED, at<Step.AskMaker>().question)
            flow.knowMaker()
            flow.chooseWordCount(12)
            for (word in List(11) { "abandon" } + "about") {
                word.take(4).forEach(flow.words::add)
                flow.chooseWord(word)
            }
            flow.continueWords()
            flow.noPassphrase()
            flow.continueImport()
            sendPin(card)
            assertFoundLate("$version", card, 1)
            assertTrue("The words are gone", flow.words.copy(24).all { it == -1 })
        }
    }

    /** The first moment when a new card can answer. */
    @Test
    fun foundRightAfterTheSetUp() {
        for (version in WITH_CERTIFICATE) {
            flow = newFlow()
            val card = red(version, hasSeed = false, isSetUp = false, pinTries = 3)
            tap(card)
            assertFalse(at<Step.Overview>().card.isRed)
            flow.open(CardAction.SET_UP)
            repeat(2) {
                type("my PIN")
                flow.continueSetUp()
            }
            val puk = String(CharArray(flow.puk.length) { flow.puk[it] })
            flow.continueSetUp()
            puk.forEach(flow.typedPuk::add)
            flow.continueSetUp()
            flow.name.type("Card 1")
            flow.continueSetUp()
            tap(card)
            // No "ready" page, no name and no import.
            assertRed("$version", listOf(CardAction.FACTORY_RESET))
            assertEquals(0, card.labelsSent.size)
            assertEquals(0, flow.puk.length + flow.pin.length)
            flow.open(CardAction.IMPORT_SEED)
            at<Step.Overview>()
        }
    }

    /** Nobody is left alone with a PIN that may be the old or the new one. */
    @Test
    fun anInterruptedPinChangeCanBeFinished() {
        for (version in listOf(V12_5, V15, V16)) {
            val card = red(version)
            unlockUnchecked(card)
            flow.open(CardAction.CHANGE_PIN)
            for (pin in listOf("1234", "5678", "5678")) {
                type(pin)
                flow.continueChange()
            }
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "CHANGE" } }
            tap(card)
            card.faultAt = { _, _ -> null }
            card.answerWith = { null }
            at<Step.CheckChange>()
            tap(card)
            // The page says that the PIN may be the old or the new one, not only "red".
            at<Step.ChangeNotSure>()
        }
    }
}
