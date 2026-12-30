// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin


/** One signature that the card must make. */
class ToSign internal constructor(val input: Int, val path: KeyPath, internal val publicKey: ByteArray, internal val hash: ByteArray) {
    /** [key] as a card shows it: 65 bytes, not compressed. */
    fun isKey(key: ByteArray) =
        key.size == 65 && key[0] == 4.toByte() && (byteArrayOf(if (key[64].toInt() and 1 == 0) 2 else 3) + key.copyOfRange(1, 33)).contentEquals(publicKey)

    /** Checks what the card gave back. */
    fun isRight(der: ByteArray) = Signature.read(der)?.isRight(publicKey, hash) == true

    override fun toString() = "ToSign"
}

sealed interface ApprovalResult {
    data class Valid(val approval: Approval) : ApprovalResult
    data class Invalid(val problem: PaymentProblem) : ApprovalResult
}

/** What is compared before a signed payment is shown. */
enum class Compared { ADDRESSES, AMOUNTS, FEE, CHANGE, INPUTS }

/** Everything that the user saw and said yes to. Two payments with the same facts do the same. */
data class PaymentFacts(
    val version: Long,
    val lockTime: Long,
    val inputs: List<Input>,
    val outputs: List<Output>,
    val leaving: Long,
    val fee: Long,
) {
    data class Input(val spends: OutPoint, val amount: Long, val sequence: Long, val place: AddressPlace)
    data class Output(val script: List<Byte>, val amount: Long, val address: String?, val use: OutputUse, val place: AddressPlace?)

    override fun toString() = "PaymentFacts"

    /** What is really the same here and in [other]. Change only when there is some. */
    internal fun sameIn(other: PaymentFacts): Set<Compared> {
        fun PaymentFacts.own() = outputs.filter { it.place != null }.map { Triple(it.script, it.use, it.place) }
        return Compared.entries.filterTo(mutableSetOf()) { what ->
            when (what) {
                Compared.ADDRESSES -> outputs.map { it.script to it.address } == other.outputs.map { it.script to it.address }
                Compared.AMOUNTS -> outputs.map { it.amount } == other.outputs.map { it.amount } && leaving == other.leaving
                Compared.FEE -> fee == other.fee
                Compared.CHANGE -> own().isNotEmpty() && own() == other.own()
                Compared.INPUTS -> inputs == other.inputs
            }
        }
    }

    companion object {
        fun of(payment: Payment): PaymentFacts {
            val transaction = payment.psbt.transaction
            return PaymentFacts(
                transaction.version, transaction.lockTime,
                payment.inputs.map { Input(it.spends, it.amount, it.sequence, it.place) },
                payment.outputs.mapIndexed { at, it ->
                    Output(transaction.outputs[at].script.toList(), it.amount, it.address, it.use, it.place)
                },
                payment.leaving, payment.fee,
            )
        }
    }
}

/**
 * The exact copy of what the user approved. It cannot be changed any more. The hashes for the card come only from here,
 * and the signed payment is compared with it before anybody can see its QR code.
 */
