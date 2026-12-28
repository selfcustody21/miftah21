// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.card.TestSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the payment pages say about the change and the fee, before and after signing. */
class PaymentInfoTest {
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val dora = TestSeed(ByteArray(16) { 8 })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val shop = PublishedKeys.hex("0014" + "11".repeat(20))

    private fun single(type: WalletType = WalletType.SINGLE_NATIVE_SEGWIT, account: Int = 0) = type.path(account).let { path ->
        SigningWallet.of(type, WalletKey.of(anna.fingerprint, path, anna.account("$path").substringAfter("]"))!!)!!
    }

    private fun vault(vararg seeds: TestSeed = arrayOf(anna, ben, carl), form: (String) -> String = { "wsh($it)" }) = seeds
        .joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
        .let { SigningWallet.of((Vault.parse(form("sortedmulti(2,$it)")) as VaultResult.Valid).vault) }

    private fun result(wallet: SigningWallet, psbt: Psbt) = PaymentCheck.check(psbt, wallet, anna.fingerprint)

    private fun approval(wallet: SigningWallet, psbt: Psbt, seed: TestSeed = anna): Approval {
        val payment = (PaymentCheck.check(psbt, wallet, seed.fingerprint) as PaymentResult.Valid).payment
        return (Approval.of(payment, seed.fingerprint) as ApprovalResult.Valid).approval
    }

    private fun Approval.signed(seed: TestSeed = anna) = finish(toSign.map { seed.sign(it.path.steps, it.hash) })!!

    /** Before and after signing. */
    private fun proof(wallet: SigningWallet, from: SigningWallet = wallet, change: PaymentMaker.() -> Unit): Pair<ChangeProof, List<Long>> {
        val approval = approval(wallet, PaymentMaker(from).input(0, 100_000).apply(change).psbt())
        val signed = approval.signed()
        assertEquals(approval.payment.change, signed.change)
        assertEquals(approval.payment.own.map { it.address }, signed.payment.own.map { it.address })
        return signed.change to signed.payment.own.map { it.amount }
    }

    /** In "path" of an address that is really somebody else's. */
    private fun falseClaim(maker: PaymentMaker, amount: Long) =
        PaymentMaker.Output(shop, amount, listOf(Triple(maker.claims(AddressPlace(true, 2))[0].first, anna.fingerprint, maker.claims(AddressPlace(true, 2))[0].third)))

    @Test
    fun onlyWhatMiftahProvedIsChecked() {
        for ((wallet, right) in listOf(single() to ChangeProof.SINGLE, vault() to ChangeProof.VAULT)) {
            assertEquals(right to listOf(59_000L), proof(wallet) { pay(friend, 40_000).change(2, 59_000) })
            assertEquals("No change", ChangeProof.NONE to emptyList<Long>(), proof(wallet) { pay(friend, 99_000) })
            assertEquals("Several", right to listOf(30_000L, 29_000L), proof(wallet) { pay(friend, 40_000).change(2, 30_000).change(3, 29_000) })
            assertEquals("Several receivers", right to listOf(9_000L), proof(wallet) { pay(friend, 40_000).change(2, 9_000).pay(shop, 50_000) })
            // All of it comes back, to change or to receive addresses.
            assertEquals(right to listOf(99_000L), proof(wallet) { change(2, 99_000) })
            assertEquals(right to listOf(50_000L, 49_000L), proof(wallet) { own(AddressPlace(false, 7), 50_000).change(2, 49_000) })
        }
    }

