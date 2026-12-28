// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.PublishedKeys.hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentCheckTest {
    private val fingerprint = "73C5DA0A"
    private val types = listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_NESTED_SEGWIT, WalletType.SINGLE_LEGACY)

    private fun single(type: WalletType, account: Int = 0): SigningWallet {
        val text = PublishedKeys.EXPECTED_TEXTS.getValue(ExportChoice(type, account))
        return SigningWallet.of(type, WalletKey.of(fingerprint, type.path(account), text.substringAfter("]"))!!)!!
    }

    private val native = single(types[0])
    private val vaults = javaClass.getResource("/address/vaults.txt")!!.readText().lines()
        .map { it.substringBefore("|") }.filter { it.startsWith("wsh(") || it.startsWith("sh(") }
        .map { SigningWallet.of((Vault.parse(it) as VaultResult.Valid).vault) }
    private val all = types.map(::single) + vaults
    private val friend = hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")

    /** One input of 100,000 sats: 60,000 leave, 39,000 come back, and the fee is 1,000. */
    private fun normal(wallet: SigningWallet = native) =
        PaymentMaker(wallet).input(3, 100_000).pay(friend, 60_000).change(7, 39_000)

    private fun check(maker: PaymentMaker, wallet: SigningWallet = native) = PaymentCheck.check(maker.psbt(), wallet, fingerprint)
    private fun payment(maker: PaymentMaker, wallet: SigningWallet = native) = (check(maker, wallet) as PaymentResult.Valid).payment
    private fun problem(maker: PaymentMaker, wallet: SigningWallet = native) = (check(maker, wallet) as? PaymentResult.Invalid)?.problem

    @Test
    fun everyKindOfWallet() {
        assertEquals(24, all.size)
        for (wallet in all) {
            val payment = payment(normal(wallet), wallet)
            assertEquals(60_000L, payment.leaving)
            assertEquals(1_000L, payment.fee)
            assertEquals(listOf(OutputUse.LEAVES, OutputUse.CHANGE), payment.outputs.map { it.use })
            assertEquals("bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4", payment.outputs[0].address)
            assertEquals(wallet.keys.addressAt(AddressPlace(true, 7))!!.text, payment.outputs[1].address)
            assertEquals(AddressPlace(true, 7), payment.outputs[1].place)
            assertEquals(0, payment.signatures)
            assertFalse(payment.hasUnprovenAmounts)
            // Not from any other wallet. Some of the published vaults are the same one, written in another way.
            fun first(of: SigningWallet) = of.keys.addressAt(AddressPlace(false, 3))!!.text
            for (other in all.filter { first(it) != first(wallet) }) assertEquals(PaymentProblem.OTHER_WALLET, problem(normal(wallet), other))
        }
    }

    @Test
    fun whichWalletToAskFor() {
        for (type in types) for (account in listOf(0, 5)) {
            if (type != types[0] && account == 5) continue
            assertEquals(WalletClaim.Single(type, account), WalletClaim.of(normal(single(type, account)).psbt(), fingerprint))
        }
        for (vault in vaults) assertEquals(WalletClaim.Multisig, WalletClaim.of(normal(vault).psbt(), fingerprint))
        fun problem(psbt: Psbt, card: String = fingerprint) = (WalletClaim.of(psbt, card) as WalletClaim.Problem).problem
        assertEquals(PaymentProblem.OTHER_WALLET, problem(normal().psbt(), "3442193E"))
        // Two accounts in one payment.
        val mixed = normal().psbt().run { withInputs(listOf(inputs[0], normal(single(types[0], 5)).psbt().inputs[0])) }
        assertEquals(PaymentProblem.OTHER_WALLET, problem(mixed))
        assertEquals(PaymentProblem.OTHER_WALLET, problem(changed(normal()) { emptyList() }))
        assertEquals(PaymentProblem.TESTNET, problem(claimedAt(normal(), "84'/1'/0'/0/3")))
        assertEquals(PaymentProblem.TESTNET, problem(claimedAt(normal(), "48'/1'/0'/2'/0/3")))
        for (path in listOf("84'/2'/0'/0/3", "84'/0'/0/0/3", "84'/0'/0'/3", "0'/0/3", "84/0'/0'/0/3", "86'/0'/0'/0/3")) {
            assertEquals(path, PaymentProblem.OTHER_PATH, problem(claimedAt(normal(), path)))
        }
    }

    /** The claims about the first input, changed. */
    private fun changed(maker: PaymentMaker, change: (List<PsbtField>) -> List<PsbtField>): Psbt {
        val psbt = maker.psbt()
        val (claims, others) = psbt.inputs[0].all.partition { it.type == InputField.KEY }
        return psbt.withInputs(listOf(PsbtFields(others + change(claims))) + psbt.inputs.drop(1))
    }

    private fun steps(path: String) = path.split("/").map { PathStep(it.removeSuffix("'").toInt(), it.endsWith("'")) }

    private fun claimedAt(maker: PaymentMaker, path: String) =
        changed(maker) { claims -> claims.map { PsbtField(it.key, PaymentMaker.origin(fingerprint.lowercase(), steps(path))) } }

    private fun problem(psbt: Psbt, wallet: SigningWallet = native) =
        (PaymentCheck.check(psbt, wallet, fingerprint) as? PaymentResult.Invalid)?.problem

    @Test
    fun inputsThatAreNotOurs() {
        // Our key, but another place than the script says.
        for (path in listOf("84'/0'/0'/0/4", "84'/0'/0'/1/3", "84'/0'/1'/0/3", "84'/0'/0'/2/3", "84'/0'/0'/0/3'", "84'/0'/0'/0/3/1")) {
            assertEquals(path, PaymentProblem.OTHER_WALLET, problem(claimedAt(normal(), path)))
        }
        // The right place, with another key.
        val vault = vaults[0]
        val otherKey = PaymentMaker(vault).claims(AddressPlace(false, 9))[0].first
        assertEquals(PaymentProblem.OTHER_WALLET, problem(changed(normal(vault)) { claims ->
            listOf(PsbtField(byteArrayOf(6) + otherKey, claims[0].value)) + claims.drop(1)
        }, vault))
        // Without the claim of one signer.
        assertEquals(PaymentProblem.OTHER_WALLET, problem(changed(normal(vault)) { it.drop(1) }, vault))
        // A script that does not fit the address.
        for (wallet in all) for (type in listOf(InputField.REDEEM_SCRIPT, InputField.WITNESS_SCRIPT)) {
            val psbt = normal(wallet).psbt()
            val fields = psbt.inputs[0].all.filter { it.type != type } + PsbtField(byteArrayOf(type.toByte()), byteArrayOf(0x51))
            assertEquals(PaymentProblem.OTHER_WALLET, problem(psbt.withInputs(listOf(PsbtFields(fields))), wallet))
            // Leaving it out hides nothing, because Miftah21 makes its own.
            val without = psbt.withInputs(listOf(PsbtFields(psbt.inputs[0].all.filter { it.type != type })))
            assertNull(problem(without, wallet))
        }
        // One input of somebody else among ours.
        val foreign = PaymentMaker(single(types[0], 5)).input(3, 100_000).pay(friend, 1).psbt()
        val two = PaymentMaker(native).input(3, 100_000).input(4, 100_000).pay(friend, 190_000)
        assertNull(problem(two))
        assertEquals(PaymentProblem.OTHER_WALLET, problem(two.psbt().run { withInputs(listOf(inputs[0], foreign.inputs[0])) }))
    }

    @Test
    fun amounts() {
        val segwit = all.filter { it.keys.scriptAt(AddressPlace(false, 0))!!.isSegwit }
        val legacy = all - segwit.toSet()
        assertTrue(legacy.size >= 2)
        fun one(wallet: SigningWallet, change: PaymentMaker.Input.() -> Unit) =
            PaymentMaker(wallet).input(3, 100_000, change = change).pay(friend, 99_000)
        for (wallet in all) {
            assertNull(problem(one(wallet) { hasPreviousPayment = true; hasPreviousOutput = true }, wallet))
            assertEquals(PaymentProblem.NO_AMOUNT, problem(one(wallet) { hasPreviousPayment = false; hasPreviousOutput = false }, wallet))
            // The two forms do not say the same.
            assertEquals(PaymentProblem.WRONG_PREVIOUS_PAYMENT, problem(one(wallet) {
                hasPreviousPayment = true; hasPreviousOutput = true; claimedAmount = 99_999
            }, wallet))
        }
        for (wallet in legacy) {
            assertEquals(PaymentProblem.NO_PREVIOUS_PAYMENT, problem(one(wallet) { hasPreviousPayment = false; hasPreviousOutput = true }, wallet))
        }
        // The previous payment is another one, or damaged.
        val maker = one(native) { hasPreviousPayment = true }
        val psbt = maker.psbt()
        val previous = psbt.inputs[0].value(0)!!
        val changedAmount = previous.copyOf().also { it[it.size - 4 - 22 - 1 - 8]++ }
        for (wrong in listOf(changedAmount, previous + 0, previous.copyOf(previous.size - 1), ByteArray(0))) {
            val fields = psbt.inputs[0].all.map { if (it.type == 0) PsbtField(it.key, wrong) else it }
            assertEquals(PaymentProblem.WRONG_PREVIOUS_PAYMENT, problem(psbt.withInputs(listOf(PsbtFields(fields)))))
        }
        val short = psbt.inputs[0].all.map { if (it.type == 1) PsbtField(it.key, it.value + 0) else it }
        assertEquals(PaymentProblem.NOT_VALID, problem(psbt.withInputs(listOf(PsbtFields(short)))))
        // More out than in, by one sat.
        assertNull(problem(PaymentMaker(native).input(3, 100_000).pay(friend, 100_000)))
        assertEquals(PaymentProblem.WRONG_AMOUNTS, problem(PaymentMaker(native).input(3, 100_000).pay(friend, 100_001)))
        val most = 21_000_000L * 100_000_000L
        assertEquals(PaymentProblem.WRONG_AMOUNTS, problem(PaymentMaker(native).input(3, most).input(4, 1).pay(friend, 5)))
    }

    @Test
    fun theOrangeNoteOnlyWhenAnAmountIsNotProven() {
        fun two(vararg proven: Boolean) = PaymentMaker(native).apply {
            proven.forEachIndexed { at, isProven -> input(at, 50_000) { hasPreviousPayment = isProven } }
        }.pay(friend, 49_000)
        assertFalse(payment(two(false)).hasUnprovenAmounts)
        assertTrue(payment(two(false, false)).hasUnprovenAmounts)
        assertTrue(payment(two(true, false)).hasUnprovenAmounts)
        assertFalse(payment(two(true, true)).hasUnprovenAmounts)
    }

    /** The trick that the memory stops: the same payment twice, each time with another false amount. */
    @Test
    fun theSameInputWithAnotherAmount() {
        val inputs = SignedInputs()
        val first = payment(PaymentMaker(native).input(1, 50_000).input(2, 50_000) { claimedAmount = 10_000 }.pay(friend, 55_000))
        val second = payment(PaymentMaker(native).input(1, 50_000) { claimedAmount = 10_000 }.input(2, 50_000).pay(friend, 55_000))
        assertFalse(inputs.hasOtherAmount(first))
        inputs.remember(first)
        assertFalse(inputs.hasOtherAmount(first))
        assertTrue(inputs.hasOtherAmount(second))
        // The first amount stays, also after the second try.
        inputs.remember(second)
        assertTrue(inputs.hasOtherAmount(second))
        assertFalse(inputs.hasOtherAmount(payment(PaymentMaker(native).input(3, 7_000).pay(friend, 6_000))))
    }

    @Test
    fun hashTypes() {
        for (wallet in all) {
            for (type in listOf(0, 2, 3, 0x81, 0x82, 0x83, 0x101)) {
                val value = ByteWriter().number(type.toLong(), 4).result()
                val maker = PaymentMaker(wallet).input(3, 100_000) { more += 3 to value }.pay(friend, 99_000)
                assertEquals(PaymentProblem.HASH_TYPE, problem(maker, wallet))
            }
            val all = PaymentMaker(wallet).input(3, 100_000) { more += 3 to byteArrayOf(1, 0, 0, 0) }.pay(friend, 99_000)
            assertNull(problem(all, wallet))
        }
    }

    @Test
    fun signaturesOfOthers() {
        val vault = vaults[0]
        fun with(key: ByteArray, value: ByteArray) = normal(vault).psbt().run {
            withInputs(listOf(PsbtFields(inputs[0].all + PsbtField(byteArrayOf(2) + key, value))))
        }
        val key = PaymentMaker(vault).claims(AddressPlace(false, 3))[0].first
        // It has the right form, but it is not a signature. Right ones are in ApprovalTest.
        assertEquals(PaymentProblem.FALSE_SIGNATURE, problem(with(key, ByteArray(70) + 1), vault))
        assertEquals(PaymentProblem.FALSE_SIGNATURE, problem(with(key, hex("300602010102010101")), vault))
        assertEquals(PaymentProblem.HASH_TYPE, problem(with(key, ByteArray(70) + 3), vault))
        assertEquals(PaymentProblem.FALSE_SIGNATURE, problem(with(key, ByteArray(0)), vault))
        val foreign = PaymentMaker(vault).claims(AddressPlace(false, 4))[0].first
        assertEquals(PaymentProblem.FALSE_SIGNATURE, problem(with(foreign, ByteArray(70) + 1), vault))
    }

    @Test
    fun finishedAndTaproot() {
        for (type in listOf(7, 8)) {
            val maker = PaymentMaker(native).input(3, 100_000) { more += type to byteArrayOf(1) }.pay(friend, 99_000)
            assertEquals(PaymentProblem.COMPLETE, problem(maker))
            assertEquals(WalletClaim.Problem(PaymentProblem.COMPLETE), WalletClaim.of(maker.psbt(), fingerprint))
        }
        val psbt = normal().psbt()
        val taproot = ByteWriter().number(100_000, 8).sizedBytes(byteArrayOf(0x51, 32) + ByteArray(32) { 5 }).result()
        val fields = psbt.inputs[0].all.map { if (it.type == 1) PsbtField(it.key, taproot) else it }
        assertEquals(PaymentProblem.TAPROOT, problem(psbt.withInputs(listOf(PsbtFields(fields)))))
        assertEquals(WalletClaim.Problem(PaymentProblem.TAPROOT), WalletClaim.of(psbt.withInputs(listOf(PsbtFields(fields))), fingerprint))
    }

    @Test
    fun whereMoneyCanGo() {
        // Published addresses of BIP173, BIP350 and older ones, with their scripts.
        val scripts = mapOf(
            "0014751e76e8199196d454941c45d1b3a323f1433bd6" to "bc1qw508d6qejxtdg4y5r3zarvary0c5xw7kv8f3t4",
            "512079be667ef9dcbbac55a06295ce870b07029bfcdb2dce28d959f2815b16f81798" to
                "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0",
            "76a91462e907b15cbf27d5425399ebf6f0fb50ebb88f1888ac" to "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa",
        )
        for ((script, address) in scripts) {
            assertEquals(address, payment(PaymentMaker(native).input(3, 100_000).pay(hex(script), 99_000)).outputs[0].address)
        }
        val unknown = listOf(
            "", "51", "5120" + "11".repeat(31), "0015" + "11".repeat(21), "5220" + "11".repeat(32), "51024e73",
            "76a91462e907b15cbf27d5425399ebf6f0fb50ebb88f1888", "a914" + "11".repeat(20) + "8751", "21" + "02".repeat(33) + "ac",
        )
        for (script in unknown) {
            assertEquals(script, PaymentProblem.UNKNOWN_OUTPUT, problem(PaymentMaker(native).input(3, 100_000).pay(hex(script), 9)))
        }
        val data = PaymentMaker(native).input(3, 100_000).pay(friend, 60_000).pay(hex("6a0548656c6c6f"), 0)
        assertEquals(listOf(OutputUse.LEAVES, OutputUse.DATA), payment(data).outputs.map { it.use })
        assertNull(payment(data).outputs[1].address)
        assertEquals(PaymentProblem.MONEY_IN_DATA, problem(data.pay(hex("6a"), 1)))
    }

    @Test
    fun ownAddresses() {
        for (wallet in all) {
            val maker = PaymentMaker(wallet).input(3, 100_000).own(AddressPlace(false, 99_999), 50_000).change(100_000, 49_000)
            val outputs = payment(maker, wallet).outputs
            assertEquals(listOf(OutputUse.OWN, OutputUse.CHANGE), outputs.map { it.use })
            assertEquals(listOf(false, true), outputs.map { it.isFarAway })
            assertEquals(0L, payment(maker, wallet).leaving)
            // Without a claim nobody can know it, so it counts as money that leaves.
            val silent = PaymentMaker(wallet).input(3, 100_000).pay(maker.script(AddressPlace(true, 7)).output, 99_000)
            assertEquals(OutputUse.LEAVES, payment(silent, wallet).outputs.single().use)
        }
    }

    /** The wallet app says "change", but the address belongs to somebody else. */
    @Test
    fun falseChange() {
        for (wallet in all) {
            val maker = PaymentMaker(wallet).input(3, 100_000)
            val right = maker.claims(AddressPlace(true, 7))
            fun with(script: ByteArray, claims: List<Triple<ByteArray, String, List<PathStep>>>) =
                PaymentMaker(wallet).input(3, 100_000).apply { outputs += PaymentMaker.Output(script, 99_000, claims) }
            assertEquals(PaymentProblem.FALSE_CHANGE, problem(with(friend, right), wallet))
            // Our own address, but another number than the payment says.
            assertEquals(PaymentProblem.FALSE_CHANGE, problem(with(maker.script(AddressPlace(true, 8)).output, right), wallet))
            // Two places at once.
            val two = right + maker.claims(AddressPlace(true, 8))
            assertEquals(PaymentProblem.FALSE_CHANGE, problem(with(maker.script(AddressPlace(true, 7)).output, two), wallet))
            // The right address, with another key.
            val key = maker.claims(AddressPlace(true, 8))[0].first
            val swapped = listOf(Triple(key, right[0].second, right[0].third)) + right.drop(1)
            assertEquals(PaymentProblem.FALSE_CHANGE, problem(with(maker.script(AddressPlace(true, 7)).output, swapped), wallet))
        }
    }

    /** Another account of this card is not false. It leaves this wallet, with a note. */
    @Test
    fun anotherAccountOfThisCard() {
        fun with(claims: List<Triple<ByteArray, String, List<PathStep>>>, wallet: SigningWallet = native) =
            payment(PaymentMaker(wallet).input(3, 100_000).apply { outputs += PaymentMaker.Output(friend, 99_000, claims) }, wallet).outputs.single()
        val key = PaymentMaker(native).claims(AddressPlace(true, 7))[0].first
        for (path in listOf("84'/0'/5'/1/7", "49'/0'/0'/1/7", "84'/0'/0'/2/7", "84'/0'/0'/1/7'", "0/1")) {
            val output = with(listOf(Triple(key, fingerprint.lowercase(), steps(path))))
            assertEquals(OutputUse.LEAVES, output.use)
            assertTrue(path, output.mayBeOwn)
            assertNull(output.place)
        }
        assertFalse(with(listOf(Triple(key, "3442193e", steps("84'/0'/0'/1/7")))).mayBeOwn)
        assertFalse(with(emptyList()).mayBeOwn)
        // Only some keys of the vault: no address of this vault is made like that.
        val vault = vaults.first { it.origins.size > 1 }
        val part = PaymentMaker(vault).input(3, 100_000)
            .apply { outputs += PaymentMaker.Output(friend, 99_000, claims(AddressPlace(true, 7)).drop(1)) }
        assertEquals(PaymentProblem.FALSE_CHANGE, problem(part, vault))
    }

    @Test
    fun theKeysThatComeWithThePayment() {
        for (wallet in all) {
            fun with(fingerprint: String, path: List<PathStep>, key: ByteArray) =
                normal(wallet).apply { global += (byteArrayOf(1) + key) to PaymentMaker.origin(fingerprint, path) }
            val right = wallet.origins[0]
            val key = Base58.decode(right.xpub)!!
            assertNull(problem(with(right.fingerprint, right.path.steps, key), wallet))
            val wrong = key.copyOf().also { it[70]++ }
            assertEquals(PaymentProblem.OTHER_KEYS, problem(with(right.fingerprint, right.path.steps, wrong), wallet))
            assertEquals(PaymentProblem.OTHER_KEYS, problem(with("01020304", right.path.steps, key), wallet))
            assertEquals(PaymentProblem.OTHER_KEYS, problem(with(right.fingerprint, right.path.steps.drop(1), key), wallet))
        }
    }

    @Test
    fun highFees() {
        fun isHigh(input: Long, leaves: Long, own: Long): Boolean {
            val maker = PaymentMaker(native).input(3, input)
            if (leaves > 0) maker.pay(friend, leaves)
            if (own > 0) maker.change(7, own)
            return payment(maker).isFeeHigh
        }
        // 10% of what leaves, without the change.
        assertFalse(isHigh(200_000, leaves = 50_000, own = 145_000))
        assertTrue(isHigh(200_000, leaves = 50_000, own = 144_999))
        // Nothing leaves: 10% of what moves.
        assertFalse(isHigh(110_000, leaves = 0, own = 100_000))
        assertTrue(isHigh(110_001, leaves = 0, own = 100_000))
        // 500 sats for each vB.
        val size = payment(PaymentMaker(native).input(3, 1_000_000_000).pay(friend, 1)).size
        assertFalse(isHigh(1_000_000_000 + 500 * size, leaves = 1_000_000_000, own = 0))
        assertTrue(isHigh(1_000_000_001 + 500 * size, leaves = 1_000_000_000, own = 0))
        assertFalse(payment(PaymentMaker(native).input(3, 100).pay(friend, 100)).isFeeHigh)
    }

    @Test
    fun whenItCanBeSent() {
        fun with(time: Long, sequence: Long, version: Long = 2) = payment(
            PaymentMaker(native).apply { lockTime = time; this.version = version }.input(3, 100_000) { this.sequence = sequence }.pay(friend, 99_000),
        )
        assertNull(with(0, 0xFFFFFFFD).lockTime)
        assertEquals(LockTime.Block(900_000), with(900_000, 0xFFFFFFFE).lockTime)
        assertEquals(LockTime.Block(499_999_999), with(499_999_999, 0).lockTime)
        assertEquals(LockTime.Time(500_000_000), with(500_000_000, 0xFFFFFFFD).lockTime)
        assertNull(with(900_000, 0xFFFFFFFF).lockTime)
        assertEquals(listOf(true, false, false), listOf(0xFFFFFFFD, 0xFFFFFFFE, 0xFFFFFFFF).map { with(1, it).canBeReplaced })
        assertEquals(listOf(true, true, false, false), listOf(1L, 0x400001L, 0L, 0x80000001L).map { with(1, it).mustWait })
        assertFalse(with(1, 1, version = 1).mustWait)
    }

    @Test
    fun nothingEndsUpInALog() {
        val payment = payment(normal())
        val texts = listOf(payment, payment.wallet, payment.psbt, payment.wallet.origins[0], SignedInputs())
        for (item in texts) assertNotNull(Regex("[A-Za-z]+").matchEntire(item.toString()))
    }
}