class Approval private constructor(
    val payment: Payment,
    val toSign: List<ToSign>,
    private val approved: ByteArray,
    private val facts: PaymentFacts,
    private val fingerprint: String,
) {
    /**
     * Puts the [signatures] of the card in, one for each of [toSign] in the same order, and checks everything again.
     * Null when anything is not as approved. Then nothing of it may be used.
     */
    fun finish(signatures: List<ByteArray>): SignedPayment? = finish(signatures) { it }

    /** [onTheWay] changes the QR parts, to prove in tests that every change is found. */
    internal fun finish(signatures: List<ByteArray>, onTheWay: (List<String>) -> List<String>): SignedPayment? {
        if (signatures.size != toSign.size) return null
        val fields = payment.psbt.inputs.toMutableList()
        toSign.forEachIndexed { at, wanted ->
            val signature = Signature.read(signatures[at])?.takeIf { it.isRight(wanted.publicKey, wanted.hash) } ?: return null
            val added = PsbtField(byteArrayOf(InputField.SIGNATURE.toByte()) + wanted.publicKey, signature.bytes)
            fields[wanted.input] = with(fields[wanted.input], added)
        }
        val signed = payment.psbt.withInputs(fields).bytes
        val codes = QrType.entries.associateWith { type ->
            QrSize.entries.associateWith { size ->
                val parts = QrWriter.parts(signed, type, size)
                if (parts.isEmpty()) parts else onTheWay(parts).ifEmpty { return null }
            }
        }
        // Every QR code of every type is read back, like a new scan.
        val read = codes.values.flatMap { it.values }.filter { it.isNotEmpty() }.map { read(it) ?: return null }
        val checked = check(read[0]) ?: return null
        if (read.any { !it.bytes.contentEquals(signed) }) return null
        return SignedPayment(checked, codes, facts.sameIn(PaymentFacts.of(checked)))
    }

    /**
     * All keys of the wallet that are said to be from this card, not only the one that signs. The card must have every one of
     * them before it gets anything to sign. Empty when the vault is not known: see [claimedKeys].
     */
    val ownOrigins = payment.wallet.origins.filter { it.fingerprint.equals(fingerprint, ignoreCase = true) }

    /** The same without the vault, from all inputs: the keys that the payment says are from this card, by their account. */
    internal val claimedKeys: Map<KeyPath, List<OwnKey>> = payment.inputs.flatMap { it.ownKeys }.groupBy { it.account }

    /** The key that this approval signs with. */
    fun isSigner(signer: Signer): Boolean =
        signer.fingerprint.equals(fingerprint, ignoreCase = true) && signer.path?.steps == toSign[0].path.steps.dropLast(2)

    private fun read(parts: List<String>): Psbt? {
        val reader = AnimatedPsbt()
        // Some types want to see every part once more.
        val last = (parts + parts).firstNotNullOfOrNull { reader.add(it) as? PsbtScan.Finished }
        return (last?.result as? PsbtResult.Valid)?.psbt
    }

    /** Compares what came out with the approved copy. */
    private fun check(psbt: Psbt): Payment? {
        // This also checks every signature again, also those of other signers.
        val read = (PaymentCheck.check(psbt, payment.wallet, fingerprint) as? PaymentResult.Valid)?.payment ?: return null
        if (PaymentFacts.of(read) != facts) return null
        // Without our own signatures it must be the approved payment, byte for byte.
        val fields = psbt.inputs.toMutableList()
        for (wanted in toSign) {
            val (ours, others) = fields[wanted.input].all.partition {
                it.type == InputField.SIGNATURE && it.about.contentEquals(wanted.publicKey)
            }
            if (ours.size != 1) return null
            fields[wanted.input] = PsbtFields(others)
        }
        return read.takeIf { psbt.withInputs(fields).bytes.contentEquals(approved) }
    }

    override fun toString() = "Approval"

    companion object {
        /** What one signature adds to a payment, at most. */
        private const val ONE_SIGNATURE = 1 + 34 + 1 + 73

        /** [reviewed]: the payment as it was on the screen. [fingerprint] of the card that will sign. */
        fun of(reviewed: Payment, fingerprint: String): ApprovalResult {
            val approved = reviewed.psbt.bytes
            // Everything is read and checked again, from the bytes that will be signed.
            val psbt = (Psbt.parse(approved) as? PsbtResult.Valid)?.psbt ?: return invalid(PaymentProblem.NOT_VALID)
            val payment = when (val result = PaymentCheck.check(psbt, reviewed.wallet, fingerprint)) {
                is PaymentResult.Valid -> result.payment
                is PaymentResult.Invalid -> return invalid(result.problem)
            }
            val facts = PaymentFacts.of(payment)
            if (facts != PaymentFacts.of(reviewed)) return invalid(PaymentProblem.NOT_VALID)
            if (payment.signatures >= payment.threshold) return invalid(PaymentProblem.COMPLETE)
            if (payment.wallet.isUnknown) return withoutVault(payment, approved, facts, fingerprint)
            val origins = payment.wallet.origins.withIndex().filter { it.value.fingerprint.equals(fingerprint, ignoreCase = true) }
            if (origins.isEmpty()) return invalid(PaymentProblem.OTHER_CARD)
            // A vault can have two keys of one card. The first one that did not sign yet is used.
            for ((at, origin) in origins) {
                val toSign = missing(payment, { it.script.keys[at] }, { origin.path })
                if (toSign.isEmpty()) continue
                if (isTooLarge(approved, toSign)) return invalid(PaymentProblem.TOO_LARGE)
                return ApprovalResult.Valid(Approval(payment, toSign, approved, facts, fingerprint))
            }
            return invalid(PaymentProblem.ALREADY_SIGNED)
        }

        private fun withoutVault(payment: Payment, approved: ByteArray, facts: PaymentFacts, fingerprint: String): ApprovalResult {
            for (at in payment.inputs[0].ownKeys.indices) {
                val toSign = missing(payment, { it.ownKeys[at].key }, { it.ownKeys[at].account }, { it.ownKeys[at].place })
                if (toSign.isEmpty()) continue
                if (isTooLarge(approved, toSign)) return invalid(PaymentProblem.TOO_LARGE)
                return ApprovalResult.Valid(Approval(payment, toSign, approved, facts, fingerprint))
            }
            return invalid(PaymentProblem.ALREADY_SIGNED)
        }

        private fun isTooLarge(approved: ByteArray, toSign: List<ToSign>) =
            approved.size + toSign.size * ONE_SIGNATURE > Psbt.MAX_LENGTH

        private fun invalid(problem: PaymentProblem) = ApprovalResult.Invalid(problem)

        /** The inputs that still need a signature of one key of the wallet. */
        private fun missing(
            payment: Payment,
            keyOf: (PaymentInput) -> ByteArray,
            account: (PaymentInput) -> KeyPath,
            placeOf: (PaymentInput) -> AddressPlace = { it.place },
        ) = payment.inputs.withIndex().mapNotNull { (number, input) ->
            val key = keyOf(input)
            val isDone = input.signedBy.size >= input.script.threshold || input.signedBy.any { it.contentEquals(key) }
            if (isDone) return@mapNotNull null
            val place = placeOf(input)
            val end = listOf(PathStep(if (place.isChange) 1 else 0, false), PathStep(place.number, false))
            ToSign(number, KeyPath(account(input).steps + end), key, SigHash.of(payment.psbt.transaction, number, input.script, input.amount))
        }

        /** Next to the other signatures. The order of all other entries stays. */
        private fun with(fields: PsbtFields, added: PsbtField): PsbtFields {
            val at = fields.all.indexOfLast { it.type <= InputField.SIGNATURE } + 1
            return PsbtFields(fields.all.take(at) + added + fields.all.drop(at))
        }
    }
}

/** How much is in one picture of the animated QR code. */
enum class QrSize(internal val partLength: Int) { SMALL(50), MEDIUM(100), LARGE(200) }

/** A signed payment that is exactly what the user approved, except for the new signatures. */
class SignedPayment internal constructor(
    val payment: Payment,
    private val codes: Map<QrType, Map<QrSize, List<String>>>,
    /** What was compared with the approved payment, and is the same. */
    val compared: Set<Compared>,
) {
    /** One type is only for small payments, because everything must be in one QR code. */
    val types: List<QrType> = QrType.entries.filter { codes.getValue(it).getValue(QrSize.SMALL).isNotEmpty() }

    /** The QR code, or the parts of the animated one. */
    fun parts(size: QrSize, type: QrType = QrType.UR): List<String> = codes.getValue(type).getValue(size)

    val isComplete get() = payment.signatures >= payment.threshold

    /** Of the signed payment itself, and only when it was really compared. */
    val change: ChangeProof
        get() = payment.change.takeIf { payment.own.isEmpty() || Compared.CHANGE in compared } ?: ChangeProof.NOT_PROVEN

    override fun toString() = "SignedPayment"
}
