// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.SeedPhrase
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Import seed, from the card commands to the final answer. */
class ImportSeedTest {
    /** Each tap gets a new one, so no test depends on what an earlier card showed. See CheckedCardsTest. */
    private val reader get() = testReader()
    private val seed = ByteArray(64) { (it * 3).toByte() }
    private val hexSeed = seed.joinToString("") { "%02x".format(it) }
    private val fingerprint = SeedPhrase.fingerprint(seed)

    private val kinds: Map<String, () -> FakeCard> = mapOf(
        "0.12-0.4" to { FakeCard(V12, hasSeed = false, changesIdentity = true) },
        "early 0.12-0.5" to { FakeCard(V12_5, hasSeed = false, changesIdentity = true) },
        "0.12-0.5" to { FakeCard(V12_5, hasSeed = false) },
        "0.15" to { FakeCard(V15, hasSeed = false) },
        "0.16" to { FakeCard(V16, hasSeed = false) },
    )

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity

    /** Most cards here come from a known maker. The oldest have no certificate, so the user was asked before. */
    private fun FakeCard.import(
        identity: CardIdentity = identity(), pin: String = "1234", agreedTo: MakerQuestion? = MakerQuestion.NO_CERTIFICATE,
    ): PinResult {
        val before = importsSent.size
        val pinCopy = pin.toByteArray()
        val seedCopy = seed.copyOf()
        val result = reader.importSeed(newTap(), identity, pinCopy, seedCopy, fingerprint, agreedTo = agreedTo)
        assertTrue("Sent more than once", importsSent.size - before <= 1)
        assertFalse("Sent unencrypted", "unencrypted" in importsSent + pinsSent)
        assertTrue("Not wiped", (pinCopy + seedCopy).all { it == 0.toByte() })
        return result
    }

    @Test
    fun everyVersion() {
        for ((kind, make) in kinds) {
            val card = make()
            val old = card.identity()
            val result = card.import() as PinResult.Imported
            assertEquals(kind, listOf(hexSeed), card.importsSent)
            assertEquals(kind, fingerprint, result.overview.visibleFingerprint)
            assertTrue(kind, result.overview.isUnlocked && result.overview.hasSeed)
            assertEquals(kind, card.version != V12 && kind != "early 0.12-0.5", result.identity!!.isSameCardAs(old))
            // The next tap works with the identity that was given back.
            assertTrue(kind, reader.enterPin(card.newTap(), result.identity, "1234".toByteArray()) is PinResult.Accepted)
        }
    }

    /** The order is what keeps the seed from going to the wrong card. */
    @Test
    fun theSeedIsSentOnlyAfterEveryCheck() {
        for ((kind, make) in kinds) {
            val card = make()
            card.import()
            val sent = card.sent.filterIndexed { index, name -> index == 0 || card.sent[index - 1] != name }
            val certificate = listOfNotNull("CERTIFICATE", "CHALLENGE".takeIf { card.version in FakeCard.WITH_CERTIFICATE })
            // From v0.16 the certificate can be read before the PIN is sent.
            val checks = if (card.version == V16) certificate + "PIN" else listOf("PIN") + certificate
            val start = listOf("SELECT", "STATUS", "CHANNEL") + checks + listOf("STATUS", "IMPORT", "STATUS", "KEY")
            assertEquals(kind, start, sent.take(start.size))
        }
    }