    @Test
    fun oneThatIsNotProvenTakesTheCheckMarkAway() {
        // Another account of the same card: only the payment says so.
        val other = PaymentMaker(single(account = 1))
        val place = AddressPlace(true, 2)
        val claimed = PaymentMaker.Output(other.script(place).output, 30_000, other.claims(place))
        assertEquals(ChangeProof.NOT_PROVEN to emptyList<Long>(), proof(single()) { pay(friend, 40_000).outputs += claimed })
        assertEquals(ChangeProof.NOT_PROVEN to listOf(29_000L), proof(single()) { pay(friend, 40_000).change(2, 29_000).outputs += claimed })
        val payment = approval(single(), PaymentMaker(single()).input(0, 100_000).change(2, 69_000).apply { outputs += claimed }.psbt()).payment
        assertEquals("It counts as money that leaves", 30_000, payment.leaving)
        // Without the vault, nothing is proven.
        assertEquals(ChangeProof.NOT_PROVEN to emptyList<Long>(), proof(SigningWallet.NO_VAULT, vault()) { pay(friend, 40_000).change(2, 59_000) })
        assertEquals(ChangeProof.NOT_PROVEN to emptyList<Long>(), proof(SigningWallet.NO_VAULT, vault()) { change(2, 99_000) })
        assertEquals(ChangeProof.NONE to emptyList<Long>(), proof(SigningWallet.NO_VAULT, vault()) { pay(friend, 99_000) })
    }

    /** The wallet app lies. */
    @Test
    fun aFalseChangeAddressIsRefusedOrNotChecked() {
        val wallet = single()
        val lie = PaymentMaker(wallet).input(0, 100_000).pay(friend, 40_000).apply { outputs += falseClaim(this, 59_000) }.psbt()
        assertEquals(PaymentProblem.FALSE_CHANGE, (result(wallet, lie) as PaymentResult.Invalid).problem)
        // The card's key with two others.
        val thief = PaymentMaker(vault(anna, dora, TestSeed(ByteArray(16) { 7 })))
        val place = AddressPlace(true, 2)
        for (claims in listOf(thief.claims(place), PaymentMaker(vault()).claims(place))) {
            val output = PaymentMaker.Output(thief.script(place).output, 59_000, claims)
            val psbt = PaymentMaker(vault()).input(0, 100_000).pay(friend, 40_000).apply { outputs += output }.psbt()
            assertEquals(PaymentProblem.FALSE_CHANGE, (result(vault(), psbt) as PaymentResult.Invalid).problem)
            assertEquals(ChangeProof.NOT_PROVEN, approval(SigningWallet.NO_VAULT, psbt).signed().change)
        }
        // The same with a single wallet: it is a normal receiver with a note.
        val output = PaymentMaker.Output(thief.script(place).output, 59_000, thief.claims(place))
        assertEquals(ChangeProof.NOT_PROVEN to emptyList<Long>(), proof(wallet) { pay(friend, 40_000).outputs += output })
    }

    /** After signing, a change that was not compared has no check mark. */
    @Test
    fun theCheckMarkNeedsTheComparison() {
        val payment = approval(single(), PaymentMaker(single()).input(0, 100_000).change(2, 99_000).psbt()).signed().payment
        assertEquals(ChangeProof.SINGLE, SignedPayment(payment, emptyMap<QrType, Map<QrSize, List<String>>>().withParts(), Compared.entries.toSet()).change)
        assertEquals(
            ChangeProof.NOT_PROVEN,
            SignedPayment(payment, emptyMap<QrType, Map<QrSize, List<String>>>().withParts(), Compared.entries.toSet() - Compared.CHANGE).change,
        )
    }

    private fun Map<QrType, Map<QrSize, List<String>>>.withParts() =
        this + QrType.entries.associateWith { QrSize.entries.associateWith { listOf("part") } }

    @Test
    fun feeRatesAreShort() {
        fun rate(fee: Long, size: Long, isEstimated: Boolean = false) = FeeRate.of(fee, size, isEstimated)
        assertEquals(FeeRate(10, isExact = true), rate(200, 200))
        assertEquals(FeeRate(12, isExact = true), rate(240, 200))
        assertEquals("The size is estimated", FeeRate(10, isExact = false), rate(200, 200, isEstimated = true))
        assertEquals("Rounded down", FeeRate(12, isExact = false), rate(248, 200))
        assertEquals("Rounded up", FeeRate(13, isExact = false), rate(250, 200))
        assertEquals("Below 1", FeeRate(5, isExact = true), rate(100, 200))
        assertEquals("Below 1", FeeRate(10, isExact = false), rate(199, 200))
        assertEquals(FeeRate(1, isExact = true), rate(20, 200))
        for (fee in listOf(0L, 1L, 19L)) assertTrue("Below 0.1", rate(fee, 200).isTiny)
        assertFalse(rate(20, 200, isEstimated = true).isTiny)
        assertEquals("All bitcoin", FeeRate(210_000_000_000_000, isExact = true), rate(2_100_000_000_000_000, 100))
    }

