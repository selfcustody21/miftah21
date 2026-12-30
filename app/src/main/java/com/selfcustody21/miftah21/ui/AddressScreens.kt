// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.SingleKeys
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultScript
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.flow.AddressOutcome
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.PinEntry
import com.selfcustody21.miftah21.ui.theme.MiftahText

@StringRes
fun AddressProblem.message(): Int = when (this) {
    AddressProblem.NOT_VALID -> R.string.address_not_valid
    AddressProblem.TESTNET -> R.string.address_testnet
    AddressProblem.TAPROOT -> R.string.address_taproot
    AddressProblem.NEWER_TYPE -> R.string.address_newer
    AddressProblem.ONLY_VAULTS -> R.string.address_only_vaults
    AddressProblem.OTHER_VAULT_TYPE -> R.string.address_other_vault_type
    AddressProblem.NOTHING_COPIED -> R.string.address_nothing_copied
}

/** Money sent to an address of another type would not reach the vault. */
val AddressProblem.isDanger get() = this == AddressProblem.OTHER_VAULT_TYPE

/** Something in the vault was changed, or it is a secret. A new problem must say here what it is. */
val VaultProblem.isDanger: Boolean get() = when (this) {
    VaultProblem.WRONG_CHECKSUM, VaultProblem.PRIVATE_KEY, VaultProblem.KEY_COUNT, VaultProblem.REPEATED_KEY -> true
    VaultProblem.NOT_A_VAULT, VaultProblem.ANIMATED, VaultProblem.DAMAGED, VaultProblem.MIXED, VaultProblem.TOO_LARGE,
    VaultProblem.TESTNET, VaultProblem.TAPROOT, VaultProblem.NOT_SUPPORTED, VaultProblem.PAYMENT, VaultProblem.FIELDS,
    VaultProblem.KEY_TYPE, VaultProblem.NOT_SORTED, VaultProblem.FORMAT, VaultProblem.LONG_PATH -> false
}

@StringRes
fun VaultProblem.message(): Int = when (this) {
    VaultProblem.NOT_A_VAULT -> R.string.vault_none
    VaultProblem.ANIMATED -> R.string.vault_animated
    VaultProblem.DAMAGED -> R.string.vault_damaged
    VaultProblem.MIXED -> R.string.vault_mixed
    VaultProblem.TOO_LARGE -> R.string.vault_too_large
    VaultProblem.WRONG_CHECKSUM -> R.string.vault_checksum_wrong
    VaultProblem.TESTNET -> R.string.vault_testnet
    VaultProblem.TAPROOT -> R.string.vault_taproot
    VaultProblem.PRIVATE_KEY -> R.string.vault_private
    VaultProblem.KEY_TYPE -> R.string.vault_key_type
    VaultProblem.LONG_PATH -> R.string.vault_long_path
    VaultProblem.NOT_SUPPORTED -> R.string.vault_not_supported
    VaultProblem.PAYMENT -> R.string.vault_payment
    VaultProblem.FIELDS -> R.string.vault_fields
    VaultProblem.NOT_SORTED -> R.string.vault_not_sorted
    VaultProblem.FORMAT -> R.string.vault_format
    VaultProblem.KEY_COUNT -> R.string.vault_key_count
    VaultProblem.REPEATED_KEY -> R.string.vault_repeated_key
}

class AddressActions(
    val onScan: () -> Unit,
    val onType: () -> Unit,
    val onPaste: (String?) -> Unit,
    /** With the address that is known already. */
    val onCheck: () -> Unit,
    val onChoose: () -> Unit,
)

