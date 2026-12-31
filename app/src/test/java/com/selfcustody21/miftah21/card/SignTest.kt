// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.ApprovalResult
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.PathStep
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Signing, from the encrypted card commands to the checked payment. */
class SignTest {
    /** Each tap gets a new one, so no test depends on what an earlier card showed. See CheckedCardsTest. */
    private val reader get() = testReader()
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val starts = mutableListOf<Int>()
    private val steps = mutableListOf<Int>()

    private fun card(version: AppletVersion = V12, has2FA: Boolean = false, hasSeed: Boolean = true, tries: Int = 5) =
        FakeCard(version, pinTries = tries, seed = PublishedKeys.ABANDON_SEED, has2FA = has2FA, hasSeed = hasSeed)

    private fun single(type: WalletType): SigningWallet {
        val path = type.path(0)
        return SigningWallet.of(type, WalletKey.of(anna.fingerprint, path, anna.account("$path").substringAfter("]"))!!)!!
    }

    private val native = single(WalletType.SINGLE_NATIVE_SEGWIT)
    private val vault = listOf(anna, ben).joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
        .let { SigningWallet.of((Vault.parse("wsh(sortedmulti(2,$it))") as VaultResult.Valid).vault) }

    private fun approval(wallet: SigningWallet = native, inputs: Int = 3): Approval {
        val maker = PaymentMaker(wallet)
        repeat(inputs) { maker.input(it, 50_000, isChange = it % 2 == 1) }
        val psbt = maker.pay(friend, 40_000).change(2, inputs * 50_000L - 41_000).psbt()
        val payment = (PaymentCheck.check(psbt, wallet, anna.fingerprint) as PaymentResult.Valid).payment
        return (Approval.of(payment, anna.fingerprint) as ApprovalResult.Valid).approval
    }

    private fun FakeCard.sign(
        approval: Approval = approval(), pin: String = "1234", confirmed: Boolean = false,
        identity: CardIdentity = (reader.read(newTap()) as ReadResult.Card).identity,
    ): PinResult {
        val before = pinsSent.size
        val bytes = pin.toByteArray()
        starts.clear()
        steps.clear()
        val result = reader.sign(newTap(), identity, bytes, approval, confirmed, { starts += hashesSigned.size }, { steps += it })
        assertTrue("PIN sent more than once", pinsSent.size - before <= 1)
        assertFalse("PIN sent unencrypted", "unencrypted" in pinsSent)
        assertTrue("PIN not wiped", bytes.all { it == 0.toByte() })
        return result
    }

    @Test
    fun everyWalletOnEveryVersion() {
        val wallets = listOf(native, single(WalletType.SINGLE_NESTED_SEGWIT), single(WalletType.SINGLE_LEGACY), vault)
        for (version in VERSIONS) for (wallet in wallets) {
            val card = card(version)
            val approval = approval(wallet)
            val result = card.sign(approval) as PinResult.Signed
            assertEquals(3, result.signatures.size)
            assertEquals(5, result.pinTriesLeft)
            assertEquals(3, card.hashesSigned.size)
            assertEquals(listOf(0), starts)
            assertEquals(listOf(1, 2, 3), steps)
            // Two of the three came in the form that Bitcoin nodes do not accept.
            assertNotNull(approval.finish(result.signatures))
        }
    }

    @Test
    fun noHashBeforeTheCardProvedItsKey() {
        // The same card from the first tap, but with another seed now.
        for (version in VERSIONS) {
            val card = FakeCard(version, seed = ByteArray(16) { 3 })
            assertEquals(PinResult.NotSigned(SignStop.OTHER_KEY, 5), card.sign())
            assertEquals(0, card.hashesSigned.size)
            assertTrue(starts.isEmpty())
            val empty = card(version, hasSeed = false)
            assertEquals(PinResult.NotSigned(SignStop.OTHER_KEY, 5), empty.sign())
            assertEquals(0, empty.hashesSigned.size)
        }
        val other = FakeCard(V12, name = "card B", seed = PublishedKeys.ABANDON_SEED)
        val first = (reader.read(card().newTap()) as ReadResult.Card).identity
        assertEquals(PinResult.Failed(CardError.DIFFERENT_CARD), other.sign(identity = first))
        assertTrue(other.pinsSent.isEmpty())
    }

