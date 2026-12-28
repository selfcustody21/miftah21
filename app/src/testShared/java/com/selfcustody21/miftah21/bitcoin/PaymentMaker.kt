// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/**
 * Makes unsigned payments for tests, right ones and wrong ones. Every part can be changed.
 */
class PaymentMaker(private val wallet: SigningWallet) {
    class Input(val place: AddressPlace, val amount: Long) {
        var sequence = 0xFFFFFFFDL

        /** Both ways to say the amount. */
        var hasPreviousPayment = false
        var hasPreviousOutput = true

        /** What the short form says. */
        var claimedAmount = amount
        val more = mutableListOf<Pair<Int, ByteArray>>()

        /** Also changes which payment is spent. */
        var number = 0L
    }

    class Output(val script: ByteArray, val amount: Long, val claims: List<Triple<ByteArray, String, List<PathStep>>> = emptyList())

    val inputs = mutableListOf<Input>()
    val outputs = mutableListOf<Output>()
    val global = mutableListOf<Pair<ByteArray, ByteArray>>()
    var version = 2L
    var lockTime = 0L

    fun input(number: Int, amount: Long, isChange: Boolean = false, change: Input.() -> Unit = {}) = apply {
        inputs += Input(AddressPlace(isChange, number), amount).apply {
            this.number = inputs.size.toLong()
            // Legacy signatures do not cover the amount.
            if (!script(place).isSegwit) {
                hasPreviousPayment = true
                hasPreviousOutput = false
            }
            change()
        }
    }

    fun pay(script: ByteArray, amount: Long) = apply { outputs += Output(script, amount) }

    /** To the wallet itself, with everything that proves it. */
    fun own(place: AddressPlace, amount: Long) = apply { outputs += Output(script(place).output, amount, claims(place)) }

    fun change(number: Int, amount: Long) = own(AddressPlace(true, number), amount)

    fun script(place: AddressPlace) = checkNotNull(wallet.keys.scriptAt(place))

    /** The key, fingerprint and path of every signer. */
    fun claims(place: AddressPlace) = wallet.origins.map { origin ->
        val chain = Xpub.node(origin.xpub)!!.child(if (place.isChange) 1 else 0)!!
        val end = listOf(PathStep(if (place.isChange) 1 else 0, false), PathStep(place.number, false))
        Triple(chain.child(place.number)!!.publicKey, origin.fingerprint, origin.path.steps + end)
    }

    /** A made-up older payment that pays [Input.amount] to the input's address. */
    fun previous(input: Input): ByteArray {
        val at = 1 + (input.number % 2).toInt()
        val writer = ByteWriter().number(2, 4).size(1)
            .bytes(ByteArray(32) { 7 }).number(input.number, 4).size(0).number(0xFFFFFFFF, 4).size(at + 1)
        repeat(at) { writer.number(1_000L + it, 8).sizedBytes(OutputScript.ofSegwit(ByteArray(20))) }
        return writer.number(input.amount, 8).sizedBytes(script(input.place).output).number(0, 4).result()
    }

    fun spends(input: Input) = OutPoint(Hashes.hash256(previous(input)), 1 + input.number % 2)

    fun bytes(): ByteArray {
        val tx = ByteWriter().number(version, 4).size(inputs.size)
        for (input in inputs) tx.bytes(spends(input).bytes).size(0).number(input.sequence, 4)
        tx.size(outputs.size)
        for (output in outputs) tx.number(output.amount, 8).sizedBytes(output.script)
        val unsigned = tx.number(lockTime, 4).result()

        val psbt = ByteWriter().bytes("psbt".toByteArray() + 0xFF.toByte())
        psbt.field(byteArrayOf(0), unsigned)
        global.forEach { (key, value) -> psbt.field(key, value) }
        psbt.size(0)
        for (input in inputs) {
            val script = script(input.place)
            if (input.hasPreviousPayment) psbt.field(byteArrayOf(0), previous(input))
            if (input.hasPreviousOutput) {
                psbt.field(byteArrayOf(1), ByteWriter().number(input.claimedAmount, 8).sizedBytes(script.output).result())
            }
            for ((type, value) in input.more) if (type <= 3) psbt.field(byteArrayOf(type.toByte()), value)
            script.redeem?.let { psbt.field(byteArrayOf(4), it) }
            script.witness?.let { psbt.field(byteArrayOf(5), it) }
            claims(input.place).forEach { psbt.claim(6, it) }
            for ((type, value) in input.more) if (type > 3) psbt.field(byteArrayOf(type.toByte()), value)
            psbt.size(0)
        }
        for (output in outputs) {
            output.claims.forEach { psbt.claim(2, it) }
            psbt.size(0)
        }
        return psbt.result()
    }

    fun psbt() = (Psbt.parse(bytes()) as PsbtResult.Valid).psbt

    private fun ByteWriter.field(key: ByteArray, value: ByteArray) = sizedBytes(key).sizedBytes(value)

    private fun ByteWriter.claim(type: Int, claim: Triple<ByteArray, String, List<PathStep>>) =
        field(byteArrayOf(type.toByte()) + claim.first, origin(claim.second, claim.third))

    companion object {
        fun origin(fingerprint: String, path: List<PathStep>): ByteArray {
            val writer = ByteWriter().bytes(fingerprint.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
            for (step in path) writer.number(step.number.toLong() or if (step.hardened) 0x80000000L else 0L, 4)
            return writer.result()
        }
    }
}
