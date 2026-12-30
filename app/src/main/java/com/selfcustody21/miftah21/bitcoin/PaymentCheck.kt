// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

sealed interface PaymentResult {
    data class Valid(val payment: Payment) : PaymentResult
    data class Invalid(val problem: PaymentProblem) : PaymentResult
}

/**
 * Finds out what a payment really does. The card signs everything it gets and cannot show anything, so this is the only
 * protection. It uses only the wallet's own keys, and the amounts and scripts that will be signed. What the payment
 * says about itself is either proven here or refused.
 */
object PaymentCheck {
    private class Refused(val problem: PaymentProblem) : Exception()

    private const val ALL = 1L
    private const val HASH_TYPE_ALL = 1.toByte()
    private const val NO_FINGERPRINT = "00000000"
    private val WITH_COIN = setOf(44, 48, 49, 84, 86)

    /** [fingerprint] of the card, to recognize its other accounts. */
    fun check(psbt: Psbt, wallet: SigningWallet, fingerprint: String): PaymentResult = try {
        val card = fingerprint.lowercase()
        if (!wallet.isUnknown) checkKeys(psbt, wallet)
        val inputs = psbt.inputs.mapIndexed { at, fields ->
            val input = psbt.transaction.inputs[at]
            if (wallet.isUnknown) unknownInput(input, fields, card) else input(input, fields, wallet)
        }
        if (wallet.isUnknown) checkSameVault(psbt, inputs)
        checkSignatures(psbt, inputs)
        val outputs = psbt.outputs.mapIndexed { at, fields ->
            output(psbt.transaction.outputs[at], fields, wallet, card)
        }
        val total = inputs.sumOf { it.amount }
        if (total > TransactionOutput.MAX_AMOUNT || outputs.sumOf { it.amount } > total) throw Refused(PaymentProblem.WRONG_AMOUNTS)
        // The last one, so that it is only said about a payment that is really from this vault.
        if (wallet.vault?.fitsCard == false) throw Refused(PaymentProblem.LONG_PATH)
        PaymentResult.Valid(Payment(psbt, wallet, inputs, outputs))
    } catch (refused: Refused) {
        PaymentResult.Invalid(refused.problem)
    }

    /**
     * Without the vault, this is all that says that every input is from the same one: the same rule and type, and the same
     * names for all keys. It finds a mix, but it proves nothing, because the wallet app writes the names.
     */
    private fun checkSameVault(psbt: Psbt, inputs: List<PaymentInput>) {
        val forms = inputs.mapIndexed { at, input ->
            val claims = psbt.inputs[at].claims(InputField.KEY)
            val names = input.script.keys.map { key ->
                // Null when the payment says nothing about a key. Then it must be so in every input.
                claims.find { it.key.contentEquals(key) }?.let { it.fingerprint + it.path.dropLast(2) }
            }
            with(input.script) { listOf(threshold, redeem == null, witness == null, names.sortedBy { it.orEmpty() }) }
        }
        // One place of one vault has only one script.
        val scripts = inputs.flatMap { input -> input.ownKeys.map { (it.account to it.place) to input.script.output.toList() } }
        val isMixed = forms.distinct().size > 1 || scripts.groupBy({ it.first }, { it.second }).values.any { it.distinct().size > 1 }
        if (isMixed) throw Refused(PaymentProblem.OTHER_WALLET)
    }

    /** What is wrong with an input, whatever wallet it is from. */
    internal fun problemBefore(input: PsbtFields): PaymentProblem? = when {
        input.has(InputField.FINAL_SCRIPT) || input.has(InputField.FINAL_WITNESS) -> PaymentProblem.COMPLETE
        input.claims(InputField.KEY).any { it.path.size > 1 && it.path[0].number in WITH_COIN && it.path[1].number == 1 } ->
            PaymentProblem.TESTNET
        input.value(InputField.HASH_TYPE)?.let { ByteReader(it).number(4) } !in listOf(null, ALL) -> PaymentProblem.HASH_TYPE
        // Checked again with the amounts. Here it only gives a better answer than "another wallet".
        input.value(InputField.PREVIOUS_OUTPUT)?.let(::isTaproot) == true -> PaymentProblem.TAPROOT
        // Wallet apps write zeros when they do not know it.
        input.claims(InputField.KEY).any { it.fingerprint == NO_FINGERPRINT } -> PaymentProblem.NO_FINGERPRINT
        else -> null
    }

    private fun isTaproot(output: ByteArray) = try {
        OutputScript.read(readOutput(output).script) is OutputTarget.Taproot
    } catch (_: BadData) {
        false
    }

    /** Extended keys that come with the payment must make the same addresses as those of the wallet. */
    private fun checkKeys(psbt: Psbt, wallet: SigningWallet) {
        for (claim in psbt.global.claims(GlobalField.XPUB)) {
            val isKnown = wallet.origins.any {
                it.fingerprint == claim.fingerprint && it.path.steps == claim.path && it.hasSameKey(claim)
            }
            if (!isKnown) throw Refused(PaymentProblem.OTHER_KEYS)
        }
    }

