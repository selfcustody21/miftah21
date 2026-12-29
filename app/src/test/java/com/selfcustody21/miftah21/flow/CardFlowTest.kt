// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.about.OtherWork
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.PathProblem
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardState
import com.selfcustody21.miftah21.card.FakeCard.Companion.WITH_CERTIFICATE
import com.selfcustody21.miftah21.card.menuFor
import com.selfcustody21.miftah21.card.CardTitle
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.TestCertificates
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.MAX_TRIES
import com.selfcustody21.miftah21.card.ResetStop
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.card.testReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The whole way through the app, from tap to tap, with a fake card. */
class CardFlowTest {
    private val flow = CardFlow(testReader())

    private fun tap(card: FakeCard) = flow.onCard(card.newTap())
    private fun type(pin: String) = pin.forEach(flow.pin::add)
    private fun typeInPuk(puk: String) = puk.forEach(flow.typedPuk::add)
    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    /** From the opening screen to "tap the same card again". */
    private fun upToPinTap(card: FakeCard, pin: String = "1234") {
        tap(card)
        flow.openPin()
        type(pin)
        flow.submitPin()
    }

    private fun assertPinGone() {
        assertEquals(0, flow.pin.length)
        assertEquals(0, flow.typedPuk.length)
    }

    @Test
    fun rightPin() {
        for (version in VERSIONS) {
            val flowCard = FakeCard(version)
            upToPinTap(flowCard)
            tap(flowCard)
            assertEquals(CardState.READY, at<Step.Overview>().card.state)
            assertPinGone()
            flow.back()
            at<Step.FirstTap>()
        }
    }

    @Test
    fun wrongPinThenRightPin() {
        val card = FakeCard(V16)
        upToPinTap(card, "9999")
        tap(card)
        val wrong = at<Step.EnterPin>()
        assertEquals(PinProblem.WRONG, wrong.problem)
        assertEquals(4, wrong.card.pinTriesLeft)
        assertPinGone()
        // Nothing to send without typing again.
        flow.submitPin()
        at<Step.EnterPin>()
        type("1234")
        flow.submitPin()
        tap(card)
        assertEquals(CardState.READY, at<Step.Overview>().card.state)
        assertEquals(listOf("9999", "1234"), card.pinsSent)
    }

    @Test
    fun lastTryIsAskedBeforeAnythingIsSent() {
        val card = FakeCard(V12, pinTries = 1)
        upToPinTap(card, "9999")
        at<Step.ConfirmLastTry>()
        tap(card)
        at<Step.ConfirmLastTry>()
        assertEquals(0, card.pinsSent.size)
        // "Check my PIN again" keeps what was typed.
        flow.back()
        at<Step.EnterPin>()
        assertEquals(4, flow.pin.length)
        flow.submitPin()
        flow.confirmLastTry()
        tap(card)
        assertEquals(CardState.PIN_LOCKED, at<Step.Overview>().card.state)
        assertPinGone()
        flow.openPin()
        at<Step.Overview>()
    }

    @Test
    fun lastTryIsAlsoAskedWhenTheCardChangedSinceTheFirstTap() {
        val card = FakeCard(V16, pinTries = 2)
        upToPinTap(card)
        card.pinTries = 1
        tap(card)
        assertEquals(1, at<Step.ConfirmLastTry>().card.pinTriesLeft)
        assertEquals(0, card.pinsSent.size)
        flow.confirmLastTry()
        tap(card)
        assertEquals(CardState.READY, at<Step.Overview>().card.state)
    }

