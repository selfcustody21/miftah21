// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.PathStep
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import java.math.BigInteger
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Export wallet, from the encrypted card commands to the finished text. */
class ExportWalletTest {
    /** Each tap gets a new one, so no test depends on what an earlier card showed. See CheckedCardsTest. */
    private val reader get() = testReader()
    private val standard = ExportChoice().path

    private fun card(version: AppletVersion, tries: Int = 5) =
        FakeCard(version, pinTries = tries, seed = PublishedKeys.ABANDON_SEED)

    private fun FakeCard.export(
        path: KeyPath = standard,
        pin: String = "1234",
        confirmed: Boolean = false,
        identity: CardIdentity = (reader.read(newTap()) as ReadResult.Card).identity,
    ): PinResult {
        val before = pinsSent.size
        val bytes = pin.toByteArray()
        val result = reader.exportWallet(newTap(), identity, bytes, path, confirmed)
        assertTrue("PIN sent more than once", pinsSent.size - before <= 1)
        assertFalse("PIN sent unencrypted", "unencrypted" in pinsSent)
        assertTrue("PIN not wiped", bytes.all { it == 0.toByte() })
        return result
    }

    private fun PinResult.text() = (this as PinResult.Exported).key.text

    @Test
    fun exactTextForEveryWalletTypeOnEveryVersion() {
        for (version in VERSIONS) {
            for ((choice, text) in PublishedKeys.EXPECTED_TEXTS) {
                assertEquals("$version $choice", text, card(version).export(choice.path).text())
            }
        }
    }

    @Test
    fun publishedBip32Keys() {
        for (vector in PublishedKeys.BIP32) {
            val steps = vector.path.split("/").drop(1).map { PathStep(it.removeSuffix("'").toInt(), it.endsWith("'")) }
            val text = FakeCard(V12, seed = vector.seed).export(KeyPath(steps)).text()!!
            assertEquals(vector.path, vector.xpub, text.substringAfter("]"))
        }
        assertEquals(13, PublishedKeys.BIP32.size)
    }

    /** BIP84 writes its key as a zpub. Miftah21 writes the same key as a normal xpub. */
    @Test
    fun sameKeyAsInBip84() {
        val text = card(V12).export().text()!!
        assertTrue(text.startsWith("[73c5da0a/84'/0'/0']xpub"))
        assertArrayEquals(keyData(PublishedKeys.BIP84_ZPUB), keyData(text.substringAfter("]")))
    }

    /** The published BIP49 and BIP86 keys. The app itself refuses both paths, so this asks the session. */
    @Test
    fun sameKeyAsInBip49AndTheTaprootPathIsReady() {
        fun direct(path: KeyPath): String {
            val session = CardSession(card(FakeCard.V16).newTap())
            session.select()
            session.readStatus()
            session.openSecureChannel()
            assertEquals(PinReply.Ok, session.sendPin("1234".toByteArray()))
            return session.readWalletKey(path, isForExport = true).text!!
        }
        val nested = direct(KeyPath(listOf(49, 1, 0).map { PathStep(it, true) }))
        assertArrayEquals(keyData(PublishedKeys.BIP49_UPUB), keyData(nested.substringAfter("]")))
        val taproot = direct(WalletType.SINGLE_TAPROOT.path(0))
        assertEquals("[73c5da0a/86'/0'/0']" + PublishedKeys.BIP86_XPUB, taproot)
    }

    /** Two places never have the same key or the same chain code. Every answer here is signed as it should be. */
    @Test
    fun oneKeyAtTwoPathsIsRefused() {
        fun read(change: FakeCard.() -> Unit): Pair<CardError?, FakeCard> {
            val card = card(FakeCard.V16).apply(change)
            val session = CardSession(card.newTap())
            session.select()
            session.readStatus()
            session.openSecureChannel()
            assertEquals(PinReply.Ok, session.sendPin("1234".toByteArray()))
            return try {
                session.readWalletKey(WalletType.SINGLE_NATIVE_SEGWIT.path(0), isForExport = false)
                session.readWalletKey(WalletType.SINGLE_NATIVE_SEGWIT.path(1), isForExport = false)
                // The same path again is no second key.
                session.readWalletKey(WalletType.SINGLE_NATIVE_SEGWIT.path(0), isForExport = false)
                null to card
            } catch (failure: CardFailure) {
                failure.error to card
            }
        }
        val first = WalletType.SINGLE_NATIVE_SEGWIT.path(0).steps.map { it.number or Int.MIN_VALUE }
        assertEquals(null, read {}.first)
        assertEquals("the same key and chain code", CardError.BAD_REPLY, read { changesPath = { if (it.isEmpty()) it else first } }.first)
        assertEquals("the key of the root", CardError.BAD_REPLY, read {
            changesPath = { emptyList() }
            changesChain = { path, chain -> chain.copyOf().also { it[0] = path.size.toByte() } }
        }.first)
        assertEquals("the same chain code", CardError.BAD_REPLY, read { changesChain = { _, _ -> ByteArray(32) { 1 } } }.first)
    }

    /** Everything after the 4 version bytes, without the checksum. */
    private fun keyData(key: String): ByteArray {
        val alphabet = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
        val number = key.fold(BigInteger.ZERO) { sum, c -> sum * 58.toBigInteger() + alphabet.indexOf(c).toBigInteger() }
        return number.toByteArray().let { it.copyOfRange(it.size - 78, it.size - 4) }
    }