/** The first screen: how to give the address. Miftah21 chooses the wallet, or the user does. */
@Composable
fun StartAddressScreen(
    step: AddressStep.Start,
    hasSaved: Boolean,
    actions: AddressActions,
    onAccount: () -> Unit,
    onSaved: () -> Unit,
    onCompare: () -> Unit,
    onVault: () -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        when (val wallet = step.wallet) {
            AddressWallet.Automatic -> {
                TopBar(stringResource(R.string.menu_verify), onBack)
                Text(stringResource(R.string.address_info), style = MiftahText.Body)
                GiveAddress(step, actions)
                SmallButton(stringResource(R.string.address_choose), actions.onChoose)
            }
            is AddressWallet.Single -> {
                TopBar(stringResource(R.string.address_choose_title), onBack)
                Text(stringResource(R.string.address_choose_info), style = MiftahText.Body)
                GiveAddress(step, actions)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(R.string.export_advanced)
                    WhiteCard { EditRow(R.string.export_account, wallet.account.toString(), onAccount) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(R.string.export_multisig)
                    Text(stringResource(R.string.vault_info), style = MiftahText.Body)
                }
                if (hasSaved) PillButton(stringResource(R.string.saved_use), onSaved, Modifier.fillMaxWidth())
                PillButton(stringResource(R.string.vault_scan), onVault, Modifier.fillMaxWidth())
            }
            is AddressWallet.Shared -> {
                TopBar(stringResource(R.string.vault_title), onBack)
                Differences(wallet.differences)
                if (!wallet.isCompared) {
                    Notice(stringResource(R.string.saved_not_compared), isError = false)
                    PillButton(stringResource(R.string.saved_compare), onCompare, Modifier.fillMaxWidth())
                }
                SecondVaults(wallet)
                if (wallet.name == null) {
                    // Before every button that uses this vault.
                    ConfirmKeys(wallet, onConfirm, isAlwaysOpen = true)
                    GiveAddress(step, actions)
                } else {
                    val note = if (step.isAutomatic) R.string.saved_this else R.string.saved_as
                    WhiteCard { Column(Modifier.padding(20.dp)) { Fact(stringResource(note), wallet.name) } }
                    if (wallet.isAutomatic) Text(stringResource(R.string.saved_chosen), style = MiftahText.Body)
                    // The address is already here, so checking it comes before the long list of keys.
                    if (step.isAutomatic) GiveAddress(step, actions)
                    VaultFacts(wallet.vault)
                    if (!step.isAutomatic) GiveAddress(step, actions)
                }
                PillButton(stringResource(R.string.vault_scan_other), onVault, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GiveAddress(step: AddressStep.Start, actions: AddressActions) {
    val context = LocalContext.current
    step.problem?.let { Refusal(stringResource(it.message()), it.isDanger) }
    step.address?.let {
        AddressCard(it)
        MainButton(stringResource(R.string.address_check), actions.onCheck)
        // Only the vault is new. Another address starts from the beginning.
        if (step.isAutomatic && step.wallet is AddressWallet.Shared) return
    }
    PillButton(stringResource(R.string.address_scan), actions.onScan, Modifier.fillMaxWidth())
    PillButton(stringResource(R.string.address_type), actions.onType, Modifier.fillMaxWidth())
    PillButton(stringResource(R.string.address_paste), { actions.onPaste(copiedAddress(context)) }, Modifier.fillMaxWidth())
}

@Composable
private fun AddressCard(address: BitcoinAddress) {
    WhiteCard { Column(Modifier.padding(20.dp)) { AddressText(address) } }
    if (address.hasOtherWays) Notice(stringResource(R.string.address_other_ways))
}

@Composable
private fun AddressText(address: BitcoinAddress) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.address_checked), style = MiftahText.Body)
        // Groups of four are easier to compare with another screen.
        Text(address.text.chunked(4).joinToString(" "), style = MiftahText.Code)
    }
}

/** What this wallet is called in "Found in" and in the list of what was checked. */
@Composable
private fun AddressWallet.title(): String = when (this) {
    AddressWallet.Automatic -> ""
    is AddressWallet.Single -> stringResource(R.string.address_place_single, account)
    is AddressWallet.Shared -> name ?: stringResource(R.string.address_place_scanned)
}

/** Neutral: the card has not proven anything yet. */
@Composable
fun InVaultScreen(step: AddressStep.InVault, onProve: () -> Unit, onAnother: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_verify), onBack)
        Differences(step.wallet.differences)
        SecondVaults(step.wallet)
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact(stringResource(R.string.address_found_in), step.wallet.title())
                AddressText(step.address)
            }
        }
        if (step.address.hasOtherWays) Notice(stringResource(R.string.address_other_ways))
        Text(stringResource(R.string.address_prove_info), style = MiftahText.Body)
        MainButton(stringResource(R.string.address_prove), onProve)
        SmallButton(stringResource(R.string.address_another), onAnother)
    }
}

/** Not found, with everything that was checked. Or nothing could be checked yet. */
@Composable
fun NowhereScreen(
    step: AddressStep.Nowhere,
    isLocked: Boolean,
    onVault: () -> Unit,
    onSaved: () -> Unit,
    onFurther: () -> Unit,
    onAccount: () -> Unit,
    onAnother: () -> Unit,
    onChoose: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.menu_verify), onBack)
        if (step.places.isEmpty()) {
            Text(stringResource(if (isLocked) R.string.address_locked else R.string.address_needs_vault), style = MiftahText.Body)
        } else {
            Notice(stringResource(R.string.address_nowhere), isError = true)
        }
        AddressCard(step.address)
        if (step.places.isNotEmpty()) {
            WhiteCard {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.address_places, step.searched), style = MiftahText.Body)
                    for (place in step.places) Text(place.wallet.title(), style = MiftahText.Item)
                }
            }
            if (isLocked) Text(stringResource(R.string.address_places_locked), style = MiftahText.Body)
        }
        if (isLocked) PillButton(stringResource(R.string.saved_open), onSaved, Modifier.fillMaxWidth())
        MainButton(stringResource(R.string.vault_scan), onVault)
        if (step.places.isNotEmpty()) {
            PillButton(stringResource(R.string.address_further), onFurther, Modifier.fillMaxWidth())
        }
        if (step.single != null) PillButton(stringResource(R.string.address_change_account), onAccount, Modifier.fillMaxWidth())
        SmallButton(stringResource(R.string.address_another), onAnother)
        SmallButton(stringResource(R.string.address_choose), onChoose)
    }
}

