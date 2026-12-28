// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Which output of an older payment is spent. [hash] has the byte order of the network, not the one people see. */
data class OutPoint(private val hash: List<Byte>, val number: Long) {
    constructor(hash: ByteArray, number: Long) : this(hash.toList(), number)

    internal val bytes get() = ByteWriter().bytes(hash.toByteArray()).number(number, 4).result()

    fun isFrom(payment: Transaction) = payment.hash.toList() == hash
}

/** [script] is empty in a payment that is not signed yet. */
class TransactionInput(val spends: OutPoint, internal val script: ByteArray, val sequence: Long)

/** [amount] in sats. */
class TransactionOutput(val amount: Long, internal val script: ByteArray) {
    internal fun writeTo(writer: ByteWriter) = writer.number(amount, 8).sizedBytes(script)

    fun isSame(other: TransactionOutput) = amount == other.amount && script.contentEquals(other.script)

    internal companion object {
        /** 21 million bitcoin. */
        const val MAX_AMOUNT = 21_000_000L * 100_000_000L

        fun read(reader: ByteReader): TransactionOutput {
            val amount = reader.number(8)
            if (amount !in 0..MAX_AMOUNT) throw BadData()
            return TransactionOutput(amount, reader.sizedBytes())
        }
    }
}

/** A Bitcoin payment, as the network sees it. */
class Transaction private constructor(
    val version: Long,
    val inputs: List<TransactionInput>,
    val outputs: List<TransactionOutput>,
    val lockTime: Long,
) {
    /** Without the SegWit signatures. They are never part of the [hash]. */
    internal val bytes: ByteArray
        get() {
            val writer = ByteWriter().number(version, 4).size(inputs.size)
            for (input in inputs) writer.bytes(input.spends.bytes).sizedBytes(input.script).number(input.sequence, 4)
            writer.size(outputs.size)
            for (output in outputs) output.writeTo(writer)
            return writer.number(lockTime, 4).result()
        }

    val hash: ByteArray by lazy { Hashes.hash256(bytes) }

    /** As above, with these scripts in the inputs. They are part of the ID, but the SegWit signatures are not. */
    internal fun idWith(scripts: List<ByteArray>): String = Transaction(
        version, inputs.mapIndexed { at, it -> TransactionInput(it.spends, scripts[at], it.sequence) }, outputs, lockTime,
    ).hash.reversed().joinToString("") { "%02x".format(it) }

    internal companion object {
        /**
         * [isSigned]: an older payment, which can hold SegWit signatures. An unsigned one must not have them, and must
         * have at least one input.
         */
        fun read(data: ByteArray, isSigned: Boolean): Transaction {
            val reader = ByteReader(data)
            val version = reader.number(4)
            val hasWitness = isSigned && reader.peek() == 0 && reader.peek(1) == 1
            if (hasWitness) reader.bytes(2)
            val inputs = reader.list(SMALLEST_INPUT) {
                TransactionInput(OutPoint(bytes(32), number(4)), sizedBytes(), number(4))
            }
            val outputs = reader.list(SMALLEST_OUTPUT) { TransactionOutput.read(this) }
            if (hasWitness) inputs.forEach { _ -> reader.list(1) { sizedBytes() } }
            val lockTime = reader.number(4)
            reader.end()
            if (inputs.isEmpty() || outputs.isEmpty()) throw BadData()
            return Transaction(version, inputs, outputs, lockTime)
        }

        private const val SMALLEST_INPUT = 41
        private const val SMALLEST_OUTPUT = 9

        /** [smallest]: what one item needs at least, so a false number cannot fill the memory. */
        private fun <T> ByteReader.list(smallest: Int, item: ByteReader.() -> T): List<T> {
            val count = size()
            if (count > left / smallest) throw BadData()
            return List(count.toInt()) { item() }
        }
    }
}
