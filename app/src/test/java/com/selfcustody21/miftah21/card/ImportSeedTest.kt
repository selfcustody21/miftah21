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
    private val reader = testReader()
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

    private fun FakeCard.import(identity: CardIdentity = identity(), pin: String = "1234"): PinResult {
        val before = importsSent.size
        val pinCopy = pin.toByteArray()
        val seedCopy = seed.copyOf()
        val result = reader.importSeed(newTap(), identity, pinCopy, seedCopy, fingerprint)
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
            val start = listOf("SELECT", "STATUS", "CHANNEL", "PIN") + certificate + listOf("STATUS", "IMPORT", "STATUS", "KEY")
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
            assertNothingSent("$version", fake) { assertEquals(PinResult.FalseCertificate, it.import()) }
            // Normal for self-made cards and small makers.
            for (certificate in listOf(TestCertificates::none, TestCertificates::fromStranger)) {
                val card = FakeCard(version, hasSeed = false, certificate = certificate)
                assertTrue(card.import() is PinResult.Imported)
            }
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