@StringRes
internal fun VaultScript.title(): Int = when (this) {
    VaultScript.NATIVE_SEGWIT -> R.string.vault_native
    VaultScript.NESTED_SEGWIT -> R.string.vault_nested
    VaultScript.LEGACY -> R.string.vault_legacy
}

/** Orange, never red: it can be a real second vault of the user. */
@Composable
internal fun SecondVaults(wallet: AddressWallet.Shared) {
    for (name in wallet.second) Notice(stringResource(R.string.vault_second, name))
}

/** The whole keys of a vault that is not saved, and the tick for them. The list closes after the tick unless it [isAlwaysOpen]. */
@Composable
internal fun ConfirmKeys(wallet: AddressWallet.Shared, onConfirm: () -> Unit, isAlwaysOpen: Boolean = false) {
    if (isAlwaysOpen || !wallet.isConfirmed) {
        Text(stringResource(R.string.vault_compare), style = MiftahText.Body)
        VaultFacts(wallet.vault, isAlwaysWhole = true)
    }
    CheckRow(stringResource(R.string.vault_confirm), wallet.isConfirmed, onConfirm)
}

@Composable
internal fun VaultFacts(vault: Vault, isAlwaysWhole: Boolean = false) {
    // A hacked wallet app can keep the fingerprint and path of a key, and change only the key.
    var showsKeys by remember(vault) { mutableStateOf(isAlwaysWhole) }
    if (!vault.fitsCard) Notice(stringResource(R.string.saved_long_path))
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact(stringResource(R.string.vault_signatures), stringResource(R.string.vault_of, vault.threshold, vault.keys.size))
            Fact(stringResource(R.string.vault_script), stringResource(vault.script.title()))
            Fact(
                stringResource(R.string.vault_order),
                stringResource(if (vault.isSorted) R.string.vault_sorted else R.string.vault_as_written),
            )
            Fact(
                stringResource(R.string.vault_checksum),
                stringResource(if (vault.hasChecksum) R.string.vault_checksum_right else R.string.vault_checksum_none),
            )
        }
    }
    vault.keys.forEachIndexed { index, key ->
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.vault_key, index + 1), style = MiftahText.Item)
                Fact(stringResource(R.string.vault_fingerprint), key.fingerprint.uppercase(), style = MiftahText.Code)
                Fact(stringResource(R.string.export_fact_path), key.path.toString(), style = MiftahText.Code)
                if (showsKeys) Text(key.xpub.chunked(4).joinToString(" "), style = MiftahText.Code)
            }
        }
    }
    Text(stringResource(R.string.vault_whole_info), style = MiftahText.Body)
    if (isAlwaysWhole) return
    PillButton(
        stringResource(if (showsKeys) R.string.vault_hide_keys else R.string.vault_show_keys),
        { showsKeys = !showsKeys },
        Modifier.fillMaxWidth(),
    )
}

@Composable
fun NotInVaultScreen(step: AddressStep.NotInVault, onVault: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_verify), onBack)
        Refusal(stringResource(R.string.vault_not_yours), isDanger = false)
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step.isFound) {
                    Fact(stringResource(R.string.address_found_in), step.wallet.title())
                    step.address?.let { AddressText(it) }
                }
                step.card.masterFingerprint?.let {
                    Fact(stringResource(R.string.address_fingerprint), it, style = MiftahText.Code)
                }
            }
        }
        Text(
            stringResource(if (step.isFound) R.string.vault_found_not_yours_info else R.string.vault_not_yours_info),
            style = MiftahText.Body,
        )
        PillButton(stringResource(R.string.vault_scan_other), onVault, Modifier.fillMaxWidth())
    }
}

@Composable
fun TypeAddressScreen(address: PinEntry, problem: AddressProblem?, onBack: () -> Unit, onContinue: () -> Unit) = CodeScreen(
    stringResource(R.string.address_type),
    address,
    stringResource(R.string.address_type_info),
    problem?.let { stringResource(it.message()) },
    onBack,
    onContinue,
    CodeTexts(
        length = stringResource(R.string.address_empty),
        show = null,
        hide = "",
        hidden = "",
        keysHidden = stringResource(R.string.address_keys),
        tooLong = stringResource(R.string.address_too_long),
    ),
    isDanger = problem?.isDanger == true,
)

