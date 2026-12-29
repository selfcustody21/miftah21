// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressKeys
import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.SingleKeys
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultDifference
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.camera.QrKind
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CardOverview

/** A step where the camera looks for one kind of QR code. */
interface ScanStep {
    val wanted: QrKind

    /** False when another QR code was found. The camera is then closed until the user wants to scan again. */
    val isScanning: Boolean
}

/** The wallet that an address must belong to. */
sealed interface AddressWallet {
    /** Why no address of this kind can belong to this wallet. Null when it can. */
    fun problemWith(address: BitcoinAddress): AddressProblem?

    /** Not chosen yet: Miftah21 chooses from the address. Only an address of a usable type is ever asked here. */
    data object Automatic : AddressWallet {
        override fun problemWith(address: BitcoinAddress) = null
    }

    /** The card alone. The address itself says which type it is. */
    data class Single(val account: Int = 0) : AddressWallet {
        override fun problemWith(address: BitcoinAddress) =
            if (SingleKeys.typeFor(address.kind) == null) AddressProblem.ONLY_VAULTS else null
    }

    /**
     * A multisig vault. It is only in memory, and only while these screens are open, unless the user saves it.
     * [name]: exactly this vault is saved on this phone. [differences] with other saved vaults, for a red warning.
     */
    data class Shared(
        val vault: Vault,
        val name: String? = null,
        val differences: List<VaultDifference> = emptyList(),
        /** From the QR code. */
        val suggestedName: String? = null,
        /** False when saved vaults are still locked, so nothing is known about differences. */
        val isCompared: Boolean = true,
        /** Miftah21 chose it from the saved vaults, by the fingerprint of the card. */
        val isAutomatic: Boolean = false,
        /** The user compared all keys with a backup. Only for this scan, and only while the app is open. */
        val isConfirmed: Boolean = false,
        /** Names of saved vaults with the same fingerprint of the card at another path. Only a note: see [VaultDifference.findSecond]. */
        val second: List<String> = emptyList(),
    ) : AddressWallet {
        /** Saving needs [isConfirmed], so a saved vault does not ask for it again. */
        val isTrusted get() = name != null || isConfirmed

        fun toggled() = if (name == null) copy(isConfirmed = !isConfirmed) else this

        override fun problemWith(address: BitcoinAddress) =
            if (address.kind != vault.script.kind) AddressProblem.OTHER_VAULT_TYPE else null
    }
}

/**
 * What is asked: does [address] belong to [wallet]?
 * [isAutomatic]: Miftah21 chose the wallet, so it looks in the saved vaults too when that can help.
 */
data class AddressCheck(
    val address: BitcoinAddress,
    val wallet: AddressWallet,
    val isAutomatic: Boolean = false,
    /** The screen before the PIN. */
    val from: AddressStep? = null,
    val numbers: IntRange = 0 until AddressStep.FIRST_SEARCH,
)

/** A wallet where an address can be, and how many receive and change addresses of it were compared already. */
data class Place(
    val wallet: AddressWallet,
    val keys: AddressKeys,
    /** Only when the card already gave its key. */
    val cardPaths: List<KeyPath> = emptyList(),
    val searched: Int = 0,
) {
    fun isSameWallet(other: AddressWallet) =
        if (wallet is AddressWallet.Shared && other is AddressWallet.Shared) wallet.vault.isSame(other.vault) else wallet == other
}

enum class AddressOutcome { FOUND, NOT_FOUND }

/** The card proved that it is part of [newVault], so the user may save it. */
interface ProvesVault {
    val card: CardOverview
    val identity: CardIdentity

    /** Null when there is nothing new to save. */
    val newVault: AddressWallet.Shared?

    /** The same step, now with a saved vault. */
    fun saved(wallet: AddressWallet.Shared): Step

    /** The same step, after the user confirmed the keys of [newVault], or took that back. */
    fun toggled(): ProvesVault
}

/** Verify address. The card is only read. */
sealed interface AddressStep : Step {
    val card: CardOverview
    val identity: CardIdentity
    val wallet: AddressWallet

    /** Kept until the user leaves, so it is never asked twice. */
    val address: BitcoinAddress? get() = null

    /** Where Miftah21 looked already. */
    val places: List<Place> get() = emptyList()

    /** The user gives an address. For a vault, this is also where all its keys are shown. */
    data class Start(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet = AddressWallet.Automatic,
        override val address: BitcoinAddress? = null,
        val problem: AddressProblem? = null,
        /** The screen before. */
        val from: AddressStep? = null,
        /** Also for a vault that was scanned because the address was not found. */
        val isAutomatic: Boolean = wallet == AddressWallet.Automatic,
    ) : AddressStep {
        override val places get() = from?.places.orEmpty()
    }

    /** Typing the account number in [CardFlow.entry]. When [from] has an address, the check goes on after it. */
    data class EditAccount(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet.Single,
        val from: AddressStep? = null,
    ) : AddressStep {
        override val address get() = from?.address
    }