    /** The last check, also when the payment came past all others. The card is not even asked for the PIN. */
    @Test
    fun noKeyOfAnotherCoinIsRead() {
        for (text in listOf("m/84'/2'/0'", "m/48'/60'/0'/2'", "m/86'/0'/0'", "m/48'/0'/0'/3'")) {
            val path = KeyPath(text.split("/").drop(1).map { PathStep(it.dropLast(1).toInt(), true) })
            val wallet = SigningWallet.of(
                WalletType.SINGLE_NATIVE_SEGWIT, WalletKey.of(anna.fingerprint, path, anna.account(path).substringAfter("]"))!!,
            )!!
            for (version in VERSIONS) {
                val card = card(version)
                assertEquals(text, PinResult.Failed(CardError.PATH_NOT_ALLOWED), card.sign(approval(wallet)))
                assertTrue(card.pinsSent.isEmpty() && card.pathsRead.isEmpty() && card.hashesSigned.isEmpty())
            }
        }
    }

    @Test
    fun aCardThatWantsASecondCode() {
        for (version in VERSIONS) {
            val card = card(version, has2FA = true)
            assertEquals(PinResult.NotSigned(SignStop.TWO_FACTOR, 5), card.sign())
            assertEquals(0, card.hashesSigned.size)
        }
    }

    @Test
    fun falseSignaturesStopEverything() {
        val wrong: List<(ByteArray) -> ByteArray> = listOf(
            { it.copyOf().also { bytes -> bytes[10]++ } },
            { it.copyOf(it.size - 1) },
            { it + 1 },
            { anna.sign(native.origins[0].path.steps, ByteArray(32) { 1 }) },
        )
        for (change in wrong) for (at in 1..3) {
            val card = card()
            card.changesSignature = { if (card.hashesSigned.size == at) change(it) else it }
            assertEquals(PinResult.NotSigned(SignStop.FALSE_SIGNATURE, 5), card.sign())
            assertEquals("asked again", at, card.hashesSigned.size)
            assertEquals((1 until at).toList(), steps)
        }
        val empty = card().apply { changesSignature = { ByteArray(0) } }
        assertEquals(PinResult.NotRead(CardError.BAD_REPLY), empty.sign())
    }

    /** Lost before or after every single command, and every damaged reply. Nothing is ever sent twice. */
    @Test
    fun lostAtEveryStep() {
        for (version in listOf(V12, V16)) for (fault in Fault.entries) {
            val commands = card(version).also { it.sign() }.sent.size
            assertTrue(commands > 10)
            for (at in 0 until commands) {
                val card = card(version)
                val identity = (reader.read(card.newTap()) as ReadResult.Card).identity
                card.faultAt = { index, _ -> fault.takeIf { index == at } }
                val approval = approval()
                val result = card.sign(approval, identity = identity)
                val where = "$version $fault at $at ${card.sent.getOrNull(at)}: $result"
                if (result is PinResult.Signed) {
                    // Only a damaged reply that the app does not use, such as the text after SELECT.
                    assertFalse(where, fault == Fault.LOST_BEFORE || fault == Fault.LOST_AFTER)
                    assertFalse(where, card.sent[at] in listOf("CHANNEL", "PIN", "KEY", "SIGN"))
                    assertNotNull(where, approval.finish(result.signatures))
                }
                assertTrue(card.hashesSigned.size <= 3)
                assertEquals(card.hashesSigned.toSet().size, card.hashesSigned.size)
                // A new tap with the PIN starts from the beginning, and works.
                card.faultAt = { _, _ -> null }
                if (card.pinTries > 0 && card.isSetUp && card.hasSeed) assertTrue(card.sign() is PinResult.Signed)
            }
        }
    }

    @Test
    fun wrongPin() {
        val card = card()
        assertEquals(PinResult.Wrong(4), card.sign(pin = "9999"))
        assertEquals(1, card.pinChecks)
        assertEquals(PinResult.Invalid, card.sign(pin = "1"))
        assertEquals(PinResult.Locked, card(tries = 0).sign())
        val last = card(tries = 1)
        assertEquals(PinResult.ConfirmLastTry, last.sign())
        assertTrue(last.pinsSent.isEmpty())
        assertTrue(last.sign(confirmed = true) is PinResult.Signed)
        assertEquals(0, card.hashesSigned.size)
    }

    @Test
    fun noEncryptionNoSigning() {
        val identity = (reader.read(card().newTap()) as ReadResult.Card).identity
        val card = card().apply { saysNoSecureChannel = true }
        assertEquals(PinResult.Failed(CardError.NOT_ENCRYPTED), card.sign(identity = identity))
        assertTrue(card.pinsSent.isEmpty())
    }
}