    @Test
    fun stopsBeforeTheSeedIsSent() {
        for ((kind, make) in kinds) {
            assertNothingSent(kind, make()) { assertEquals(PinResult.Wrong(4), it.import(pin = "9999")) }
            assertNothingSent(kind, make()) { assertEquals(PinResult.Invalid, it.import(pin = "123")) }
            assertNothingSent(kind, make()) { card ->
                val identity = card.identity()
                card.importSeed(ByteArray(32) { 7 })
                val result = card.import(if (kind.contains("0.12-0.4") || kind.contains("early")) card.identity() else identity)
                assertTrue("$kind $result", result is PinResult.AlreadySeeded)
            }
            assertNothingSent(kind, make()) { card ->
                val other = FakeCard(card.version, name = "card B").identity()
                assertEquals(PinResult.Failed(CardError.DIFFERENT_CARD), card.import(other))
            }
            assertNothingSent(kind, make()) { card ->
                val identity = card.identity()
                card.saysNoSecureChannel = true
                assertEquals(PinResult.Failed(CardError.NOT_ENCRYPTED), card.import(identity))
            }
        }
    }

    /** The first check may have been stopped, or the card behaves in another way now. So it is asked again in this tap. */
    @Test
    fun aCardWithAFalseCertificateGetsNoSeed() {
        for (version in FakeCard.WITH_CERTIFICATE) {
            val fake = FakeCard(version, hasSeed = false, certificate = TestCertificates::ofAnotherCard)
            assertNothingSent("$version", fake) { assertEquals(PinResult.FalseCertificate(5), it.import()) }
            // Normal for self-made cards and small makers.
            val open = mapOf(CertificateCheck.None to TestCertificates::none, CertificateCheck.UnknownMaker to TestCertificates::fromStranger)
            for ((result, certificate) in open) {
                val card = FakeCard(version, hasSeed = false, certificate = certificate)
                assertTrue(card.import(agreedTo = result.question) is PinResult.Imported)
                // Not asked, or asked about something else.
                for (other in listOf(null) + (MakerQuestion.entries - result.question)) {
                    val again = FakeCard(version, hasSeed = false, certificate = certificate)
                    assertNothingSent("$version", again) { assertEquals(PinResult.AskMaker(result, 5), it.import(agreedTo = other)) }
                }
            }
        }
    }

    /** It answers nothing about its maker, or it shows a certificate and never proves that it is its own. */
    @Test
    fun aCardThatNeverAnswersGetsNoSeedWithoutAYes() {
        for (version in FakeCard.WITH_CERTIFICATE) for (silent in listOf("CERTIFICATE", "CHALLENGE")) {
            fun card() = FakeCard(version, hasSeed = false, name = "silent $silent").also { card -> card.answerWith = { if (it == silent) 0x6F00 else null } }
            for (other in listOf(null, MakerQuestion.NO_CERTIFICATE, MakerQuestion.UNKNOWN_MAKER)) {
                assertNothingSent("$version $silent $other", card()) { assertEquals(PinResult.AskMaker(null, 5), it.import(agreedTo = other)) }
            }
            assertTrue("$version $silent", card().import(agreedTo = MakerQuestion.NOT_CHECKED) is PinResult.Imported)
        }
    }

    /** What the same card proved before still counts, but another card gets nothing from it. */
    @Test
    fun verifiedBeforeIsEnough() {
        for (version in FakeCard.WITH_CERTIFICATE) {
            val reader = testReader()
            val card = FakeCard(version, hasSeed = false, name = "known")
            val other = FakeCard(version, hasSeed = false, name = "other")
            fun FakeCard.import(): PinResult {
                val identity = (reader.read(newTap()) as ReadResult.Card).identity
                return reader.importSeed(newTap(), identity, "1234".toByteArray(), seed.copyOf(), fingerprint)
            }
            val identity = (reader.read(card.newTap()) as ReadResult.Card).identity
            assertTrue(reader.enterPin(card.newTap(), identity, "1234".toByteArray()) is PinResult.Accepted)
            for (one in listOf(card, other)) one.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            assertEquals("$version", PinResult.AskMaker(null, 5), other.import())
            assertEquals(0, other.importsSent.size)
            assertTrue("$version", card.import() is PinResult.Imported)
        }
    }

