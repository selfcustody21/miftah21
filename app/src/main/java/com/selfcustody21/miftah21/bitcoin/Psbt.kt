// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Why a payment cannot be read or signed. Every one has its own text on the screen. */
enum class PaymentProblem {
    /** Another kind of QR code. */
    NOT_A_PAYMENT,

    /** It holds a seed or a private key. */
    SECRET,
    DAMAGED,

    /** Parts of different QR codes. */
    MIXED,
    TOO_LARGE,

    /** PSBT version 2 or newer. */
    NEW_VERSION,
    TAPROOT,

    /** Silent payments, MuSig2, a signed message and other things that change what a signature means. */
    SPECIAL,

    /** It has the form of a payment, but breaks the rules. */
    NOT_VALID,
    TESTNET,

    /** All signatures are there. */
    COMPLETE,

    /** A transaction that is ready to send, so nothing in it can be signed. */
    FINISHED,

    /** One of the inputs is not from this card or vault. */
    OTHER_WALLET,

    /** The wallet app does not know from which card a key is. */
    NO_FINGERPRINT,

    /** The key of a single wallet is at a place that no standard says. */
    OTHER_PATH,

    /** It uses keys of a saved vault, but something about the vault is different. */
    CHANGED_VAULT,

    /** The vault that was scanned for it looks like a saved one, but something is different. */
    DIFFERENT_VAULT,

    /** Everything fits, but a key of the saved vault has a path that is too long for a card. */
    LONG_PATH,

    /** The keys in the payment are not the keys of the vault. */
    OTHER_KEYS,
    HASH_TYPE,
    NO_AMOUNT,

    /** A Legacy payment, without the payments that it spends. */
    NO_PREVIOUS_PAYMENT,
    WRONG_PREVIOUS_PAYMENT,

    /** More goes out than comes in. */
    WRONG_AMOUNTS,

    /** The same input was signed before, with another amount. */
    CHANGED_AMOUNT,

    /** No address can show where the money goes. */
    UNKNOWN_OUTPUT,

    /** Money in an output that nobody can ever spend. */
    MONEY_IN_DATA,
    FALSE_CHANGE,
    FALSE_SIGNATURE,

    /** The card is not one of the vault's signers. */
    OTHER_CARD,
    ALREADY_SIGNED,
}

sealed interface PsbtResult {
    data class Valid(val psbt: Psbt) : PsbtResult
    data class Invalid(val problem: PaymentProblem) : PsbtResult
}

/** One entry of a PSBT. The first byte of [key] says what it is. */
internal class PsbtField(val key: ByteArray, val value: ByteArray) {
    val type get() = key[0].toInt() and 0xFF

    /** What follows the type, often a public key. */
    val about get() = key.copyOfRange(1, key.size)

    fun isSame(other: PsbtField) = key.contentEquals(other.key) && value.contentEquals(other.value)
}

/** Where a wallet app says that a key comes from. It is only a claim. */
internal class KeyClaim(val key: ByteArray, val fingerprint: String, val path: List<PathStep>)

/** The entries that belong together. */
internal class PsbtFields(val all: List<PsbtField>) {
    fun value(type: Int) = all.find { it.type == type }?.value

    fun allOf(type: Int) = all.filter { it.type == type }

    fun has(type: Int) = all.any { it.type == type }

    /** Fingerprint (4 bytes) and path (4 bytes for each step, the lowest first). */
    fun claims(type: Int) = allOf(type).map { field ->
        val steps = List(field.value.size / 4 - 1) { at ->
            val step = ByteReader(field.value.copyOfRange(4 + at * 4, 8 + at * 4)).number(4).toInt()
            PathStep(step and Int.MAX_VALUE, hardened = step < 0)
        }
        KeyClaim(field.about, field.value.take(4).joinToString("") { "%02x".format(it) }, steps)
    }

