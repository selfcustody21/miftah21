// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** One key of a wallet: which card, where on it, and the key itself. */
class KeyOrigin internal constructor(val fingerprint: String, val path: KeyPath, val xpub: String) {
    /** The chain code and the key. The bytes before them only describe the key, and some wallet apps fill in others. */
    internal fun hasSameKey(claim: KeyClaim) = Base58.decode(xpub)!!.drop(DESCRIPTION) == claim.key.drop(DESCRIPTION)

    fun isSame(key: WalletKey) = key.isSame(fingerprint, path, xpub)

    /** The rest of the path, when the claim is about a key below this one. */
    internal fun below(claim: KeyClaim): List<PathStep>? =
        claim.path.drop(path.steps.size).takeIf { claim.fingerprint == fingerprint && claim.path.take(path.steps.size) == path.steps }

    /** Never the key itself, so it cannot end up in a log by mistake. */
    override fun toString() = "KeyOrigin"

    private companion object {
        const val DESCRIPTION = 13
    }
}

/**
 * The wallet that a payment must come from. Its keys never come from the payment: they come from the card (single), or
 * from the vault that the user scanned or saved.
 */
class SigningWallet private constructor(val origins: List<KeyOrigin>, val vault: Vault?, internal val keys: AddressKeys) {
    /** Nothing can be proven to come back. See [NO_VAULT]. */
    val isUnknown get() = origins.isEmpty()

    override fun toString() = "SigningWallet"

    companion object {
        /**
         * A payment from a vault that Miftah21 does not know. The scripts then come from the payment. They must be what the
         * inputs really spend, and the card must prove that it has one of their keys. No output is ever shown as own.
         */
        val NO_VAULT = SigningWallet(emptyList(), null, object : AddressKeys() {
            override fun scriptAt(place: AddressPlace): OwnScript? = null
        })

        /** Null when the key was forgotten. */
        fun of(type: WalletType, key: WalletKey): SigningWallet? {
            val text = key.text ?: return null
            val origin = KeyOrigin(key.fingerprint, key.path, text.substringAfter("]"))
            return SigningWallet(listOf(origin), null, SingleKeys(type, key.node ?: return null))
        }

        fun of(vault: Vault) =
            SigningWallet(vault.keys.map { KeyOrigin(it.fingerprint, it.path, it.xpub) }, vault, VaultKeys(vault))
    }
}

/** Which wallet a payment says that it comes from. Only to know what to ask next: [PaymentCheck] proves it. */
sealed interface WalletClaim {
    data class Single(val type: WalletType, val account: Int) : WalletClaim
    data object Multisig : WalletClaim
    data class Problem(val problem: PaymentProblem) : WalletClaim

    companion object {
        private val SINGLE = mapOf(
            84 to WalletType.SINGLE_NATIVE_SEGWIT, 49 to WalletType.SINGLE_NESTED_SEGWIT, 44 to WalletType.SINGLE_LEGACY,
        )

        /** [fingerprint] of the card. */
        fun of(psbt: Psbt, fingerprint: String): WalletClaim {
            val all = psbt.inputs.map { input ->
                PaymentCheck.problemBefore(input)?.let { return Problem(it) }
                val claims = input.claims(InputField.KEY)
                if (claims.size > 1 || hasScript(input)) Multisig else single(claims.singleOrNull(), fingerprint)
            }
            all.firstOrNull { it is Problem }?.let { return it }
            return all.toSet().singleOrNull() ?: Problem(PaymentProblem.OTHER_WALLET)
        }

        /** Also a vault with one key has a script of its own. A single wallet has at most the short SegWit one. */
        private fun hasScript(input: PsbtFields) = input.has(InputField.WITNESS_SCRIPT) ||
            input.value(InputField.REDEEM_SCRIPT)?.let { OutputScript.read(it) !is OutputTarget.Segwit } == true

        private fun single(claim: KeyClaim?, fingerprint: String): WalletClaim {
            if (claim == null || !claim.fingerprint.equals(fingerprint, ignoreCase = true)) return Problem(PaymentProblem.OTHER_WALLET)
            val path = claim.path
            val type = SINGLE[path.firstOrNull()?.number]
            val isStandard = type != null && path.size == 5 && path.take(3).all { it.hardened } && path[1].number == 0
            return if (isStandard) Single(type, path[2].number) else Problem(PaymentProblem.OTHER_PATH)
        }
    }
}