    /** Lost during the check is not "never answered": the user only taps again. */
    @Test
    fun aCardThatMovedAwayIsNotAsked() {
        for (version in FakeCard.WITH_CERTIFICATE) for (command in listOf("CERTIFICATE", "CHALLENGE")) for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER)) {
            val card = FakeCard(version, hasSeed = false, name = "moved $command $fault")
            val identity = card.identity()
            card.faultAt = { _, name -> fault.takeIf { name == command } }
            val fresh = testReader().importSeed(card.newTap(), identity, "1234".toByteArray(), seed.copyOf(), fingerprint)
            assertFalse("$version $command $fresh", fresh is PinResult.AskMaker || fresh is PinResult.Imported)
            assertEquals(0, card.importsSent.size)
        }
    }

    private fun assertNothingSent(kind: String, card: FakeCard, tap: (FakeCard) -> Unit) {
        tap(card)
        assertEquals(kind, 0, card.importsSent.size)
    }

    @Test
    fun anotherFingerprintIsNeverASuccess() {
        for ((kind, make) in kinds) {
            val card = make().apply { damagesSeed = true }
            val result = card.import() as PinResult.WrongSeed
            assertFalse(kind, result.overview.visibleFingerprint == fingerprint)
            // It can be removed right away.
            val removed = reader.removeSeed(
                card.newTap(), result.identity!!, "1234".toByteArray(), result.overview.visibleFingerprint!!,
            )
            assertTrue(kind, removed is PinResult.Removed)
        }
    }

    /** A refusal is judged by the card's status. */
    @Test
    fun refused() {
        for ((kind, make) in kinds) for (answer in listOf(0x9C17, 0x6700, 0x9C06, 0x9C21, 0x6F00)) {
            val card = make().apply { answerWith = { if (it == "IMPORT") answer else null } }
            val result = card.import()
            assertTrue("$kind $result", result is PinResult.NotImported || result == PinResult.MayBeImported)
        }
    }

    @Test
    fun everyFaultAtEveryStage() {
        for ((kind, make) in kinds) {
            val healthy = make()
            healthy.import()
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                val card = make()
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.import(identity)
                val where = "$kind $fault at $stage $command -> $result"
                when (result) {
                    is PinResult.Imported -> assertTrue(where, card.hasSeed)
                    is PinResult.NotImported -> assertFalse(where, card.hasSeed)
                    PinResult.MayBeImported -> assertEquals(where, 1, card.importsSent.size)
                    is PinResult.WrongSeed, is PinResult.AlreadySeeded -> throw AssertionError(where)
                    else -> assertEquals(where, 0, card.importsSent.size)
                }
            }
        }
    }

    @Test
    fun readingAfterALostImport() {
        for ((kind, make) in kinds) {
            val card = make()
            val identity = card.identity()
            card.faultAt = { _, command -> Fault.LOST_AFTER.takeIf { command == "IMPORT" } }
            assertEquals(kind, PinResult.MayBeImported, card.import(identity))
            card.faultAt = { _, _ -> null }
            val check = reader.readAfterImport(card.newTap(), identity, card.version) as ImportCheck.Read
            assertTrue(kind, check.overview.hasSeed)
            assertEquals(kind, kind != "0.12-0.4" && kind != "early 0.12-0.5", check.isSameCard)
            assertEquals(kind, 1, card.importsSent.size)
            // Newer cards keep their identity, so another card is refused.
            val other = reader.readAfterImport(FakeCard(card.version, name = "card B"), identity, card.version)
            if (card.version.mayChangeIdentity) assertFalse(kind, (other as ImportCheck.Read).isSameCard)
            else assertEquals(kind, ImportCheck.Failed(CardError.DIFFERENT_CARD), other)
        }
    }

    @Test
    fun aFixedNfcNumberProvesTheSameCard() {
        val card = FakeCard(V12, hasSeed = false, changesIdentity = true, fixedNfcNumber = "04a1")
        val identity = card.identity()
        card.importSeed(seed)
        assertTrue((reader.readAfterImport(card.newTap(), identity, V12) as ImportCheck.Read).isSameCard)
    }
}
