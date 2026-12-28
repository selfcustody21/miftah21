// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.card.TestSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What stands under "More details", and what must never be only there. */
class PaymentDetailsTest {
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")

    private fun single(type: WalletType) =
        SigningWallet.of(type, WalletKey.of(anna.fingerprint, type.path(0), anna.account("${type.path(0)}").substringAfter("]"))!!)!!

    private fun vault(form: (String) -> String = { "wsh($it)" }) = listOf(anna, ben, carl)
        .joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
        .let { SigningWallet.of((Vault.parse(form("sortedmulti(2,$it)")) as VaultResult.Valid).vault) }

    private fun approval(wallet: SigningWallet, psbt: Psbt, seed: TestSeed = anna): Approval {
        val payment = (PaymentCheck.check(psbt, wallet, seed.fingerprint) as PaymentResult.Valid).payment
        return (Approval.of(payment, seed.fingerprint) as ApprovalResult.Valid).approval
    }

    private fun Approval.signed(seed: TestSeed = anna) = finish(toSign.map { seed.sign(it.path.steps, it.hash) })!!

    private fun payment(wallet: SigningWallet) =
        PaymentMaker(wallet).input(0, 60_000).input(1, 50_000).pay(friend, 40_000).change(2, 69_000).psbt()

    /** The published example of BIP143: an input that starts with 3. The ID is known from the signed payment. */
    @Test
    fun theIdOfAPublishedPayment() {
        val unsigned = Transaction.read(
            PublishedKeys.hex(
                "0100000001db6b1b20aa0fd7b23880be2ecbd4a98130974cf4748fb66092ac4d3ceb1a54770100000000feffffff02b8b4eb0b0000" +
                    "00001976a914a457b684d7f0d539a46a45bbc043f35b59d0d96388ac0008af2f000000001976a914fd270b1ee6abcaea97fea7ad" +
                    "0402e8bd8ad6d77c88ac92040000",
            ),
            isSigned = false,
        )
        val script = PublishedKeys.hex("16001479091972186c449eb1ded22b78e40d009bdf0089")
        assertEquals("ef48d9d0f595052e0f8cdcf825f7a5e50b6a388a81f206f3f4846e5ecd7a0c23", unsigned.idWith(listOf(script)))
    }

    @Test
    fun theIdIsFinalOnlyWithSegwit() {
        for (wallet in listOf(single(WalletType.SINGLE_NATIVE_SEGWIT), single(WalletType.SINGLE_NESTED_SEGWIT), vault(), vault { "sh(wsh($it))" })) {
            val approval = approval(wallet, payment(wallet))
            val id = approval.payment.finalId
            assertEquals(64, id?.length)
            assertEquals("The signatures do not change it", id, approval.signed().payment.finalId)
        }
        for (wallet in listOf(single(WalletType.SINGLE_LEGACY), vault { "sh($it)" })) {
            val approval = approval(wallet, payment(wallet))
            assertNull(approval.payment.finalId)
            assertNull(approval.signed().payment.finalId)
        }
    }

    @Test
    fun whoSignedAndWhoDidNot() {
        for (isKnown in listOf(true, false)) {
            val known = vault()
            val wallet = if (isKnown) known else SigningWallet.NO_VAULT
            val first = approval(wallet, payment(known))
            assertEquals(listOf(false, false, false), first.payment.signers.map { it.hasSigned })
            assertEquals(listOf(anna, ben, carl).map { it.fingerprint }.toSet(), first.payment.signers.map { it.fingerprint }.toSet())
            assertEquals(anna.fingerprint, first.payment.signers.single(first::isSigner).fingerprint)
            val signed = first.signed().payment
            assertEquals(listOf(anna.fingerprint), signed.signers.filter { it.hasSigned }.map { it.fingerprint })
            // Now the next signer.
            val second = approval(wallet, signed.psbt, carl)
            assertEquals(carl.fingerprint, second.payment.signers.single(second::isSigner).fingerprint)
            val both = second.signed(carl)
            assertTrue(both.isComplete)
            assertEquals(setOf(anna.fingerprint, carl.fingerprint), both.payment.signers.filter { it.hasSigned }.map { it.fingerprint }.toSet())
        }
    }

    /** A check mark is only for what was compared and is there. */
    @Test
    fun whatWasCompared() {
        val wallet = single(WalletType.SINGLE_NATIVE_SEGWIT)
        assertEquals(Compared.entries.toSet(), approval(wallet, payment(wallet)).signed().compared)
        val without = PaymentMaker(wallet).input(0, 60_000).pay(friend, 59_000).psbt()
        assertEquals(Compared.entries.toSet() - Compared.CHANGE, approval(wallet, without).signed().compared)

        fun facts(change: PaymentMaker.() -> Unit) = PaymentFacts.of(
            (PaymentCheck.check(PaymentMaker(wallet).apply(change).psbt(), wallet, anna.fingerprint) as PaymentResult.Valid).payment,
        )
        val right = facts { input(0, 60_000).pay(friend, 40_000).change(2, 19_000) }
        val otherAmount = facts { input(0, 60_000).pay(friend, 40_001).change(2, 18_999) }
        assertEquals(Compared.entries.toSet() - Compared.AMOUNTS, right.sameIn(otherAmount))
        val otherFee = facts { input(0, 60_000).pay(friend, 40_000).change(2, 18_000) }
        assertEquals(Compared.entries.toSet() - Compared.FEE - Compared.AMOUNTS, right.sameIn(otherFee))
        val otherChange = facts { input(0, 60_000).pay(friend, 40_000).change(3, 19_000) }
        assertEquals(Compared.entries.toSet() - Compared.CHANGE - Compared.ADDRESSES, right.sameIn(otherChange))
        val otherInput = facts { input(1, 60_000).pay(friend, 40_000).change(2, 19_000) }
        assertEquals(Compared.entries.toSet() - Compared.INPUTS, right.sameIn(otherInput))
    }

    @Test
    fun aTimeLockThatDelays() {
        // Real blocks: 840,000 was found on 20 April 2024.
        val time = 1_713_571_767L
        assertFalse("What many wallet apps write", LockTime.Block(840_000).isLater(time))
        assertFalse(LockTime.Block(1).isLater(time))
        assertTrue(LockTime.Block(850_000).isLater(time))
        assertFalse(LockTime.Time(time).isLater(time))
        assertTrue(LockTime.Time(time + 1).isLater(time))
    }
}
