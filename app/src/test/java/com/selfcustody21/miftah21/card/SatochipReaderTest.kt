// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import com.selfcustody21.miftah21.card.FakeCard.Companion.WITH_CERTIFICATE
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.satochip.client.SatochipCommandSet
import org.satochip.io.APDUCommand
import org.satochip.io.APDUResponse
import org.satochip.io.CardChannel

class SatochipReaderTest {
    /** Each tap gets a new one, so no test depends on what an earlier card showed. See CheckedCardsTest. */
    private val reader get() = testReader()

    private fun FakeCard.firstTap() = reader.read(newTap()) as ReadResult.Card
    private fun FakeCard.identity() = firstTap().identity

    /** One PIN entry on the second tap. Also checks the rules that hold for every entry. */
    private fun FakeCard.enterPin(
        pin: String = "1234",
        identity: CardIdentity = identity(),
        confirmed: Boolean = false,
    ): PinResult {
        val before = pinsSent.size
        val checksBefore = pinChecks
        val bytes = pin.toByteArray()
        val result = reader.enterPin(newTap(), identity, bytes, confirmed)
        assertTrue("PIN sent more than once: $sent", pinsSent.size - before <= 1)
        assertTrue("PIN checked more than once", pinChecks - checksBefore <= 1)
        assertFalse("PIN sent unencrypted", "unencrypted" in pinsSent)
        assertTrue("PIN not wiped", bytes.all { it == 0.toByte() })
        return result
    }

    // ---- Good cards, on each version ----

    @Test
    fun firstTapShowsOnlyWhatNeedsNoPin() {
        for (version in VERSIONS) {
            val card = FakeCard(version, pinTries = 4, pukTries = 3)
            val overview = card.firstTap().overview
            assertEquals(version, overview.version)
            assertEquals(CardState.PIN_NEEDED, overview.state)
            assertEquals(4, overview.pinTriesLeft)
            assertEquals(3, overview.pukTriesLeft)
            assertEquals(CardTitle.Hidden, overview.title)
            assertNull(overview.visibleFingerprint)
            val expected = if (version == V16) Authenticity.VERIFIED else Authenticity.NEEDS_PIN
            assertEquals("$version", expected, overview.authenticity)
            // Old cards are not even asked for what needs the PIN.
            if (version != V16) assertEquals(listOf("SELECT", "STATUS", "STATUS", "CHANNEL"), card.sent)
            assertEquals(0, card.pinsSent.size)
        }
    }

    @Test
    fun rightPinShowsNameFingerprintAndAuthenticity() {
        for (version in VERSIONS) {
            val card = FakeCard(version, pinTries = 3)
            val overview = (card.enterPin() as PinResult.Accepted).overview
            assertEquals(CardState.READY, overview.state)
            assertEquals(CardTitle.Named("Sample card"), overview.title)
            // The fingerprint published in BIP32 test vector 1.
            assertEquals("3442193E", overview.visibleFingerprint)
            val expected = if (version == V12) Authenticity.NO_CERTIFICATE else Authenticity.VERIFIED
            assertEquals("$version", expected, overview.authenticity)
            assertEquals("the right PIN resets the counter", 5, overview.pinTriesLeft)
            assertEquals(listOf("1234"), card.pinsSent)
        }
    }

    @Test
    fun cardWithoutSeed() {
        for (version in VERSIONS) {
            val card = FakeCard(version, hasSeed = false)
            assertEquals(CardState.PIN_NEEDED, card.firstTap().overview.state)
            val overview = (card.enterPin() as PinResult.Accepted).overview
            assertEquals(CardTitle.Named("Sample card"), overview.title)
            assertNull(overview.visibleFingerprint)
            assertFalse("KEY" in card.sent)
        }
    }

    @Test
    fun newCard() {
        for (version in VERSIONS) {
            val card = FakeCard(version, isSetUp = false, hasSeed = false)
            val tap = card.firstTap()
            assertEquals(CardState.NEW, tap.overview.state)
            assertEquals(Authenticity.NOT_CHECKED, tap.overview.authenticity)
            assertEquals(PinResult.Failed(CardError.BAD_REPLY), card.enterPin(identity = tap.identity))
            assertEquals(0, card.pinsSent.size)
        }
    }

