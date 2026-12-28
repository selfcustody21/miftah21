// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.saved.StoreProblem

/** Settings, "Saved vaults". No card is needed. The list is in [CardFlow.savedVaults]. */
sealed interface SavedStep : Step {
    val settings: Step.Settings

    data class All(override val settings: Step.Settings) : SavedStep

    data class One(override val settings: Step.Settings, val saved: SavedVault) : SavedStep

    /** The new name is in [CardFlow.vaultName]. */
    data class Rename(
        override val settings: Step.Settings,
        val saved: SavedVault,
        val isTaken: Boolean = false,
    ) : SavedStep

    data class Delete(override val settings: Step.Settings, val saved: SavedVault) : SavedStep
}

/** Saved vaults could not be opened or saved. [previous] comes back after it. */
data class VaultsFailed(val problem: StoreProblem, val previous: Step) : Step

/** The question before everything is deleted, because it cannot be opened any more. */
data class DeleteAllVaults(val failed: VaultsFailed) : Step

/** What happens after the user unlocked with the fingerprint or screen lock. */
internal sealed interface VaultTask {
    data class Choose(val start: AddressStep.Start) : VaultTask
    /** Look for the address in all saved vaults. */
    data class Look(val step: AddressStep.Nowhere) : VaultTask
    data class Compare(val start: AddressStep.Start) : VaultTask
    data class ChooseForSigning(val step: SignStep.AskVault) : VaultTask
    data class CompareForSigning(val step: SignStep.ShowVault) : VaultTask
    data class Save(val step: AddressStep.NameVault, val name: String, val isWarned: Boolean) : VaultTask
    data class List(val settings: Step.Settings) : VaultTask
    data class Rename(val step: SavedStep.Rename, val name: String) : VaultTask
    data class Delete(val step: SavedStep.Delete) : VaultTask
}
