// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.ChangeProof
import com.selfcustody21.miftah21.bitcoin.Compared
import com.selfcustody21.miftah21.bitcoin.FeeRate
import com.selfcustody21.miftah21.bitcoin.LockTime
import com.selfcustody21.miftah21.bitcoin.OutputUse
import com.selfcustody21.miftah21.bitcoin.Payment
import com.selfcustody21.miftah21.bitcoin.PaymentOutput
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.QrType
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SignedPayment
import com.selfcustody21.miftah21.bitcoin.VaultScript
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.flow.Review
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Unusual
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahText
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay

val PaymentScan = ScanTexts(
    R.string.sign_scan, R.string.sign_scan_info, R.string.sign_scan_not_allowed, R.string.sign_scan_missing, type = null,
)

/** [isVault]: the payment was compared with a vault, and not with the card alone. */
@StringRes
fun PaymentProblem.message(isVault: Boolean): Int = when (this) {
    PaymentProblem.NOT_A_PAYMENT -> R.string.payment_none
    PaymentProblem.SECRET -> R.string.payment_secret
    PaymentProblem.DAMAGED -> R.string.payment_damaged
    PaymentProblem.MIXED -> R.string.vault_mixed
    PaymentProblem.TOO_LARGE -> R.string.payment_too_large
    PaymentProblem.NEW_VERSION -> R.string.payment_new_version
    PaymentProblem.TAPROOT -> R.string.payment_taproot
    PaymentProblem.SPECIAL -> R.string.payment_special
    PaymentProblem.NOT_VALID -> R.string.payment_not_valid
    PaymentProblem.TESTNET -> R.string.payment_testnet
    PaymentProblem.COMPLETE -> R.string.payment_complete
    PaymentProblem.FINISHED -> R.string.payment_finished
    PaymentProblem.OTHER_WALLET -> if (isVault) R.string.payment_other_vault else R.string.payment_other_card
    PaymentProblem.NO_FINGERPRINT -> R.string.payment_no_fingerprint
    PaymentProblem.OTHER_PATH -> R.string.payment_other_path
    PaymentProblem.CHANGED_VAULT -> R.string.payment_changed_vault
    PaymentProblem.DIFFERENT_VAULT -> R.string.payment_different_vault
    PaymentProblem.LONG_PATH -> R.string.payment_long_path
    PaymentProblem.OTHER_KEYS -> if (isVault) R.string.payment_other_keys else R.string.payment_other_key
    PaymentProblem.HASH_TYPE -> R.string.payment_hash_type
    PaymentProblem.NO_AMOUNT -> R.string.payment_no_amount
    PaymentProblem.NO_PREVIOUS_PAYMENT -> R.string.payment_no_previous
    PaymentProblem.WRONG_PREVIOUS_PAYMENT -> R.string.payment_wrong_previous
    PaymentProblem.WRONG_AMOUNTS -> R.string.payment_wrong_amounts
    PaymentProblem.CHANGED_AMOUNT -> R.string.payment_changed_amount
    PaymentProblem.UNKNOWN_OUTPUT -> R.string.payment_unknown_output
    PaymentProblem.MONEY_IN_DATA -> R.string.payment_money_in_data
    PaymentProblem.FALSE_CHANGE -> R.string.payment_false_change
    PaymentProblem.FALSE_SIGNATURE -> R.string.payment_false_signature
    PaymentProblem.OTHER_CARD -> R.string.vault_not_yours
    PaymentProblem.ALREADY_SIGNED -> R.string.payment_already_signed
}

/**
 * Something false or changed, a secret, a signature that others could misuse, or money that would be lost.
 * All others are normal situations. A new problem must say here what it is.
 */