    @Test
    fun taprootAndOtherCoinsNeverReachTheCard() {
        val blocked = listOf(
            WalletType.SINGLE_TAPROOT.path(0),
            WalletType.SINGLE_TAPROOT.path(3),
            KeyPath(listOf(PathStep(86, false))),
            KeyPath(listOf(PathStep(48, true), PathStep(0, true), PathStep(0, true), PathStep(3, true))),
            KeyPath(listOf(PathStep(84, true), PathStep(1, true), PathStep(0, true))),
        )
        for (version in VERSIONS) for (path in blocked) {
            val card = card(version)
            assertEquals("$version $path", PinResult.Failed(CardError.PATH_NOT_ALLOWED), card.export(path))
            assertEquals(0, card.sent.size)
            assertEquals(0, card.pinsSent.size)
        }
    }

    @Test
    fun onlyReadsAndOnlyWhatIsNeeded() {
        for (version in VERSIONS) {
            val card = card(version)
            card.export()
            val sent = card.sent.filter { it != "CERTIFICATE" && it != "CHALLENGE" }
            assertEquals("STATUS", sent[sent.indexOf("PIN") + 1])
            assertTrue("The maker is known before any key is read", card.sent.lastIndexOf("CERTIFICATE") < card.sent.indexOf("KEY"))
            val allowed = setOf("SELECT", "STATUS", "CHANNEL", "PIN", "KEY", "CERTIFICATE", "CHALLENGE")
            assertTrue("${card.sent}", allowed.containsAll(card.sent))
            // The master key for the fingerprint, then the key and the one above it.
            val hard = Int.MIN_VALUE
            assertEquals(
                setOf(emptyList(), listOf(84 or hard, hard, hard), listOf(84 or hard, hard)),
                card.pathsRead.toSet(),
            )
            assertEquals(3, card.pathsRead.size)
        }
    }

    @Test
    fun samePinRulesAsEverywhere() {
        for (version in VERSIONS) {
            val wrong = card(version)
            assertEquals(PinResult.Wrong(4), wrong.export(pin = "9999"))
            assertEquals(0, wrong.pathsRead.size)

            val last = card(version, tries = 1)
            assertEquals(PinResult.ConfirmLastTry, last.export())
            assertEquals(0, last.pinsSent.size)
            assertEquals(5, (last.export(confirmed = true) as PinResult.Exported).pinTriesLeft)

            assertEquals(PinResult.Locked, card(version, tries = 0).export())
            assertEquals(PinResult.Invalid, card(version).export(pin = "123"))
        }
    }

    @Test
    fun anotherCardIsRefusedBeforeThePin() {
        val identity = (reader.read(card(V12).newTap()) as ReadResult.Card).identity
        val other = FakeCard(V12, name = "card B")
        val result = other.export(identity = identity)
        assertEquals(PinResult.Failed(CardError.DIFFERENT_CARD), result)
        assertEquals(0, other.pinsSent.size)
    }

    /** Every kind of fault at every command: the right key or an error, never a wrong key. */
    @Test
    fun faultsNeverGiveAWrongKey() {
        for (version in VERSIONS) {
            val steps = card(version).apply { export() }.sent.size
            val identity = (reader.read(card(version).newTap()) as ReadResult.Card).identity
            for (stage in 0 until steps) for (fault in Fault.entries) {
                val card = card(version)
                card.faultAt = { index, _ -> if (index == stage) fault else null }
                val result = card.export(identity = identity)
                val where = "$version $fault at $stage of ${card.sent}: $result"
                if (result is PinResult.Exported) {
                    assertEquals(where, PublishedKeys.EXPECTED_TEXTS[ExportChoice()], result.key.text)
                    // Only what the key does not depend on may fail without an error.
                    assertFalse(where, card.sent[stage] in listOf("CHANNEL", "PIN", "KEY"))
                }
            }
        }
    }

    @Test
    fun aCardThatNeverStopsRefusingStillEnds() {
        for (sw in listOf(0x9C01, 0x9C06, 0x9C14, 0x9C20, 0x9C21, 0x9C23, 0x6D00, 0x6F00)) {
            val card = card(V12)
            val identity = (reader.read(card.newTap()) as ReadResult.Card).identity
            card.answerWith = { if (it == "KEY") sw else null }
            assertFalse("%04X".format(sw), card.export(identity = identity) is PinResult.Exported)
            assertTrue(card.sent.size < 20)
        }
    }

    @Test
    fun theKeyIsNotLogged() {
        val seen = StringBuilder()
        val handler = object : Handler() {
            override fun publish(record: LogRecord) { seen.append(record.message).append('\n') }
            override fun flush() = Unit
            override fun close() = Unit
        }
        // Everything, also what a phone would normally drop.
        val library = Logger.getLogger("org.satochip.client")
        val level = library.level
        library.level = Level.ALL
        library.addHandler(handler)
        try {
            val result = card(V12).export()
            seen.append(result)
        } finally {
            library.removeHandler(handler)
            library.level = level
        }
        assertFalse(seen.contains("xpub6"))
        assertFalse(seen.contains("73c5da0a", ignoreCase = true))
        assertTrue("The library logged nothing, so this proves nothing", seen.contains("cardBip32GetExtendedKey"))
    }
}
