// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CertificateCheck
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.WITH_CERTIFICATE
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.MakerQuestion
import com.selfcustody21.miftah21.card.TestCertificates
import com.selfcustody21.miftah21.card.testReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Do you know who made this card?", once before a seed goes into a card without a known maker. */
class MakerQuestionTest {
    private var flow = CardFlow(testReader())
    private var made = 0
    private val abandon = List(11) { "abandon" } + "about"

    private val open = mapOf(CertificateCheck.None to TestCertificates::none, CertificateCheck.UnknownMaker to TestCertificates::fromStranger)

    private fun empty(version: AppletVersion, certificate: (ByteArray) -> ByteArray = TestCertificates::none) =
        FakeCard(version, hasSeed = false, name = "empty ${made++}", certificate = certificate)

    private fun tap(card: FakeCard) = flow.onCard(card.newTap())
    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun sendPin(card: FakeCard) {
        "1234".forEach(flow.pin::add)
        flow.submitPin()
        tap(card)
    }

    /** To the first page after "Import seed". */
    private fun open(card: FakeCard) {
        flow.leave()
        tap(card)
        flow.openPin()
        sendPin(card)
        flow.open(CardAction.IMPORT_SEED)
    }

    private fun typeWords() {
        flow.chooseWordCount(12)
        for (word in abandon) {
            word.take(4).forEach(flow.words::add)
            flow.chooseWord(word)
        }
        flow.continueWords()
        flow.noPassphrase()
        flow.continueImport()
        assertTrue(at<Step.EnterPin>().task is PinTask.ImportSeed)
    }

    private fun assertNothingLeft() {
        assertTrue(flow.words.copy(24).all { it == -1 })
        val seed = CardFlow::class.java.getDeclaredField("seed").apply { isAccessible = true }.get(flow) as ByteArray
        assertEquals(0, seed.size + flow.pin.length)
    }

