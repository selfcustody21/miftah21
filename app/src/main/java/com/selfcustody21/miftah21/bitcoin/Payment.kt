// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** What an output is for the user. */
enum class OutputUse {
    /** To somebody else, as far as Miftah21 can prove. */
    LEAVES,

    /** A change address of the same wallet. */
    CHANGE,

    /** A receive address of the same wallet. */
    OWN,

    /** No money, only data. */
    DATA,
}

class PaymentInput internal constructor(
    val spends: OutPoint,
    val amount: Long,
    val sequence: Long,
    val place: AddressPlace,
    internal val script: OwnScript,
    /** The payment that made this money is there, so the amount cannot be a lie. */
    val isProven: Boolean,
    /** The keys that signed already. */
    internal val signedBy: List<ByteArray>,
    /** Only without the vault: what the payment says about the card's keys. The card must prove it. */
    internal val ownKeys: List<OwnKey> = emptyList(),
)

/** One key that can sign. [fingerprint] and [path] are null when an unknown vault says nothing about this key. */
class Signer internal constructor(val fingerprint: String?, val path: KeyPath?, val hasSigned: Boolean)

internal class OwnKey(val account: KeyPath, val place: AddressPlace, val key: ByteArray) {
    /** [node]: the card's key at [account]. */
    fun isBelow(node: PublicNode) =
        node.child(if (place.isChange) 1 else 0)?.child(place.number)?.publicKey?.contentEquals(key) == true
}

class PaymentOutput internal constructor(
    val amount: Long,
    /** Null only for data. */
    val address: String?,
    val use: OutputUse,
    /** Only for own addresses. */
    val place: AddressPlace? = null,
    /** The payment says that it is another account of this card. Miftah21 has no key to prove it. */
    val mayBeOwn: Boolean = false,
    /** The payment says that it comes back to the vault. Without the vault, Miftah21 cannot prove it. */
    val isClaimed: Boolean = false,
) {
    /** The money is the user's, but the wallet app may not look so far. */
    val isFarAway get() = place != null && place.number >= FAR_AWAY

    companion object {
        const val FAR_AWAY = 100_000
    }
}

/** What Miftah21 itself proved about the change, with the card's key or the vault. Never what the payment says. */
enum class ChangeProof {
    /** All of it returns to the single wallet of the card. */
    SINGLE,

    /** All of it returns to the vault. */
    VAULT,

    /** Nothing says that money returns. */
    NONE,

    /** The payment says that something returns, but at least one address is not proven. */
    NOT_PROVEN,
}

/** In [tenths] of a sat for each vB, only to read. Warnings use the exact numbers. */
data class FeeRate(val tenths: Long, val isExact: Boolean) {
    /** Less than 0.1. */
    val isTiny get() = tenths == 0L

    companion object {
        /** [isEstimated]: the size is not final. */
        fun of(fee: Long, size: Long, isEstimated: Boolean) = when {
            fee * 10 < size -> FeeRate(0, isExact = false)
            else -> FeeRate((fee * 20 + size) / (size * 2), isExact = !isEstimated && fee * 10 % size == 0L)
        }
    }
}

/** From when the payment can be sent. */
sealed interface LockTime {
    /** After the block with this [number]. */
    data class Block(val number: Long) : LockTime {
        /** The phone is offline, so it only guesses the newest block. Rather a little too high than a false warning. */
        override fun isLater(now: Long) = number > KNOWN_BLOCK + (now - KNOWN_TIME) / FASTEST_BLOCK
    }

    /** In [seconds] since 1970. */
    data class Time(val seconds: Long) : LockTime {
        override fun isLater(now: Long) = seconds > now
    }

    /**
     * True when the payment surely has to wait. Many wallet apps write the newest block here, which delays nothing.
     * [now] in seconds since 1970.
     */
    fun isLater(now: Long): Boolean

    private companion object {
        /** Block 800,000 was found on 24 July 2023. */
        const val KNOWN_BLOCK = 800_000L
        const val KNOWN_TIME = 1_690_168_629L

        /** Blocks need about 600 seconds, and a little less while the network grows. */
        const val FASTEST_BLOCK = 580L
    }
}

