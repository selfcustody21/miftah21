// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.Payment
import com.selfcustody21.miftah21.bitcoin.PaymentOutput
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.QrType
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SignedPayment
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.WalletClaim
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.camera.QrKind
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.SignStop

/**
 * What the user reads before saying yes. Everything on the screen comes from the [approval], which is also the only
 * thing that the card will sign.
 */
class Review(
    val approval: Approval,
    val fingerprint: String,
    /** Of a saved vault. */ val vaultName: String?,
    /** Scanned for this payment, and not saved yet. */
    val newVault: AddressWallet.Shared? = null,
) {
    val payment: Payment get() = approval.payment

    /** Saved, or its keys were confirmed by the user. Otherwise the change is right only if the scanned vault is right. */
    val isVaultTrusted get() = vaultName != null || newVault?.isConfirmed == true

    val receivers: List<PaymentOutput> get() = payment.receivers

    override fun toString() = "Review"
}

/** What has a page of its own in a payment. */
enum class Unusual { AMOUNTS, ADDRESS }

fun Payment.has(what: Unusual) = when (what) {
    Unusual.AMOUNTS -> hasUnprovenAmounts
    Unusual.ADDRESS -> farAway.isNotEmpty()
}

/** Sign transaction. The payment is only in memory, and only while these screens are open. */
sealed interface SignStep : Step {
    val card: CardOverview
    val identity: CardIdentity

    /** [problem]: something was read, but it cannot be signed. [isVault]: it was compared with a vault. */
    data class Scan(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val problem: PaymentProblem? = null,
        val isVault: Boolean = false,
        val parts: QrFound.Parts? = null,
        /** The keys of a saved vault with another rule. It is refused, but it may be another vault of the user. */
        val mayBeOtherVault: Boolean = false,
    ) : SignStep, ScanStep {
        override val wanted get() = QrKind.PAYMENT
        override val isScanning get() = problem == null
    }

    /** This card may not sign. */
    data class Refused(override val card: CardOverview, override val identity: CardIdentity, val reason: SignStop) : SignStep

    /**
     * The payment is from a vault, and no saved one fits. Or nobody knows it yet, because the saved vaults are still locked or
     * were not all compared with it: then the page says so. Something in the payment says that it comes back.
     * Without the vault, Miftah21 can sign, but it cannot say what is change.
     */
    data class AskVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        /** The last vault does not fit. */
        val problem: PaymentProblem? = null,
        /** False after a vault with keys of this payment, but with something else different. */
        val canGoWithout: Boolean = true,
    ) : SignStep

    data class ScanVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        val problem: VaultProblem? = null,
        val parts: QrFound.Parts? = null,
    ) : SignStep, ScanStep {
        override val wanted get() = QrKind.VAULT
        override val isScanning get() = problem == null
    }

    /** A scanned vault. One that looks like a saved one but is different is never used. */
    data class ShowVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        val wallet: AddressWallet.Shared,
    ) : SignStep {
        val canContinue get() = wallet.isCompared && wallet.differences.isEmpty()

        /** Like [Scan.mayBeOtherVault]. */
        val mayBeOtherVault get() = wallet.differences.isNotEmpty() && wallet.differences.all { it.hasSameKeys }
    }

    /** More than one saved vault fits the card and the payment. */
    data class ChooseVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        val fitting: List<SavedVault>,
    ) : SignStep

    /** Says why the first tap is needed: only the card's own key can prove what is change. */
    data class ReadKey(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        val claim: WalletClaim.Single,
    ) : SignStep

    /** The phone works. The card is not needed now, and the user may stop. */
    sealed interface Working : SignStep

    /** Looks for the saved vault that fits. */
    data class FindVault(override val card: CardOverview, override val identity: CardIdentity, val psbt: Psbt) : Working

    /** All checks of the payment. */
    data class Check(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val psbt: Psbt,
        val wallet: SigningWallet,
        val vaultName: String? = null,
        val newVault: AddressWallet.Shared? = null,
    ) : Working

    /** Everything on one page: each address with its amount, the fee, the change and every warning. */
    data class Summary(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val review: Review,
        /** Only for a very high fee. */
        val isFeeConfirmed: Boolean = false,
        /** Only when Miftah21 cannot check the amounts, and so not the fee. */
        val isUnprovenConfirmed: Boolean = false,
    ) : SignStep {
        val canSign
            get() = (!review.payment.isFeeHigh || isFeeConfirmed) && (!review.payment.hasUnprovenAmounts || isUnprovenConfirmed)
    }

    /** Puts the signatures in, and compares everything with what was approved. */
    class CheckSigned(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val review: Review,
        val signatures: List<ByteArray>,
    ) : Working

    /** The signed payment is not what was approved. There is no way to show or keep it. */
    data class Different(override val card: CardOverview, override val identity: CardIdentity) : SignStep

    /** Also shows the QR code for the wallet app. */
    data class Done(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val review: Review,
        val signed: SignedPayment,
        val type: QrType,
        val size: QrSize = QrSize.MEDIUM,
        /** The user looks at the list of all types. */
        val isChoosing: Boolean = false,
        override val newVault: AddressWallet.Shared? = review.newVault,
    ) : SignStep, ProvesVault {
        override fun saved(wallet: AddressWallet.Shared) = copy(newVault = null)
        override fun toggled(): Done {
            val vault = newVault?.toggled() ?: return this
            return copy(newVault = vault, review = Review(review.approval, review.fingerprint, review.vaultName, vault))
        }
    }

    /** A page about something unusual in the payment. [from]: exactly this step comes back. */
    data class Explain(val from: SignStep, val what: Unusual) : SignStep {
        override val card get() = from.card
        override val identity get() = from.identity
    }

    /** The signed payment is only in memory, so the user must not leave it by mistake. */
    data class Leave(val done: Done) : SignStep {
        override val card get() = done.card
        override val identity get() = done.identity
    }
}
