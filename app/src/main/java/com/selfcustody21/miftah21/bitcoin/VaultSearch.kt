// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Finds the saved vault that a payment is from, only by the keys and scripts in the payment. */
sealed interface VaultSearch {
    /** This one is used. [PaymentCheck] says if anything in the payment is wrong. */
    data class Fits(val saved: SavedVault) : VaultSearch

    /** More than one proves everything, so only the user can know. */
    data class Several(val all: List<SavedVault>) : VaultSearch

    /** The keys of a saved vault, but a key, a rule, the type or a path is different. This is what an attacker would do. */
    data class Changed(
        val saved: SavedVault,
        /** Every key is the same, and only the rule or the type is not. It may be a second vault of the same signers. */
        val hasSameKeys: Boolean,
    ) : VaultSearch

    data object None : VaultSearch

    companion object {
        /** With these, the vault itself is the wrong one. With any other problem, the payment is. */
        val WRONG_VAULT = setOf(PaymentProblem.OTHER_WALLET, PaymentProblem.OTHER_KEYS, PaymentProblem.OTHER_CARD)

        /** Something in the payment says that it comes back. Wallet apps write from which keys such an address is made. */
        fun hasChange(psbt: Psbt) = psbt.outputs.any { it.has(OutputField.KEY) }

        /** [fingerprint] of the card. */
        fun find(psbt: Psbt, saved: List<SavedVault>, fingerprint: String): VaultSearch {
            val results = saved.map { it to PaymentCheck.check(psbt, SigningWallet.of(it.vault), fingerprint) }
            val right = results.filter { it.second is PaymentResult.Valid }.map { it.first }
            if (right.size > 1) return Several(right)
            val fitting = right.firstOrNull()
                ?: results.find { (_, result) -> (result as PaymentResult.Invalid).problem !in WRONG_VAULT }?.first
            if (fitting != null) return Fits(fitting)
            val changed = saved.filter { isChanged(psbt, it.vault, fingerprint) }
            if (changed.isEmpty()) return None
            // Only for a payment that would be right without the saved vaults.
            val isRight = PaymentCheck.check(psbt, SigningWallet.NO_VAULT, fingerprint) is PaymentResult.Valid
            return Changed(changed[0], hasSameKeys = isRight && changed.all { hasOtherRule(psbt, it.vault) })
        }

        /** True when all keys of [vault], and no others, are in every input, but with another rule or type. */
        private fun hasOtherRule(psbt: Psbt, vault: Vault): Boolean {
            var isOrdered = true
            val forms = psbt.inputs.map { input ->
                val witness = input.value(InputField.WITNESS_SCRIPT)
                val redeem = input.value(InputField.REDEEM_SCRIPT)
                val script = (witness ?: redeem)?.let(Multisig::read) ?: return false
                val claims = input.claims(InputField.KEY)
                val end = claims.map { it.path.takeLast(2) }.distinct().singleOrNull()?.takeIf(::isPlace) ?: return false
                val own = vault.keys.map { it.node.child(end[0].number)?.child(end[1].number)?.publicKey ?: return false }
                if (own.map { it.toList() }.toSet() != script.keys.map { it.toList() }.toSet()) return false
                val areNamesRight = claims.all { claim ->
                    val key = vault.keys[own.indexOfFirst { it.contentEquals(claim.key) }.also { if (it < 0) return false }]
                    KeyOrigin(key.fingerprint, key.path, key.xpub).below(claim) == end
                }
                if (!areNamesRight) return false
                val order = if (vault.isSorted) Multisig.sort(own) else own
                if (order.map { it.toList() } != script.keys.map { it.toList() }) isOrdered = false
                script.threshold to when {
                    witness == null -> VaultScript.LEGACY
                    redeem != null -> VaultScript.NESTED_SEGWIT
                    else -> VaultScript.NATIVE_SEGWIT
                }
            }
            val form = forms.distinct().singleOrNull() ?: return false
            return form != vault.threshold to vault.script || !isOrdered
        }

        /**
         * True when a payment that does not fit [vault] still uses keys of it. The card's own key alone says nothing: it
         * can be in many vaults. But another signer of this vault can, and so can a false key at the card's own place.
         */
        fun isChanged(psbt: Psbt, vault: Vault, fingerprint: String): Boolean {
            val card = fingerprint.lowercase()
            val isOnlyCard = vault.keys.all { it.fingerprint == card }
            return psbt.inputs.any { input ->
                val claims = input.claims(InputField.KEY)
                val script = (input.value(InputField.WITNESS_SCRIPT) ?: input.value(InputField.REDEEM_SCRIPT))?.let(Multisig::read)
                val inScript = script?.keys.orEmpty() + claims.map { it.key }
                vault.keys.any { key ->
                    val isOwn = key.fingerprint == card
                    val origin = KeyOrigin(key.fingerprint, key.path, key.xpub)
                    // Also when the names of the keys were changed.
                    val isUsed = claims.mapNotNull { it.path.takeLast(2).takeIf(::isPlace) }.distinct().any { end ->
                        val own = key.node.child(end[0].number)?.child(end[1].number)?.publicKey
                        own != null && inScript.any { it.contentEquals(own) }
                    }
                    val isFalse = claims.any { claim ->
                        val end = origin.below(claim)?.takeIf(::isPlace) ?: return@any false
                        key.node.child(end[0].number)?.child(end[1].number)?.publicKey?.contentEquals(claim.key) == false
                    }
                    isFalse || ((!isOwn || isOnlyCard) && (isUsed || claims.any { it.fingerprint == key.fingerprint }))
                }
            }
        }

        private fun isPlace(steps: List<PathStep>) = steps.size == 2 && steps.none { it.hardened } && steps[0].number in 0..1
    }
}