/** A payment that passed every check of [PaymentCheck]. */
class Payment internal constructor(
    val psbt: Psbt,
    val wallet: SigningWallet,
    val inputs: List<PaymentInput>,
    val outputs: List<PaymentOutput>,
) {
    val leaving get() = receivers.sumOf { it.amount }
    val fee = inputs.sumOf { it.amount } - outputs.sumOf { it.amount }

    /** After signing, in vB. A signature has 71 or 72 bytes, so this can be a little too large. */
    val size = PaymentSize.of(psbt.transaction, inputs)

    /** The real size, in vB. Only when every signature is there, and no other one could be used in its place. */
    private val finalSize: Long?
        get() {
            val signatures = psbt.inputs.map { input -> input.all.filter { it.type == InputField.SIGNATURE }.map { it.value.size } }
            val isFinal = inputs.indices.all { signatures[it].size == inputs[it].script.threshold }
            return if (isFinal) PaymentSize.of(psbt.transaction, inputs, signatures) else null
        }

    val feeRate get() = finalSize.let { FeeRate.of(fee, it ?: size, isEstimated = it == null) }

    /** Everything that leaves, as far as Miftah21 can prove. All of them are always shown. */
    val receivers = outputs.filter { it.use == OutputUse.LEAVES }

    /** Miftah21 made these addresses itself, from the card's key or the vault. */
    val own = outputs.filter { it.use == OutputUse.CHANGE || it.use == OutputUse.OWN }

    /** The own ones that a wallet app may not find again. */
    val farAway = own.filter { it.isFarAway }

    val change: ChangeProof
        get() = when {
            outputs.any { it.isClaimed || it.mayBeOwn } -> ChangeProof.NOT_PROVEN
            own.isEmpty() -> ChangeProof.NONE
            wallet.vault != null -> ChangeProof.VAULT
            else -> ChangeProof.SINGLE
        }

    /** More than 10% of what leaves, or of what moves when nothing leaves. Or a rate that is never needed. */
    val isFeeHigh: Boolean
        get() {
            val compared = if (leaving > 0) leaving else outputs.sumOf { it.amount }
            return fee * 10 > compared || fee > HIGH_RATE * size
        }

    /** The payment does not depend on it when no input says so. */
    val lockTime: LockTime?
        get() {
            val value = psbt.transaction.lockTime
            return when {
                value == 0L || inputs.all { it.sequence == FINAL } -> null
                value < FIRST_TIME -> LockTime.Block(value)
                else -> LockTime.Time(value)
            }
        }

    /** BIP125: the fee can be raised, or the payment replaced, until it is in a block. */
    val canBeReplaced get() = inputs.any { it.sequence < FINAL - 1 }

    /** BIP68: an input must first be old enough. */
    val mustWait get() = psbt.transaction.version >= 2 && inputs.any { it.sequence and NO_WAIT == 0L && it.sequence and 0xFFFF != 0L }

    /**
     * With one SegWit input a false amount makes the signature worthless. With more, two half payments could be put
     * together, and too much would go to the fee.
     */
    val hasUnprovenAmounts get() = inputs.size > 1 && inputs.any { !it.isProven }

    /**
     * Without the vault, only the names in the payment say that all inputs are from the same one. The wallet app writes these
     * names, so they are no proof.
     */
    val mayBeMixed get() = wallet.isUnknown && inputs.size > 1

    /** How many signatures every input has. */
    val signatures get() = inputs.minOf { it.signedBy.size }
    val threshold get() = inputs[0].script.threshold

    /** All keys of the wallet. For an unknown vault, the names come from the payment and are not proven. */
    val signers: List<Signer>
        get() {
            fun PaymentInput.hasFrom(key: ByteArray) = signedBy.any { it.contentEquals(key) }
            if (!wallet.isUnknown) return wallet.origins.mapIndexed { at, origin ->
                Signer(origin.fingerprint, origin.path, inputs.all { it.hasFrom(it.script.keys[at]) })
            }
            val all = inputs.mapIndexed { at, input ->
                val claims = psbt.inputs[at].claims(InputField.KEY)
                input.script.keys.map { key ->
                    val claim = claims.find { it.key.contentEquals(key) }
                    val path = claim?.path?.dropLast(2)?.takeIf { it.size in 1..KeyPath.MAX_STEPS }?.let(::KeyPath)
                    Signer(claim?.fingerprint, path, input.hasFrom(key))
                }
            }
            // Only what every input has. [PaymentCheck] refuses a mix before.
            return all[0].groupBy { it.fingerprint to it.path }.keys.flatMap { name ->
                val same = all.map { input -> input.filter { it.fingerprint to it.path == name } }
                val signed = same.minOf { signers -> signers.count { it.hasSigned } }
                List(same.minOf { it.size }) { Signer(name.first, name.second, hasSigned = it < signed) }
            }
        }

    /**
     * Null when the ID still changes with the signatures: the signature of a Legacy input is part of it. With only SegWit
     * inputs it is final before anybody signs.
     */
    val finalId: String?
        get() {
            if (inputs.any { !it.script.isSegwit }) return null
            // An address that starts with 3 needs its short script in the input.
            return psbt.transaction.idWith(inputs.map { input ->
                input.script.redeem?.let { byteArrayOf(it.size.toByte()) + it } ?: ByteArray(0)
            })
        }

    override fun toString() = "Payment"

    private companion object {
        const val HIGH_RATE = 500L
        const val FINAL = 0xFFFFFFFFL
        const val NO_WAIT = 0x80000000L
        const val FIRST_TIME = 500_000_000L
    }
}