    @Test
    fun aDifferentCardIsRefusedAndTheRightOneStillWorks() {
        val card = FakeCard(V16, name = "card A")
        val other = FakeCard(V16, name = "card B")
        upToPinTap(card)
        tap(other)
        assertEquals(CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
        flow.onCard(null)
        assertEquals(CardError.NOT_SATOCHIP, at<Step.PinTap>().problem)
        assertEquals(0, other.pinsSent.size)
        tap(card)
        assertEquals(CardState.READY, at<Step.Overview>().card.state)
    }

    /** The most important test: whatever goes wrong, and however often the user taps. */
    @Test
    fun onlyAnAcceptedPinIsEverSentTwice() {
        for (version in VERSIONS) for (pin in listOf("1234", "9999")) {
            val healthy = FakeCard(version)
            upToPinTap(healthy, pin)
            tap(healthy)
            val stages = healthy.sent.size
            flow.leave()
            for (fault in Fault.entries) for (stage in 0 until stages) {
                val card = FakeCard(version)
                upToPinTap(card, pin)
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                tap(card)
                val where = "$version $pin $fault at $stage: ${flow.step}"
                // The card accepted it, and then something went wrong while it was only read.
                val isKept = (flow.step as? Step.PinTap)?.isPinRight == true
                if (isKept) {
                    assertTrue(where, pin == "1234" && stage > healthy.sent.indexOf("PIN"))
                } else if (card.pinsSent.isNotEmpty()) {
                    assertEquals(where, 0, flow.pin.length)
                    assertFalse(where, flow.step is Step.PinTap)
                } else {
                    // Not sent for sure, so the user does not have to type it again.
                    assertTrue(where, flow.step is Step.PinTap)
                }
                // More taps, now without problems, never send the same entry again.
                card.faultAt = { _, _ -> null }
                repeat(3) { tap(card) }
                assertEquals(where, List(if (isKept) 2 else 1) { pin }, card.pinsSent)
                assertTrue(where, if (pin == "1234") card.pinTries == 5 else card.pinTries >= 4)
                assertPinGone()
                flow.leave()
            }
        }
    }

    @Test
    fun lostWhileTheCardChecksThePin() {
        for ((fault, triesLeft) in listOf(Fault.LOST_BEFORE to 5, Fault.LOST_AFTER to 4)) {
            val card = FakeCard(V16)
            upToPinTap(card, "9999")
            card.faultAt = { _, command -> fault.takeIf { command == "PIN" } }
            tap(card)
            assertEquals(Reason.TRY_MAY_BE_USED, at<Step.CheckAgain>().reason)
            tap(FakeCard(V16, name = "another"))
            assertEquals(CardError.DIFFERENT_CARD, at<Step.CheckAgain>().problem)
            tap(card)
            assertEquals(triesLeft, at<Step.Overview>().card.pinTriesLeft)
            assertEquals(1, card.pinsSent.size)
            flow.leave()
        }
    }

    @Test
    fun problemsOnTheFirstTap() {
        val card = FakeCard(V16)
        card.faultAt = { index, _ -> Fault.LOST_BEFORE.takeIf { index == 2 } }
        tap(card)
        assertEquals(CardError.CARD_LOST, at<Step.FirstTap>().problem)
        tap(FakeCard(V16, isSatochip = false))
        assertEquals(CardError.NOT_SATOCHIP, at<Step.FirstTap>().problem)
        tap(FakeCard(V16).apply { saysNoSecureChannel = true })
        assertEquals(CardError.NOT_ENCRYPTED, at<Step.FirstTap>().problem)
        card.faultAt = { _, _ -> null }
        tap(card)
        at<Step.Overview>()
    }

    @Test
    fun noPinForNewLockedOrOldCards() {
        val cards = listOf(
            FakeCard(V16, isSetUp = false, hasSeed = false),
            FakeCard(V16, pinTries = 0),
            FakeCard(AppletVersion(0, 11, 0, 5)),
        )
        for (card in cards) {
            tap(card)
            flow.openPin()
            at<Step.Overview>()
            flow.back()
        }
    }

    @Test
    fun licensesOpenFromAboutAndGoBack() {
        flow.openLicenses()
        at<Step.FirstTap>()
        flow.openSettings()
        flow.openAbout()
        flow.openLicense(null)
        assertEquals(null, at<Step.LicenseText>().work)
        flow.back()
        at<Step.About>()
        flow.openLicenses()
        flow.openLicense(OtherWork.ZXING)
        assertEquals(OtherWork.ZXING, at<Step.LicenseText>().work)
        flow.back()
        at<Step.Licenses>()
        flow.onHidden()
        at<Step.FirstTap>()
    }

    @Test
    fun onlyTheVersionOfTheLastCardIsRemembered() {
        assertEquals(null, flow.lastVersion)
        flow.onCard(null)
        assertEquals(null, flow.lastVersion)
        tap(FakeCard(V16))
        val version = at<Step.Overview>().card.version
        assertEquals(version, flow.lastVersion)
        flow.onHidden()
        assertEquals(version, flow.lastVersion)
    }

    @Test
    fun cardsAreIgnoredWhenNoTapWasAskedFor() {
        val card = FakeCard(V16)
        flow.openAbout()
        at<Step.FirstTap>()
        flow.openSettings()
        tap(card)
        at<Step.Settings>()
        flow.openAbout()
        tap(card)
        at<Step.About>()
        flow.back()
        at<Step.Settings>()
        flow.back()
        tap(card)
        for (open in listOf({}, flow::openPin)) {
            open()
            tap(card)
            assertEquals(0, card.sent.size)
        }
    }

    /** A warning about the last card must still be there after a look at the settings. */
    @Test
    fun settingsKeepTheWarningOfTheOpeningScreen() {
        val card = FakeCard(V12)
        upToRemove(card)
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "REMOVE" } }
        removeTap(card)
        flow.leave()
        for (close in listOf<() -> Unit>({ repeat(2) { flow.back() } }, flow::leave)) {
            flow.openSettings()
            flow.openAbout()
            close()
            assertEquals(NotKnown.REMOVED, at<Step.FirstTap>().notKnown)
        }
    }

    @Test
    fun leavingTheAppForgetsEverything() {
        val card = FakeCard(V16)
        upToPinTap(card)
        flow.leave()
        assertEquals(Step.FirstTap(), at<Step.FirstTap>())
        assertPinGone()
        tap(card)
        at<Step.Overview>()
        assertEquals(0, card.pinsSent.size)
    }

    @Test
    fun leavingWhileThePinIsChecked() {
        val card = FakeCard(V16)
        upToPinTap(card)
        card.newTap()
        flow.onCard(
            CardTransport { command ->
                if ("PIN" !in card.sent) {
                    assertEquals(Work.CHECKING_PIN, flow.work)
                    // Buttons do nothing while the card works.
                    flow.back()
                    assertTrue(flow.step is Step.PinTap)
                }
                val reply = card.transceive(command)
                if (card.sent.last() == "PIN") flow.leave()
                reply
            },
        )
        // The late answer is ignored, and the user is warned.
        assertTrue(at<Step.FirstTap>().pinCheckStopped)
        assertPinGone()
        assertEquals(1, card.pinsSent.size)
    }

    @Test
    fun aSecondCardDuringWorkIsIgnored() {
        val card = FakeCard(V16)
        val second = FakeCard(V16, name = "second")
        card.newTap()
        flow.onCard(
            CardTransport { command ->
                assertEquals(Work.READING, flow.work)
                flow.onCard(second)
                card.transceive(command)
            },
        )
        at<Step.Overview>()
        assertEquals(0, second.sent.size)
    }

    // ---- Export wallet ----

    private fun exportCard(tries: Int = 5) = FakeCard(V12, pinTries = tries, seed = PublishedKeys.ABANDON_SEED)

    /** From the opening screen to the open export screen. */
    private fun upToExport(card: FakeCard) {
        upToPinTap(card)
        tap(card)
        flow.open(CardAction.EXPORT_WALLET)
        at<Step.ChooseExport>()
    }

    private fun exportTap(card: FakeCard, pin: String = "1234") {
        flow.continueExport()
        type(pin)
        flow.submitPin()
        tap(card)
    }

    @Test
    fun exportEveryWalletType() {
        for ((choice, text) in PublishedKeys.EXPECTED_TEXTS) {
            val card = exportCard()
            upToExport(card)
            flow.choose(choice)
            exportTap(card)
            assertEquals(choice, at<Step.ShowExport>().choice)
            assertEquals(text, flow.exported?.text)
            assertPinGone()
            // Hidden until the user asks for it.
            assertFalse(flow.isKeyShown)
            flow.toggleKeyShown()
            assertTrue(flow.isKeyShown)
            flow.leave()
        }
    }

    private fun assertKeyGone(key: WalletKey) {
        assertNull(key.text)
        assertNull(flow.exported)
        assertFalse(flow.isKeyShown)
    }

    @Test
    fun theKeyIsForgottenWhenTheScreenIsLeft() {
        for (leave in listOf(flow::back, flow::leave)) {
            val card = exportCard()
            upToExport(card)
            exportTap(card)
            val key = flow.exported!!
            flow.toggleKeyShown()
            leave()
            assertKeyGone(key)
        }
        at<Step.FirstTap>()
    }

    @Test
    fun leavingWhileTheKeyIsRead() {
        val card = exportCard()
        upToExport(card)
        flow.continueExport()
        type("1234")
        flow.submitPin()
        card.newTap()
        flow.onCard(
            CardTransport { command ->
                if (card.sent.count { it == "KEY" } == 1 && flow.work != null) {
                    assertEquals(Work.EXPORTING, flow.work)
                    flow.leave()
                }
                card.transceive(command)
            },
        )
        assertTrue(at<Step.FirstTap>().pinCheckStopped)
        assertNull(flow.exported)
        assertPinGone()
    }

    @Test
    fun wrongPinDuringExportKeepsTheChoice() {
        val card = exportCard()
        upToExport(card)
        val choice = ExportChoice(WalletType.MULTISIG_NATIVE_SEGWIT, account = 2)
        flow.choose(choice)
        exportTap(card, "9999")
        val step = at<Step.EnterPin>()
        assertEquals(PinProblem.WRONG, step.problem)
        assertEquals(4, step.card.pinTriesLeft)
        assertNull(flow.exported)
        type("1234")
        flow.submitPin()
        tap(card)
        assertEquals(choice, at<Step.ShowExport>().choice)
        assertEquals(5, at<Step.ShowExport>().card.pinTriesLeft)
        assertTrue(flow.exported!!.text!!.startsWith("[73c5da0a/48'/0'/2'/2']xpub"))
    }

    @Test
    fun lastTryAndLockedDuringExport() {
        val card = exportCard()
        upToExport(card)
        card.pinTries = 1
        exportTap(card, "9999")
        at<Step.ConfirmLastTry>()
        flow.confirmLastTry()
        tap(card)
        assertEquals(CardState.PIN_LOCKED, at<Step.Overview>().card.state)
        assertNull(flow.exported)
        flow.open(CardAction.EXPORT_WALLET)
        at<Step.Overview>()
    }

    @Test
    fun anotherCardCannotBeExported() {
        val card = exportCard()
        upToExport(card)
        val other = FakeCard(V12, name = "card B")
        exportTap(other)
        assertEquals(CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
        assertEquals(0, other.pinsSent.size)
        assertNull(flow.exported)
        tap(card)
        at<Step.ShowExport>()
    }

    @Test
    fun exportOnlyOpensForAReadyCard() {
        for (card in listOf(exportCard(), exportCard(tries = 0), FakeCard(V12, hasSeed = false), FakeCard(V12, isSetUp = false))) {
            tap(card)
            flow.open(CardAction.EXPORT_WALLET)
            at<Step.Overview>()
            flow.leave()
        }
    }

    @Test
    fun taprootCannotBeChosenOrTyped() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            upToExport(card)
            val before = at<Step.ChooseExport>()
            flow.choose(ExportChoice(WalletType.SINGLE_TAPROOT))
            assertEquals(before, flow.step)
            flow.choose(ExportChoice(customPath = WalletType.SINGLE_TAPROOT.path(0)))
            assertEquals(before, flow.step)

            flow.edit(ExportField.PATH)
            flow.entry.deleteAll()
            "86'/0'/0'".forEach(flow.entry::add)
            assertEquals("m/86'/0'/0'", flow.entry.text)
            assertEquals(PathProblem.TAPROOT, flow.entry.problem)
            flow.saveEntry()
            at<Step.EditExport>()
            flow.leave()
        }
    }

    @Test
    fun accountNumber() {
        upToExport(exportCard())
        flow.edit(ExportField.ACCOUNT)
        assertEquals("", flow.entry.text)
        "0'/x".forEach(flow.entry::add)
        assertEquals("0", flow.entry.text)
        flow.entry.deleteLast()
        flow.entry.deleteLast()
        "2147483648".forEach(flow.entry::add)
        assertEquals(PathProblem.NUMBER_TOO_BIG, flow.entry.problem)
        flow.saveEntry()
        at<Step.EditExport>()
        flow.entry.deleteLast()
        "7".forEach(flow.entry::add)
        flow.saveEntry()
        assertEquals("m/84'/0'/2147483647'", at<Step.ChooseExport>().choice.path.toString())
    }

    @Test
    fun customPath() {
        val card = exportCard()
        upToExport(card)
        flow.edit(ExportField.PATH)
        assertEquals("m/84'/0'/0'", flow.entry.text)
        repeat(30) { flow.entry.deleteLast() }
        assertEquals("m/", flow.entry.text)
        assertEquals(PathProblem.NOT_COMPLETE, flow.entry.problem)
        "45'/3".forEach(flow.entry::add)
        flow.saveEntry()
        exportTap(card)
        assertTrue(flow.exported!!.text!!.startsWith("[73c5da0a/45'/3]xpub"))
        // Going back shows the card again, without the key.
        flow.back()
        assertEquals(CardState.READY, at<Step.Overview>().card.state)
    }

    @Test
    fun backInsideExport() {
        val card = exportCard()
        upToExport(card)
        val choice = ExportChoice(WalletType.SINGLE_LEGACY)
        flow.choose(choice)
        flow.edit(ExportField.PATH)
        flow.back()
        assertEquals(choice, at<Step.ChooseExport>().choice)
        flow.continueExport()
        type("1234")
        flow.back()
        assertEquals(choice, at<Step.ChooseExport>().choice)
        assertPinGone()
        flow.back()
        assertEquals(CardState.READY, at<Step.Overview>().card.state)
    }

    // ---- Remove seed ----

    /** From the opening screen to the confirmation. */
    private fun upToRemove(card: FakeCard) {
        upToPinTap(card)
        tap(card)
        flow.open(CardAction.REMOVE_SEED)
    }

    /** From the confirmation to the tap that removes. */
    private fun removeTap(card: FakeCard, pin: String = "1234") {
        flow.toggleBackup()
        flow.continueRemove()
        type(pin)
        flow.submitPin()
        at<Step.PinTap>()
        tap(card)
    }

    @Test
    fun removeSeed() {
        for (changes in listOf(false, true)) {
            val card = FakeCard(V12, changesIdentity = changes)
            upToRemove(card)
            assertEquals(FakeCard.FINGERPRINT, at<Step.ConfirmRemove>().card.visibleFingerprint)
            removeTap(card)
            val expected = if (changes) RemoveOutcome.REMOVED_NEW_IDENTITY else RemoveOutcome.REMOVED
            assertEquals(expected, at<Step.RemoveResult>().outcome)
            assertPinGone()
            flow.back()
            assertEquals(Step.FirstTap(), at<Step.FirstTap>())
            // A fresh first tap works, whatever its identity is.
            tap(card)
            assertEquals(CardState.NO_SEED, at<Step.Overview>().card.state)
            flow.back()
        }
    }

    @Test
    fun removeNeedsTheBackupAndAReadyCard() {
        val card = FakeCard(V16)
        tap(card)
        flow.open(CardAction.REMOVE_SEED)
        at<Step.Overview>()
        flow.back()
        upToRemove(card)
        flow.continueRemove()
        assertFalse(at<Step.ConfirmRemove>().hasBackup)
        flow.toggleBackup()
        flow.toggleBackup()
        flow.continueRemove()
        at<Step.ConfirmRemove>()
        // Going back from the PIN asks for the confirmation again.
        flow.toggleBackup()
        flow.continueRemove()
        at<Step.EnterPin>()
        flow.back()
        assertFalse(at<Step.ConfirmRemove>().hasBackup)
        flow.back()
        at<Step.Overview>()
        assertEquals(0, card.removesSent)
    }

    @Test
    fun removeStopsWith2FA() {
        val card = FakeCard(V12, has2FA = true)
        upToRemove(card)
        assertTrue(at<Step.ConfirmRemove>().card.has2FA)
        flow.toggleBackup()
        flow.continueRemove()
        at<Step.ConfirmRemove>()
        flow.leave()
        // Turned on after the first tap.
        val later = FakeCard(V12)
        upToRemove(later)
        later.has2FA = true
        removeTap(later)
        assertTrue(at<Step.ConfirmRemove>().card.has2FA)
        assertEquals(0, card.removesSent + later.removesSent)
        assertPinGone()
    }

    @Test
    fun wrongPinDuringRemove() {
        val card = FakeCard(V16)
        upToRemove(card)
        removeTap(card, "9999")
        assertEquals(PinProblem.WRONG, at<Step.EnterPin>().problem)
        assertEquals(4, card.pinTries)
        assertEquals(0, card.removesSent)
        type("1234")
        flow.submitPin()
        tap(card)
        assertEquals(RemoveOutcome.REMOVED, at<Step.RemoveResult>().outcome)
    }

    @Test
    fun lostDuringRemove() {
        for (version in VERSIONS) for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER)) {
            val card = FakeCard(version)
            upToRemove(card)
            card.faultAt = { _, command -> fault.takeIf { command == "REMOVE" } }
            removeTap(card)
            at<Step.CheckRemoved>()
            assertPinGone()
            flow.onCard(null)
            assertEquals(CardError.NOT_SATOCHIP, at<Step.CheckRemoved>().problem)
            card.faultAt = { _, _ -> null }
            tap(card)
            val expected = if (fault == Fault.LOST_BEFORE) RemoveOutcome.STILL_THERE else RemoveOutcome.REMOVED
            assertEquals("$version", expected, at<Step.RemoveResult>().outcome)
            repeat(2) { tap(card) }
            assertEquals(1, card.removesSent)
            flow.back()
        }
    }

    @Test
    fun lostDuringRemoveAndTheIdentityIsDifferent() {
        val card = FakeCard(V12, changesIdentity = true)
        upToRemove(card)
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "REMOVE" } }
        removeTap(card)
        card.faultAt = { _, _ -> null }
        tap(card)
        assertFalse(at<Step.RemoveNotSure>().now.hasSeed)
        flow.checkAnotherCard()
        at<Step.CheckRemoved>()
        tap(FakeCard(V12, name = "card B"))
        assertTrue(at<Step.RemoveNotSure>().now.hasSeed)
        // The warning stays until a card is read again.
        flow.back()
        assertEquals(NotKnown.REMOVED, at<Step.FirstTap>().notKnown)
        flow.onCard(null)
        assertEquals(NotKnown.REMOVED, at<Step.FirstTap>().notKnown)
        flow.leave()
        assertEquals(NotKnown.REMOVED, at<Step.FirstTap>().notKnown)
        tap(card)
        at<Step.Overview>()
        flow.back()
        assertNull(at<Step.FirstTap>().notKnown)
    }

    @Test
    fun lostBeforeTheRemoveCommand() {
        val card = FakeCard(V16)
        upToRemove(card)
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "KEY" } }
        removeTap(card)
        assertEquals(Reason.NOT_REMOVED, at<Step.CheckAgain>().reason)
        assertEquals(0, card.removesSent)
        assertTrue(card.hasSeed)
    }

    @Test
    fun leavingWhileTheSeedIsRemoved() {
        val card = FakeCard(V16)
        upToRemove(card)
        flow.toggleBackup()
        flow.continueRemove()
        type("1234")
        flow.submitPin()
        card.newTap()
        flow.onCard(
            CardTransport { command ->
                assertTrue(flow.work == Work.REMOVING || "REMOVE" in card.sent)
                card.transceive(command).also { if (card.sent.last() == "REMOVE") flow.leave() }
            },
        )
        val step = at<Step.FirstTap>()
        assertEquals(NotKnown.REMOVED, step.notKnown)
        assertFalse(step.pinCheckStopped)
        assertPinGone()
        assertEquals(1, card.removesSent)
        flow.leave()
        assertEquals(NotKnown.REMOVED, at<Step.FirstTap>().notKnown)
    }

    // ---- Factory reset ----

    /** From the opening screen to the first reset tap. */
    private fun upToReset(card: FakeCard) {
        tap(card)
        flow.open(CardAction.FACTORY_RESET)
        if (at<Step.ConfirmReset>().card.resetIsRisky) {
            flow.haveNoPuk()
            flow.toggleRisk()
        }
        flow.toggleBackup()
        flow.continueReset()
        at<Step.TypeReset>()
        "RESET".forEach(flow::typeReset)
        flow.submitReset()
        assertEquals(0, at<Step.ResetTap>().done)
    }

    @Test
    fun resetOnEveryVersion() {
        for (version in VERSIONS + V12_5) for (changes in listOf(false, true)) {
            if (changes && !version.mayChangeIdentity) continue
            val card = FakeCard(version, changesIdentity = changes, fixedNfcNumber = "04a1")
            upToReset(card)
            val taps = if (version == V16) 1 else 5
            for (done in 1 until taps) {
                tap(card)
                assertEquals(done, at<Step.ResetTap>().done)
                assertTrue(card.isSetUp)
            }
            tap(card)
            val result = at<Step.ResetResult>()
            val expected = if (changes) ResetOutcome.RESET_NEW_IDENTITY else ResetOutcome.RESET
            assertEquals("$version", expected, result.outcome)
            assertFalse(result.mayRefuseSetUp)
            assertEquals(taps, card.resetsSent)
            assertEquals("no PIN", 0, card.pinsSent.size)
            flow.back()
            tap(card)
            assertEquals(CardState.NEW, at<Step.Overview>().card.state)
            flow.back()
        }
    }

    @Test
    fun resetNeedsTheBackupAndTheWord() {
        val card = FakeCard(V16)
        tap(card)
        flow.open(CardAction.FACTORY_RESET)
        flow.continueReset()
        at<Step.ConfirmReset>()
        flow.toggleBackup()
        flow.continueReset()
        for (word in listOf("", "RESE", "RESTE")) {
            word.forEach(flow::typeReset)
            flow.submitReset()
            at<Step.TypeReset>()
            tap(card)
            repeat(5) { flow.deleteResetLetter() }
        }
        "RESETT".forEach(flow::typeReset)
        assertEquals("RESET", flow.resetWord)
        flow.back()
        assertTrue(at<Step.ConfirmReset>().hasBackup)
        flow.continueReset()
        assertEquals("", flow.resetWord)
        assertEquals(0, card.resetsSent)
    }

    @Test
    fun aCardWithoutASeedNeedsNoBackup() {
        tap(FakeCard(V16, hasSeed = false))
        flow.open(CardAction.FACTORY_RESET)
        assertTrue(at<Step.ConfirmReset>().canContinue)
    }

    @Test
    fun tooOldForAReset() {
        tap(FakeCard(AppletVersion(0, 12, 0, 3)))
        flow.open(CardAction.FACTORY_RESET)
        flow.toggleBackup()
        flow.continueReset()
        at<Step.ConfirmReset>()
        flow.leave()
        tap(FakeCard(AppletVersion(0, 11, 0, 5)))
        flow.open(CardAction.FACTORY_RESET)
        at<Step.Overview>()
    }

    @Test
    fun lockedOlderCardIsBlockedFirst() {
        for (version in listOf(V12, V12_5, V15)) {
            val card = FakeCard(version, pinTries = 0, staysLockedAfterReset = true)
            tap(card)
            flow.open(CardAction.FACTORY_RESET)
            flow.toggleBackup()
            flow.toggleRisk()
            flow.continueReset()
            assertFalse(at<Step.ConfirmReset>().acceptsRisk)
            flow.haveNoPuk()
            flow.continueReset()
            at<Step.ConfirmReset>()
            flow.leave()

            upToReset(card)
            repeat(5) { tap(card) }
            val result = at<Step.ResetResult>()
            assertEquals(ResetOutcome.RESET, result.outcome)
            assertTrue(result.mayRefuseSetUp)
            // The card looks new, but it will not work. That is why the warning must stay.
            assertTrue(result.card.isNew && card.refusesSetUp)
            flow.back()
        }
        // v0.16 unlocks by itself.
        val card = FakeCard(V16, pinTries = 0, staysLockedAfterReset = true)
        tap(card)
        flow.open(CardAction.FACTORY_RESET)
        assertFalse(at<Step.ConfirmReset>().card.resetIsRisky)
        flow.leave()
        upToReset(card)
        tap(card)
        assertFalse(at<Step.ResetResult>().mayRefuseSetUp)
        assertFalse(card.refusesSetUp)
    }

    @Test
    fun answerLostOnEachResetTap() {
        for (version in VERSIONS) for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER)) {
            val taps = version.resetWay.taps
            for (lostTap in 1..taps) {
                val card = FakeCard(version)
                upToReset(card)
                repeat(lostTap - 1) { tap(card) }
                card.faultAt = { _, command -> fault.takeIf { command == "COUNT" || command == "RESET" } }
                tap(card)
                val where = "$version $fault $lostTap"
                val check = at<Step.CheckReset>()
                assertEquals(where, ResetStop.NO_ANSWER, check.reason)
                assertEquals(where, lostTap == taps, check.mayBeReset)
                card.faultAt = { _, _ -> null }
                val sent = card.resetsSent
                tap(card)
                val erased = lostTap == taps && fault == Fault.LOST_AFTER
                val expected = if (erased) ResetOutcome.RESET else ResetOutcome.NOT_RESET
                assertEquals(where, expected, at<Step.ResetResult>().outcome)
                assertEquals(where, !erased, card.isSetUp)
                assertEquals("not sent again", sent, card.resetsSent)
                assertEquals("count cancelled", 5, card.tapsLeft)
                flow.back()
            }
        }
    }

    @Test
    fun answerLostOnTheLastTapAndTheIdentityIsDifferent() {
        val card = FakeCard(V12, changesIdentity = true)
        upToReset(card)
        repeat(4) { tap(card) }
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "COUNT" } }
        tap(card)
        card.faultAt = { _, _ -> null }
        tap(card)
        assertTrue(at<Step.ResetNotSure>().now.isNew)
        flow.checkAnotherCard()
        tap(FakeCard(V12, name = "card B"))
        assertFalse(at<Step.ResetNotSure>().now.isNew)
        flow.leave()
        assertEquals(NotKnown.RESET, at<Step.FirstTap>().notKnown)
    }

    @Test
    fun goneBeforeTheResetCommandKeepsTheCount() {
        val card = FakeCard(V12)
        upToReset(card)
        repeat(2) { tap(card) }
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "SELECT" } }
        tap(card)
        assertEquals(CardError.CARD_LOST, at<Step.ResetTap>().problem)
        flow.onCard(null)
        assertEquals(CardError.NOT_SATOCHIP, at<Step.ResetTap>().problem)
        tap(FakeCard(V12, isSatochip = false))
        assertEquals(2, at<Step.ResetTap>().done)
        card.faultAt = { _, _ -> null }
        repeat(3) { tap(card) }
        assertEquals(ResetOutcome.RESET, at<Step.ResetResult>().outcome)
    }

    @Test
    fun aSwappedCardStopsTheCount() {
        for (swapAt in 2..5) {
            val card = FakeCard(V12)
            val other = FakeCard(V12, name = "card B")
            upToReset(card)
            repeat(swapAt - 1) { tap(card) }
            tap(other)
            assertEquals(ResetStop.WRONG_NUMBER, at<Step.CheckReset>().reason)
            assertTrue(other.isSetUp && card.isSetUp)
            flow.leave()
        }
    }

    @Test
    fun aKnownNfcNumberStopsAnotherCardBeforeAnythingIsSent() {
        for (swapAt in 1..5) {
            val card = FakeCard(V12, fixedNfcNumber = "04a1")
            val other = FakeCard(V12, name = "card B", fixedNfcNumber = "04b2")
            upToReset(card)
            repeat(swapAt - 1) { tap(card) }
            tap(other)
            assertEquals(ResetStop.OTHER_NFC_NUMBER, at<Step.CheckReset>().reason)
            assertEquals(0, other.sent.size)
            // Nothing can be erased yet, so only the right card may end this.
            tap(other)
            assertEquals(CardError.DIFFERENT_CARD, at<Step.CheckReset>().problem)
            tap(card)
            assertEquals(ResetOutcome.NOT_RESET, at<Step.ResetResult>().outcome)
            assertEquals(5, card.tapsLeft)
            flow.back()
        }
    }

    /** With a random NFC number, five taps with another card do erase it. Then say so. */
    @Test
    fun anotherCardWasReset() {
        val other = FakeCard(V15, name = "card B")
        upToReset(FakeCard(V15))
        repeat(5) { tap(other) }
        assertEquals(ResetOutcome.ANOTHER_CARD_RESET, at<Step.ResetResult>().outcome)
    }

    /** An older card may have a new identity after a reset, so another card cannot be told apart. */
    @Test
    fun onOlderCardsAnotherCardIsNotCalledWrong() {
        for (version in listOf(V12, V12_5)) {
            upToReset(FakeCard(version))
            val other = FakeCard(version, name = "card B")
            repeat(5) { tap(other) }
            assertEquals(ResetOutcome.EMPTY_NOT_CONFIRMED, at<Step.ResetResult>().outcome)
            flow.back()
        }
    }

    /** The signal to take the card away comes once per tap, and never before the card has answered. */
    @Test
    fun theSignalComesOnlyAfterTheAnswer() {
        val card = FakeCard(V12)
        upToReset(card)
        for (done in 1..5) {
            val before = flow.tapsFinished
            card.newTap()
            flow.onCard(
                CardTransport { command ->
                    card.transceive(command).also {
                        assertEquals(before, flow.tapsFinished)
                        assertEquals(done - 1, (flow.step as Step.ResetTap).done)
                    }
                },
            )
            assertEquals(before + 1, flow.tapsFinished)
        }
    }

    @Test
    fun stoppingBetweenTheTaps() {
        val card = FakeCard(V12)
        upToReset(card)
        flow.back()
        at<Step.ConfirmReset>()
        flow.leave()
        upToReset(card)
        repeat(3) { tap(card) }
        flow.back()
        assertEquals(ResetStop.CANCELLED, at<Step.CheckReset>().reason)
        flow.back()
        assertTrue(at<Step.FirstTap>().countStopped)
        assertEquals(2, card.tapsLeft)
        tap(card)
        at<Step.Overview>()
        assertEquals(5, card.tapsLeft)
        flow.back()
        assertEquals(Step.FirstTap(), at<Step.FirstTap>())

        upToReset(card)
        tap(card)
        flow.leave()
        assertTrue(at<Step.FirstTap>().countStopped)
    }

    @Test
    fun leavingDuringTheLastResetTap() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            upToReset(card)
            repeat(version.resetWay.taps - 1) { tap(card) }
            card.newTap()
            flow.onCard(
                CardTransport { command ->
                    card.transceive(command).also {
                        if (card.sent.last() in listOf("COUNT", "RESET")) flow.leave()
                    }
                },
            )
            assertEquals(NotKnown.RESET, at<Step.FirstTap>().notKnown)
            tap(card)
            assertEquals(CardState.NEW, at<Step.Overview>().card.state)
            flow.back()
        }
    }

    // ---- Set up card ----

    private var made = 0

    /** Every card has its own identity, because Miftah21 remembers which cards refused. */
    private fun new(version: AppletVersion) = FakeCard(
        version, isSetUp = false, hasSeed = false, pinTries = 3, label = ByteArray(0), name = "new ${made++}",
    )

    private fun shownPuk() = String(CharArray(flow.puk.length) { flow.puk[it] })

    /** From the opening screen to the set up tap. Gives the PUK that was shown. */
    private fun upToSetUp(card: FakeCard, name: String? = null): String {
        tap(card)
        flow.open(CardAction.SET_UP)
        type("my PIN")
        flow.continueSetUp()
        at<Step.RepeatPin>()
        type("my PIN")
        flow.continueSetUp()
        at<Step.ShowPuk>()
        val puk = shownPuk()
        flow.continueSetUp()
        typeInPuk(puk)
        flow.continueSetUp()
        at<Step.NameNewCard>()
        assertEquals("", typedName())
        if (name == null) {
            flow.skipName()
        } else {
            flow.name.type(name)
            flow.continueSetUp()
        }
        assertEquals(name.orEmpty(), at<Step.SetUpTap>().name)
        return puk
    }

    private fun assertSetUpGone() {
        assertEquals(0, flow.puk.length)
        assertEquals("", typedName())
        assertPinGone()
    }

    @Test
    fun setUpOnEveryVersion() {
        for (version in VERSIONS + V12_5) {
            val card = new(version)
            val puk = upToSetUp(card)
            tap(card)
            assertEquals(SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
            assertEquals(listOf("my PIN $puk"), card.setUpsSent)
            assertSetUpGone()
            flow.continueSetUp()
            assertEquals(CardState.NO_SEED, at<Step.Overview>().card.state)
            flow.back()
        }
    }

    @Test
    fun theTwoPinsMustBeTheSame() {
        tap(new(V16))
        flow.open(CardAction.SET_UP)
        flow.continueSetUp()
        at<Step.ChoosePin>()
        type("1234")
        flow.continueSetUp()
        type("1243")
        flow.continueSetUp()
        assertTrue(at<Step.ChoosePin>().isDifferent)
        assertSetUpGone()
        // The first PIN is forgotten too.
        type("1243")
        flow.continueSetUp()
        type("1234")
        flow.continueSetUp()
        assertTrue(at<Step.ChoosePin>().isDifferent)
    }

    @Test
    fun nothingIsSentBeforeThePukIsTypedBack() {
        val card = new(V16)
        tap(card)
        flow.open(CardAction.SET_UP)
        repeat(2) {
            type("1234")
            flow.continueSetUp()
        }
        val puk = shownPuk()
        for (wrong in listOf("", puk.dropLast(1), puk + "A", puk.dropLast(1) + "0", puk.reversed())) {
            if (flow.step is Step.ShowPuk) flow.continueSetUp()
            typeInPuk(wrong)
            flow.continueSetUp()
            assertTrue(at<Step.RepeatPuk>().isWrong)
            tap(card)
            at<Step.RepeatPuk>()
        }
        // Back shows the same PUK again, because nothing was sent yet.
        flow.back()
        at<Step.ShowPuk>()
        assertEquals(puk, shownPuk())
        assertEquals(0, card.setUpsSent.size)
        // From the start, there is a new one.
        flow.back()
        assertSetUpGone()
        repeat(2) {
            type("1234")
            flow.continueSetUp()
        }
        assertFalse(puk == shownPuk())
    }

    /** Whatever goes wrong at any moment, the PIN and PUK are sent once, until the user asks for another try. */
    @Test
    fun setUpIsNeverSentAgainByItself() {
        for (version in VERSIONS) {
            val healthy = new(version)
            upToSetUp(healthy)
            tap(healthy)
            val stages = healthy.sent.size
            flow.leave()
            for (fault in Fault.entries) for (stage in 0 until stages) {
                val card = new(version)
                val puk = upToSetUp(card)
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                tap(card)
                card.faultAt = { _, _ -> null }
                val where = "$version $fault $stage ${flow.step}"
                if (flow.step is Step.CheckSetUp) {
                    val sent = card.setUpsSent.size
                    tap(card)
                    assertEquals(where, sent, card.setUpsSent.size)
                    if (flow.step is Step.SetUpStillNew) {
                        assertFalse(where, card.isSetUp)
                        tap(card)
                        assertEquals(where, sent, card.setUpsSent.size)
                        assertEquals("The same PUK", puk, shownPuk())
                        flow.continueSetUp()
                        tap(card)
                        assertEquals(where, SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
                    } else {
                        assertEquals(where, SetUpOutcome.FOUND, at<Step.SetUpDone>().outcome)
                        assertSetUpGone()
                        flow.continueSetUp()
                        type("my PIN")
                        flow.submitPin()
                        tap(card)
                        assertEquals(where, CardState.NO_SEED, at<Step.Overview>().card.state)
                    }
                } else if (flow.step is Step.SetUpTap) {
                    assertEquals(where, 0, card.setUpsSent.size)
                    tap(card)
                    assertEquals(where, SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
                }
                flow.leave()
                assertSetUpGone()
            }
        }
    }

    @Test
    fun aCutOffSetUpIsRepairedWithTheReset() {
        for (version in listOf(V12, V12_5, V15)) {
            val card = new(version)
            upToSetUp(card)
            card.cutOffInSetUp = true
            tap(card)
            tap(card)
            at<Step.SetUpStillNew>()
            flow.continueSetUp()
            tap(card)
            assertEquals(SetUpOutcome.REFUSED, at<Step.SetUpDone>().outcome)
            assertSetUpGone()
            assertEquals(2, card.setUpsSent.size)
            // Not offered again, also not after leaving the app.
            flow.leave()
            tap(card)
            flow.open(CardAction.SET_UP)
            at<Step.Overview>()
            flow.open(CardAction.FACTORY_RESET)
            assertTrue(at<Step.ConfirmReset>().canContinue)
            flow.continueReset()
            "RESET".forEach(flow::typeReset)
            flow.submitReset()
            repeat(5) { tap(card) }
            assertEquals(ResetOutcome.RESET, at<Step.ResetResult>().outcome)
            flow.back()
            upToSetUp(card)
            tap(card)
            assertEquals(SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
            flow.leave()
        }
    }

    /** It looks new before and after, so only the card's own "done" counts. */
    @Test
    fun aLostResetOfACardThatLooksNewIsNotASuccess() {
        for (lostTap in 1..5) {
            val card = new(V15).apply { pinTries = 0 }
            upToSetUp(card)
            tap(card)
            flow.continueSetUp()
            flow.continueReset()
            "RESET".forEach(flow::typeReset)
            flow.submitReset()
            repeat(lostTap - 1) { tap(card) }
            card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "COUNT" } }
            tap(card)
            card.faultAt = { _, _ -> null }
            tap(card)
            assertEquals(ResetOutcome.CANNOT_SEE, at<Step.ResetResult>().outcome)
            assertTrue(card.refusesSetUp)
            flow.leave()
            tap(card)
            assertTrue(at<Step.Overview>().card.refusedSetUp)
            flow.leave()
        }
    }

    @Test
    fun leavingDuringSetUp() {
        val card = new(V16)
        upToSetUp(card)
        flow.leave()
        assertNull(at<Step.FirstTap>().notKnown)
        assertSetUpGone()

        upToSetUp(card)
        card.newTap()
        flow.onCard(
            CardTransport { command ->
                card.transceive(command).also { if (card.sent.last() == "SETUP") flow.leave() }
            },
        )
        assertEquals(NotKnown.SET_UP, at<Step.FirstTap>().notKnown)
        assertSetUpGone()
        tap(card)
        assertEquals(CardState.NO_SEED, at<Step.Overview>().card.state)
    }

    @Test
    fun setUpOfAnotherCard() {
        val card = new(V12)
        val other = FakeCard(V12, isSetUp = false, hasSeed = false, name = "card B")
        upToSetUp(card)
        tap(other)
        assertEquals(CardError.DIFFERENT_CARD, at<Step.SetUpTap>().problem)
        flow.onCard(null)
        assertEquals(CardError.NOT_SATOCHIP, at<Step.SetUpTap>().problem)
        assertEquals(0, other.setUpsSent.size)
        tap(card)
        assertEquals(SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
    }

    private val arabicName = "\u0628\u0637\u0627\u0642\u062a\u064a 1"

    @Test
    fun setUpWithAName() {
        for (version in VERSIONS) for (name in listOf("Card 1", arabicName)) {
            val card = new(version)
            val puk = upToSetUp(card, name)
            tap(card)
            val done = at<Step.SetUpDone>()
            assertEquals(SetUpOutcome.DONE to SetUpName.SAVED, done.outcome to done.name)
            assertEquals(CardTitle.Named(name), done.card.title)
            assertEquals(listOf("my PIN $puk"), card.setUpsSent)
            assertEquals(listOf("my PIN"), card.pinsSent)
            assertEquals(listOf(name), card.labelsSent)
            assertSetUpGone()
            flow.continueSetUp()
            assertEquals(CardTitle.Named(name), at<Step.Overview>().card.title)
            // It can be changed later.
            flow.open(CardAction.CARD_NAME)
            assertEquals(name, typedName())
            flow.leave()
        }
    }

    @Test
    fun aSkippedOrEmptyNameIsNotSent() {
        for (name in listOf(null, "")) {
            val card = new(V16)
            upToSetUp(card, name)
            tap(card)
            assertEquals(SetUpName.NOT_ASKED, at<Step.SetUpDone>().name)
            assertEquals(CardTitle.Unnamed, at<Step.SetUpDone>().card.title)
            assertEquals(0, card.labelsSent.size)
            flow.leave()
        }
    }

    @Test
    fun aNameThatCannotBeUsedStopsAtItsStep() {
        val card = new(V12_5)
        upToSetUp(card)
        flow.back()
        for (bad in listOf("x".repeat(65), "\u0628".repeat(33), "abandon ".repeat(11) + "about")) {
            flow.name.type(bad)
            flow.continueSetUp()
            at<Step.NameNewCard>()
            tap(card)
            at<Step.NameNewCard>()
        }
        assertEquals(0, card.setUpsSent.size)
        // Skip works, and forgets what is typed.
        flow.skipName()
        assertEquals("", at<Step.SetUpTap>().name)
        tap(card)
        assertEquals(SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
        assertEquals(0, card.labelsSent.size)
    }

    @Test
    fun backFromTheNameKeepsThePuk() {
        val puk = upToSetUp(new(V16), "Card 1")
        flow.back()
        at<Step.NameNewCard>()
        assertEquals("Card 1", typedName())
        assertEquals(puk, shownPuk())
        flow.back()
        at<Step.ShowPuk>()
        assertEquals(puk, shownPuk())
        // The PUK must be typed again.
        flow.continueSetUp()
        flow.continueSetUp()
        assertTrue(at<Step.RepeatPuk>().isWrong)
        flow.leave()
        assertSetUpGone()
    }

    /** Whatever goes wrong at any moment: one set up, one PIN check and one name, until the user does something. */
    @Test
    fun setUpNeverDependsOnTheName() {
        for (version in VERSIONS) {
            val healthy = new(version)
            upToSetUp(healthy, "Card 1")
            tap(healthy)
            val commands = healthy.sent.toList()
            flow.leave()
            for (fault in Fault.entries) for ((stage, command) in commands.withIndex()) {
                val card = new(version)
                upToSetUp(card, "Card 1")
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                tap(card)
                card.faultAt = { _, _ -> null }
                val where = "$version $fault at $stage $command ${flow.step}"
                assertTrue(where, card.setUpsSent.size <= 1 && card.pinsSent.size <= 1 && card.labelsSent.size <= 1)
                val isNaming = stage >= commands.indexOf("SET LABEL")
                if (isNaming) assertEquals(where, SetUpOutcome.DONE, at<Step.SetUpDone>().outcome)
                if ((flow.step as? Step.SetUpDone)?.outcome == SetUpOutcome.REFUSED) {
                    // It only said "OK", and is still new.
                    assertTrue(where, !card.isSetUp && card.pinsSent.isEmpty() && card.labelsSent.isEmpty())
                    flow.leave()
                    continue
                }
                if (flow.step is Step.CheckSetUp) {
                    val names = card.labelsSent.size
                    tap(card)
                    if (flow.step is Step.SetUpDone) assertEquals(where, SetUpName.NOT_SAVED, at<Step.SetUpDone>().name)
                    assertEquals(where, 0 to names, card.label.size to card.labelsSent.size)
                }
                if (flow.step is Step.SetUpStillNew) flow.continueSetUp()
                if (flow.step is Step.SetUpTap) {
                    // The name is still there for the next try.
                    assertEquals(where, "Card 1", at<Step.SetUpTap>().name)
                    tap(card)
                    assertEquals(where, SetUpName.SAVED, at<Step.SetUpDone>().name)
                }
                val done = at<Step.SetUpDone>()
                assertTrue(where, card.isSetUp && card.pinTries == MAX_TRIES)
                if (done.name == SetUpName.SAVED) assertEquals(where, "Card 1", String(card.label))
                val sent = card.setUpsSent.size
                val pins = card.pinsSent.size
                flow.continueSetUp()
                tap(card)
                assertEquals(where, sent to pins, card.setUpsSent.size to card.pinsSent.size)
                flow.leave()
                assertSetUpGone()
            }
        }
    }

    // ---- Import seed ----

    private val abandon = List(11) { "abandon" } + "about"

    private fun empty(version: AppletVersion, changes: Boolean = false) =
        FakeCard(version, hasSeed = false, changesIdentity = changes, name = "empty ${made++}")

    /** The last ones are both kinds of old cards that get a new identity from the seed. */
    private val emptyCards: List<() -> FakeCard> =
        (VERSIONS + V12_5).map { { empty(it) } } + listOf(V12, V12_5).map { { empty(it, changes = true) } }

    private fun chooseWords(list: List<String>) {
        flow.open(CardAction.IMPORT_SEED)
        flow.chooseWordCount(list.size)
        list.forEachIndexed { place, word ->
            assertEquals(place, at<Step.TypeWord>().place)
            word.take(4).forEach(flow.words::add)
            assertTrue(word in flow.words.suggestions)
            flow.chooseWord(word)
        }
        at<Step.CheckWords>()
    }

    /** From the opening screen to the fingerprint. */
    private fun upToFingerprint(card: FakeCard, words: List<String> = abandon) {
        upToPinTap(card)
        tap(card)
        chooseWords(words)
        flow.continueWords()
        flow.noPassphrase()
        assertEquals("73C5DA0A", at<Step.ConfirmFingerprint>().fingerprint)
    }

    private fun upToImport(card: FakeCard) {
        upToFingerprint(card)
        flow.continueImport()
        type("1234")
        flow.submitPin()
        assertTrue(at<Step.PinTap>().task is PinTask.ImportSeed)
    }

    private fun assertWordsGone() {
        assertTrue(flow.words.copy(24).all { it == -1 })
        assertEquals(0, flow.passphrase.length)
        assertPinGone()
        // Nothing is left to send: the private seed is empty too.
        val seed = CardFlow::class.java.getDeclaredField("seed").apply { isAccessible = true }.get(flow) as ByteArray
        assertEquals(0, seed.size)
    }

    /** On the first import screen, and again before the PIN that sends the seed. None of these is blocked. */
    @Test
    fun theMakerIsKnownBeforeASeedIsImported() {
        val certificates = mapOf(
            Authenticity.VERIFIED to TestCertificates::trusted,
            Authenticity.UNKNOWN_MAKER to TestCertificates::fromStranger,
            Authenticity.NO_CERTIFICATE to TestCertificates::none,
        )
        for (version in WITH_CERTIFICATE) for ((expected, certificate) in certificates) {
            val card = FakeCard(version, hasSeed = false, certificate = certificate, name = "empty ${made++}")
            upToFingerprint(card)
            assertEquals("$version", expected, at<Step.ConfirmFingerprint>().card.authenticity)
            repeat(15) { flow.back() }
            assertEquals("$version", expected, at<Step.ChooseWordCount>().card.authenticity)
            flow.leave()
        }
    }

    /** It may be a fake card, so it does not even see the words. */
    @Test
    fun noSeedForACardWithAFalseCertificate() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, hasSeed = false, certificate = TestCertificates::ofAnotherCard, name = "fake ${made++}")
            upToPinTap(card)
            tap(card)
            assertEquals(Authenticity.MISMATCH, at<Step.Overview>().card.authenticity)
            flow.open(CardAction.IMPORT_SEED)
            at<Step.ImportRefused>()
            flow.chooseWordCount(12)
            flow.scanSeed()
            flow.continueImport()
            at<Step.ImportRefused>()
            flow.back()
            at<Step.Overview>()
            flow.leave()
        }
    }

    /** The first check was stopped, so it is only known in the tap that would send the seed. */
    @Test
    fun aFalseCertificateThatIsSeenLate() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, hasSeed = false, certificate = TestCertificates::ofAnotherCard, name = "late ${made++}")
            card.answerWith = { if (it == "CHALLENGE") 0x6F00 else null }
            upToImport(card)
            card.answerWith = { null }
            tap(card)
            assertEquals(Authenticity.MISMATCH, at<Step.ImportRefused>().card.authenticity)
            assertEquals(0, card.importsSent.size)
            assertWordsGone()
            flow.back()
            assertEquals(Authenticity.MISMATCH, at<Step.Overview>().card.authenticity)
            flow.leave()
        }
    }

    /** From v0.16 without the PIN. Before, the card wants the PIN. */
    @Test
    fun anUnfinishedCertificateCheckCanBeRepeated() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, name = "moved ${made++}")
            card.answerWith = { if (it == "CHALLENGE") 0x6F00 else null }
            tap(card)
            if (version != V16) {
                flow.openPin()
                type("1234")
                flow.submitPin()
                tap(card)
            }
            assertEquals(Authenticity.NOT_CHECKED, at<Step.Overview>().card.authenticity)
            card.answerWith = { null }
            flow.checkMakerAgain()
            if (version == V16) {
                assertEquals(Reason.MAKER_NOT_CHECKED, at<Step.CheckAgain>().reason)
            } else {
                at<Step.EnterPin>()
                type("1234")
                flow.submitPin()
            }
            tap(card)
            assertEquals("$version", Authenticity.VERIFIED, at<Step.Overview>().card.authenticity)
            // Nothing to repeat now.
            flow.checkMakerAgain()
            at<Step.Overview>()
            flow.leave()
        }
    }

    @Test
    fun importOnEveryVersion() {
        for (make in emptyCards) {
            val card = make()
            upToImport(card)
            tap(card)
            assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
            assertEquals(1, card.importsSent.size)
            assertWordsGone()
            flow.continueImport()
            assertEquals("73C5DA0A", at<Step.Overview>().card.visibleFingerprint)
            // The new identity is known, so the wallet can be exported next.
            flow.open(CardAction.EXPORT_WALLET)
            flow.continueExport()
            type("1234")
            flow.submitPin()
            tap(card)
            at<Step.ShowExport>()
            flow.leave()
        }
    }

    @Test
    fun wrongWordsAreShownAndCanBeFixed() {
        val card = empty(V16)
        upToPinTap(card)
        tap(card)
        chooseWords(abandon.dropLast(1) + "zoo")
        flow.continueWords()
        assertTrue(at<Step.CheckWords>().isWrong)
        flow.fixWord(11)
        assertEquals("zoo", flow.words.suggestions.first())
        flow.back()
        flow.fixWord(11)
        flow.chooseWord("bitcoin")
        assertEquals(11, at<Step.TypeWord>().place)
        flow.chooseWord("about")
        flow.continueWords()
        at<Step.TypePassphrase>()
        assertEquals(0, card.importsSent.size)
    }

    @Test
    fun twentyFourWordsAndGoingBack() {
        val card = empty(V16)
        upToPinTap(card)
        tap(card)
        chooseWords(List(23) { "abandon" } + "art")
        flow.back()
        assertEquals(23, at<Step.TypeWord>().place)
        flow.back()
        assertEquals(22, at<Step.TypeWord>().place)
        repeat(2) { flow.chooseWord(flow.words.suggestions.first()) }
        flow.continueWords()
        flow.noPassphrase()
        assertEquals("5436D724", at<Step.ConfirmFingerprint>().fingerprint)
    }

    @Test
    fun passphraseIsTypedTwice() {
        val card = empty(V16)
        upToPinTap(card)
        tap(card)
        chooseWords(abandon)
        flow.continueWords()
        flow.continuePassphrase()
        assertFalse(at<Step.TypePassphrase>().isRepeat)
        "TREZOR".forEach(flow.passphrase::add)
        flow.continuePassphrase()
        "TREZOr".forEach(flow.passphrase::add)
        flow.continuePassphrase()
        assertTrue(at<Step.TypePassphrase>().isDifferent)
        assertFalse(at<Step.TypePassphrase>().isRepeat)
        repeat(2) {
            "TREZOR".forEach(flow.passphrase::add)
            flow.continuePassphrase()
        }
        val step = at<Step.ConfirmFingerprint>()
        assertTrue(step.hasPassphrase)
        assertEquals("B4E3F5ED", step.fingerprint)
        assertEquals(0, flow.passphrase.length)
        // Back and without it: the passphrase is really gone. While something is typed, "no passphrase" does nothing.
        flow.back()
        assertEquals(0, hidden("firstPassphrase"))
        flow.passphrase.add('T')
        flow.noPassphrase()
        flow.continuePassphrase()
        flow.noPassphrase()
        assertTrue(at<Step.TypePassphrase>().isRepeat)
        flow.back()
        assertFalse(at<Step.TypePassphrase>().isRepeat)
        assertEquals(0, flow.passphrase.length)
        assertEquals(0, hidden("firstPassphrase"))
        // An empty box never means "no passphrase".
        flow.continuePassphrase()
        assertFalse(at<Step.TypePassphrase>().isRepeat)
        flow.noPassphrase()
        assertEquals("73C5DA0A", at<Step.ConfirmFingerprint>().fingerprint)
    }

    /** Whatever goes wrong, the seed leaves the phone once, until the user asks for another try. */
    @Test
    fun theSeedIsNeverSentAgainByItself() {
        for (make in emptyCards) {
            val healthy = make()
            upToImport(healthy)
            tap(healthy)
            val stages = healthy.sent.size
            flow.leave()
            for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER, Fault.GARBAGE)) for (stage in 0 until stages) {
                val card = make()
                upToImport(card)
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                tap(card)
                card.faultAt = { _, _ -> null }
                var taps = 0
                while (flow.step !is Step.ImportResult) {
                    val where = "${card.version} $fault $stage ${flow.step}"
                    assertTrue(where, taps++ < 8)
                    val sent = card.importsSent.size
                    when (val now = flow.step) {
                        is Step.EnterPin -> {
                            type("1234")
                            flow.submitPin()
                        }
                        is Step.ConfirmLastTry -> flow.confirmLastTry()
                        is Step.NotImported -> {
                            assertFalse(where, card.hasSeed)
                            tap(card)
                            flow.continueImport()
                        }
                        is Step.PinTap -> {
                            val mayImport = now.task is PinTask.ImportSeed
                            tap(card)
                            assertTrue(where, mayImport || card.importsSent.size == sent)
                            continue
                        }
                        is Step.CheckImport, is Step.CheckAgain -> tap(card)
                        else -> throw AssertionError(where)
                    }
                    assertEquals(where, sent, card.importsSent.size)
                }
                assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
                assertTrue("${card.version} $fault $stage", card.importsSent.size <= 2)
                assertWordsGone()
                flow.leave()
            }
        }
    }

    @Test
    fun aWrongFingerprintMeansDoNotUse() {
        for (make in emptyCards) {
            val card = make().apply { damagesSeed = true }
            upToImport(card)
            tap(card)
            assertEquals(ImportOutcome.WRONG_SEED, at<Step.ImportResult>().outcome)
            assertWordsGone()
            flow.continueImport()
            flow.toggleBackup()
            flow.continueRemove()
            type("1234")
            flow.submitPin()
            tap(card)
            at<Step.RemoveResult>()
            assertFalse(card.hasSeed)
            flow.leave()
        }
    }

    private fun loseImport(card: FakeCard) {
        upToImport(card)
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "IMPORT" } }
        tap(card)
        card.faultAt = { _, _ -> null }
        at<Step.CheckImport>()
    }

    private fun comparePin(card: FakeCard) {
        assertTrue(at<Step.EnterPin>().task is PinTask.CompareSeed)
        assertWordsGone()
        type("1234")
        flow.submitPin()
        tap(card)
    }

    /** After a lost import, only the fingerprint decides. Another card with a seed is never a success. */
    @Test
    fun aLostImportThenAnotherCard() {
        val card = empty(V12, changes = true)
        loseImport(card)
        tap(empty(V12))
        at<Step.ImportNotSure>()
        flow.checkAnotherCard()
        at<Step.CheckImport>()
        val other = FakeCard(V12, name = "card B")
        tap(other)
        comparePin(other)
        assertEquals(ImportOutcome.OTHER_SEED, at<Step.ImportResult>().outcome)
        flow.leave()

        val newer = empty(V16)
        loseImport(newer)
        tap(FakeCard(V16, name = "card B"))
        assertEquals(CardError.DIFFERENT_CARD, at<Step.CheckImport>().problem)
        flow.onCard(null)
        assertEquals(CardError.NOT_SATOCHIP, at<Step.CheckImport>().problem)
        tap(newer)
        comparePin(newer)
        assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
    }

    @Test
    fun aLostImportOfAWrongSeed() {
        val card = empty(V15).apply { damagesSeed = true }
        loseImport(card)
        tap(card)
        comparePin(card)
        assertEquals(ImportOutcome.WRONG_SEED, at<Step.ImportResult>().outcome)
    }

    @Test
    fun leavingWipesTheWords() {
        val card = empty(V16)
        val steps = listOf<() -> Unit>(
            { upToPinTap(card); tap(card); chooseWords(abandon) },
            { upToFingerprint(card) },
            { upToFingerprint(card); flow.continueImport(); type("12") },
            { upToImport(card) },
        )
        for (go in steps) {
            go()
            flow.leave()
            assertNull(at<Step.FirstTap>().notKnown)
            assertWordsGone()
        }
        upToFingerprint(card)
        repeat(5) { if (flow.step !is Step.Overview) flow.back() }
        while (flow.step !is Step.Overview) flow.back()
        assertWordsGone()
        flow.leave()

        // In the middle of the tap, the result is not known.
        upToImport(card)
        card.newTap()
        flow.onCard(CardTransport { command -> card.transceive(command).also { if (card.sent.last() == "IMPORT") flow.leave() } })
        assertEquals(NotKnown.IMPORTED, at<Step.FirstTap>().notKnown)
        assertWordsGone()

        val lost = empty(V16)
        loseImport(lost)
        tap(lost)
        flow.back()
        assertEquals(NotKnown.IMPORTED, at<Step.FirstTap>().notKnown)
    }

    @Test
    fun aWrongPinKeepsTheWords() {
        val card = empty(V15)
        upToFingerprint(card)
        flow.continueImport()
        type("9999")
        flow.submitPin()
        tap(card)
        assertEquals(4, at<Step.EnterPin>().card.pinTriesLeft)
        assertEquals(0, card.importsSent.size)
        type("1234")
        flow.submitPin()
        tap(card)
        assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
    }

    // ---- Import seed by QR ----

    private val abandonNumbers get() = IntArray(12).also { it[11] = 3 }

    private fun upToScan(card: FakeCard) {
        upToPinTap(card)
        tap(card)
        flow.open(CardAction.IMPORT_SEED)
        flow.scanSeed()
        assertFalse(at<Step.ScanSeed>().isOther)
    }

    @Test
    fun scanThenImport() {
        val card = empty(V16)
        upToScan(card)
        // A card on the phone does nothing while the camera is open.
        tap(card)
        at<Step.ScanSeed>()
        val numbers = abandonNumbers
        flow.onScanned(QrFound.Seed(numbers))
        assertTrue("Not wiped", numbers.all { it == 0 })
        val check = at<Step.CheckWords>()
        assertEquals(12, check.count)
        assertFalse(check.isWrong)
        assertEquals(abandon, List(12) { flow.words[it] })
        flow.continueWords()
        flow.noPassphrase()
        assertEquals("73C5DA0A", at<Step.ConfirmFingerprint>().fingerprint)
        flow.continueImport()
        type("1234")
        flow.submitPin()
        tap(card)
        assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        assertEquals(1, card.importsSent.size)
        assertWordsGone()
    }

    @Test
    fun anotherQrCodeStopsTheScan() {
        upToScan(empty(V16))
        flow.onScanned(QrFound.Other)
        assertTrue(at<Step.ScanSeed>().isOther)
        // The camera is closed now, so a late answer does not count.
        val late = abandonNumbers
        flow.onScanned(QrFound.Seed(late))
        assertTrue(at<Step.ScanSeed>().isOther)
        assertTrue(late.all { it == 0 })
        flow.scanSeed()
        assertFalse(at<Step.ScanSeed>().isOther)
        flow.back()
        at<Step.ChooseWordCount>()
    }

    @Test
    fun aScannedWrongChecksumIsShownAndCannotContinue() {
        upToScan(empty(V16))
        flow.onScanned(QrFound.Seed(IntArray(24)))
        assertTrue(at<Step.CheckWords>().isWrong)
        flow.continueWords()
        assertTrue(at<Step.CheckWords>().isWrong)
    }

    @Test
    fun aScanAfterLeavingIsWiped() {
        upToScan(empty(V16))
        flow.leave()
        val late = abandonNumbers
        flow.onScanned(QrFound.Seed(late))
        assertTrue(late.all { it == 0 })
        at<Step.FirstTap>()
        assertWordsGone()
        // Leaving after the scan wipes the words too.
        upToScan(empty(V16))
        flow.onScanned(QrFound.Seed(abandonNumbers))
        flow.leave()
        assertWordsGone()
    }

    // ---- Change PIN ----

    private fun upToOldPin(card: FakeCard) {
        upToPinTap(card)
        tap(card)
        flow.open(CardAction.CHANGE_PIN)
        at<Step.TypeOldPin>()
    }

    private fun next(pin: String) {
        type(pin)
        flow.continueChange()
        assertPinGone()
    }

    private fun upToChangeTap(card: FakeCard, old: String = "1234", new: String = "5678") {
        upToOldPin(card)
        next(old)
        next(new)
        next(new)
        at<Step.ChangeTap>()
    }

    private fun hidden(name: String) =
        (CardFlow::class.java.getDeclaredField(name).apply { isAccessible = true }.get(flow) as PinEntry).length

    private fun assertChangeGone() {
        assertPinGone()
        assertEquals(0, hidden("oldPin"))
        assertEquals(0, hidden("newPin"))
    }

    private fun loseChange(card: FakeCard, fault: Fault, old: String = "1234") {
        upToChangeTap(card, old)
        card.faultAt = { _, command -> fault.takeIf { command == "CHANGE" } }
        tap(card)
        card.faultAt = { _, _ -> null }
        at<Step.CheckChange>()
        assertChangeGone()
    }

    @Test
    fun changePinOnEveryVersion() {
        for (version in VERSIONS + V12_5) for (hasSeed in listOf(true, false)) {
            val card = FakeCard(version, hasSeed = hasSeed)
            upToChangeTap(card)
            tap(card)
            assertFalse(at<Step.ChangeDone>().isFound)
            assertEquals(listOf("1234 5678"), card.changesSent)
            assertChangeGone()
            flow.continueChange()
            assertTrue(at<Step.Overview>().card.isUnlocked)
            flow.back()
        }
    }

    @Test
    fun theNewPinMustBeTypedTwiceAndBeAnotherOne() {
        val card = FakeCard(V16)
        upToOldPin(card)
        flow.continueChange()
        at<Step.TypeOldPin>()
        next("1234")
        next("1234")
        assertEquals(NewPinProblem.SAME_AS_OLD, at<Step.TypeNewPin>().problem)
        next("5678")
        next("5679")
        assertEquals(NewPinProblem.DIFFERENT, at<Step.TypeNewPin>().problem)
        next("5679")
        next("5678")
        assertEquals("The first one is forgotten", NewPinProblem.DIFFERENT, at<Step.TypeNewPin>().problem)
        tap(card)
        assertEquals(0, card.changesSent.size)
        next("5678")
        next("5678")
        at<Step.ChangeTap>()
    }

    @Test
    fun aWrongOldPinKeepsTheNewOne() {
        val card = FakeCard(V15)
        upToChangeTap(card, old = "9999")
        tap(card)
        val again = at<Step.TypeOldPin>()
        assertEquals(PinProblem.WRONG, again.problem)
        assertEquals(4, again.card.pinTriesLeft)
        assertEquals(0, hidden("oldPin"))
        // The same entry is never sent twice.
        tap(card)
        assertEquals(1, card.changesSent.size)
        // Now the right old PIN is also the new one that was chosen.
        next("5678")
        assertEquals(NewPinProblem.SAME_AS_OLD, at<Step.TypeNewPin>().problem)
        flow.back()
        flow.back()
        assertChangeGone()
        flow.back()

        upToChangeTap(card, old = "9999")
        tap(card)
        next("1234")
        at<Step.ChangeTap>()
        tap(card)
        at<Step.ChangeDone>()
        assertEquals("1234 5678", card.changesSent.last())
    }

    @Test
    fun lastTryDuringChange() {
        val card = FakeCard(V12)
        upToOldPin(card)
        card.pinTries = 1
        next("9999")
        next("5678")
        next("5678")
        tap(card)
        // The card itself says that it is the last try. Nothing was sent.
        at<Step.ConfirmLastChange>()
        assertEquals(0, card.changesSent.size)
        tap(card)
        at<Step.ConfirmLastChange>()
        flow.back()
        assertEquals("The user can correct it", 4, flow.pin.length)
        flow.continueChange()
        at<Step.ConfirmLastChange>()
        flow.continueChange()
        assertTrue(at<Step.ChangeTap>().lastTryConfirmed)
        tap(card)
        assertEquals(CardState.PIN_LOCKED, at<Step.Overview>().card.state)
        assertEquals(1, card.changesSent.size)
        assertChangeGone()
    }

    /** The card is lost: the next tap only reads, and the tries are shown before a PIN is asked. */
    @Test
    fun lostDuringChange() {
        for (version in VERSIONS + V12_5) for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER, Fault.ZEROS)) {
            val card = FakeCard(version)
            loseChange(card, fault)
            val pins = card.pinsSent.size
            tap(FakeCard(version, name = "card B"))
            assertEquals(CardError.DIFFERENT_CARD, at<Step.CheckChange>().problem)
            tap(card)
            val notSure = at<Step.ChangeNotSure>()
            assertEquals(5, notSure.card.pinTriesLeft)
            assertFalse(notSure.hasFewTries)
            assertEquals("No PIN by itself", pins, card.pinsSent.size)
            assertEquals(1, card.changesSent.size)

            flow.continueChange()
            assertEquals(PinTask.FindPin, at<Step.EnterPin>().task)
            type("5678")
            flow.submitPin()
            tap(card)
            if (fault == Fault.LOST_BEFORE) {
                val wrong = at<Step.ChangeNotSure>()
                assertTrue(wrong.isNewWrong)
                assertEquals(4, wrong.card.pinTriesLeft)
                flow.continueChange()
                type("1234")
                flow.submitPin()
                tap(card)
            }
            assertTrue(at<Step.ChangeDone>().isFound)
            assertEquals(1, card.changesSent.size)
            flow.continueChange()
            assertTrue(at<Step.Overview>().card.isUnlocked)
            flow.back()
        }
    }

    @Test
    fun lostWithFewTries() {
        val card = FakeCard(V16)
        loseChange(card, Fault.LOST_BEFORE)
        for (tries in listOf(3, 2, 1)) {
            assertEquals(tries < 3, Step.ChangeNotSure(at<Step.CheckChange>().card.copy(pinTriesLeft = tries), at<Step.CheckChange>().identity).hasFewTries)
        }
        card.pinTries = 2
        tap(card)
        assertTrue(at<Step.ChangeNotSure>().hasFewTries)
        flow.continueChange()
        type("5678")
        flow.submitPin()
        tap(card)
        assertEquals(1, at<Step.ChangeNotSure>().card.pinTriesLeft)
        flow.continueChange()
        type("0000")
        flow.submitPin()
        at<Step.ConfirmLastTry>()
        flow.confirmLastTry()
        tap(card)
        assertEquals(CardState.PIN_LOCKED, at<Step.Overview>().card.state)
    }

    @Test
    fun lostAgainWhileLookingForThePin() {
        val card = FakeCard(V12)
        loseChange(card, Fault.LOST_AFTER)
        tap(card)
        flow.continueChange()
        type("5678")
        flow.submitPin()
        card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "PIN" } }
        tap(card)
        card.faultAt = { _, _ -> null }
        assertEquals(Reason.TRY_MAY_BE_USED, at<Step.CheckAgain>().reason)
        tap(card)
        at<Step.ChangeNotSure>()
        flow.continueChange()
        type("5678")
        flow.submitPin()
        card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "LABEL" } }
        tap(card)
        // The card said "OK", but it did not show anything after that.
        at<Step.CheckChange>()
        card.faultAt = { _, _ -> null }
        tap(card)
        at<Step.ChangeNotSure>()
        flow.continueChange()
        type("5678")
        flow.submitPin()
        tap(card)
        assertTrue(at<Step.ChangeDone>().isFound)
        flow.continueChange()
        assertTrue(at<Step.Overview>().card.isUnlocked)
    }

    /** A sure success needs the read after the new PIN. Without it, the user checks the PIN with a new tap. */
    @Test
    fun aChangeWithoutTheLastReadIsNotSure() {
        for (isUnblock in listOf(false, true)) {
            val card = if (isUnblock) lockedCard(V16) else FakeCard(V16)
            if (isUnblock) upToUnblock(card) else upToChangeTap(card)
            card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "LABEL" } }
            tap(card)
            if (isUnblock) at<Step.CheckUnblock>() else at<Step.CheckChange>()
            assertChangeGone()
            card.faultAt = { _, _ -> null }
            card.sent.clear()
            tap(card)
            assertEquals(5, at<Step.ChangeNotSure>().card.pinTriesLeft)
            assertFalse("Only reads", "PIN" in card.sent)
            flow.continueChange()
            type("5678")
            flow.submitPin()
            tap(card)
            assertTrue(at<Step.ChangeDone>().isFound)
            flow.leave()
        }
    }

    @Test
    fun anotherCardDoesNotGetThePins() {
        val card = FakeCard(V16)
        upToChangeTap(card)
        val other = FakeCard(V16, name = "card B")
        tap(other)
        assertEquals(CardError.DIFFERENT_CARD, at<Step.ChangeTap>().problem)
        flow.onCard(null)
        assertEquals(CardError.NOT_SATOCHIP, at<Step.ChangeTap>().problem)
        assertEquals(0, other.changesSent.size)
        tap(card)
        at<Step.ChangeDone>()
    }

    @Test
    fun leavingDuringChange() {
        val card = FakeCard(V16)
        for (codes in listOf(listOf("12"), listOf("1234", "56"), listOf("1234", "5678", "5"), listOf("1234", "5678", "5678"))) {
            upToOldPin(card)
            codes.dropLast(1).forEach(::next)
            type(codes.last())
            flow.continueChange()
            flow.leave()
            assertNull(at<Step.FirstTap>().notKnown)
            assertChangeGone()
        }
        // In the middle of the tap, the result is not known.
        upToChangeTap(card)
        card.newTap()
        flow.onCard(CardTransport { command -> card.transceive(command).also { if (card.sent.last() == "CHANGE") flow.leave() } })
        assertEquals(NotKnown.PIN_CHANGED, at<Step.FirstTap>().notKnown)
        assertChangeGone()

        val lost = FakeCard(V16)
        val ways = listOf<() -> Unit>(
            { },
            { tap(lost) },
            { tap(lost); flow.continueChange(); type("12") },
        )
        for (go in ways) for (end in listOf(flow::leave, flow::back)) {
            loseChange(lost, Fault.LOST_BEFORE)
            go()
            end()
            if (flow.step is Step.ChangeNotSure) flow.back()
            assertEquals(NotKnown.PIN_CHANGED, at<Step.FirstTap>().notKnown)
            assertPinGone()
        }
    }

    // ---- Card name ----

    private fun upToName(card: FakeCard) {
        upToPinTap(card)
        tap(card)
        flow.open(CardAction.CARD_NAME)
        at<Step.TypeName>()
    }

    private fun typedName() = flow.name.text
    private val arabic = "\u0628\u0637\u0627\u0642\u062a\u064a 1"

    private fun saveName(card: FakeCard, name: String, pin: String = "1234") {
        flow.name.type(name)
        flow.continueName()
        type(pin)
        flow.submitPin()
        tap(card)
    }

    @Test
    fun changeAndRemoveTheName() {
        for (version in VERSIONS + V12_5) for (hasSeed in listOf(true, false)) {
            val card = FakeCard(version, hasSeed = hasSeed)
            upToName(card)
            assertEquals("Sample card", typedName())
            saveName(card, "  My card ")
            val saved = at<Step.NameResult>()
            assertEquals(NameOutcome.SAVED, saved.outcome)
            assertEquals(CardTitle.Named("My card"), saved.card.title)
            assertEquals(listOf("My card"), card.labelsSent)
            assertEquals("", typedName())
            assertPinGone()
            flow.back()
            assertTrue(at<Step.Overview>().card.isUnlocked)
            flow.open(CardAction.CARD_NAME)
            assertEquals("My card", typedName())
            saveName(card, " ")
            assertEquals(NameOutcome.REMOVED, at<Step.NameResult>().outcome)
            assertEquals(0, card.label.size)
            flow.back()
            assertEquals(CardTitle.Unnamed, at<Step.Overview>().card.title)
            flow.back()
        }
    }

    @Test
    fun theSameOrATooLongNameIsNotSent() {
        val card = FakeCard(V16)
        upToName(card)
        flow.name.type("x".repeat(80))
        flow.continueName()
        at<Step.TypeName>()
        flow.name.type("Sample card ")
        flow.continueName()
        at<Step.Overview>()
        assertEquals(0, card.labelsSent.size)
    }

    @Test
    fun aNameInAnotherLanguage() {
        for (version in VERSIONS + V12_5) {
            val card = FakeCard(version, label = "Caf\u00e9".toByteArray())
            upToName(card)
            assertEquals("Caf\u00e9", typedName())
            flow.continueName()
            at<Step.Overview>()
            assertEquals(0, card.labelsSent.size)
            flow.open(CardAction.CARD_NAME)
            saveName(card, arabic)
            assertEquals(CardTitle.Named(arabic), at<Step.NameResult>().card.title)
            assertEquals(arabic, String(card.label))
            flow.leave()
        }
    }

    /** The limit of the card counts bytes. */
    @Test
    fun aNameThatIsTooLongForTheCard() {
        val card = FakeCard(V16)
        upToName(card)
        for ((letter, most) in listOf("x" to 64, "\u062e" to 32, "\ud83d\udd11" to 16)) {
            flow.name.type(letter.repeat(most))
            assertNull(flow.name.problem)
            flow.name.type(letter.repeat(most + 1))
            assertEquals(NameProblem.TOO_LONG, flow.name.problem)
            flow.continueName()
            at<Step.TypeName>()
        }
    }

    @Test
    fun aSecretIsNotAName() {
        val card = FakeCard(V16)
        upToName(card)
        flow.name.type("legal winner thank year wave sausage")
        assertEquals(NameProblem.SECRET, flow.name.problem)
        flow.continueName()
        at<Step.TypeName>()
        assertEquals(0, card.labelsSent.size)
    }

    @Test
    fun wrongPinKeepsTheName() {
        val card = FakeCard(V15)
        upToName(card)
        saveName(card, "New", pin = "9999")
        assertEquals(4, at<Step.EnterPin>().card.pinTriesLeft)
        flow.back()
        at<Step.TypeName>()
        assertEquals("New", typedName())
        saveName(card, "New")
        assertEquals(5, at<Step.NameResult>().card.pinTriesLeft)
    }

    @Test
    fun lostWhileTheNameIsSent() {
        for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER, Fault.GARBAGE)) for (leave in listOf(false, true)) {
            val card = FakeCard(V12)
            upToName(card)
            card.faultAt = { _, command -> fault.takeIf { command == "SET LABEL" } }
            saveName(card, "New")
            card.faultAt = { _, _ -> null }
            if (fault != Fault.GARBAGE) {
                assertEquals(Reason.NAME_NOT_SURE, at<Step.CheckAgain>().reason)
                assertEquals(1, card.labelsSent.size)
                if (leave) {
                    flow.leave()
                    assertEquals(NotKnown.NAMED, at<Step.FirstTap>().notKnown)
                } else {
                    tap(card)
                    at<Step.Overview>()
                }
                assertEquals(1, card.labelsSent.size)
            }
            flow.leave()
        }
    }

    @Test
    fun leavingWhileTheNameIsSent() {
        val card = FakeCard(V16)
        upToName(card)
        flow.name.type(typedName() + "!")
        flow.continueName()
        type("1234")
        flow.submitPin()
        card.newTap()
        flow.onCard(CardTransport { command -> card.transceive(command).also { if (card.sent.last() == "SET LABEL") flow.leave() } })
        assertEquals(NotKnown.NAMED, at<Step.FirstTap>().notKnown)
        assertEquals("", typedName())
        assertPinGone()
    }

    // ---- Unblock PIN ----

    private fun lockedCard(version: AppletVersion, pukTries: Int = 5) = FakeCard(version, pinTries = 0, pukTries = pukTries)

    private fun upToPuk(card: FakeCard) {
        tap(card)
        flow.open(CardAction.UNBLOCK_PIN)
        at<Step.ExplainUnblock>()
        flow.continueUnblock()
        at<Step.TypePuk>()
    }

    /** The PUK of the test cards does not have the form of Miftah21. */
    private fun typePuk(puk: String, maker: PukMaker = PukMaker.OTHER_APP) {
        flow.choosePukMaker(maker)
        typeInPuk(puk)
        flow.continueUnblock()
        assertPinGone()
    }

    private fun upToUnblock(card: FakeCard, puk: String = "87654321") {
        upToPuk(card)
        typePuk(puk)
        if (card.version.isAtLeast(0, 16)) {
            assertTrue(at<Step.TypeNewPin>().isUnblock)
            next("5678")
            next("5678")
        }
    }

    private fun lose(card: FakeCard, fault: Fault) {
        card.faultAt = { _, command -> fault.takeIf { command == "UNBLOCK" } }
        tap(card)
        card.faultAt = { _, _ -> null }
        at<Step.CheckUnblock>()
        assertChangeGone()
    }

    @Test
    fun unblockOnEveryVersion() {
        for (version in VERSIONS + V12_5) {
            val card = lockedCard(version)
            upToUnblock(card)
            assertFalse(at<Step.UnblockTap>().lastTryConfirmed)
            tap(card)
            val done = at<Step.UnblockDone>()
            assertChangeGone()
            assertEquals(1, card.unblocksSent.size)
            flow.continueUnblock()
            if (version.isAtLeast(0, 16)) {
                assertEquals(UnblockOutcome.NEW_PIN, done.outcome)
                assertTrue(at<Step.Overview>().card.isUnlocked)
            } else {
                assertEquals(UnblockOutcome.OLD_PIN, done.outcome)
                at<Step.EnterPin>()
                type("1234")
                flow.submitPin()
                tap(card)
                assertTrue(at<Step.Overview>().card.isUnlocked)
            }
            flow.leave()
        }
    }

    @Test
    fun theNewPinOfUnblockMustBeTypedTwice() {
        val card = lockedCard(V16)
        upToPuk(card)
        flow.continueUnblock()
        at<Step.TypePuk>()
        typePuk("87654321")
        next("5678")
        next("5679")
        val again = at<Step.TypeNewPin>()
        assertEquals(NewPinProblem.DIFFERENT, again.problem)
        assertTrue(again.isUnblock)
        next("5678")
        flow.back()
        assertTrue(at<Step.TypeNewPin>().isUnblock)
        flow.back()
        at<Step.TypePuk>()
        assertChangeGone()
        tap(card)
        assertEquals(0, card.unblocksSent.size)
    }

    @Test
    fun aWrongPukKeepsTheNewPin() {
        for (version in VERSIONS) {
            val card = lockedCard(version)
            upToUnblock(card, "11111111")
            tap(card)
            val wrong = at<Step.TypePuk>()
            assertTrue(wrong.isWrong)
            assertEquals(4, wrong.card.pukTriesLeft)
            assertPinGone()
            assertEquals(0, hidden("oldPin"))
            repeat(3) { tap(card) }
            assertEquals("Never sent again", 1, card.unblocksSent.size)
            typePuk("87654321")
            tap(card)
            at<Step.UnblockDone>()
            assertEquals(2, card.unblocksSent.size)
            flow.leave()
        }
    }

    @Test
    fun theLastPukTryIsAskedFirst() {
        for (version in VERSIONS) {
            val card = lockedCard(version, pukTries = 1)
            upToUnblock(card, "11111111")
            at<Step.ConfirmLastPuk>()
            tap(card)
            at<Step.ConfirmLastPuk>()
            flow.back()
            assertEquals("The user can correct it", 8, flow.typedPuk.length)
            assertEquals(PukMaker.OTHER_APP, flow.typedPuk.maker)
            flow.continueUnblock()
            at<Step.ConfirmLastPuk>()
            assertEquals(0, card.unblocksSent.size)
            flow.continueUnblock()
            tap(card)
            val card2 = at<Step.Overview>().card
            assertEquals(0, card2.pukTriesLeft)
            assertEquals(listOf(CardAction.FACTORY_RESET), menuFor(card2))
            assertChangeGone()
            flow.open(CardAction.UNBLOCK_PIN)
            at<Step.Overview>()
            flow.open(CardAction.FACTORY_RESET)
            assertEquals(card2.resetIsRisky, at<Step.ConfirmReset>().noPuk)
            flow.leave()
        }
        // The count went down after the first tap.
        val card = lockedCard(V16)
        upToUnblock(card)
        card.pukTries = 1
        tap(card)
        at<Step.ConfirmLastPuk>()
        assertEquals(0, card.unblocksSent.size)
    }

    @Test
    fun lostDuringUnblock() {
        for (version in VERSIONS + V12_5) for (puk in listOf("87654321", "11111111")) {
            for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER, Fault.ZEROS)) {
                val card = lockedCard(version)
                upToUnblock(card, puk)
                lose(card, fault)
                tap(FakeCard(version, name = "card B", pinTries = 0))
                assertEquals(CardError.DIFFERENT_CARD, at<Step.CheckUnblock>().problem)
                tap(card)
                assertEquals(1, card.unblocksSent.size)
                val worked = puk == "87654321" && fault != Fault.LOST_BEFORE
                if (!worked) {
                    val still = at<Step.UnblockDone>()
                    assertEquals(UnblockOutcome.STILL_LOCKED, still.outcome)
                    assertEquals(if (fault == Fault.LOST_BEFORE) 5 else 4, still.card.pukTriesLeft)
                    flow.continueUnblock()
                    at<Step.TypePuk>()
                } else if (version.isAtLeast(0, 16)) {
                    // Unlocked, but maybe with the old PIN. The tries come first.
                    assertEquals(5, at<Step.ChangeNotSure>().card.pinTriesLeft)
                    assertEquals(0, card.pinsSent.size)
                } else {
                    assertEquals(UnblockOutcome.OLD_PIN, at<Step.UnblockDone>().outcome)
                }
                flow.leave()
            }
        }
    }

    /** The card unlocks first and saves the new PIN after that, so the old PIN may be left. */
    @Test
    fun cutOffBetweenUnlockingAndTheNewPin() {
        val card = lockedCard(V16)
        upToUnblock(card)
        card.cutOffInUnblock = true
        tap(card)
        at<Step.CheckUnblock>()
        tap(card)
        at<Step.ChangeNotSure>()
        for (pin in listOf("5678", "1234")) {
            flow.continueChange()
            type(pin)
            flow.submitPin()
            tap(card)
        }
        assertTrue(at<Step.ChangeDone>().isFound)
        assertEquals(1, card.unblocksSent.size)
    }

    @Test
    fun unlockedButTheNewPinIsRefused() {
        val card = lockedCard(V16)
        card.liesAboutChange = true
        upToUnblock(card)
        tap(card)
        assertTrue(at<Step.ChangeNotSure>().isNewWrong)
        assertChangeGone()
    }

    @Test
    fun anotherCardDoesNotGetThePuk() {
        for (version in VERSIONS) {
            val card = lockedCard(version)
            upToUnblock(card)
            val other = FakeCard(version, name = "card B", pinTries = 0)
            tap(other)
            assertEquals(CardError.DIFFERENT_CARD, at<Step.UnblockTap>().problem)
            flow.onCard(null)
            assertEquals(CardError.NOT_SATOCHIP, at<Step.UnblockTap>().problem)
            assertEquals(0, other.unblocksSent.size)
            tap(card)
            at<Step.UnblockDone>()
            flow.leave()
        }
    }

    @Test
    fun leavingDuringUnblock() {
        val card = lockedCard(V16)
        val ways = listOf<() -> Unit>(
            { upToPuk(card); typeInPuk("ACDE") },
            { upToPuk(card); flow.choosePukMaker(PukMaker.OTHER_APP); typeInPuk("8765") },
            { upToPuk(card); typePuk("87654321"); type("56") },
            { upToPuk(card); typePuk("87654321"); next("5678"); type("5") },
            { upToUnblock(card) },
        )
        for (go in ways) {
            go()
            flow.leave()
            assertNull(at<Step.FirstTap>().notKnown)
            assertChangeGone()
        }
        assertEquals(0, card.unblocksSent.size)
        for (end in listOf(flow::leave, flow::back)) {
            val lost = lockedCard(V15)
            upToUnblock(lost)
            lose(lost, Fault.LOST_AFTER)
            end()
            assertEquals(NotKnown.UNBLOCKED, at<Step.FirstTap>().notKnown)
        }
        upToUnblock(card)
        card.newTap()
        flow.onCard(CardTransport { command -> card.transceive(command).also { if (card.sent.last() == "UNBLOCK") flow.leave() } })
        assertEquals(NotKnown.UNBLOCKED, at<Step.FirstTap>().notKnown)
        assertChangeGone()
    }

    /** From set up to unlock: the card gets exactly the bytes that it got as its PUK, however the user types them. */
    @Test
    fun aPukFromMiftah21UnlocksInBothFormats() {
        val ways = listOf<(String) -> String>(
            { it }, { it.lowercase() }, { it.chunked(4).joinToString("-") }, { it.chunked(4).joinToString(" ") },
            { "-" + it.chunked(1).joinToString("--") + "- " },
        )
        for (version in VERSIONS + V12_5) for (way in ways) {
            val card = new(version)
            val puk = upToSetUp(card)
            tap(card)
            assertEquals(12, puk.length)
            assertEquals(puk, String(card.puk))
            flow.leave()
            card.pinTries = 0
            upToPuk(card)
            assertEquals(PukMaker.MIFTAH21, flow.typedPuk.maker)
            typePuk(way(puk), PukMaker.MIFTAH21)
            val isNew = version.isAtLeast(0, 16)
            if (isNew) repeat(2) { next("5678") }
            at<Step.UnblockTap>()
            assertEquals(0, card.unblocksSent.size)
            tap(card)
            at<Step.UnblockDone>()
            assertEquals(listOf(if (isNew) "$puk 5678" else puk), card.unblocksSent)
            assertEquals(5, card.pinTries)
            flow.leave()
        }
    }

    /** Hyphens, spaces and small letters of another app are real characters. */
    @Test
    fun aPukFromAnotherAppIsSentExactlyAsTyped() {
        for (version in VERSIONS + V12_5) {
            for (puk in listOf("ACDE-FGHJ-KMNP", "acdefghjkmnp", "ACDEFGHJKMNP", "a B-", "0O1lI|S5@B8#zZ2~", "1234")) {
                val card = lockedCard(version)
                card.puk = puk.toByteArray()
                upToUnblock(card, puk)
                tap(card)
                at<Step.UnblockDone>()
                assertEquals(listOf(if (version.isAtLeast(0, 16)) "$puk 5678" else puk), card.unblocksSent)
                flow.leave()
            }
        }
    }

    @Test
    fun aPukOfAnotherFormIsNotSentAsAMiftah21Puk() {
        val card = lockedCard(V15)
        upToPuk(card)
        for (puk in listOf("", "ACDE", "ACDEFGHJKMN", "ACDEFGHJKMNPQ", "87654321", "ACDEFGHJKMN0", "ACDE.FGHJ.KMNP")) {
            flow.choosePukMaker(PukMaker.MIFTAH21)
            typeInPuk(puk)
            flow.continueUnblock()
            at<Step.TypePuk>()
            tap(card)
        }
        assertEquals(0, card.unblocksSent.size)
        assertEquals(5, card.pukTries)
    }

    /** A second try in the other form would use another try. Only the user can start it. */
    @Test
    fun aRefusedPukNeverChangesTheMaker() {
        for (version in VERSIONS) for (maker in PukMaker.entries) {
            val card = lockedCard(version)
            upToPuk(card)
            typePuk("ACDEFGHJKMNP", maker)
            if (version.isAtLeast(0, 16)) repeat(2) { next("5678") }
            tap(card)
            assertEquals(4, at<Step.TypePuk>().card.pukTriesLeft)
            assertEquals(maker, flow.typedPuk.maker)
            repeat(3) { tap(card) }
            assertEquals(1, card.unblocksSent.size)
            assertEquals(4, card.pukTries)
            // The next time it starts with the default again.
            flow.leave()
            upToPuk(card)
            assertEquals(PukMaker.MIFTAH21, flow.typedPuk.maker)
            flow.leave()
        }
    }

    @Test
    fun thePukIsVisibleAndThePinIsNot() {
        upToPuk(lockedCard(V16))
        assertTrue(flow.typedPuk.isShown)
        flow.typedPuk.toggleShown()
        typeInPuk("ACDE")
        assertFalse(flow.typedPuk.isShown)
        flow.choosePukMaker(PukMaker.OTHER_APP)
        assertEquals(0, flow.typedPuk.length)
        assertTrue(flow.typedPuk.isShown)
        typeInPuk("ACDE")
        flow.leave()
        at<Step.FirstTap>()
        assertPinGone()
        assertFalse(flow.pin.isShown)
        upToPuk(lockedCard(V16))
        flow.typedPuk.toggleShown()
        typePuk("87654321")
        at<Step.TypeNewPin>()
        assertFalse(flow.pin.isShown)
    }

    @Test
    fun setUpKnowsOnlyMiftah21Puks() {
        tap(new(V16))
        flow.open(CardAction.SET_UP)
        repeat(2) {
            type("1234")
            flow.continueSetUp()
        }
        flow.continueSetUp()
        at<Step.RepeatPuk>()
        assertTrue(flow.typedPuk.isShown)
        flow.choosePukMaker(PukMaker.OTHER_APP)
        assertEquals(PukMaker.MIFTAH21, flow.typedPuk.maker)
    }
}