/** The card is not needed any more, and the user may stop. */
@Composable
fun SearchAddressScreen(onCancel: () -> Unit) = BusyScreen(
    stringResource(R.string.address_searching),
    stringResource(R.string.address_searching_info),
) { PillButton(stringResource(R.string.action_cancel), onCancel) }

@Composable
fun AddressDoneScreen(
    step: AddressStep.Done,
    canSaveVaults: Boolean,
    onSave: () -> Unit,
    onConfirm: () -> Unit,
    onFurther: () -> Unit,
    onAccount: () -> Unit,
    onAnother: () -> Unit,
    onBack: () -> Unit,
) {
    val confirmed = step.confirmedTexts()
    Page {
        TopBar(stringResource(R.string.menu_verify), onBack)
        val vault = step.wallet as? AddressWallet.Shared
        if (vault != null) Differences(vault.differences)
        if (step.card.authenticity == Authenticity.MISMATCH) Notice(stringResource(R.string.address_mismatch), isError = true)
        val doubt = step.doubt
        when {
            confirmed != null -> Confirmed(confirmed)
            // It matches, but that is not good news, so it has no color. Orange when the user should do something.
            doubt != null -> {
                if (doubt == Doubt.NOT_CONFIRMED || doubt == Doubt.LONG_PATH) Notice(stringResource(doubt.text), style = MiftahText.Item)
                else WhiteCard { Text(stringResource(doubt.text), style = MiftahText.Item, modifier = Modifier.padding(20.dp)) }
                if (step.place?.isChange == true) Notice(stringResource(R.string.address_change_warning))
            }
            else -> Notice(stringResource(R.string.address_not_found, step.searched), isError = true)
        }
        if (vault != null) {
            SecondVaults(vault)
            if (!vault.isCompared && doubt != Doubt.NOT_COMPARED) Notice(stringResource(R.string.saved_not_compared))
        }
        if (step.check.address.hasOtherWays) Notice(stringResource(R.string.address_other_ways))
        AddressFacts(step)
        if (step.newVault != null && (doubt == null || doubt == Doubt.NOT_CONFIRMED)) ConfirmKeys(step.newVault!!, onConfirm)
        if (step.outcome == AddressOutcome.NOT_FOUND) {
            Text(stringResource(
                if (step.wallet is AddressWallet.Shared) R.string.vault_not_found_info else R.string.address_not_found_info,
            ), style = MiftahText.Body)
            PillButton(stringResource(R.string.address_further), onFurther, Modifier.fillMaxWidth())
            if (step.wallet is AddressWallet.Single) {
                PillButton(stringResource(R.string.address_change_account), onAccount, Modifier.fillMaxWidth())
            }
        }
        PillButton(stringResource(R.string.address_another), onAnother, Modifier.fillMaxWidth())
        if (step.canSave) {
            if (canSaveVaults) {
                PillButton(stringResource(R.string.save_button), onSave, Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.save_no_lock), style = MiftahText.Small)
            }
        }
    }
}

@Composable
private fun AddressFacts(step: AddressStep.Done) {
    val (address, wallet) = step.check
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AddressText(address)
            when (wallet) {
                AddressWallet.Automatic -> Unit
                is AddressWallet.Single -> {
                    SingleKeys.typeFor(address.kind)?.let {
                        Fact(stringResource(R.string.export_fact_type), stringResource(it.title()))
                    }
                    Fact(stringResource(R.string.export_account), wallet.account.toString())
                }
                is AddressWallet.Shared -> {
                    val vault = wallet.vault
                    Fact(stringResource(R.string.vault_title), stringResource(R.string.vault_of, vault.threshold, vault.keys.size))
                    Fact(stringResource(R.string.vault_script), stringResource(vault.script.title()))
                    wallet.name?.let { Fact(stringResource(R.string.saved_as), it) }
                }
            }
            step.place?.let { place ->
                val use = if (place.isChange) R.string.address_change else R.string.address_receive
                Fact(stringResource(R.string.address_use), stringResource(use))
                Fact(stringResource(R.string.address_number), place.number.toString())
            }
            for (cardPath in step.cardPaths) {
                val path = step.place?.let { "$cardPath/$it" } ?: cardPath.toString()
                Fact(stringResource(R.string.export_fact_path), path, style = MiftahText.Code)
            }
            step.card.masterFingerprint?.let {
                Fact(stringResource(R.string.address_fingerprint), it, style = MiftahText.Code)
            }
        }
    }
}