    fun writeTo(writer: ByteWriter) {
        for (field in all) writer.sizedBytes(field.key).sizedBytes(field.value)
        writer.size(0)
    }

    internal companion object {
        fun read(reader: ByteReader): PsbtFields {
            val all = mutableListOf<PsbtField>()
            val keys = mutableSetOf<List<Byte>>()
            while (true) {
                val key = reader.sizedBytes()
                if (key.isEmpty()) return PsbtFields(all)
                if (!keys.add(key.toList())) throw BadData()
                all += PsbtField(key, reader.sizedBytes())
            }
        }
    }
}

/**
 * A payment that is not completely signed yet (BIP174, version 0). This only reads it, and believes nothing: what the
 * wallet app says about it is checked elsewhere. Entries that Miftah21 does not know stay as they are. Entries that change
 * what a signature means are refused.
 */
class Psbt private constructor(
    val transaction: Transaction,
    internal val global: PsbtFields,
    internal val inputs: List<PsbtFields>,
    internal val outputs: List<PsbtFields>,
) {
    val bytes: ByteArray
        get() {
            val writer = ByteWriter().bytes(MAGIC)
            (listOf(global) + inputs + outputs).forEach { it.writeTo(writer) }
            return writer.result()
        }

    /** The same payment with other input entries. Only for adding signatures. */
    internal fun withInputs(fields: List<PsbtFields>) = Psbt(transaction, global, fields, outputs)

    /** Never the content, so it cannot end up in a log by mistake. */
    override fun toString() = "Psbt"

    companion object {
        /** A payment with 100 inputs of a large vault fits. */
        const val MAX_LENGTH = 128 * 1024
        const val MAX_INPUTS = 100
        const val MAX_OUTPUTS = 100

        /** "psbt", and a byte that no text has. */
        private val MAGIC = "psbt".toByteArray() + 0xFF.toByte()

        /** Only the start is checked. */
        fun isOne(data: ByteArray) = data.size >= MAGIC.size && data.copyOf(MAGIC.size).contentEquals(MAGIC)

        fun parse(data: ByteArray): PsbtResult = when {
            data.size > MAX_LENGTH -> PsbtResult.Invalid(PaymentProblem.TOO_LARGE)
            !isOne(data) ->
                PsbtResult.Invalid(PaymentProblem.NOT_A_PAYMENT)
            else -> try {
                read(ByteReader(data).apply { bytes(MAGIC.size.toLong()) })
            } catch (_: BadData) {
                PsbtResult.Invalid(PaymentProblem.NOT_VALID)
            }
        }

        private fun read(reader: ByteReader): PsbtResult {
            val global = PsbtFields.read(reader)
            GlobalField.problemIn(global)?.let { return PsbtResult.Invalid(it) }
            val transaction = Transaction.read(global.value(GlobalField.TRANSACTION) ?: throw BadData(), isSigned = false)
            if (transaction.version !in 1..3) throw BadData()
            if (transaction.inputs.size > MAX_INPUTS || transaction.outputs.size > MAX_OUTPUTS) {
                return PsbtResult.Invalid(PaymentProblem.TOO_LARGE)
            }
            // The same money twice, or signatures where they must not be.
            if (transaction.inputs.map { it.spends }.toSet().size != transaction.inputs.size) throw BadData()
            if (transaction.inputs.any { it.script.isNotEmpty() }) throw BadData()
            // No single amount is above 21 million bitcoin, so 100 of them always fit in the sum.
            if (transaction.outputs.sumOf { it.amount } > TransactionOutput.MAX_AMOUNT) throw BadData()
            val inputs = List(transaction.inputs.size) { PsbtFields.read(reader) }
            val outputs = List(transaction.outputs.size) { PsbtFields.read(reader) }
            reader.end()
            inputs.firstNotNullOfOrNull(InputField::problemIn)?.let { return PsbtResult.Invalid(it) }
            outputs.firstNotNullOfOrNull(OutputField::problemIn)?.let { return PsbtResult.Invalid(it) }
            return PsbtResult.Valid(Psbt(transaction, global, inputs, outputs))
        }
    }
}

