// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.WITH_CERTIFICATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A finished certificate check counts for exactly this card, until the app is closed. */
class CheckedCardsTest {
    private val reader = testReader()

    private fun FakeCard.look() = reader.read(newTap()) as ReadResult.Card
    private fun FakeCard.enterPin(identity: CardIdentity) =
        (reader.enterPin(newTap(), identity, "1234".toByteArray()) as PinResult.Accepted).overview

    private val FakeCard.wasChecked get() = "CERTIFICATE" in sent

    @Test
    fun aFinishedCheckIsNotRepeated() {
        val kinds = mapOf(
            CertificateCheck.Verified("Satochip") to TestCertificates::trusted, CertificateCheck.UnknownMaker to TestCertificates::fromStranger,
            CertificateCheck.None to TestCertificates::none, CertificateCheck.Mismatch to TestCertificates::ofAnotherCard,
        )
        var made = 0
        for (version in WITH_CERTIFICATE) for ((result, certificate) in kinds) {
            val card = FakeCard(version, certificate = certificate, name = "card ${made++}")
            val first = card.look()
            assertEquals("$version", version.isAtLeast(0, 16), card.wasChecked)
            assertEquals("$version", result, card.enterPin(first.identity).certificate)
            // From here on, every tap knows it.
            assertEquals("$version $result", result, card.enterPin(first.identity).certificate)
            assertFalse("$version $result", card.wasChecked)
            card.look()
            assertFalse("$version $result", card.wasChecked)
        }
    }

    /** Before v0.16, the first tap cannot show the maker before the PIN, also when it is known. Only red is never hidden. */
    @Test
    fun onlyRedIsShownBeforeThePinOfAnOldCard() {
        for (version in listOf(V12_5, V15)) {
            val good = FakeCard(version, name = "good $version")
            good.enterPin(good.look().identity)
            assertEquals(Authenticity.NEEDS_PIN, good.look().overview.authenticity)
            val red = FakeCard(version, certificate = TestCertificates::ofAnotherCard, name = "red $version")
            red.enterPin(red.look().identity)
            assertTrue(red.look().overview.isRed)
        }
    }

    @Test
    fun aCheckThatWasNotFinishedIsRepeated() {
        for (version in WITH_CERTIFICATE) for (command in listOf("CERTIFICATE", "CHALLENGE")) {
            val card = FakeCard(version, name = "$version $command")
            card.answerWith = { if (it == command) 0x6F00 else null }
            val identity = card.look().identity
            assertNull(card.enterPin(identity).certificate)
            card.answerWith = { null }
            assertEquals(CertificateCheck.Verified("Satochip"), card.enterPin(identity).certificate)
            assertTrue(card.wasChecked)
            card.enterPin(identity)
            assertFalse(card.wasChecked)
        }
    }

    @Test
    fun anotherCardIsCheckedAgain() {
        for (version in WITH_CERTIFICATE) {
            val good = FakeCard(version, name = "good $version")
            good.enterPin(good.look().identity)
            val red = FakeCard(version, name = "red $version", certificate = TestCertificates::ofAnotherCard)
            assertTrue("$version", red.enterPin(red.look().identity).isRed)
            // And the other way: the good one does not get the result of the red one.
            assertEquals("$version", CertificateCheck.Verified("Satochip"), good.enterPin(good.look().identity).certificate)
        }
    }

    /** A card that gets a new key from a reset is a new card for this, and is checked again. */
    @Test
    fun aNewKeyIsCheckedAgain() {
        val card = FakeCard(V12_5, changesIdentity = true)
        card.enterPin(card.look().identity)
        val removed = reader.removeSeed(card.newTap(), card.look().identity, "1234".toByteArray(), FakeCard.FINGERPRINT)
        assertTrue("$removed", (removed as PinResult.Removed).identityChanged)
        card.enterPin(card.look().identity)
        assertTrue(card.wasChecked)
    }

    /** A reset does not remove the certificate. Before set up, no version answers the question. */
    @Test
    fun redIsRememberedAfterTheSeedIsRemoved() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, name = "red $version", certificate = TestCertificates::ofAnotherCard)
            val identity = card.look().identity
            assertTrue(card.enterPin(identity).isRed)
            val removed = reader.removeSeed(card.newTap(), identity, "1234".toByteArray(), FakeCard.FINGERPRINT)
            assertTrue("$version $removed", removed is PinResult.Removed)
            assertTrue("$version", card.look().overview.run { isRed && !hasSeed })
        }
    }

    /** The last tap of an import always asks the card itself. */
    @Test
    fun anImportAlwaysChecksAgain() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, hasSeed = false, name = "empty $version")
            val identity = card.look().identity
            card.enterPin(identity)
            card.enterPin(identity)
            assertFalse(card.wasChecked)
            val seed = PublishedKeys.ABANDON_SEED.copyOf()
            val result = reader.importSeed(card.newTap(), identity, "1234".toByteArray(), seed, "73C5DA0A")
            assertTrue("$version $result", result is PinResult.Imported)
            assertTrue("$version", card.wasChecked)
        }
    }

    /** The maker is known before a key is read, and from v0.16 before the PIN is sent. */
    @Test
    fun theCheckComesFirst() {
        for (version in WITH_CERTIFICATE) {
            val card = FakeCard(version, name = "red $version", certificate = TestCertificates::ofAnotherCard)
            card.answerWith = { if (it == "CERTIFICATE") 0x6F00 else null }
            val identity = card.look().identity
            card.answerWith = { null }
            val result = reader.exportWallet(card.newTap(), identity, "1234".toByteArray(), ExportChoice().path!!)
            assertEquals("$version", PinResult.FalseCertificate(5), result)
            assertFalse("$version", "KEY" in card.sent)
            assertEquals("$version", if (version == V16) 0 else 1, card.pinsSent.size)
        }
    }
}