val PaymentProblem.isDanger: Boolean get() = when (this) {
    PaymentProblem.SECRET, PaymentProblem.CHANGED_VAULT, PaymentProblem.DIFFERENT_VAULT, PaymentProblem.OTHER_KEYS,
    PaymentProblem.HASH_TYPE, PaymentProblem.WRONG_PREVIOUS_PAYMENT,
    PaymentProblem.WRONG_AMOUNTS, PaymentProblem.CHANGED_AMOUNT, PaymentProblem.UNKNOWN_OUTPUT,
    PaymentProblem.MONEY_IN_DATA, PaymentProblem.FALSE_CHANGE, PaymentProblem.FALSE_SIGNATURE -> true
    PaymentProblem.NOT_A_PAYMENT, PaymentProblem.DAMAGED, PaymentProblem.MIXED, PaymentProblem.TOO_LARGE,
    PaymentProblem.NEW_VERSION, PaymentProblem.TAPROOT, PaymentProblem.SPECIAL, PaymentProblem.NOT_VALID,
    PaymentProblem.TESTNET, PaymentProblem.COMPLETE, PaymentProblem.FINISHED, PaymentProblem.OTHER_WALLET, PaymentProblem.OTHER_PATH,
    PaymentProblem.LONG_PATH,
    PaymentProblem.NO_AMOUNT, PaymentProblem.NO_PREVIOUS_PAYMENT, PaymentProblem.OTHER_CARD,
    PaymentProblem.ALREADY_SIGNED, PaymentProblem.NO_FINGERPRINT -> false
}

val SignStop.isDanger: Boolean get() = when (this) {
    SignStop.FALSE_SIGNATURE -> true
    SignStop.TWO_FACTOR, SignStop.OTHER_KEY -> false
}

@Composable
fun SignRefusedScreen(reason: SignStop, onBack: () -> Unit) {
    val text = when (reason) {
        SignStop.TWO_FACTOR -> R.string.sign_two_factor
        SignStop.OTHER_KEY -> R.string.sign_other_key
        SignStop.FALSE_SIGNATURE -> R.string.sign_false_signature
    }
    Page {
        TopBar(stringResource(R.string.sign_refused_title), onBack)
        Refusal(stringResource(text), reason.isDanger)
        PillButton(stringResource(R.string.action_done), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun AskVaultScreen(
    step: SignStep.AskVault,
    isLocked: Boolean,
    mustCompare: Boolean,
    onSaved: () -> Unit,
    onScan: () -> Unit,
    onWithout: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.sign_vault), onBack)
        step.problem?.let { Refusal(stringResource(it.message(isVault = true)), it.isDanger) }
        val info = when {
            isLocked -> R.string.sign_vault_locked
            mustCompare -> R.string.sign_vault_compare_first
            else -> R.string.sign_vault_info
        }
        Text(stringResource(info), style = MiftahText.Body)
        // The saved vault is the best proof, so it comes first when there is one.
        if (isLocked || mustCompare) {
            MainButton(stringResource(if (isLocked) R.string.saved_open else R.string.saved_compare), onSaved)
            PillButton(stringResource(R.string.vault_scan), onScan, Modifier.fillMaxWidth())
        } else {
            MainButton(stringResource(R.string.sign_vault_scan), onScan)
        }
        if (step.canGoWithout && !isLocked && !mustCompare) {
            PillButton(stringResource(R.string.sign_vault_without), onWithout, Modifier.fillMaxWidth())
            Text(stringResource(R.string.sign_vault_without_info), style = MiftahText.Small)
        }
    }
}

@Composable
fun SignVaultScreen(
    step: SignStep.ShowVault,
    onConfirm: () -> Unit,
    onContinue: () -> Unit,
    onCompare: () -> Unit,
    onScan: () -> Unit,
    onBack: () -> Unit,
) {
    val wallet = step.wallet
    Page {
        TopBar(stringResource(R.string.vault_title), onBack)
        Differences(wallet.differences)
        when {
            wallet.differences.isNotEmpty() -> {
                Text(stringResource(R.string.sign_vault_different), style = MiftahText.Item)
                if (step.mayBeOtherVault) Text(stringResource(R.string.sign_other_vault), style = MiftahText.Item)
            }
            !wallet.isCompared -> {
                Text(stringResource(R.string.sign_vault_not_compared), style = MiftahText.Item)
                PillButton(stringResource(R.string.saved_compare), onCompare, Modifier.fillMaxWidth())
            }
            wallet.name != null -> WhiteCard { Column(Modifier.padding(20.dp)) { Fact(stringResource(R.string.saved_as), wallet.name) } }
        }
        SecondVaults(wallet)
        // A vault that is different is never used, so there is nothing to confirm.
        if (wallet.name == null && wallet.differences.isEmpty()) ConfirmKeys(wallet, onConfirm, isAlwaysOpen = true)
        else VaultFacts(wallet.vault)
        if (step.canContinue) PillButton(stringResource(R.string.pin_continue), onContinue, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.vault_scan_other), onScan, Modifier.fillMaxWidth())
    }
}