private const val COMPRESSED_KEY = 33

/** A path of the form that BIP174 wants: the fingerprint, then whole steps. */
private fun PsbtField.isClaim() = about.size == COMPRESSED_KEY && value.size % 4 == 0 && value.size in 4..1024

/** The entry types of BIP174 and the later BIPs. */
internal object GlobalField {
    const val TRANSACTION = 0x00
    const val XPUB = 0x01
    private val VERSION_2 = 0x02..0x06
    private const val XPUB_LENGTH = 78

    /** Shares and proofs of silent payments, and a message to sign. */
    private val SPECIAL = 0x07..0x09
    private const val VERSION = 0xFB

    fun problemIn(fields: PsbtFields): PaymentProblem? {
        fields.value(VERSION)?.let {
            if (it.size != 4) throw BadData()
            if (ByteReader(it).number(4) != 0L) return PaymentProblem.NEW_VERSION
        }
        for (field in fields.all) when (field.type) {
            in VERSION_2 -> return PaymentProblem.NEW_VERSION
            in SPECIAL -> return PaymentProblem.SPECIAL
            TRANSACTION, VERSION -> if (field.about.isNotEmpty()) throw BadData()
            XPUB -> if (field.about.size != XPUB_LENGTH || field.value.size % 4 != 0 || field.value.size !in 4..1024) throw BadData()
        }
        return null
    }
}

internal object InputField {
    const val PREVIOUS_PAYMENT = 0x00
    const val PREVIOUS_OUTPUT = 0x01
    const val SIGNATURE = 0x02
    const val HASH_TYPE = 0x03
    const val REDEEM_SCRIPT = 0x04
    const val WITNESS_SCRIPT = 0x05
    const val KEY = 0x06
    const val FINAL_SCRIPT = 0x07
    const val FINAL_WITNESS = 0x08
    private val VERSION_2 = 0x0E..0x12
    private val TAPROOT = 0x13..0x18

    /** A proof of reserves, secrets for special scripts, MuSig2, and silent payments. */
    private val SPECIAL = (0x09..0x0D) + (0x1A..0x20)

    fun problemIn(fields: PsbtFields): PaymentProblem? {
        for (field in fields.all) when (field.type) {
            in VERSION_2 -> return PaymentProblem.NEW_VERSION
            in TAPROOT -> return PaymentProblem.TAPROOT
            in SPECIAL -> return PaymentProblem.SPECIAL
            PREVIOUS_PAYMENT, PREVIOUS_OUTPUT, REDEEM_SCRIPT, WITNESS_SCRIPT, FINAL_SCRIPT, FINAL_WITNESS ->
                if (field.about.isNotEmpty()) throw BadData()
            HASH_TYPE -> if (field.about.isNotEmpty() || field.value.size != 4) throw BadData()
            SIGNATURE -> if (field.about.size != COMPRESSED_KEY) throw BadData()
            KEY -> if (!field.isClaim()) throw BadData()
        }
        return null
    }
}

internal object OutputField {
    const val REDEEM_SCRIPT = 0x00
    const val WITNESS_SCRIPT = 0x01
    const val KEY = 0x02
    private val VERSION_2 = 0x03..0x04
    private val SILENT_PAYMENT = 0x09..0x0A

    fun problemIn(fields: PsbtFields): PaymentProblem? {
        for (field in fields.all) when (field.type) {
            in VERSION_2 -> return PaymentProblem.NEW_VERSION
            in SILENT_PAYMENT -> return PaymentProblem.SPECIAL
            REDEEM_SCRIPT, WITNESS_SCRIPT -> if (field.about.isNotEmpty()) throw BadData()
            KEY -> if (!field.isClaim()) throw BadData()
        }
        return null
    }
}
