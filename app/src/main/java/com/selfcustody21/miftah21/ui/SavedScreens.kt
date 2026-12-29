// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.VaultDifference
import com.selfcustody21.miftah21.bitcoin.VaultKey
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.NameEntry
import com.selfcustody21.miftah21.flow.NameProblem
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
internal fun VaultRow(saved: SavedVault, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(saved.name, style = MiftahText.Item)
            Text(stringResource(R.string.vault_of, saved.vault.threshold, saved.vault.keys.size), style = MiftahText.Small)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, tint = MiftahColors.Muted, modifier = Modifier.size(20.dp))
    }
}

/** Not exactly one saved vault fits the card, so the user chooses. */
@Composable
fun ChooseVaultScreen(
    step: AddressStep.ChooseVault,
    vaults: List<SavedVault>,
    onChoose: (SavedVault) -> Unit,
    onScan: () -> Unit,
    onBack: () -> Unit,
) {
    val matches = vaults.filter { it.vault.hasFingerprint(step.card.masterFingerprint) }
    Page {
        TopBar(stringResource(R.string.saved_choose), onBack)
        if (matches.isEmpty()) {
            Refusal(stringResource(R.string.saved_none_fits), isDanger = false)
        } else {
            Info(stringResource(R.string.saved_many_fit))
        }
        for (saved in matches.ifEmpty { vaults }) WhiteCard { VaultRow(saved) { onChoose(saved) } }
        PillButton(stringResource(R.string.vault_scan), onScan, Modifier.fillMaxWidth())
    }
}

@Composable
fun AskSaveScreen(wallet: AddressWallet.Shared, onConfirm: () -> Unit, onSave: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.save_title), onBack)
        Info(stringResource(R.string.save_warning))
        Text(stringResource(R.string.save_info), style = MiftahText.Body)
        SecondVaults(wallet)
        ConfirmKeys(wallet, onConfirm)
        PillButton(stringResource(R.string.save_yes), onSave, Modifier.fillMaxWidth(), enabled = wallet.isConfirmed)
        PillButton(stringResource(R.string.save_no), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun VaultNameScreen(name: NameEntry, isTaken: Boolean, onBack: () -> Unit, onContinue: () -> Unit) = NameFieldScreen(
    stringResource(R.string.saved_name),
    name,
    stringResource(R.string.saved_name_info),
    when (name.problem) {
        NameProblem.SECRET -> stringResource(R.string.name_secret)
        NameProblem.TOO_LONG -> stringResource(R.string.saved_name_too_long, "${name.size}", "${name.max}")
        null -> if (isTaken) stringResource(R.string.saved_name_taken) else null
    },
    hint = stringResource(R.string.saved_name),
    button = stringResource(R.string.saved_name_save),
    onBack,
    onContinue,
)

@Composable
fun SaveConflictScreen(step: AddressStep.SaveConflict, onSave: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.save_not_yet), onBack)
        Differences(step.differences)
        if (step.isNameTaken) {
            Text(stringResource(R.string.save_other_name_info), style = MiftahText.Body)
            PillButton(stringResource(R.string.save_other_name), onBack, Modifier.fillMaxWidth())
        } else {
            Text(stringResource(R.string.save_separate_info), style = MiftahText.Body)
            PillButton(stringResource(R.string.save_separate), onSave, Modifier.fillMaxWidth())
        }
    }
}

/** A red warning for each saved vault that looks like this one, with everything that is different. */
@Composable
internal fun Differences(differences: List<VaultDifference>) {
    for (difference in differences) {
        val title = if (difference.isSameName) R.string.different_same_name else R.string.different_same_keys
        Notice(stringResource(title, difference.saved.name), isError = true)
        WhiteCard(border = MiftahColors.DangerBorder) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val saved = difference.saved.vault
                val now = difference.now
                if (difference.hasOtherNumbers) {
                    Both(
                        R.string.vault_signatures,
                        stringResource(R.string.vault_of, saved.threshold, saved.keys.size),
                        stringResource(R.string.vault_of, now.threshold, now.keys.size),
                    )
                }
                if (difference.hasOtherScript) {
                    Both(R.string.vault_script, stringResource(saved.script.title()), stringResource(now.script.title()))
                }
                if (difference.hasOtherSorting) {
                    fun order(isSorted: Boolean) = if (isSorted) R.string.vault_sorted else R.string.vault_as_written
                    Both(R.string.vault_order, stringResource(order(saved.isSorted)), stringResource(order(now.isSorted)))
                }
                if (difference.hasOnlyOtherOrder) Text(stringResource(R.string.different_order), style = MiftahText.Body)
                for (key in difference.swapped) {
                    val old = saved.keys.first { it.isAt(key) }
                    Text(stringResource(R.string.different_key), style = MiftahText.Item)
                    KeyPlace(key)
                    Fact(stringResource(R.string.different_saved), grouped(old), style = MiftahText.Code)
                    Fact(stringResource(R.string.different_now), grouped(key), style = MiftahText.Code)
                }
                Keys(R.string.different_only_saved, difference.onlySaved)
                Keys(R.string.different_only_now, difference.onlyNow)
            }
        }
    }
}