@Composable
fun SignChooseVaultScreen(
    fitting: List<SavedVault>,
    onChoose: (SavedVault) -> Unit,
    onScan: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.saved_choose), onBack)
        Text(stringResource(R.string.sign_many_saved_fit), style = MiftahText.Body)
        for (saved in fitting) WhiteCard { VaultRow(saved) { onChoose(saved) } }
        PillButton(stringResource(R.string.vault_scan), onScan, Modifier.fillMaxWidth())
    }
}

@Composable
fun ReadKeyScreen(onContinue: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.sign_read_key), onBack)
        Text(stringResource(R.string.sign_read_key_info), style = MiftahText.Body)
        Text(stringResource(R.string.sign_read_key_next), style = MiftahText.Item)
        PillButton(stringResource(R.string.pin_continue), onContinue, Modifier.fillMaxWidth())
    }
}

/** The card is not needed now, and the user may stop. */
@Composable
fun SignBusyScreen(onCancel: () -> Unit) =
    BusyScreen(stringResource(R.string.sign_checking), stringResource(R.string.address_searching_info)) {
        PillButton(stringResource(R.string.action_cancel), onCancel)
    }

internal fun sats(amount: Long) = String.format(Locale.US, "%,d", amount)

internal fun btc(amount: Long): String = BigDecimal.valueOf(amount, 8).toPlainString()

/** Both units, because a mistake in one of them is easy to miss. */
@Composable
internal fun Amount(amount: Long, isLarge: Boolean = false) {
    Column {
        Text(stringResource(R.string.amount_btc, btc(amount)), style = if (isLarge) MiftahText.Heading else MiftahText.Item)
        Text(stringResource(R.string.amount_sats, sats(amount)), style = MiftahText.Body)
    }
}

/** Always the whole address. Groups of four are easier to compare. */
@Composable
internal fun WholeAddress(address: String) = Text(address.chunked(4).joinToString(" "), style = MiftahText.Code)

