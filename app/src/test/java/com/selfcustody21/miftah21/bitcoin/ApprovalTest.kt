// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.PublishedKeys.hex
import com.selfcustody21.miftah21.card.TestSeed
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalTest {
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val cleo = TestSeed(ByteArray(32) { 5 })
    private val friend = hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")

    private fun single(type: WalletType): SigningWallet {
        val path = type.path(0)
        return SigningWallet.of(type, WalletKey.of(anna.fingerprint, path, anna.account(path.toString()).substringAfter("]"))!!)!!
    }

    private val singles = listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_NESTED_SEGWIT, WalletType.SINGLE_LEGACY).map(::single)

    private fun vault(cover: String, path: String, vararg seeds: TestSeed): SigningWallet {
        val keys = seeds.joinToString(",") { "${it.account(path)}/<0;1>/*" }
        return SigningWallet.of((Vault.parse(cover.replace("KEYS", keys)) as VaultResult.Valid).vault)
    }

    private val vaults = listOf(
        vault("wsh(sortedmulti(2,KEYS))", "m/48'/0'/0'/2'", anna, ben, cleo),
        vault("wsh(multi(2,KEYS))", "m/48'/0'/0'/2'", cleo, ben, anna),
        vault("sh(wsh(sortedmulti(2,KEYS)))", "m/48'/0'/0'/1'", ben, anna, cleo),
        vault("sh(sortedmulti(2,KEYS))", "m/45'", anna, cleo, ben),
    )

    private fun maker(wallet: SigningWallet) = PaymentMaker(wallet).input(3, 100_000).input(5, 50_000, isChange = true)
        .pay(friend, 60_000).change(7, 89_000)

    private fun payment(psbt: Psbt, wallet: SigningWallet, seed: TestSeed = anna) =
        (PaymentCheck.check(psbt, wallet, seed.fingerprint) as PaymentResult.Valid).payment

    private fun approve(psbt: Psbt, wallet: SigningWallet, seed: TestSeed = anna) =
        Approval.of(payment(psbt, wallet, seed), seed.fingerprint)

    private fun approval(psbt: Psbt, wallet: SigningWallet, seed: TestSeed = anna) =
        (approve(psbt, wallet, seed) as ApprovalResult.Valid).approval

    private fun signatures(approval: Approval, seed: TestSeed = anna, isHigh: Boolean = false) =
        approval.toSign.map { seed.sign(it.path.steps, it.hash, isHigh) }

    private fun read(parts: List<String>): Psbt {
        val reader = AnimatedPsbt()
        val last = parts.map { reader.add(it) }.last() as PsbtScan.Finished
        return (last.result as PsbtResult.Valid).psbt
    }

    private fun parts(data: ByteArray) = UREncoder(UR.fromBytes("crypto-psbt", data), 100, 10, 0).let { all -> List(all.seqLen) { all.nextPart() } }

    /** Nunchuk gives only the full previous payments, also for SegWit. Then every amount is proven, and there is no orange note. */
    @Test
    fun onlyTheFullPreviousPayments() {
        for (wallet in singles + vaults) {
            fun psbt(hasPayment: Boolean, hasOutput: Boolean) = PaymentMaker(wallet).apply {
                for (at in 0..2) {
                    input(at * 7, 40_000L + at, isChange = at == 1) { hasPreviousPayment = hasPayment; hasPreviousOutput = hasOutput }
                }
            }.pay(friend, 60_000).change(7, 59_000).psbt()
            val nunchuk = psbt(hasPayment = true, hasOutput = false)
            val payment = payment(nunchuk, wallet)
            assertFalse(payment.hasUnprovenAmounts)
            assertEquals(1_003L, payment.fee)
            val approval = approval(nunchuk, wallet)
            val both = approval(psbt(hasPayment = true, hasOutput = true), wallet)
            assertEquals(both.toSign.map { it.hash.toList() }, approval.toSign.map { it.hash.toList() })
            val signed = approval.finish(signatures(approval))!!
            assertEquals(1, signed.payment.signatures)
            assertFalse(signed.payment.hasUnprovenAmounts)
        }
    }

    /** BIP143: a native, a nested and a nested vault example. */
    @Test
    fun officialHashes() {
        fun hash(payment: String, at: Int, script: OwnScript, amount: Long) =
            SigHash.of(Transaction.read(hex(payment), isSigned = false), at, script, amount).joinToString("") { "%02x".format(it) }
        assertEquals(
            "c37af31116d1b27caf68aae9e3ac82f1477929014d5b917657d0eb49478cb670",
            hash(
                "0100000002fff7f7881a8099afa6940d42d1e7f6362bec38171ea3edf433541db4e4ad969f0000000000eeffffffef51e1b804cc89d182d279655c3aa89e" +
                    "815b1b309fe287d9b2b55d57b90ec68a0100000000ffffffff02202cb206000000001976a9148280b37df378db99f66f85c95a783a76ac7a6d5988ac" +
                    "9093510d000000001976a9143bde42dbee7e4dbe6a21b2d50ce2f0167faa815988ac11000000",
                1, OwnScript(hex("00141d0f172a0ecb48aee1be1f2687d2963ae33f71a1"), emptyList()), 600_000_000,
            ),
        )
        assertEquals(
            "64f3b0f4dd2bb3aa1ce8566d220cc74dda9df97d8490cc81d89d735c92e59fb6",
            hash(
                "0100000001db6b1b20aa0fd7b23880be2ecbd4a98130974cf4748fb66092ac4d3ceb1a54770100000000feffffff02b8b4eb0b000000001976a914" +
                    "a457b684d7f0d539a46a45bbc043f35b59d0d96388ac0008af2f000000001976a914fd270b1ee6abcaea97fea7ad0402e8bd8ad6d77c88ac92040000",
                0,
                OwnScript(
                    hex("a9144733f37cf4db86fbc2efed2500b4f4e49f31202387"), emptyList(),
                    redeem = hex("001479091972186c449eb1ded22b78e40d009bdf0089"),
                ),
                1_000_000_000,
            ),
        )
        assertEquals(
            "185c0be5263dce5b4bb50a047973c1b6272bfbd0103a89444597dc40b248ee7c",
            hash(
                "010000000136641869ca081e70f394c6948e8af409e18b619df2ed74aa106c1ca29787b96e0100000000ffffffff0200e9a435000000001976a914" +
                    "389ffce9cd9ae88dcc0631e88a821ffdbe9bfe2688acc0832f05000000001976a9147480a33f950689af511e6e84c138dbbd3c3ee41588ac00000000",
                0,
                OwnScript(
                    hex("a9149993a429037b5d912407a71c252019287b8d27a587"), emptyList(), 6,
                    redeem = hex("0020a16b5755f7f6f96dbd65f5f0d6ab9418b89af4b1f14a1bb8a09062c35f0dcb54"),
                    witness = hex(
                        "56210307b8ae49ac90a048e9b53357a2354b3334e9c8bee813ecb98e99a7e07e8c3ba32103b28f0c28bfab54554ae8c658ac5c3e0ce6e79ad3" +
                            "36331f78c428dd43eea8449b21034b8113d703413d57761b8b9781957b8c0ac1dfe69f492580ca4195f50376ba4a21033400f6afecb833" +
                            "092a9a21cfdf1ed1376e58c5d1f47de74683123987e967a8f42103a6d48b1131e94ba04d9737d61acdaa1322008af9602b3b14862c07a1" +
                            "789aac162102d8b661b0b3302ee2f162b09e07a55ad5dfbe673a9f01d9f0c19617681024306b56ae",
                    ),
                ),
                987_654_321,
            ),
        )
    }

    /** The signatures of BIP174, in a Legacy vault and a nested SegWit vault, fit only with the right hashes. */
    @Test
    fun officialSignatures() {
        val (unsigned, first, second, both) = javaClass.getResource("/psbt/bip174-signed.txt")!!.readText().lines()
            .filter { it.isNotEmpty() && !it.startsWith("#") }.map { (Psbt.parse(hex(it)) as PsbtResult.Valid).psbt }
        assertEquals(listOf(0, 1, 1, 2), listOf(unsigned, first, second, both).map { it.inputs[0].allOf(InputField.SIGNATURE).size })
        var checked = 0
        for (psbt in listOf(first, second, both)) psbt.inputs.forEachIndexed { at, fields ->
            val previous = fields.value(InputField.PREVIOUS_PAYMENT)?.let {
                Transaction.read(it, isSigned = true).outputs[psbt.transaction.inputs[at].spends.number.toInt()]
            } ?: TransactionOutput.read(ByteReader(fields.value(InputField.PREVIOUS_OUTPUT)!!))
            val script = OwnScript(
                previous.script, emptyList(), 2, fields.value(InputField.REDEEM_SCRIPT), fields.value(InputField.WITNESS_SCRIPT),
            )
            val hash = SigHash.of(psbt.transaction, at, script, previous.amount)
            for (field in fields.allOf(InputField.SIGNATURE)) {
                val signature = Signature.read(field.value.copyOf(field.value.size - 1))!!
                assertTrue(signature.isRight(field.about, hash))
                assertArrayEquals(field.value, signature.bytes)
                assertFalse(signature.isRight(field.about, Hashes.sha256(hash)))
                checked++
            }
        }
        assertEquals(8, checked)
    }

    @Test
    fun singleWallets() {
        for (wallet in singles) for (isHigh in listOf(false, true)) {
            val psbt = maker(wallet).psbt()
            val approval = approval(psbt, wallet)
            assertEquals(listOf(0, 1), approval.toSign.map { it.input })
            assertEquals(wallet.origins[0].path.toString() + "/1/5", approval.toSign[1].path.toString())
            val signed = approval.finish(signatures(approval, isHigh = isHigh))!!
            assertTrue(signed.isComplete)
            for (size in QrSize.entries) {
                val read = read(signed.parts(size))
                assertEquals(listOf(1, 1), read.inputs.map { it.allOf(InputField.SIGNATURE).size })
                assertArrayEquals(psbt.transaction.bytes, read.transaction.bytes)
            }
            assertTrue(signed.parts(QrSize.SMALL).size > signed.parts(QrSize.LARGE).size)
            // Only one signature is needed.
            val done = read(signed.parts(QrSize.MEDIUM))
            assertEquals(ApprovalResult.Invalid(PaymentProblem.COMPLETE), approve(done, wallet))
        }
    }

    @Test
    fun vaultsWithTwoSigners() {
        for (wallet in vaults) {
            val approval = approval(maker(wallet).psbt(), wallet)
            val signed = approval.finish(signatures(approval))!!
            assertFalse(signed.isComplete)
            assertEquals(1, signed.payment.signatures)
            val half = read(signed.parts(QrSize.SMALL))
            assertEquals(ApprovalResult.Invalid(PaymentProblem.ALREADY_SIGNED), approve(half, wallet))
            val second = approval(half, wallet, ben)
            val done = second.finish(signatures(second, ben))!!
            assertTrue(done.isComplete)
            assertEquals(ApprovalResult.Invalid(PaymentProblem.COMPLETE), approve(read(done.parts(QrSize.LARGE)), wallet, cleo))
            val stranger = TestSeed(ByteArray(16) { 9 })
            assertEquals(ApprovalResult.Invalid(PaymentProblem.OTHER_CARD), approve(half, wallet, stranger))
        }
    }

    /** The first signer signed only one of the inputs. */
    @Test
    fun onlyMissingSignaturesAreMade() {
        val wallet = vaults[0]
        val psbt = maker(wallet).psbt()
        val approval = approval(psbt, wallet)
        val signed = read(approval.finish(signatures(approval))!!.parts(QrSize.SMALL))
        val rest = approval(psbt.withInputs(listOf(signed.inputs[0], psbt.inputs[1])), wallet)
        assertEquals(listOf(1), rest.toSign.map { it.input })
        assertArrayEquals(signed.bytes, read(rest.finish(signatures(rest))!!.parts(QrSize.SMALL)).bytes)
    }

    @Test
    fun wrongSignatures() {
        for (wallet in singles + vaults) {
            val approval = approval(maker(wallet).psbt(), wallet)
            val right = signatures(approval)
            val first = approval.toSign[0]
            fun isRefused(first: ByteArray) = assertNull(approval.finish(listOf(first, right[1])))
            isRefused(right[1])
            isRefused(anna.sign(first.path.steps, Hashes.sha256(first.hash)))
            isRefused(ben.sign(first.path.steps, first.hash))
            isRefused(ByteArray(0))
            isRefused(right[0] + 1)
            isRefused(right[0].copyOf(right[0].size - 1))
            for (at in right[0].indices) isRefused(right[0].copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() })
            assertNull(approval.finish(right.reversed()))
            assertNull(approval.finish(right.take(1)))
            assertNull(approval.finish(right + right[0]))
            assertNull(approval.finish(emptyList()))
            assertNotNull(approval.finish(right))
        }
    }

    @Test
    fun onlyOneFormOfASignature() {
        fun number(value: String) = "02%02x".format(value.length / 2) + value
        fun der(r: String, s: String) = hex((number(r) + number(s)).let { "30%02x".format(it.length / 2) + it })
        assertNotNull(Signature.read(der("01", "01")))
        // Zero, negative, a zero too many, nothing, and too large.
        val order = "00fffffffffffffffffffffffffffffffebaaedce6af48a03bbfd25e8cd0364141"
        for (wrong in listOf("00", "80", "0001", "", order)) {
            assertNull(wrong, Signature.read(der(wrong, "01")))
            assertNull(wrong, Signature.read(der("01", wrong)))
        }
        assertNull(Signature.read(der("01", "01") + 0))
        assertNull(Signature.read(hex("3081060201010201" + "01")))
    }

    /** Every byte of the signed payment, changed after the approval: always found. */
    @Test
    fun everyChangeIsFound() {
        val vault = vaults[0]
        val half = approval(maker(vault).psbt(), vault, ben).let { read(it.finish(signatures(it, ben))!!.parts(QrSize.SMALL)) }
        for ((psbt, wallet) in listOf(PaymentMaker(singles[0]).input(3, 100_000).pay(friend, 60_000).change(7, 39_000).psbt() to singles[0], half to vault)) {
            val approval = approval(psbt, wallet)
            val signatures = signatures(approval)
            val signed = read(approval.finish(signatures)!!.parts(QrSize.SMALL)).bytes
            assertNotNull(approval.finish(signatures) { parts(signed) })
            for (at in signed.indices) {
                val changed = signed.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
                assertNull("byte $at", approval.finish(signatures) { parts(changed) })
            }
        }
    }

    @Test
    fun otherChangesAreFound() {
        val vault = vaults[0]
        val half = approval(maker(vault).psbt(), vault, ben).let { read(it.finish(signatures(it, ben))!!.parts(QrSize.SMALL)) }
        val approval = approval(half, vault)
        val signatures = signatures(approval)
        val signed = read(approval.finish(signatures)!!.parts(QrSize.SMALL))
        fun isRefused(name: String, psbt: Psbt) = assertNull(name, approval.finish(signatures) { parts(psbt.bytes) })
        fun first(change: (List<PsbtField>) -> List<PsbtField>) =
            signed.withInputs(listOf(PsbtFields(change(signed.inputs[0].all)), signed.inputs[1]))
        val signatureFields = signed.inputs[0].allOf(InputField.SIGNATURE)
        assertEquals(2, signatureFields.size)
        for (field in signatureFields) isRefused("a signature is missing", first { all -> all.filter { it !== field } })
        isRefused("not signed", half)
        isRefused("another order", first { it.reversed() })
        isRefused("one more entry", first { it + PsbtField(hex("f0"), hex("01")) })
        // Cleo signs too, but nobody asked for it. Her signature is right.
        val third = approval(maker(vault).psbt(), vault, cleo).let { read(it.finish(signatures(it, cleo))!!.parts(QrSize.SMALL)) }
        isRefused("one more signature", first { third.inputs[0].allOf(InputField.SIGNATURE) + it })

        // Other payments, completely and correctly signed by the same card.
        val changes: Map<String, PaymentMaker.() -> Unit> = mapOf(
            "nothing" to {},
            "one sat more" to { outputs[0] = PaymentMaker.Output(friend, 60_001) },
            "change" to { outputs.removeAt(1); change(8, 89_000) },
            "address" to { outputs[0] = PaymentMaker.Output(friend.copyOf().also { it[21]++ }, 60_000) },
            "order of outputs" to { outputs.reverse() },
            "order of inputs" to { inputs.reverse() },
            "locktime" to { lockTime = 5 },
            "sequence" to { inputs[1].sequence-- },
            "version" to { version = 1 },
            "one input less" to { inputs.removeAt(1); outputs.removeAt(1) },
            "amount" to { inputs[1].claimedAmount++ },
        )
        val wallet = singles[0]
        val plain = approval(maker(wallet).psbt(), wallet)
        for ((name, change) in changes) {
            val other = approval(maker(wallet).apply(change).psbt(), wallet)
            val result = plain.finish(signatures(plain)) { other.finish(signatures(other))!!.parts(QrSize.SMALL) }
            if (name == "nothing") assertNotNull(result) else assertNull(name, result)
        }
    }

    @Test
    fun damagedQrCodes() {
        val wallet = singles[0]
        val approval = approval(maker(wallet).psbt(), wallet)
        val signatures = signatures(approval)
        assertNull(approval.finish(signatures) { it.dropLast(1) })
        assertNull(approval.finish(signatures) { emptyList() })
        assertNull(approval.finish(signatures) { it.drop(1) + it.last() })
        assertNull(approval.finish(signatures) { all -> all.map { it.dropLast(2) } })
        // Only one of the three sizes is wrong.
        var count = 0
        assertNull(approval.finish(signatures) { all -> if (++count == 3) all.dropLast(1) else all })
    }

    /** What was on the screen is not what is in the payment: a mistake in the app, or worse. */
    @Test
    fun theReviewMustFitThePayment() {
        val wallet = singles[0]
        val shown = payment(maker(wallet).psbt(), wallet)
        val others = listOf<PaymentMaker.() -> Unit>(
            { outputs[0] = PaymentMaker.Output(friend, 60_001) },
            { outputs[0] = PaymentMaker.Output(friend.copyOf().also { it[21]++ }, 60_000) },
            { outputs.reverse() },
            { inputs[0].claimedAmount++ },
            { inputs[0].sequence-- },
        )
        for (change in others) {
            val other = Payment(maker(wallet).apply(change).psbt(), wallet, shown.inputs, shown.outputs)
            assertEquals(ApprovalResult.Invalid(PaymentProblem.NOT_VALID), Approval.of(other, anna.fingerprint))
        }
        assertTrue(Approval.of(shown, anna.fingerprint) is ApprovalResult.Valid)
    }

    @Test
    fun aFullSizePaymentWithManyInputs() {
        val wallet = vaults[0]
        val maker = PaymentMaker(wallet)
        repeat(100) { maker.input(it, 10_000) }
        maker.pay(friend, 990_000)
        val approval = approval(maker.psbt(), wallet)
        assertEquals(100, approval.toSign.size)
        val signed = approval.finish(signatures(approval))!!
        for (size in QrSize.entries) assertTrue(signed.parts(size).size <= 501)
        assertEquals(listOf("Approval", "SignedPayment", "ToSign"), listOf(approval, signed, approval.toSign[0]).map { "$it" })
    }

    @Test
    fun noRoomForTheSignatures() {
        val wallet = singles[0]
        val psbt = maker(wallet).psbt()
        val filler = PsbtField(hex("f0"), ByteArray(Psbt.MAX_LENGTH - psbt.bytes.size - 50))
        val large = psbt.withInputs(listOf(PsbtFields(psbt.inputs[0].all + filler), psbt.inputs[1]))
        assertEquals(ApprovalResult.Invalid(PaymentProblem.TOO_LARGE), approve(large, wallet))
    }
}