internal object PaymentSize {
    /** With the byte for the hash type. */
    private const val SIGNATURE = 72
    private const val KEY = 33

    /** [signatures]: the size of each one, for every input. Without them, each has the largest size. */
    fun of(transaction: Transaction, inputs: List<PaymentInput>, signatures: List<List<Int>>? = null): Long {
        // BIP141: SegWit signatures count once, and everything else four times.
        var weight = transaction.bytes.size * 4L
        val isSegwit = inputs.any { it.script.isSegwit }
        if (isSegwit) weight += 2
        inputs.forEachIndexed { at, input ->
            val script = input.script
            val witness = script.witness
            // Each with one byte for its length.
            val signed = signatures?.get(at)?.sumOf { 1 + it } ?: (script.threshold * (1 + SIGNATURE))
            // The script inside an address that starts with 3, with its length.
            if (script.isSegwit && script.redeem != null) weight += (1 + script.redeem.size) * 4
            weight += when {
                witness != null -> 2 + signed + sized(witness.size)
                script.isSegwit -> 1 + signed + 1 + KEY
                else -> {
                    val content = if (script.redeem == null) signed + 1 + KEY else
                        1 + signed + pushed(script.redeem.size)
                    // One byte for the empty script is counted already.
                    (sized(content) - 1) * 4 + if (isSegwit) 1 else 0
                }
            }
        }
        return (weight + 3) / 4
    }

    private fun sized(size: Int) = ByteWriter().size(size).result().size + size

    private fun pushed(size: Int) = size + if (size < 0x4C) 1 else if (size < 0x100) 2 else 3
}

/** The amounts that were used for signing since the app was started. Only in memory. */
class SignedInputs {
    private val amounts = mutableMapOf<OutPoint, Long>()

    @Synchronized
    fun hasOtherAmount(payment: Payment) = payment.inputs.any { input -> amounts[input.spends].let { it != null && it != input.amount } }

    @Synchronized
    fun remember(payment: Payment) = payment.inputs.forEach { amounts.putIfAbsent(it.spends, it.amount) }

    override fun toString() = "SignedInputs"

    companion object {
        /**
         * One for the whole app. Android can make the screen again, for example after "Back", while the app goes on in the
         * background, and the amounts must be known then too. They are gone when Android ends the app, and never saved.
         */
        val ofThisApp = SignedInputs()
    }
}