/** Everything that the user must know before signing. What is unusual is never hidden under "More details". */
@Composable
fun SignSummaryScreen(
    step: SignStep.Summary,
    onFee: () -> Unit,
    onUnproven: () -> Unit,
    onSign: () -> Unit,
    onStop: () -> Unit,
    onExplain: (Unusual) -> Unit,
    onBack: () -> Unit,
) {
    val payment = step.review.payment
    Page {
        TopBar(stringResource(R.string.sign_summary), onBack)
        if (payment.isFeeHigh) Notice(stringResource(R.string.sign_fee_high), isError = true)
        VaultLine(step.review, signaturesBefore(payment))
        Receivers(step.review)
        if (step.review.receivers.isNotEmpty()) Text(stringResource(R.string.sign_compare), style = MiftahText.Item)
        WhiteCard { Column(Modifier.padding(20.dp)) { Fee(payment) } }
        if (step.review.receivers.isEmpty()) ComesBack(payment)
        changeText(step.review, payment.change)?.let {
            if (it.isDoubtful) Notice(it.text) else WhiteCard { ChangeLine(it, Modifier.padding(20.dp)) }
        }
        step.review.newVault?.let { SecondVaults(it) }
        FarAway(step.review, payment, isSigned = false, onExplain)
        Cautions(payment, onExplain)
        MoreDetails {
            ChangeAndFee(payment)
            WalletFacts(step.review)
            SignerFacts(step.review, payment, R.string.signer_now)
            payment.inputs.forEachIndexed { at, input ->
                Column {
                    Text(stringResource(R.string.details_input, at + 1), style = MiftahText.Body)
                    Amount(input.amount)
                    Text(ownPath(payment, input.place), style = MiftahText.Code)
                }
            }
            // The others are under "Change".
            payment.outputs.forEachIndexed { at, output -> if (output !in payment.own) OutputFacts(payment, at, output) }
            Fact(stringResource(R.string.details_total_in), stringResource(R.string.amount_sats, sats(payment.inputs.sumOf { it.amount })))
            Fact(stringResource(R.string.details_total_out), stringResource(R.string.amount_sats, sats(payment.outputs.sumOf { it.amount })))
            Fact(
                stringResource(R.string.sign_fee_later),
                stringResource(if (payment.canBeReplaced) R.string.sign_yes else R.string.sign_not),
            )
            if (payment.lockTime == null) Fact(stringResource(R.string.sign_lock_time), stringResource(R.string.details_no_lock))
            IdFact(payment)
        }
        if (payment.isFeeHigh) {
            CheckRow(stringResource(R.string.sign_fee_confirm, sats(payment.fee)), step.isFeeConfirmed, onFee)
        }
        if (payment.hasUnprovenAmounts) {
            CheckRow(stringResource(R.string.sign_unproven_confirm), step.isUnprovenConfirmed, onUnproven)
        }
        MainButton(stringResource(R.string.sign_yes_sign), onSign, enabled = step.canSign)
        PillButton(stringResource(R.string.sign_no), onStop, Modifier.fillMaxWidth())
    }
}

/** For a single wallet nothing is said about signatures: there is only one. */
internal val Payment.isVault get() = wallet.vault != null || wallet.isUnknown

@Composable
private fun signaturesBefore(payment: Payment): String {
    val (done, needed) = payment.signatures to payment.threshold
    return when (done) {
        0 -> pluralStringResource(R.plurals.sign_state_none, needed, needed)
        needed - 1 -> pluralStringResource(R.plurals.sign_state_last, done, done)
        else -> pluralStringResource(R.plurals.sign_state_some, done, done, needed)
    }
}

@Composable
private fun signaturesAfter(signed: SignedPayment): String {
    val missing = signed.payment.threshold - signed.payment.signatures
    return when {
        !signed.payment.isVault -> stringResource(R.string.signed_ready)
        signed.isComplete -> stringResource(R.string.signed_complete)
        else -> pluralStringResource(R.plurals.signed_missing, missing, missing)
    }
}

@Composable
private fun VaultLine(review: Review, signatures: String) {
    if (!review.payment.isVault) return
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact(stringResource(R.string.vault_title), vaultName(review))
            Text(signatures, style = MiftahText.Item)
        }
    }
}

@Composable
internal fun vaultName(review: Review) = review.vaultName ?: stringResource(
    if (review.payment.wallet.isUnknown) R.string.details_vault_unknown else R.string.address_place_scanned,
)

/** Every address that gets money, always whole and with its own amount. */
@Composable
private fun Receivers(review: Review) {
    val receivers = review.receivers
    if (receivers.isEmpty()) {
        WhiteCard { Text(stringResource(R.string.sign_nothing_leaves), style = MiftahText.Item, modifier = Modifier.padding(20.dp)) }
    }
    receivers.forEachIndexed { at, output ->
        WhiteCard {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) { ReceiverFacts(at, receivers.size, output) }
        }
        noteAbout(output)?.let { Notice(stringResource(it)) }
    }
    if (receivers.size > 1) WhiteCard { Column(Modifier.padding(20.dp)) { Leaves(review.payment) } }
}

@Composable
private fun ReceiverFacts(at: Int, count: Int, output: PaymentOutput) {
    if (count > 1) Text(stringResource(R.string.sign_address, at + 1, count), style = MiftahText.Item)
    Column {
        Text(stringResource(R.string.sign_sends), style = MiftahText.Body)
        Amount(output.amount, isLarge = true)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.sign_to), style = MiftahText.Body)
        WholeAddress(output.address.orEmpty())
    }
}

