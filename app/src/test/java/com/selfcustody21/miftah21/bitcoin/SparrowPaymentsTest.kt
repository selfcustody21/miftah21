// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.PublishedKeys.hex
import com.selfcustody21.miftah21.card.TestSeed
import com.sparrowwallet.hummingbird.UR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Payments from Sparrow's own library, with results from a second program that shares no code with Miftah21. */
class SparrowPaymentsTest {
    private class Example(line: String) {
        private val parts = line.split("|")
        val descriptor = parts[0]
        val data = hex(parts[1])
        val hashes = parts[2].split(",")
        val change = parts[3]
        val outputs = parts[4].split(",")
        val fee = parts[5].toLong()
        val size = parts[6].toDouble()
    }

    private val seed = TestSeed(PublishedKeys.ABANDON_SEED)
    private val examples = javaClass.getResource("/psbt/sparrow.txt")!!.readText().lines()
        .filter { it.isNotEmpty() && !it.startsWith("#") }.map(::Example)

    private fun wallet(claim: WalletClaim, descriptor: String): SigningWallet = when (claim) {
        is WalletClaim.Single -> {
            val path = claim.type.path(claim.account)
            SigningWallet.of(claim.type, WalletKey.of(seed.fingerprint, path, seed.account(path.toString()).substringAfter("]"))!!)!!
        }
        WalletClaim.Multisig -> SigningWallet.of((Vault.parse(descriptor) as VaultResult.Valid).vault)
        is WalletClaim.Problem -> error("${claim.problem}")
    }

    private fun scan(data: ByteArray, density: Int): Psbt {
        val reader = AnimatedPsbt()
        val codes = SparrowCodes.parts(UR.fromBytes("crypto-psbt", data), density)
        return ((codes.firstNotNullOf { reader.add(it) as? PsbtScan.Finished }).result as PsbtResult.Valid).psbt
    }

    @Test
    fun everythingIsTheSame() {
        assertEquals(18, examples.size)
        for (example in examples) {
            val psbt = scan(example.data, SparrowCodes.DENSITIES[1])
            val wallet = wallet(WalletClaim.of(psbt, seed.fingerprint), example.descriptor)
            val payment = (PaymentCheck.check(psbt, wallet, seed.fingerprint) as PaymentResult.Valid).payment
            assertEquals(example.outputs, payment.outputs.map { "${it.address} ${it.amount}" })
            assertEquals(example.change, payment.outputs.single { it.use == OutputUse.CHANGE }.address)
            assertEquals(example.fee, payment.fee)
            // The size is only an estimate, because one signature can be one byte longer than another.
            assertEquals(example.size, payment.size.toDouble(), payment.inputs.size * 2.0 * payment.threshold)
            assertEquals(payment.inputs.size > 1 && payment.inputs[0].script.isSegwit, payment.hasUnprovenAmounts)
            assertTrue(payment.canBeReplaced)

            val approval = (Approval.of(payment, seed.fingerprint) as ApprovalResult.Valid).approval
            assertEquals(example.hashes, approval.toSign.map { one -> one.hash.joinToString("") { "%02x".format(it) } })
            val done = approval.finish(approval.toSign.map { seed.sign(it.path.steps, it.hash) })!!
            assertEquals(payment.threshold == 1, done.isComplete)
        }
    }

    /** Wallet apps can fill in other details of an extended key. Only what makes addresses counts. */
    @Test
    fun extendedKeysFromTheWalletApp() {
        val example = examples.first { it.descriptor.startsWith("wsh") }
        val psbt = scan(example.data, 400)
        val wallet = wallet(WalletClaim.Multisig, example.descriptor)
        assertEquals(3, psbt.global.allOf(GlobalField.XPUB).size)
        fun problem(at: Int): PaymentProblem? {
            val data = example.data.copyOf()
            // The first extended key in the payment, after its length and type.
            val start = data.toList().windowed(4).indexOfFirst { it == hex("0488b21e").toList() }
            data[start + at]++
            return (PaymentCheck.check(scan(data, 400), wallet, seed.fingerprint) as? PaymentResult.Invalid)?.problem
        }
        for (at in listOf(4, 5, 9)) assertNull(problem(at))
        for (at in listOf(13, 44, 46, 77)) assertEquals(PaymentProblem.OTHER_KEYS, problem(at))
        assertFalse(psbt.global.has(GlobalField.TRANSACTION + 2))
    }
}