private fun grouped(key: VaultKey) = key.xpub.chunked(4).joinToString(" ")

@Composable
private fun Both(@StringRes title: Int, saved: String, now: String) {
    Text(stringResource(title), style = MiftahText.Item)
    Fact(stringResource(R.string.different_saved), saved)
    Fact(stringResource(R.string.different_now), now)
}

@Composable
private fun KeyPlace(key: VaultKey) {
    Fact(stringResource(R.string.vault_fingerprint), key.fingerprint.uppercase(), style = MiftahText.Code)
    Fact(stringResource(R.string.export_fact_path), key.path.toString(), style = MiftahText.Code)
}

@Composable
private fun Keys(@StringRes title: Int, keys: List<VaultKey>) {
    for (key in keys) {
        Text(stringResource(title), style = MiftahText.Item)
        KeyPlace(key)
    }
}

@Composable
fun SavedVaultsScreen(vaults: List<SavedVault>, canSave: Boolean, onOpen: (SavedVault) -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.saved_title), onBack)
        if (vaults.isEmpty()) {
            Text(stringResource(R.string.saved_empty), style = MiftahText.Body)
            if (!canSave) Notice(stringResource(R.string.save_no_lock), isError = false)
        } else {
            Text(stringResource(R.string.saved_info), style = MiftahText.Body)
            for (saved in vaults) WhiteCard { VaultRow(saved) { onOpen(saved) } }
        }
    }
}

@Composable
fun SavedVaultScreen(saved: SavedVault, onRename: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(saved.name, onBack)
        VaultFacts(saved.vault)
        PillButton(stringResource(R.string.saved_rename), onRename, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.saved_delete), onDelete, Modifier.fillMaxWidth())
    }
}

@Composable
fun DeleteVaultScreen(step: SavedStep.Delete, onDelete: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.saved_delete_title), onBack)
        WhiteCard { Column(Modifier.padding(20.dp)) { Fact(stringResource(R.string.saved_name), step.saved.name) } }
        Info(stringResource(R.string.saved_delete_info))
        PillButton(stringResource(R.string.saved_delete), onDelete, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.action_cancel), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun VaultsFailedScreen(problem: StoreProblem, hasSaved: Boolean, onDelete: () -> Unit, onBack: () -> Unit) {
    val text = when (problem) {
        StoreProblem.NO_SCREEN_LOCK -> if (hasSaved) R.string.saved_lock_removed else R.string.save_no_lock
        StoreProblem.NOT_UNLOCKED -> R.string.saved_not_unlocked
        StoreProblem.KEY_LOST -> R.string.saved_key_lost
        StoreProblem.CHANGED -> R.string.saved_changed
        StoreProblem.FAILED -> R.string.saved_failed
    }
    Page {
        TopBar(stringResource(R.string.saved_title), onBack)
        Notice(stringResource(text), isError = problem == StoreProblem.CHANGED)
        // Not after a problem that can be gone the next time.
        if (hasSaved && problem != StoreProblem.NOT_UNLOCKED && problem != StoreProblem.FAILED) {
            PillButton(stringResource(R.string.saved_delete_all), onDelete, Modifier.fillMaxWidth())
        }
        PillButton(stringResource(R.string.action_back), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun DeleteAllVaultsScreen(onDelete: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.saved_delete_all_title), onBack)
        Info(stringResource(R.string.saved_delete_all_info))
        PillButton(stringResource(R.string.saved_delete_all), onDelete, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.action_cancel), onBack, Modifier.fillMaxWidth())
    }
}