@StringRes
private fun noteAbout(output: PaymentOutput): Int? = when {
    output.mayBeOwn -> R.string.sign_may_be_own
    output.isClaimed -> R.string.sign_not_proven
    else -> null
}

@Composable
private fun Leaves(payment: Payment) = Column {
    Text(stringResource(R.string.sign_leaves), style = MiftahText.Body)
    Amount(payment.leaving)
}

@Composable
private fun Fee(payment: Payment) = Column {
    Text(stringResource(R.string.sign_fee), style = MiftahText.Body)
    Amount(payment.fee)
}

/** After signing, everything about the money is in one block. All of it is from the signed payment. */
@Composable
private fun SignedFacts(review: Review, signed: SignedPayment) = WhiteCard {
    val payment = signed.payment
    val receivers = payment.receivers
    Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
        receivers.forEachIndexed { at, output -> ReceiverFacts(at, receivers.size, output) }
        if (receivers.isEmpty()) {
            Text(stringResource(R.string.sign_nothing_leaves), style = MiftahText.Item)
            for (output in payment.own) {
                Column {
                    Text(stringResource(output.title()), style = MiftahText.Body)
                    Amount(output.amount, isLarge = true)
                    WholeAddress(output.address.orEmpty())
                }
            }
        }
        if (receivers.size > 1) Leaves(payment)
        Fee(payment)
        changeText(review, signed.change)?.let { if (it.isDoubtful) Notice(it.text) else ChangeLine(it) }
    }
}

/** Directly under [SignedFacts], and never under "More details". */
@Composable
private fun SignedNotes(review: Review, payment: Payment, onExplain: (Unusual) -> Unit) {
    // The user agreed to it before, and red is never next to green.
    if (payment.isFeeHigh) Notice(stringResource(R.string.sign_fee_high))
    val receivers = payment.receivers
    receivers.forEachIndexed { at, output ->
        val note = stringResource(noteAbout(output) ?: return@forEachIndexed)
        val address = stringResource(R.string.sign_address, at + 1, receivers.size)
        Notice(if (receivers.size > 1) stringResource(R.string.signed_note_about, address, note) else note)
    }
    FarAway(review, payment, isSigned = true, onExplain)
    Cautions(payment, onExplain)
}

/** Nothing for a change that is not proven: its address has its own note. */
@Composable
private fun changeText(review: Review, change: ChangeProof): ChangeWords? = when (change) {
    ChangeProof.SINGLE -> ChangeWords(stringResource(R.string.change_single), isChecked = true)
    ChangeProof.VAULT ->
        if (!review.isVaultTrusted) {
            ChangeWords(stringResource(R.string.change_not_confirmed), isChecked = false, isDoubtful = true)
        } else {
            ChangeWords(
                review.vaultName?.let { stringResource(R.string.change_saved_vault, it) } ?: stringResource(R.string.change_vault),
                isChecked = true,
            )
        }
    ChangeProof.NONE -> ChangeWords(stringResource(R.string.change_none), isChecked = false)
    ChangeProof.NOT_PROVEN -> null
}

/** [isDoubtful]: right for the scanned vault, but nobody confirmed that vault. Then it is orange. */
private class ChangeWords(val text: String, val isChecked: Boolean, val isDoubtful: Boolean = false)

/** Green only when Miftah21 proved every change address. */
@Composable
private fun ChangeLine(words: ChangeWords, modifier: Modifier = Modifier) =
    if (words.isChecked) ProvenLine(words.text, modifier) else Text(words.text, modifier, style = MiftahText.Item)

/** The first part of "More details", before and after signing. */
@Composable
private fun ChangeAndFee(payment: Payment) {
    if (payment.own.isNotEmpty()) Text(stringResource(R.string.details_change), style = MiftahText.Item)
    payment.outputs.forEachIndexed { at, output -> if (output in payment.own) OutputFacts(payment, at, output) }
    Fee(payment)
    Fact(stringResource(R.string.details_fee_rate), feeRateText(payment.feeRate))
}