    private fun input(input: TransactionInput, fields: PsbtFields, wallet: SigningWallet): PaymentInput {
        problemBefore(fields)?.let { throw Refused(it) }
        val (spent, isProven) = spent(input, fields)
        if (OutputScript.read(spent.script) is OutputTarget.Taproot) throw Refused(PaymentProblem.TAPROOT)
        val claims = fields.claims(InputField.KEY)
        val place = claimed(claims, wallet).singleOrNull() ?: throw Refused(PaymentProblem.OTHER_WALLET)
        val script = wallet.keys.scriptAt(place) ?: throw Refused(PaymentProblem.OTHER_WALLET)
        val isOwn = script.output.contentEquals(spent.script) && areRight(claims, wallet, script) &&
            fields.isEmptyOr(InputField.REDEEM_SCRIPT, script.redeem) && fields.isEmptyOr(InputField.WITNESS_SCRIPT, script.witness)
        if (!isOwn) throw Refused(PaymentProblem.OTHER_WALLET)
        return PaymentInput(input.spends, spent.amount, input.sequence, place, script, isProven, signedBy(fields, script, isProven))
    }

    /**
     * An input of a vault that Miftah21 does not know. Its script must be exactly what the money needs, so the signature
     * and the threshold are not a lie. Only the claims about the card's own key are used, and the card must prove them.
     */
    private fun unknownInput(input: TransactionInput, fields: PsbtFields, card: String): PaymentInput {
        problemBefore(fields)?.let { throw Refused(it) }
        val (spent, isProven) = spent(input, fields)
        if (OutputScript.read(spent.script) is OutputTarget.Taproot) throw Refused(PaymentProblem.TAPROOT)
        val redeem = fields.value(InputField.REDEEM_SCRIPT)
        val witness = fields.value(InputField.WITNESS_SCRIPT)
        val segwit = witness?.let { OutputScript.ofSegwit(Hashes.sha256(it)) }
        if (redeem != null && segwit != null && !redeem.contentEquals(segwit)) throw Refused(PaymentProblem.NOT_VALID)
        val output = redeem?.let(OutputScript::ofScript) ?: segwit ?: throw Refused(PaymentProblem.NOT_VALID)
        if (!output.contentEquals(spent.script)) throw Refused(PaymentProblem.NOT_VALID)
        val multisig = Multisig.read(witness ?: redeem!!) ?: throw Refused(PaymentProblem.SPECIAL)
        val script = OwnScript(output, multisig.keys, multisig.threshold, redeem, witness)
        val claims = fields.claims(InputField.KEY)
        if (claims.any { claim -> script.keys.none { it.contentEquals(claim.key) } }) throw Refused(PaymentProblem.NOT_VALID)
        val own = claims.filter { it.fingerprint == card }.map { claim ->
            val end = place(claim.path.takeLast(2)) ?: throw Refused(PaymentProblem.OTHER_PATH)
            if (claim.path.size !in 3..KeyPath.MAX_STEPS) throw Refused(PaymentProblem.OTHER_PATH)
            val account = KeyPath(claim.path.dropLast(2))
            if (account.isTaproot) throw Refused(PaymentProblem.TAPROOT)
            if (account.isForAnotherCoin) throw Refused(PaymentProblem.OTHER_PATH)
            OwnKey(account, end, claim.key)
        }.sortedBy { it.account.toString() }
        if (own.isEmpty()) throw Refused(PaymentProblem.OTHER_CARD)
        return PaymentInput(
            input.spends, spent.amount, input.sequence, own[0].place, script, isProven, signedBy(fields, script, isProven), own,
        )
    }

    /** The keys that signed already. That the signatures are right is checked later. */
    private fun signedBy(fields: PsbtFields, script: OwnScript, isProven: Boolean): List<ByteArray> {
        // The signature of a Legacy input does not cover the amount.
        if (!script.isSegwit && !isProven) throw Refused(PaymentProblem.NO_PREVIOUS_PAYMENT)
        val signatures = fields.allOf(InputField.SIGNATURE)
        for (signature in signatures) {
            if (script.keys.none { it.contentEquals(signature.about) } || signature.value.isEmpty()) {
                throw Refused(PaymentProblem.FALSE_SIGNATURE)
            }
            if (signature.value.last() != HASH_TYPE_ALL) throw Refused(PaymentProblem.HASH_TYPE)
        }
        return signatures.map { it.about }
    }

