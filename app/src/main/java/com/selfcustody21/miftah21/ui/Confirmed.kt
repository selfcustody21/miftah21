// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.CardState
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.flow.AddressOutcome
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.ImportOutcome
import com.selfcustody21.miftah21.flow.NameOutcome
import com.selfcustody21.miftah21.flow.RemoveOutcome
import com.selfcustody21.miftah21.flow.ResetOutcome
import com.selfcustody21.miftah21.flow.SetUpOutcome
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.UnblockOutcome

/*
 * Green means "confirmed by the card". This file decides what is green. The only other green thing is the
 * "Ready" badge. When Miftah21 is not certain, the answer here is null or false.
 *
 * Green and a red warning are never on the same screen. Somebody could see only the green one.
 */

/**
 * What a result screen shows.
 * [confirmed] is green: only what the card itself confirmed. [next] is a next step or information,
 * in neutral colors, or a caution in orange when it [isUnusual].
 */
data class ResultTexts(@StringRes val confirmed: Int, @StringRes val next: Int? = null, val isUnusual: Boolean = false)

/** The texts of a success screen, or null when this step is not a success that the card confirmed. */
fun Step.confirmedTexts(): ResultTexts? = when (this) {
    is Step.SetUpDone -> when (outcome) {
        SetUpOutcome.DONE -> ResultTexts(
            if (name == SetUpName.SAVED) R.string.set_up_done_named else R.string.set_up_done, R.string.next_import,
        )
        // The card says it is set up. Its PIN is not checked yet.
        SetUpOutcome.FOUND -> ResultTexts(R.string.set_up_found, R.string.set_up_found_next)
        SetUpOutcome.PIN_NOT_ACCEPTED, SetUpOutcome.REFUSED -> null
    }
    is Step.ImportResult -> when (outcome) {
        ImportOutcome.DONE -> ResultTexts(R.string.import_done, R.string.import_keep)
        ImportOutcome.WRONG_SEED, ImportOutcome.OTHER_SEED, ImportOutcome.ALREADY_SEEDED -> null
    }
    is Step.RemoveResult -> when (outcome) {
        RemoveOutcome.REMOVED -> ResultTexts(R.string.remove_done)
        RemoveOutcome.REMOVED_NEW_IDENTITY -> ResultTexts(R.string.remove_done, R.string.identity_changed, isUnusual = true)
        RemoveOutcome.STILL_THERE -> null
    }
    is Step.ResetResult -> when (outcome) {
        ResetOutcome.RESET -> ResultTexts(R.string.reset_done)
        ResetOutcome.RESET_NEW_IDENTITY -> ResultTexts(R.string.reset_done, R.string.identity_changed, isUnusual = true)
        ResetOutcome.EMPTY_NOT_CONFIRMED, ResetOutcome.ANOTHER_CARD_RESET, ResetOutcome.NOT_RESET,
        ResetOutcome.CANNOT_SEE,
        -> null
    }
    is Step.ChangeDone ->
        if (isFound) ResultTexts(R.string.change_found, R.string.change_found_next)
        else ResultTexts(R.string.change_done, R.string.puk_same)
    is Step.UnblockDone -> when (outcome) {
        UnblockOutcome.NEW_PIN -> ResultTexts(R.string.change_done, R.string.puk_same)
        UnblockOutcome.OLD_PIN -> ResultTexts(R.string.unblock_done_old, R.string.unblock_done_old_next)
        UnblockOutcome.STILL_LOCKED -> null
    }
    is Step.NameResult -> when (outcome) {
        NameOutcome.SAVED -> ResultTexts(R.string.name_saved)
        NameOutcome.REMOVED -> ResultTexts(R.string.name_removed)
        NameOutcome.NOT_SAVED -> null
    }
    // The card gave the key, and the phone calculated this same address from it.
    is AddressStep.Done -> when (outcome) {
        AddressOutcome.FOUND -> if (doubt != null) null else
            ResultTexts(
                // Never "to your card" alone: a vault needs other keys too.
                if (wallet is AddressWallet.Shared) R.string.address_in_vault else R.string.address_yours,
                R.string.address_change_warning.takeIf { place?.isChange == true },
                isUnusual = place?.isChange == true,
            )
        AddressOutcome.NOT_FOUND -> null
    }
    // Every signature was checked with the card's key, and everything was compared with what the user approved.
    is SignStep.Done -> ResultTexts(R.string.signed_done)
    else -> null
}

/** Why a matching address is not good news. */
enum class Doubt(@StringRes val text: Int) {
    /** A saved vault looks like the scanned one, but is different. */
    DIFFERENT_VAULT(R.string.address_other_vault),

    /** A fake card can give any key. */
    FAKE_CARD(R.string.address_fake_card),

    /** From a file of an older version. No card can sign for a key at such a path. */
    LONG_PATH(R.string.address_long_path),

    /** The saved vaults are locked, so there could be such a difference. */
    NOT_COMPARED(R.string.address_not_compared),

    /** Scanned and not saved, and the user did not confirm the keys. The card proves only its own key. */
    NOT_CONFIRMED(R.string.address_not_confirmed),
}

val AddressStep.Done.doubt: Doubt?
    get() {
        val vault = wallet as? AddressWallet.Shared
        return when {
            outcome != AddressOutcome.FOUND -> null
            vault != null && vault.differences.isNotEmpty() -> Doubt.DIFFERENT_VAULT
            card.authenticity == Authenticity.MISMATCH -> Doubt.FAKE_CARD
            vault != null && !vault.vault.fitsCard -> Doubt.LONG_PATH
            vault != null && !vault.isCompared -> Doubt.NOT_COMPARED
            vault != null && !vault.isTrusted -> Doubt.NOT_CONFIRMED
            else -> null
        }
    }

/** The card overview shows a red warning, so nothing else there may be green. */
val CardOverview.hasRedWarning: Boolean
    get() = state == CardState.NOT_SUPPORTED || state == CardState.PIN_LOCKED ||
        (state == CardState.NEW && refusedSetUp) || authenticity == Authenticity.MISMATCH

val CardOverview.isReadyGreen: Boolean get() = state == CardState.READY && !hasRedWarning

/** Only a known maker is green. */
val CardOverview.isMakerGreen: Boolean get() = authenticity == Authenticity.VERIFIED && !hasRedWarning