@Composable
private fun feeRateText(rate: FeeRate): String {
    val number = String.format(Locale.US, "%,.1f", BigDecimal.valueOf(rate.tenths, 1))
    return when {
        rate.isTiny -> stringResource(R.string.fee_rate_tiny)
        rate.isExact -> stringResource(R.string.fee_rate_exact, number)
        else -> stringResource(R.string.fee_rate_rounded, number)
    }
}

/** Only addresses that Miftah21 calculated itself. In full only when nothing leaves: else they are under "More details". */
@Composable
private fun ComesBack(payment: Payment) {
    for (output in payment.own) {
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusBadge(stringResource(output.title()), R.drawable.ic_info)
                Amount(output.amount)
                WholeAddress(output.address.orEmpty())
            }
        }
    }
}

@StringRes
private fun PaymentOutput.title() = when (use) {
    OutputUse.CHANGE -> R.string.sign_change
    OutputUse.OWN -> R.string.sign_own
    OutputUse.LEAVES -> R.string.details_leaves
    OutputUse.DATA -> R.string.sign_data
}

/** Money that comes back, but to an address that a wallet app may not find again. */
@Composable
private fun FarAway(review: Review, payment: Payment, isSigned: Boolean, onExplain: (Unusual) -> Unit) {
    val far = payment.farAway
    if (far.isEmpty()) return
    val isScanned = payment.isVault && !review.isVaultTrusted
    val text = when {
        far.size == 1 && isScanned -> if (isSigned) R.string.far_after_scanned else R.string.far_before_scanned
        far.size == 1 -> if (isSigned) R.string.far_after else R.string.far_before
        isScanned -> if (isSigned) R.string.far_after_scanned_many else R.string.far_before_scanned_many
        else -> if (isSigned) R.string.far_after_many else R.string.far_before_many
    }
    val number = if (far.size == 1) far[0].place!!.number else far.size
    LinkNotice(
        stringResource(R.string.far_title), stringResource(text, sats(number.toLong())), stringResource(R.string.what_is_this),
        isError = false, onLink = { onExplain(Unusual.ADDRESS) },
    )
}

/** Everything unusual that is not about one address. Before and after signing. */
@Composable
private fun Cautions(payment: Payment, onExplain: (Unusual) -> Unit) {
    payment.lockTime?.let {
        val time = when (it) {
            is LockTime.Block -> stringResource(R.string.sign_after_block, sats(it.number))
            is LockTime.Time -> stringResource(R.string.sign_after_time, day(it.seconds))
        }
        if (it.isLater(System.currentTimeMillis() / 1000)) {
            Notice(stringResource(R.string.sign_wait, time))
        } else {
            Text(stringResource(R.string.sign_lock_line, time), style = MiftahText.Small)
        }
    }
    if (payment.mustWait) Notice(stringResource(R.string.sign_must_wait))
    // Many wallet apps leave out the earlier payments, but then a false amount would hide a high fee.
    if (payment.hasUnprovenAmounts) {
        LinkNotice(
            stringResource(R.string.sign_unproven_title), stringResource(R.string.sign_unproven), stringResource(R.string.what_is_this),
            isError = false, onLink = { onExplain(Unusual.AMOUNTS) },
        )
    }
    if (payment.mayBeMixed) Notice(stringResource(R.string.sign_may_be_mixed))
    if (payment.outputs.any { it.use == OutputUse.DATA }) Text(stringResource(R.string.sign_data_line), style = MiftahText.Small)
}

/** Previews can start with the details open. */
val LocalOpenDetails = staticCompositionLocalOf { false }

/** Closed at first. Nothing unusual is only here. */
@Composable
private fun MoreDetails(content: @Composable ColumnScope.() -> Unit) {
    val isOpenAtFirst = LocalOpenDetails.current
    var isOpen by remember { mutableStateOf(isOpenAtFirst) }
    SmallButton(stringResource(if (isOpen) R.string.details_less else R.string.details_more)) { isOpen = !isOpen }
    if (isOpen) WhiteCard { Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), content = content) }
}