    data class Scan(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet,
        val problem: AddressProblem? = null,
        val start: Start? = null,
    ) : AddressStep, ScanStep {
        override val wanted get() = QrKind.ADDRESS
        override val isScanning get() = problem == null
    }

    /** Looking for the vault itself. */
    data class ScanVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet = AddressWallet.Single(),
        val problem: VaultProblem? = null,
        /** How much of an animated QR code is read. */
        val parts: QrFound.Parts? = null,
        val from: AddressStep? = null,
    ) : AddressStep, ScanStep {
        override val address get() = from?.address
        override val places get() = from?.places.orEmpty()
        override val wanted get() = QrKind.VAULT
        override val isScanning get() = problem == null
    }

    /** Choosing from [CardFlow.savedVaults], because not exactly one of them has a key with the card's fingerprint. */
    data class ChooseVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet = AddressWallet.Single(),
        val from: Start? = null,
    ) : AddressStep {
        override val address get() = from?.address
    }

    /** The question if the vault should be saved. Only after the card proved that it is part of it. */
    data class AskSave(val done: ProvesVault) : AddressStep {
        override val card get() = done.card
        override val identity get() = done.identity
        override val wallet get() = checkNotNull(done.newVault)
    }

    /** The name is in [CardFlow.vaultName]. */
    data class NameVault(val ask: AskSave) : AddressStep {
        override val card get() = ask.card
        override val identity get() = ask.identity
        override val wallet get() = ask.wallet
    }

    /** Nothing was saved, because other saved vaults look like it. */
    data class SaveConflict(val naming: NameVault, val differences: List<VaultDifference>) : AddressStep {
        override val card get() = naming.card
        override val identity get() = naming.identity
        override val wallet get() = naming.wallet

        /** Two vaults cannot have one name. */
        val isNameTaken get() = differences.any { it.isSameName }
    }

    /** The card has no key, or another key, where the vault says that it has one. */
    data class NotInVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet.Shared,
        val check: AddressCheck? = null,
        /** The address was already found in this vault. Only the card does not fit. */
        val isFound: Boolean = false,
    ) : AddressStep {
        override val address get() = check?.address
        override val places get() = check?.from?.places.orEmpty()
    }

    /** What is typed is in [CardFlow.typedAddress]. */
    data class Type(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val wallet: AddressWallet,
        val problem: AddressProblem? = null,
        val start: Start? = null,
    ) : AddressStep

    /** The phone looks in all these [places] at once, until number [until]. No card is needed for this. */
    data class Look(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val address: BitcoinAddress,
        override val places: List<Place>,
        val until: Int = FIRST_SEARCH,
    ) : AddressStep {
        override val wallet get() = AddressWallet.Automatic
    }

    /**
     * The address is in this vault. That is not good news yet: the card must still prove that it is part of the vault.
     */
    data class InVault(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val address: BitcoinAddress,
        override val wallet: AddressWallet.Shared,
        val number: Int,
        override val places: List<Place>,
    ) : AddressStep

    /** Not in any of these [places]. When there are none, nothing was compared yet and the vault is needed. */
    data class Nowhere(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val address: BitcoinAddress,
        override val places: List<Place>,
    ) : AddressStep {
        override val wallet get() = AddressWallet.Automatic
        val single get() = places.firstNotNullOfOrNull { it.wallet as? AddressWallet.Single }
        val searched get() = places.minOfOrNull { it.searched } ?: 0
        val next get() = nextLimit(searched)
    }

    /** The card has given its key and may be taken away. The phone looks through the addresses of [numbers]. */
    data class Search(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val check: AddressCheck,
        val keys: AddressKeys,
        /** Where the keys of the card are. A card can hold more than one key of a vault. */
        val cardPaths: List<KeyPath>,
        val numbers: IntRange = check.numbers,
    ) : AddressStep {
        override val wallet get() = check.wallet
        override val address get() = check.address
    }

    /** [place] is null when the address is not one of the first [searched] receive and change addresses. */
    data class Done(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val check: AddressCheck,
        val keys: AddressKeys,
        val cardPaths: List<KeyPath>,
        val place: AddressPlace?,
        val searched: Int,
    ) : AddressStep, ProvesVault {
        override val wallet get() = check.wallet
        override val address get() = check.address
        override val places get() = check.from?.places.orEmpty()

        /** Never for an address that was not found: something is not right then. */
        override val newVault get() = (wallet as? AddressWallet.Shared)?.takeIf { it.name == null && place != null }
        val canSave get() = newVault != null
        override fun saved(wallet: AddressWallet.Shared) = copy(check = check.copy(wallet = wallet))
        override fun toggled() = newVault?.let { saved(it.toggled()) } ?: this
        val outcome get() = if (place != null) AddressOutcome.FOUND else AddressOutcome.NOT_FOUND

        /** First 500 addresses in all, and then 500 more each time. */
        val next get() = searched until nextLimit(searched)
    }

    companion object {
        const val FIRST_SEARCH = 100
        private const val MORE = 500
        private fun nextLimit(searched: Int) = if (searched < MORE) MORE else searched + MORE
    }
}