    @Test
    fun theWarningUsesTheExactNumber() {
        fun payment(fee: Long) =
            approval(single(), PaymentMaker(single()).input(0, 10_000_000 + fee).pay(friend, 10_000_000).psbt()).payment
        val limit = 500 * payment(1_000).size
        assertFalse(payment(limit).isFeeHigh)
        assertTrue(payment(limit + 1).isFeeHigh)
        assertEquals("It looks like the limit", 5_000, payment(limit + 1).feeRate.tenths)
        assertFalse(payment(limit + 1).feeRate.isExact)
        // 10% of what leaves.
        fun small(fee: Long) = approval(single(), PaymentMaker(single()).input(0, 10_000 + fee).pay(friend, 10_000).psbt()).payment
        assertFalse(small(1_000).isFeeHigh)
        assertTrue(small(1_001).isFeeHigh)
    }

    /** The finished transaction, made here in the test. Then the real size is known. */
    @Test
    fun afterTheLastSignatureTheSizeIsReal() {
        val types = WalletType.entries.filter { it.name.startsWith("SINGLE") && !it.name.contains("TAPROOT") }
        val wallets = types.map { single(it) } + listOf(vault(), vault { "sh(wsh($it))" }, vault { "sh($it)" })
        for (wallet in wallets) for (count in 1..3) {
            val maker = PaymentMaker(wallet)
            repeat(count) { maker.input(it, 100_000) }
            val psbt = maker.pay(friend, 40_000).change(2, 10_000).psbt()
            val first = approval(wallet, psbt)
            assertFalse("Not signed yet", first.payment.feeRate.isExact)
            var signed = first.signed()
            if (wallet.vault != null) {
                assertFalse("One signature is missing", signed.payment.feeRate.isExact)
                signed = approval(wallet, signed.payment.psbt, ben).signed(ben)
            }
            assertTrue(signed.isComplete)
            val weight = weight(signed.payment)
            val size = (weight + 3) / 4
            assertEquals(FeeRate.of(signed.payment.fee, size, isEstimated = false), signed.payment.feeRate)
            assertTrue("Never too small", signed.payment.size >= size)
        }
    }

    /** BIP141, from the bytes that a wallet app would send. */
    private fun weight(payment: Payment): Long {
        val transaction = payment.psbt.transaction
        val plain = ByteWriter().number(transaction.version, 4).size(payment.inputs.size)
        val witness = ByteWriter()
        payment.inputs.forEachIndexed { at, input ->
            val fields = payment.psbt.inputs[at].all.filter { it.type == InputField.SIGNATURE }
            val script = input.script
            val items = when {
                script.witness != null -> listOf(ByteArray(0)) + fields.map { it.value } + script.witness
                script.redeem != null && !script.isSegwit -> listOf(ByteArray(0)) + fields.map { it.value } + script.redeem
                else -> listOf(fields.single().value, fields.single().about)
            }
            val inScript = ByteWriter()
            if (script.isSegwit) {
                witness.size(items.size)
                items.forEach { witness.sizedBytes(it) }
                script.redeem?.let { inScript.push(it) }
            } else {
                witness.size(0)
                items.forEach { if (it.isEmpty()) inScript.bytes(byteArrayOf(0)) else inScript.push(it) }
            }
            plain.bytes(input.spends.bytes).sizedBytes(inScript.result()).number(input.sequence, 4)
        }
        plain.size(transaction.outputs.size)
        transaction.outputs.forEach { plain.number(it.amount, 8).sizedBytes(it.script) }
        val base = plain.number(transaction.lockTime, 4).result().size
        return base * 4L + if (payment.inputs.any { it.script.isSegwit }) 2 + witness.result().size else 0
    }

    private fun ByteWriter.push(data: ByteArray) = apply {
        if (data.size >= 0x100) bytes(byteArrayOf(0x4D)).number(data.size.toLong(), 2)
        else if (data.size >= 0x4C) bytes(byteArrayOf(0x4C, data.size.toByte()))
        else bytes(byteArrayOf(data.size.toByte()))
        bytes(data)
    }
}