    /** The signatures that are there already must be right. A false one could make the whole payment worthless. */
    private fun checkSignatures(psbt: Psbt, inputs: List<PaymentInput>) = inputs.forEachIndexed { at, input ->
        val hash = SigHash.of(psbt.transaction, at, input.script, input.amount)
        for (field in psbt.inputs[at].allOf(InputField.SIGNATURE)) {
            val signature = Signature.read(field.value.copyOf(field.value.size - 1))
            val isRight = signature != null && signature.isRight(field.about, hash)
            if (!isRight) throw Refused(PaymentProblem.FALSE_SIGNATURE)
        }
    }

    private fun PsbtFields.isEmptyOr(type: Int, script: ByteArray?) = value(type)?.contentEquals(script ?: ByteArray(0)) ?: true

    private fun readOutput(data: ByteArray): TransactionOutput {
        val reader = ByteReader(data)
        return TransactionOutput.read(reader).also { reader.end() }
    }

    /** The money that an input spends, and if the payment that made it is there to prove it. */
    private fun spent(input: TransactionInput, fields: PsbtFields): Pair<TransactionOutput, Boolean> {
        val short = fields.value(InputField.PREVIOUS_OUTPUT)?.let {
            try {
                readOutput(it)
            } catch (_: BadData) {
                throw Refused(PaymentProblem.NOT_VALID)
            }
        }
        val full = fields.value(InputField.PREVIOUS_PAYMENT)?.let {
            val payment = try {
                Transaction.read(it, isSigned = true)
            } catch (_: BadData) {
                throw Refused(PaymentProblem.WRONG_PREVIOUS_PAYMENT)
            }
            if (!input.spends.isFrom(payment) || input.spends.number >= payment.outputs.size) {
                throw Refused(PaymentProblem.WRONG_PREVIOUS_PAYMENT)
            }
            payment.outputs[input.spends.number.toInt()]
        }
        if (short != null && full != null && !short.isSame(full)) throw Refused(PaymentProblem.WRONG_PREVIOUS_PAYMENT)
        return (full ?: short ?: throw Refused(PaymentProblem.NO_AMOUNT)) to (full != null)
    }

    /**
     * The places in the wallet that all its keys together are claimed for. Empty when a key of the wallet is missing:
     * then it is not a claim about this wallet.
     */
    private fun claimed(claims: List<KeyClaim>, wallet: SigningWallet): Set<AddressPlace> {
        val places = wallet.origins.map { origin -> claims.mapNotNull { claim -> origin.below(claim)?.let(::place) }.toSet() }
        return if (places.any { it.isEmpty() }) emptySet() else places.flatten().toSet()
    }

    /** Only 0/number and 1/number. */
    private fun place(steps: List<PathStep>): AddressPlace? =
        if (steps.size == 2 && steps.none { it.hardened } && steps[0].number in 0..1) {
            AddressPlace(isChange = steps[0].number == 1, steps[1].number)
        } else {
            null
        }

    /** Every key that is claimed to be from this wallet is really in this script. */
    private fun areRight(claims: List<KeyClaim>, wallet: SigningWallet, script: OwnScript) = claims
        .filter { claim -> wallet.origins.any { it.below(claim) != null } }
        .all { claim -> script.keys.any { it.contentEquals(claim.key) } }

    private fun output(output: TransactionOutput, fields: PsbtFields, wallet: SigningWallet, fingerprint: String): PaymentOutput {
        val target = OutputScript.read(output.script) ?: throw Refused(PaymentProblem.UNKNOWN_OUTPUT)
        val claims = fields.claims(OutputField.KEY)
        val places = claimed(claims, wallet)
        if (places.isNotEmpty()) {
            val place = places.singleOrNull() ?: throw Refused(PaymentProblem.FALSE_CHANGE)
            val script = wallet.keys.scriptAt(place)
            if (script == null || !script.output.contentEquals(output.script) || !areRight(claims, wallet, script)) {
                throw Refused(PaymentProblem.FALSE_CHANGE)
            }
            val use = if (place.isChange) OutputUse.CHANGE else OutputUse.OWN
            return PaymentOutput(output.amount, BitcoinAddress.ofOutput(output.script)!!.text, use, place)
        }
        // Some keys of the vault, but not all: no address of this vault is made like that.
        if (wallet.vault != null && claims.any { claim -> wallet.origins.any { it.below(claim) != null } }) {
            throw Refused(PaymentProblem.FALSE_CHANGE)
        }
        if (target == OutputTarget.Data) {
            if (output.amount > 0) throw Refused(PaymentProblem.MONEY_IN_DATA)
            return PaymentOutput(0, null, OutputUse.DATA)
        }
        val mayBeOwn = claims.any { claim -> claim.fingerprint == fingerprint || wallet.origins.any { it.below(claim) != null } }
        return PaymentOutput(
            output.amount, BitcoinAddress.ofOutput(output.script)!!.text, OutputUse.LEAVES,
            mayBeOwn = mayBeOwn && !wallet.isUnknown, isClaimed = wallet.isUnknown && claims.isNotEmpty(),
        )
    }
}