@Composable
private fun WalletFacts(review: Review) {
    val payment = review.payment
    val script = payment.inputs[0].script
    val type = when {
        !payment.isVault -> stringResource(
            when {
                !script.isSegwit -> WalletType.SINGLE_LEGACY
                script.redeem != null -> WalletType.SINGLE_NESTED_SEGWIT
                else -> WalletType.SINGLE_NATIVE_SEGWIT
            }.title(),
        )
        !script.isSegwit -> stringResource(VaultScript.LEGACY.title())
        script.redeem != null -> stringResource(VaultScript.NESTED_SEGWIT.title())
        else -> stringResource(VaultScript.NATIVE_SEGWIT.title())
    }
    if (payment.isVault) {
        Fact(stringResource(R.string.vault_title), vaultName(review))
        Fact(stringResource(R.string.vault_signatures), stringResource(R.string.vault_of, payment.threshold, script.keys.size))
        Fact(stringResource(R.string.vault_script), type)
    } else {
        Fact(stringResource(R.string.details_single), type)
    }
}

/** Who signed, and who did not. [now]: what is said about this card. */
@Composable
private fun SignerFacts(review: Review, payment: Payment, @StringRes now: Int) {
    if (!payment.isVault) return
    for (signer in payment.signers) {
        val isThisCard = review.approval.isSigner(signer)
        val name = signer.fingerprint?.uppercase() ?: stringResource(R.string.signer_unknown)
        Fact(
            if (isThisCard) stringResource(R.string.signer_this_card, name) else name,
            stringResource(if (isThisCard) now else if (signer.hasSigned) R.string.signer_done else R.string.signer_missing),
        )
    }
    if (payment.wallet.isUnknown) Text(stringResource(R.string.signer_not_proven), style = MiftahText.Small)
}

/** A vault has many keys, so only the last two numbers are the same for all of them. */
internal fun ownPath(payment: Payment, place: AddressPlace) =
    payment.wallet.origins.singleOrNull()?.let { "${it.path}/$place" } ?: "\u2026/$place"

@Composable
private fun OutputFacts(payment: Payment, at: Int, output: PaymentOutput) {
    Column {
        Text(stringResource(R.string.details_output, at + 1, stringResource(output.title())), style = MiftahText.Body)
        if (output.use == OutputUse.DATA) {
            Text(stringResource(R.string.sign_data_no_address), style = MiftahText.Item)
        } else {
            Amount(output.amount)
            WholeAddress(output.address.orEmpty())
        }
        output.place?.let { Text(ownPath(payment, it), style = MiftahText.Code) }
    }
}

@Composable
private fun IdFact(payment: Payment) {
    val id = payment.finalId
    if (id != null) Fact(stringResource(R.string.details_id), id.chunked(4).joinToString(" "), style = MiftahText.Code)
    else Fact(stringResource(R.string.details_id), stringResource(R.string.details_id_later))
}

/** Always in UTC, as the network counts. */
private fun day(seconds: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(seconds * 1000))

@Composable
fun SignDifferentScreen(onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.signed_different_title), onBack)
        Notice(stringResource(R.string.signed_different), isError = true)
        PillButton(stringResource(R.string.action_done), onBack, Modifier.fillMaxWidth())
    }
}

