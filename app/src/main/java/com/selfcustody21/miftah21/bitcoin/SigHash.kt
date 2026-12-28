// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** What a signature is really about. Only SIGHASH_ALL: the signature covers all inputs and all outputs. */
internal object SigHash {
    const val ALL = 1

    /** The 32 bytes that the card signs for the input number [at]. */
    fun of(payment: Transaction, at: Int, script: OwnScript, amount: Long): ByteArray =
        if (script.isSegwit) segwit(payment, at, script, amount) else legacy(payment, at, script)

    /** BIP143. The amount is inside, so a false one makes the signature worthless. */
    private fun segwit(payment: Transaction, at: Int, script: OwnScript, amount: Long): ByteArray {
        val spends = ByteWriter()
        val sequences = ByteWriter()
        for (input in payment.inputs) {
            spends.bytes(input.spends.bytes)
            sequences.number(input.sequence, 4)
        }
        val outputs = ByteWriter()
        for (output in payment.outputs) output.writeTo(outputs)
        val input = payment.inputs[at]
        return Hashes.hash256(
            ByteWriter().number(payment.version, 4)
                .bytes(Hashes.hash256(spends.result())).bytes(Hashes.hash256(sequences.result()))
                .bytes(input.spends.bytes).sizedBytes(script.signed).number(amount, 8).number(input.sequence, 4)
                .bytes(Hashes.hash256(outputs.result())).number(payment.lockTime, 4).number(ALL.toLong(), 4).result(),
        )
    }

    /** The old way: the whole payment, with the script in the place of this input's signature. */
    private fun legacy(payment: Transaction, at: Int, script: OwnScript): ByteArray {
        val writer = ByteWriter().number(payment.version, 4).size(payment.inputs.size)
        payment.inputs.forEachIndexed { number, input ->
            writer.bytes(input.spends.bytes).sizedBytes(if (number == at) script.signed else ByteArray(0)).number(input.sequence, 4)
        }
        writer.size(payment.outputs.size)
        for (output in payment.outputs) output.writeTo(writer)
        return Hashes.hash256(writer.number(payment.lockTime, 4).number(ALL.toLong(), 4).result())
    }
}