    @Test
    fun askedBeforeTheWords() {
        for (version in WITH_CERTIFICATE) for ((result, certificate) in open) {
            val card = empty(version, certificate)
            open(card)
            val question = at<Step.AskMaker>()
            assertEquals("$version", result, question.card.certificate)
            assertNull(question.task)
            flow.knowMaker()
            at<Step.ChooseWordCount>()
            typeWords()
            sendPin(card)
            assertEquals("$version $result", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
            assertNothingLeft()
        }
        // Up to 0.12-0.4 no card has a certificate.
        val old = empty(V12, TestCertificates::trusted)
        open(old)
        assertEquals(CertificateCheck.None, at<Step.AskMaker>().card.certificate)
    }

    /** Also when the words come from a SeedQR. */
    @Test
    fun askedBeforeASeedQr() {
        val card = empty(V16)
        open(card)
        at<Step.AskMaker>()
        // Nothing is read on the question page.
        flow.onScanned(QrFound.Seed(numbers()))
        at<Step.AskMaker>()
        assertNothingLeft()
        flow.knowMaker()
        flow.scanSeed()
        flow.onScanned(QrFound.Seed(numbers()))
        flow.continueWords()
        flow.noPassphrase()
        flow.continueImport()
        sendPin(card)
        assertEquals(ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        assertEquals("73C5DA0A", at<Step.ImportResult>().card.visibleFingerprint)
    }

    private fun numbers() = IntArray(12) { if (it < 11) 0 else 3 }

    @Test
    fun aKnownMakerGetsNoQuestion() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version, TestCertificates::trusted)
            open(card)
            typeWords()
            sendPin(card)
            assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        }
    }

    @Test
    fun noGoesBackToTheCard() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version)
            open(card)
            at<Step.AskMaker>()
            flow.back()
            at<Step.Overview>()
            assertFalse(card.hasSeed)
            assertEquals(0, card.importsSent.size)
            // Asked again: "no" is not kept as an answer, and no "yes" was given.
            flow.open(CardAction.IMPORT_SEED)
            at<Step.AskMaker>()
        }
    }

    /** The answer counts for one import only. */
    @Test
    fun askedAgainForTheNextImport() {
        val card = empty(V16)
        open(card)
        flow.knowMaker()
        at<Step.ChooseWordCount>()
        while (flow.step !is Step.Overview) flow.back()
        flow.open(CardAction.IMPORT_SEED)
        at<Step.AskMaker>()
        flow.knowMaker()
        flow.leave()
        open(card)
        at<Step.AskMaker>()
    }

    /** It is never asked for anything else. */
    @Test
    fun onlyBeforeAnImport() {
        for ((_, certificate) in open) {
            val card = FakeCard(V16, name = "full ${made++}", certificate = certificate)
            flow.leave()
            tap(card)
            flow.openPin()
            sendPin(card)
            for (action in listOf(CardAction.EXPORT_WALLET, CardAction.SIGN, CardAction.VERIFY_ADDRESS, CardAction.CHANGE_PIN, CardAction.CARD_NAME)) {
                flow.open(action)
                assertFalse("$action", flow.step is Step.AskMaker || flow.step is Step.Overview)
                while (flow.step !is Step.Overview) flow.back()
            }
        }
    }

    /** The first check was not finished. The last tap finishes it, before the seed is sent. */
    @Test
    fun askedInTheLastTap() {
        for (version in WITH_CERTIFICATE) for ((result, certificate) in open) for (answer in listOf(true, false)) {
            val card = empty(version, certificate)
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            open(card)
            assertEquals(MakerQuestion.NOT_CHECKED, at<Step.AskMaker>().question)
            flow.knowMaker()
            card.answerWith = { null }
            typeWords()
            sendPin(card)
            // The first "yes" was for something else.
            val question = at<Step.AskMaker>()
            assertEquals("$version", result, question.card.certificate)
            assertTrue(question.task is PinTask.ImportSeed)
            assertEquals("$version $result", 0, card.importsSent.size)
            if (answer) {
                // Nothing is typed again except the PIN.
                flow.knowMaker()
                assertEquals(0, flow.pin.length)
                sendPin(card)
                assertEquals("$version $result", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
                assertEquals(1, card.importsSent.size)
            } else {
                flow.back()
                at<Step.Overview>()
                assertFalse(card.hasSeed)
            }
            assertNothingLeft()
        }
    }

    /** What a card does not answer, so its maker is never proven. */
    private val silent = listOf("CERTIFICATE", "CHALLENGE")

    @Test
    fun aCardThatNeverAnswers() {
        for (version in WITH_CERTIFICATE) for (command in silent) {
            val card = empty(version, TestCertificates::trusted)
            card.answerWith = { if (it == command) 0x6F00 else null }
            open(card)
            assertEquals(MakerQuestion.NOT_CHECKED, at<Step.AskMaker>().question)
            // "No" leads to "Check again", and this does not help here.
            flow.back()
            assertTrue("$version", at<Step.Overview>().card.canCheckAgain)
            flow.checkMakerAgain()
            if (flow.step is Step.CheckAgain) tap(card) else sendPin(card)
            if (at<Step.Overview>().card.canEnterPin) {
                flow.openPin()
                sendPin(card)
            }
            assertEquals(0, card.importsSent.size)
            flow.open(CardAction.IMPORT_SEED)
            assertEquals(MakerQuestion.NOT_CHECKED, at<Step.AskMaker>().question)
            flow.knowMaker()
            typeWords()
            sendPin(card)
            val done = at<Step.ImportResult>()
            assertEquals("$version", ImportOutcome.DONE, done.outcome)
            assertNull("Never called verified", done.card.certificate)
            assertNothingLeft()
        }
    }

    /** "Check again" finished it, so nothing is asked. */
    @Test
    fun checkAgainHelps() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version, TestCertificates::trusted)
            card.answerWith = { if (it == "CHALLENGE") 0x6F00 else null }
            open(card)
            at<Step.AskMaker>()
            flow.back()
            card.answerWith = { null }
            flow.checkMakerAgain()
            if (flow.step is Step.CheckAgain) tap(card) else sendPin(card)
            if (at<Step.Overview>().card.canEnterPin) {
                flow.openPin()
                sendPin(card)
            }
            flow.open(CardAction.IMPORT_SEED)
            at<Step.ChooseWordCount>()
        }
    }

    /** "Yes" to "could not check", and then the last tap finds out more. */
    @Test
    fun theLastTapFindsItOut() {
        for (version in WITH_CERTIFICATE) for (certificate in listOf(TestCertificates::trusted, TestCertificates::ofAnotherCard)) {
            val card = empty(version, certificate)
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            open(card)
            flow.knowMaker()
            typeWords()
            card.answerWith = { null }
            sendPin(card)
            if (certificate == TestCertificates::trusted) {
                assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
            } else {
                assertTrue("$version", at<Step.Overview>().card.isRed)
                assertEquals(0, card.importsSent.size)
            }
            assertNothingLeft()
        }
    }

    /** The last safety net: the page says "Verified", but nothing proved it in this app, and nobody said "yes". */
    @Test
    fun theLastTapAsksWhenThereIsNeither() {
        for (version in WITH_CERTIFICATE) for (answer in listOf(true, false)) {
            val card = empty(version, TestCertificates::trusted)
            open(card)
            while (flow.step !is Step.Overview) flow.back()
            val shown = at<Step.Overview>()
            flow = CardFlow(testReader(), start = shown)
            card.answerWith = { if (it == "CHALLENGE") 0x6F00 else null }
            flow.open(CardAction.IMPORT_SEED)
            typeWords()
            sendPin(card)
            val question = at<Step.AskMaker>()
            assertEquals("$version", MakerQuestion.NOT_CHECKED, question.question)
            assertTrue(question.task is PinTask.ImportSeed)
            assertEquals(0, card.importsSent.size)
            if (answer) {
                flow.knowMaker()
                sendPin(card)
                assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
            } else {
                flow.back()
                assertTrue(at<Step.Overview>().card.canCheckAgain)
                assertFalse(card.hasSeed)
            }
            assertNothingLeft()
        }
    }

    /** It moved away in the last tap: the same "yes" still counts, and nothing is asked twice. */
    @Test
    fun aSilentCardThatMovedAwayIsNotAskedTwice() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version, TestCertificates::none)
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            open(card)
            flow.knowMaker()
            typeWords()
            card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "CERTIFICATE" } }
            sendPin(card)
            card.faultAt = { _, _ -> null }
            assertFalse("$version ${flow.step}", flow.step is Step.AskMaker)
            assertEquals(0, card.importsSent.size)
            if (flow.step is Step.CheckAgain) tap(card)
            if (flow.step is Step.PinTap) tap(card) else sendPin(card)
            assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        }
    }

    /** The yes was for another card. */
    @Test
    fun aCardChangedInTheMiddleGetsNothing() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version)
            val other = empty(version)
            open(card)
            flow.knowMaker()
            typeWords()
            sendPin(other)
            assertEquals("$version", CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
            assertEquals(0, other.importsSent.size + other.pinsSent.size)
            // The right card still works, without a new question.
            tap(card)
            assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        }
    }

    @Test
    fun leavingForgetsTheAnswer() {
        for (go in listOf<() -> Unit>({ flow.leave() }, { flow.onHidden() })) {
            val card = empty(V16)
            open(card)
            flow.knowMaker()
            typeWords()
            go()
            assertNothingLeft()
            at<Step.FirstTap>()
            open(card)
            at<Step.AskMaker>()
        }
    }

    /** Lost in the last tap, before the seed was sent: the answer and the words are still there. */
    @Test
    fun aLostCardIsNotAskedTwice() {
        for (version in WITH_CERTIFICATE) {
            val card = empty(version)
            open(card)
            flow.knowMaker()
            typeWords()
            card.faultAt = { _, command -> Fault.LOST_BEFORE.takeIf { command == "CERTIFICATE" } }
            sendPin(card)
            card.faultAt = { _, _ -> null }
            assertEquals(0, card.importsSent.size)
            assertFalse("$version ${flow.step}", flow.step is Step.AskMaker)
            if (flow.step is Step.CheckAgain) tap(card)
            if (flow.step is Step.PinTap) tap(card) else sendPin(card)
            assertEquals("$version", ImportOutcome.DONE, at<Step.ImportResult>().outcome)
        }
    }
}