    @Test
    fun lockedCard() {
        for (version in VERSIONS) {
            val card = FakeCard(version, pinTries = 0, pukTries = 4)
            val overview = card.firstTap().overview
            assertEquals(CardState.PIN_LOCKED, overview.state)
            assertEquals(4, overview.pukTriesLeft)
            val expected = if (version == V16) Authenticity.VERIFIED else Authenticity.NOT_CHECKED
            assertEquals(expected, overview.authenticity)
            assertEquals(PinResult.Locked, card.enterPin(confirmed = true))
            assertEquals(0, card.pinsSent.size)
        }
    }

    @Test
    fun cardsOlderThanV12NeverGetThePin() {
        val card = FakeCard(AppletVersion(0, 11, 0, 5))
        assertEquals(Authenticity.NOT_CHECKED, card.firstTap().overview.authenticity)
        assertEquals(PinResult.Failed(CardError.TOO_OLD), card.enterPin())
        assertEquals(0, card.pinsSent.size)
    }

    // ---- Wrong PIN ----

    @Test
    fun wrongPinUsesOneTryAndIsNeverRepeated() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            assertEquals(PinResult.Wrong(4), card.enterPin("9999"))
            assertEquals(PinResult.Wrong(3), card.enterPin("9999"))
            assertEquals(3, card.pinTries)
            assertEquals(2, card.pinsSent.size)
            assertFalse("nothing that needs the PIN is asked after a wrong one", "LABEL" in card.sent)
            assertTrue(card.enterPin() is PinResult.Accepted)
        }
    }

    @Test
    fun lastTryNeedsConfirmation() {
        for (version in VERSIONS) {
            val card = FakeCard(version, pinTries = 1)
            assertEquals(PinResult.ConfirmLastTry, card.enterPin("9999"))
            assertEquals(0, card.pinsSent.size)
            assertEquals(1, card.pinTries)
            assertEquals(PinResult.Wrong(0), card.enterPin("9999", confirmed = true))
            assertEquals(CardState.PIN_LOCKED, card.firstTap().overview.state)
        }
        assertTrue(FakeCard(V16, pinTries = 1).enterPin(confirmed = true) is PinResult.Accepted)
    }

    @Test
    fun invalidPinIsNeverSent() {
        val card = FakeCard(V16)
        val identity = card.identity()
        for (pin in listOf("", "123", "12345678901234567", "12\n4", "12é4", "١٢٣٤", "\u0000\u0000\u0000\u0000")) {
            assertEquals(PinResult.Invalid, card.enterPin(pin, identity))
            assertEquals("the card is not contacted at all", 0, card.sent.size)
        }
        for (pin in listOf("1234", "1234567890123456", "a B~!")) assertTrue(PinRules.isValid(pin.toByteArray()))
    }

    @Test
    fun oneEntryCannotBeUsedTwice() {
        val card = FakeCard(V16)
        val identity = card.identity()
        val pin = "9999".toByteArray()
        assertEquals(PinResult.Wrong(4), reader.enterPin(card.newTap(), identity, pin))
        assertEquals(PinResult.Invalid, reader.enterPin(card.newTap(), identity, pin))
        assertEquals(4, card.pinTries)
    }

    // ---- The library repeats commands by itself ----

    /** Shows the danger is real: the library alone, without our guard, against the same card. */
    @Test
    fun theLibraryAloneWouldRepeatThePinForever() {
        val card = FakeCard(V16)
        card.answerWith = { if (it == "PIN") 0x9C21 else null }
        val library = SatochipCommandSet(object : CardChannel {
            override fun send(cmd: APDUCommand) = APDUResponse(card.transceive(cmd.serialize()))
            override fun isConnected() = true
        })
        library.cardSelect("satochip")
        library.cardTransmit(APDUCommand(0xB0, 0x42, 0, 0, "1234".toByteArray()))
        // Only the fake card's own limit of 500 commands stopped it.
        assertEquals(500, card.sent.size)
        assertTrue("${card.pinsSent.size}", card.pinsSent.size > 200)
    }

    @Test
    fun lostSecureChannelNeverLoopsAndNeverRepeatsThePin() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            val identity = card.identity()
            card.answerWith = { if (it == "PIN") 0x9C21 else null }
            assertEquals(PinResult.MayHaveUsedATry, card.enterPin(identity = identity))
            assertEquals(1, card.pinsSent.size)
            assertEquals("nothing is sent after it", "PIN", card.sent.last())
            assertEquals(1, card.sent.count { it == "CHANNEL" })
        }
    }

    @Test
    fun anyStatusWordForeverStillEnds() {
        // 9C21: channel lost. 9C06: PIN needed. 9C01: card memory full. All make the library repeat.
        for (version in VERSIONS) for (sw in listOf(0x9C21, 0x9C06, 0x9C01, 0x9C20, 0x9C22, 0x9C23, 0x6F00)) {
            for (command in listOf("STATUS", "CHANNEL", "PIN", "LABEL", "KEY", "CERTIFICATE", "CHALLENGE")) {
                val card = FakeCard(version)
                val identity = card.identity()
                card.answerWith = { if (it == command) sw else null }
                val result = card.enterPin(identity = identity)
                val where = "$version $command %04X".format(sw)
                assertTrue("$where: ${card.sent}", card.sent.size < 30)
                assertTrue(where, card.sent.count { it == "CHANNEL" } <= 1)
                if (command == "CHALLENGE" && version == V12) {
                    // Never asked, because this card has no certificate.
                    assertEquals(where, Authenticity.NO_CERTIFICATE, (result as PinResult.Accepted).overview.authenticity)
                } else if (command == "CERTIFICATE" || command == "CHALLENGE") {
                    // Everything else is fine, so show it, but never guess about authenticity.
                    if (sw == 0x9C21) {
                        assertEquals(where, PinResult.NotRead(CardError.CARD_LOST), result)
                    } else {
                        val overview = (result as PinResult.Accepted).overview
                        assertEquals(where, Authenticity.NOT_CHECKED, overview.authenticity)
                    }
                } else {
                    assertFalse(where, result is PinResult.Accepted)
                }
                card.answerWith = { if (it == command) sw else null }
                reader.read(card.newTap())
                assertTrue(where, card.sent.size < 30)
            }
        }
    }

    @Test
    fun memoryFullIsRetriedOnlyOnce() {
        val card = FakeCard(V12)
        val identity = card.identity()
        card.answerWith = { if (it == "KEY") 0x9C01 else null }
        assertEquals(PinResult.NotRead(CardError.BAD_REPLY), card.enterPin(identity = identity))
        assertEquals(3, card.sent.count { it == "KEY" })

        var full = true
        card.answerWith = { if (it == "KEY" && full) 0x9C01.also { full = false } else null }
        assertTrue(card.enterPin(identity = identity) is PinResult.Accepted)
    }

    @Test
    fun cardAskingForThePinAgainStops() {
        for (version in VERSIONS) for (command in listOf("PIN", "LABEL", "KEY")) {
            val card = FakeCard(version)
            val identity = card.identity()
            card.answerWith = { if (it == command) 0x9C06 else null }
            assertEquals(PinResult.Failed(CardError.PIN_NEEDED), card.enterPin(identity = identity))
            assertEquals(1, card.pinsSent.size)
            assertEquals(command, card.sent.last())
        }
    }

    @Test
    fun okWithoutCheckingThePinIsNotSuccess() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            val identity = card.identity()
            card.faultAt = { _, command -> if (command == "PIN") Fault.BARE_OK else null }
            assertEquals(PinResult.Failed(CardError.PIN_NEEDED), card.enterPin(identity = identity))
        }
    }

    @Test
    fun pinIsNeverSentUnencrypted() {
        val card = FakeCard(V16)
        val identity = card.identity()
        card.saysNoSecureChannel = true
        assertEquals(ReadResult.Failed(CardError.NOT_ENCRYPTED), reader.read(card.newTap()))
        assertEquals(PinResult.Failed(CardError.NOT_ENCRYPTED), card.enterPin(identity = identity))
        assertEquals(0, card.pinsSent.size)
    }

    // ---- Card lost or damaged replies, at every single stage ----

    @Test
    fun everyFaultAtEveryStageOfTheFirstTap() {
        for (version in VERSIONS) {
            val card = FakeCard(version)
            card.firstTap()
            val stages = card.sent.size
            for (fault in Fault.entries) for (stage in 0 until stages) {
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = reader.read(card.newTap())
                val where = "$version $fault at $stage ${card.sent.getOrNull(stage)}"
                assertTrue(where, card.sent.size <= stages)
                when {
                    fault == Fault.LOST_BEFORE || fault == Fault.LOST_AFTER ->
                        assertEquals(where, ReadResult.Failed(CardError.CARD_LOST), result)
                    result is ReadResult.Card -> assertNotWronglyJudged(where, card, stage, result.overview)
                }
                // The next tap works again.
                card.faultAt = { _, _ -> null }
                assertTrue(where, reader.read(card.newTap()) is ReadResult.Card)
            }
        }
    }

    @Test
    fun everyFaultAtEveryStageOfThePinTap() {
        for (version in VERSIONS) for (pin in listOf("1234", "9999")) {
            val healthy = FakeCard(version)
            healthy.enterPin(pin)
            val stages = healthy.sent.toList()
            for (fault in Fault.entries) for ((stage, command) in stages.withIndex()) {
                val card = FakeCard(version)
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.enterPin(pin, identity)
                val where = "$version $pin $fault at $stage $command -> $result"
                val lost = fault == Fault.LOST_BEFORE || fault == Fault.LOST_AFTER
                val pinStage = stages.indexOf("PIN")
                assertTrue(where, card.pinTries >= 4)
                when {
                    stage < pinStage && result is PinResult.Accepted ->
                        // A damaged reply that the app does not use, such as the text after SELECT.
                        assertFalse(where, lost)
                    stage < pinStage && (lost || result is PinResult.Failed) -> {
                        assertTrue(where, result is PinResult.Failed)
                        assertEquals(where, 0, card.pinsSent.size)
                    }
                    stage == pinStage && lost -> assertEquals(where, PinResult.MayHaveUsedATry, result)
                    stage == pinStage -> assertFalse(where, result is PinResult.Accepted)
                    pin == "9999" -> assertEquals(where, PinResult.Wrong(4), result)
                    lost -> assertEquals(where, PinResult.NotRead(CardError.CARD_LOST), result)
                    result is PinResult.Accepted -> assertNotWronglyJudged(where, card, stage, result.overview)
                }
                if (pin == "9999") assertFalse(where, result is PinResult.Accepted)
            }
        }
    }

    /** If the card is shown although one reply was damaged, all of it must still be true. */
    private fun assertNotWronglyJudged(where: String, card: FakeCard, stage: Int, overview: CardOverview) {
        assertEquals(where, card.version, overview.version)
        val truth = if (card.version == V12) CertificateCheck.None else CertificateCheck.Verified("Satochip")
        assertTrue(where, overview.certificate in listOf(null, truth))
        if (card.sent[stage] in listOf("CERTIFICATE", "CHALLENGE")) assertNull(where, overview.certificate)
        if (overview.pinEntered) {
            assertEquals(where, "Sample card", overview.label)
            assertEquals(where, FakeCard.FINGERPRINT, overview.masterFingerprint)
        }
    }

    @Test
    fun afterALostPinTheNextTapShowsTheTriesLeft() {
        for (version in VERSIONS) {
            for ((fault, triesLeft) in listOf(Fault.LOST_BEFORE to 5, Fault.LOST_AFTER to 4)) {
                val card = FakeCard(version)
                val identity = card.identity()
                card.faultAt = { _, command -> fault.takeIf { command == "PIN" } }
                assertEquals(PinResult.MayHaveUsedATry, card.enterPin("9999", identity))
                val next = reader.read(card.newTap(), identity) as ReadResult.Card
                assertEquals(triesLeft, next.overview.pinTriesLeft)
                assertEquals("not sent again", 1, card.pinsSent.size)
            }
        }
    }

    // ---- Other cards ----

    @Test
    fun differentCardOnTheSecondTapIsRefused() {
        for (first in VERSIONS) for (second in VERSIONS) repeat(5) {
            val identity = FakeCard(first, name = "card A").identity()
            val other = FakeCard(second, name = "card B $it")
            assertEquals(PinResult.Failed(CardError.DIFFERENT_CARD), other.enterPin(identity = identity))
            assertEquals(0, other.pinsSent.size)
            assertEquals(ReadResult.Failed(CardError.DIFFERENT_CARD), reader.read(other.newTap(), identity))
        }
    }

    @Test
    fun sameCardIsRecognizedEveryTime() {
        for (version in VERSIONS) repeat(20) {
            val card = FakeCard(version, name = "card $it")
            val identity = card.identity()
            repeat(3) { assertTrue(reader.read(card.newTap(), identity) is ReadResult.Card) }
        }
    }

    @Test
    fun otherCardsAreRefused() {
        val other = FakeCard(V16, isSatochip = false)
        assertEquals(ReadResult.Failed(CardError.NOT_SATOCHIP), reader.read(other.newTap()))
        assertEquals("only Satochip is looked for", listOf("SELECT"), other.sent)

        // A card that says yes to any name, but does not know Satochip commands.
        for (sw in listOf(0x6D00, 0x6E00)) {
            val polite = FakeCard(V16).apply { answerWith = { if (it == "STATUS") sw else null } }
            assertEquals(ReadResult.Failed(CardError.NOT_SATOCHIP), reader.read(polite.newTap()))
        }
        for (sw in listOf(0x9C48, 0x9C49, 0x6999)) {
            val closed = FakeCard(V16).apply { selectAnswer = sw }
            assertEquals(ReadResult.Failed(CardError.NFC_OFF_ON_CARD), reader.read(closed.newTap()))
        }
    }

    // ---- Authenticity and names ----

    private fun certificateOf(card: FakeCard): CertificateCheck? {
        val first = card.firstTap().overview
        val overview = (card.enterPin() as PinResult.Accepted).overview
        // From v0.16 the first tap already tells it. Before, it needs the PIN.
        if (card.version == V16) assertEquals(overview.certificate, first.certificate) else assertNull(first.certificate)
        return overview.certificate
    }

    @Test
    fun aKnownMakerIsNamed() {
        for (version in WITH_CERTIFICATE) assertEquals(CertificateCheck.Verified("Satochip"), certificateOf(FakeCard(version)))
    }

    /** A second maker is only a second entry in the list. Without the entry, its cards are from an unknown maker. */
    @Test
    fun aSecondMakerNeedsOnlyAnEntry() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, certificate = TestCertificates::fromSelfCustody21)
            assertEquals("$version", CertificateCheck.Verified("SelfCustody21"), certificateOf(card))
            val identity = card.identity()
            for ((makers, expected) in listOf(listOf(TestMakers.satochip) to CertificateCheck.UnknownMaker, KnownMakers.all to CertificateCheck.UnknownMaker)) {
                val result = SatochipReader(makers).enterPin(card.newTap(), identity, "1234".toByteArray())
                assertEquals("$version", expected, (result as PinResult.Accepted).overview.certificate)
            }
            val fake = FakeCard(version, certificate = { TestCertificates.falseClaim(it, "Test SelfCustody21 cards") })
            assertEquals("$version", CertificateCheck.Mismatch, certificateOf(fake))
        }
    }

    /** Up to 0.12-0.4 the card does not know the command. Later cards answer that the size is zero. */
    @Test
    fun aCardWithoutACertificateSaysSo() {
        for (version in VERSIONS) {
            val card = FakeCard(version, certificate = TestCertificates::none)
            assertEquals("$version", CertificateCheck.None, certificateOf(card))
            assertEquals("$version", 1, card.sent.count { it == "CERTIFICATE" })
            assertFalse("$version", "CHALLENGE" in card.sent)
        }
    }

    /** Also when it writes a well-known name in its certificate. The name does not even leave the check. */
    @Test
    fun anUnknownMakerIsNotAFake() {
        for (version in WITH_CERTIFICATE) for (certificate in listOf(TestCertificates::fromStranger, TestCertificates::boasting)) {
            assertEquals("$version", CertificateCheck.UnknownMaker, certificateOf(FakeCard(version, certificate = certificate)))
        }
    }

    @Test
    fun aFalseSignatureOfAKnownMakerIsAFake() {
        for (version in WITH_CERTIFICATE) for (claims in listOf("Test sub CA", "TEST  SUB ca", "Test sub CA,O=Other")) {
            val card = FakeCard(version, certificate = { TestCertificates.falseClaim(it, claims) })
            assertEquals("$version $claims", CertificateCheck.Mismatch, certificateOf(card))
        }
    }

    @Test
    fun aCertificateOfAnotherCardIsAFake() {
        for (version in WITH_CERTIFICATE) {
            val strangersOtherCard = { _: ByteArray -> TestCertificates.fromStranger(FakeCard.publicKey(FakeCard.privateKey("another card"))) }
            for (certificate in listOf(TestCertificates::ofAnotherCard, strangersOtherCard)) {
                assertEquals("$version", CertificateCheck.Mismatch, certificateOf(FakeCard(version, certificate = certificate)))
            }
        }
    }

    /**
     * The fake card shows the certificate of a genuine card, and lets that card answer the question. The
     * library says "OK" to this. But the encrypted channel ends in the fake card, so it could read the PIN and the seed.
     */
    @Test
    fun aFakeCardCannotHideBehindAGenuineOne() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, certificate = TestCertificates::ofAnotherCard, asksGenuineCard = "another card")
            assertEquals("$version", CertificateCheck.Mismatch, certificateOf(card))
        }
    }

    /** It belongs to the card, but the card does not sign the question with that key. */
    @Test
    fun aWrongAnswerToTheQuestionIsAFake() {
        for (version in WITH_CERTIFICATE) {
            assertEquals("$version", CertificateCheck.Mismatch, certificateOf(FakeCard(version, asksGenuineCard = "another card")))
        }
    }

    /** One bit is different, but the card sent it like this. So nobody known signed it. */
    @Test
    fun aChangedCertificateIsNeverVerified() {
        val good = TestCertificates.trusted(FakeCard.publicKey(FakeCard.privateKey("card A")))
        for (place in good.indices) {
            val card = FakeCard(V16, certificate = { key -> TestCertificates.trusted(key).also { it[place] = (it[place].toInt() xor 1).toByte() } })
            val result = card.firstTap().overview.certificate
            assertTrue("$place $result", result == CertificateCheck.Mismatch || result == CertificateCheck.UnknownMaker)
        }
    }

    /** After an unfinished check, one more tap is enough. */
    @Test
    fun anotherTapFinishesTheCheck() {
        for (version in WITH_CERTIFICATE) for (command in listOf("CERTIFICATE", "CHALLENGE")) {
            val card = FakeCard(version)
            val identity = card.identity()
            card.answerWith = { if (it == command) 0x6F00 else null }
            val overview = (card.enterPin(identity = identity) as PinResult.Accepted).overview
            assertEquals(Authenticity.NOT_CHECKED, overview.authenticity)
            assertTrue(overview.canCheckAgain)
            card.answerWith = { null }
            val next = (card.enterPin(identity = identity) as PinResult.Accepted).overview
            assertEquals(Authenticity.VERIFIED, next.authenticity)
            assertFalse(next.canCheckAgain)
        }
    }

    /** Boxes in boxes, as deep as fits. The parser must not run out of memory for its calls. */
    @Test
    fun aHostileCertificateDoesNotStopTheApp() {
        for (box in listOf(0x30, 0x31, 0xA0)) for (depth in listOf(60, 1_400)) {
            var bytes = byteArrayOf(5, 0)
            repeat(depth) {
                val size = bytes.size
                val length = if (size < 128) byteArrayOf(size.toByte()) else byteArrayOf(-126, (size shr 8).toByte(), size.toByte())
                bytes = byteArrayOf(box.toByte()) + length + bytes
            }
            var authenticity: Authenticity? = null
            // Android gives such a thread about 1 MB. This is half of it.
            val thread = Thread(null, { authenticity = FakeCard(V16, certificate = { bytes }).firstTap().overview.authenticity }, "tap", 512 * 1024)
            thread.start()
            thread.join()
            assertEquals(Authenticity.UNKNOWN_MAKER, authenticity)
        }
    }

    @Test
    fun hugeCertificateDoesNotKeepTheAppBusy() {
        val card = FakeCard(V16, certificate = { ByteArray(65_000) })
        assertEquals(Authenticity.NOT_CHECKED, card.firstTap().overview.authenticity)
        assertTrue(card.sent.size < 60)
    }

    @Test
    fun strangeNames() {
        fun nameOf(bytes: ByteArray) = (FakeCard(V15, label = bytes).enterPin() as PinResult.Accepted).overview.title
        assertEquals(CardTitle.Unnamed, nameOf(ByteArray(0)))
        assertEquals(CardTitle.Unnamed, nameOf(" \n ".toByteArray()))
        assertEquals(CardTitle.Named("بطاقتي"), nameOf("بطاقتي".toByteArray()))
        assertEquals(CardTitle.Named("abc"), nameOf("a\u202Eb\u0000c\n".toByteArray()))
    }

    @Test
    fun fingerprintAndIdentityStayOutOfLogs() {
        assertEquals("CardIdentity", FakeCard(V16).identity().toString())
    }

    // ---- One at a time ----

    @Test
    fun secondOperationIsRefusedWhileOneRuns() {
        val reader = testReader()
        val card = FakeCard(V16)
        val identity = card.identity()
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val slow = CardTransport { command ->
            started.countDown()
            finish.await()
            card.transceive(command)
        }
        card.newTap()
        var first: ReadResult? = null
        val worker = thread { first = reader.read(slow) }
        started.await()
        val other = FakeCard(V16, name = "card A")
        assertEquals(ReadResult.Failed(CardError.BUSY), reader.read(other))
        val pin = "1234".toByteArray()
        assertEquals(PinResult.Failed(CardError.BUSY), reader.enterPin(other, identity, pin))
        assertArrayEquals(ByteArray(4), pin)
        assertEquals(0, other.sent.size)
        finish.countDown()
        worker.join()
        assertTrue(first is ReadResult.Card)
    }
}