/** The result and the QR code on one page. The screen stays on and bright only here. */
@Composable
fun SignedScreen(
    step: SignStep.Done,
    canSaveVaults: Boolean,
    onSize: (QrSize) -> Unit,
    onOtherType: () -> Unit,
    onSave: () -> Unit,
    onDone: () -> Unit,
    onExplain: (Unusual) -> Unit,
    onBack: () -> Unit,
) {
    val payment = step.signed.payment
    StayBright()
    Page {
        TopBar(stringResource(R.string.signed_title), onBack)
        step.confirmedTexts()?.let { Confirmed(it) }
        Text(signaturesAfter(step.signed), style = MiftahText.Item)
        SignedFacts(step.review, step.signed)
        SignedNotes(step.review, payment, onExplain)
        // Its own state only: the QR code below goes on.
        MoreDetails {
            ChangeAndFee(payment)
            Text(stringResource(R.string.compared_title), style = MiftahText.Body)
            Compared.entries.forEach { ComparedRow(it, isSame = it in step.signed.compared) }
            WalletFacts(step.review)
            SignerFacts(step.review, payment, R.string.signer_done)
            IdFact(payment)
        }
        Text(
            stringResource(if (step.signed.isComplete) R.string.signed_next_send else R.string.signed_next_sign),
            style = MiftahText.Item,
        )
        SignedQr(step)
        val sizes = if (step.type == QrType.TEXT || step.type == QrType.HEX) emptyList() else QrSize.entries
        sizes.getOrNull(step.size.ordinal - 1)?.let {
            PillButton(stringResource(R.string.signed_easier), { onSize(it) }, Modifier.fillMaxWidth())
        }
        sizes.getOrNull(step.size.ordinal + 1)?.let {
            PillButton(stringResource(R.string.signed_faster), { onSize(it) }, Modifier.fillMaxWidth())
        }
        SmallButton(stringResource(R.string.signed_other_type), onOtherType)
        if (step.newVault != null) {
            if (canSaveVaults) PillButton(stringResource(R.string.save_button), onSave, Modifier.fillMaxWidth())
            else Text(stringResource(R.string.save_no_lock), style = MiftahText.Small)
        }
        PillButton(stringResource(R.string.action_done), onDone, Modifier.fillMaxWidth())
    }
}

/** Five pictures in a second. */
@Composable
private fun SignedQr(step: SignStep.Done) {
    val parts = step.signed.parts(step.size, step.type)
    var at by remember(parts) { mutableIntStateOf(0) }
    LaunchedEffect(parts) {
        while (parts.size > 1) {
            delay(PICTURE_MS)
            at = (at + 1) % parts.size
        }
    }
    QrPanel(parts[at], if (parts.size > 1) R.string.signed_qr else R.string.signed_qr_one)
    if (parts.size > 1) Text(stringResource(R.string.signed_scan_info), style = MiftahText.Body)
}

/** A check mark only for what was really compared. In neutral colors: green is for the card. */
@Composable
private fun ComparedRow(what: Compared, isSame: Boolean) {
    val name = stringResource(
        when (what) {
            Compared.ADDRESSES -> R.string.compared_addresses
            Compared.AMOUNTS -> R.string.compared_amounts
            Compared.FEE -> R.string.compared_fee
            Compared.CHANGE -> if (isSame) R.string.compared_change else R.string.compared_no_change
            Compared.INPUTS -> R.string.compared_inputs
        },
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (isSame) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), MiftahColors.Ink)
        else Spacer(Modifier.size(20.dp))
        Text(name, style = MiftahText.Item)
    }
}

@StringRes
private fun QrType.text(): Int = when (this) {
    QrType.UR -> R.string.qr_type_ur
    QrType.BBQR -> R.string.qr_type_bbqr
    QrType.OLD_UR -> R.string.qr_type_old_ur
    QrType.TEXT_PARTS -> R.string.qr_type_parts
    QrType.TEXT -> R.string.qr_type_text
    QrType.HEX -> R.string.qr_type_hex
}

@Composable
fun QrTypeScreen(step: SignStep.Done, onChoose: (QrType) -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.signed_other_type), onBack)
        Text(stringResource(R.string.qr_type_info), style = MiftahText.Body)
        WhiteCard {
            step.signed.types.forEach { type ->
                ChoiceRow(stringResource(type.text()), isSelected = type == step.type) { onChoose(type) }
            }
        }
    }
}

@Composable
private fun StayBright() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val before = window.attributes.screenBrightness
        fun brightness(value: Float) {
            window.attributes = window.attributes.apply { screenBrightness = value }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        brightness(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL)
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            brightness(before)
        }
    }
}

@Composable
fun LeaveSignedScreen(onFinish: () -> Unit, onShow: () -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.signed_leave), onBack)
        Text(stringResource(R.string.signed_leave_info), style = MiftahText.Item)
        PillButton(stringResource(R.string.signed_show_again), onShow, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.signed_finish), onFinish, Modifier.fillMaxWidth())
    }
}

private const val PICTURE_MS = 200L
