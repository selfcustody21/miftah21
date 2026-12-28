// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.MAX_TRIES
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.card.menuFor
import com.selfcustody21.miftah21.flow.PinEntry
import com.selfcustody21.miftah21.flow.PukEntry
import com.selfcustody21.miftah21.flow.SetUpOutcome
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun ChoosePinScreen(pin: PinEntry, isDifferent: Boolean, onBack: () -> Unit, onContinue: () -> Unit) = CodeScreen(
    stringResource(R.string.set_up_pin_title),
    pin,
    stringResource(R.string.set_up_pin_info),
    if (isDifferent) stringResource(R.string.set_up_pin_different) else null,
    onBack,
    onContinue,
    isDanger = false,
)

@Composable
fun RepeatPinScreen(pin: PinEntry, onBack: () -> Unit, onContinue: () -> Unit) = CodeScreen(
    stringResource(R.string.set_up_repeat_title),
    pin,
    stringResource(R.string.set_up_repeat_info),
    null,
    onBack,
    onContinue,
)

/** In groups of four, each character drawn alone, so no full PUK text is made. */
@Composable
fun ShowPukScreen(puk: PinEntry, onBack: () -> Unit, onContinue: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.set_up_puk_title), onBack)
        Notice(stringResource(R.string.set_up_puk_info), isError = true)
        WhiteCard {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (start in 0 until puk.length step PukEntry.GROUP) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (index in start until minOf(start + PukEntry.GROUP, puk.length)) {
                                val style = MiftahText.Code.copy(fontSize = MiftahText.Code.fontSize * 1.3f)
                                Text(
                                    puk[index].toString(),
                                    style = style,
                                    modifier = Modifier.semantics { isSensitiveData = true },
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.set_up_puk_use), style = MiftahText.Body)
        Text(stringResource(R.string.set_up_puk_away), style = MiftahText.Item)
        PillButton(stringResource(R.string.set_up_puk_written), onContinue, Modifier.fillMaxWidth())
    }
}

/** Only the form of Miftah21, because it made this PUK a moment ago. */
@Composable
fun RepeatPukScreen(typed: PukEntry, isWrong: Boolean, onBack: () -> Unit, onContinue: () -> Unit) = PukScreen(
    stringResource(R.string.set_up_type_puk_title),
    typed,
    onBack,
    onContinue,
    message = {
        if (isWrong) Info(stringResource(R.string.set_up_type_puk_wrong))
        else Text(stringResource(R.string.set_up_type_puk_info), style = MiftahText.Body)
    },
) {
    if (typed.isNotFromMiftah21) Notice(stringResource(R.string.set_up_type_puk_foreign))
}

@Composable
fun SetUpTapScreen(hasName: Boolean, problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_setup), onBack)
        if (problem != null) {
            CardProblem(problem, R.string.set_up_not_sent)
        }
        val body = if (hasName) R.string.set_up_tap_body_name else R.string.set_up_tap_body
        TapArea(nfc, R.string.pin_tap_title, body, onNfcSettings)
    }
}

/** The card was lost after the PIN and PUK were sent. This tap only reads. */
@Composable
fun CheckSetUpScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.reset_check_title), onBack)
        Notice(stringResource(R.string.set_up_unknown), isError = true)
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, R.string.set_up_check_body, onNfcSettings)
    }
}

@Composable
fun SetUpStillNewScreen(onBack: () -> Unit, onTryAgain: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.set_up_still_new_title), onBack)
        Notice(stringResource(R.string.set_up_still_new))
        PillButton(stringResource(R.string.action_try_again), onTryAgain, Modifier.fillMaxWidth())
    }
}

@Composable
fun SetUpDoneScreen(step: Step.SetUpDone, onBack: () -> Unit, onContinue: () -> Unit) {
    val outcome = step.outcome
    val card = step.card
    val confirmed = step.confirmedTexts()
    Page {
        val title = when (outcome) {
            SetUpOutcome.DONE, SetUpOutcome.FOUND -> R.string.set_up_done_title
            SetUpOutcome.PIN_NOT_ACCEPTED -> R.string.set_up_pin_refused_title
            SetUpOutcome.REFUSED -> R.string.set_up_refused_title
        }
        TopBar(stringResource(title), onBack)
        if (confirmed != null) {
            Confirmed(confirmed)
        } else {
            val isRefused = outcome == SetUpOutcome.REFUSED
            Notice(stringResource(if (isRefused) R.string.set_up_refused else R.string.set_up_pin_refused), isError = true)
        }
        when (step.name) {
            SetUpName.NOT_SAVED -> Refusal(stringResource(R.string.set_up_name_not_saved), isDanger = false)
            SetUpName.NOT_SUPPORTED -> Refusal(stringResource(R.string.set_up_name_not_supported), isDanger = false)
            SetUpName.SAVED, SetUpName.NOT_ASKED -> Unit
        }
        val canReset = CardAction.FACTORY_RESET in menuFor(card)
        if (outcome == SetUpOutcome.REFUSED) {
            val help = if (canReset) R.string.set_up_refused_reset else R.string.set_up_refused_no_reset
            Text(stringResource(help), style = MiftahText.Body)
        }
        if (card.isSetUp) {
            WhiteCard {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (step.name == SetUpName.SAVED) Fact(stringResource(R.string.menu_card_name), card.label.orEmpty())
                    Fact(stringResource(R.string.overview_pin_tries), card.pinTriesLeft.toString())
                    Fact(stringResource(R.string.overview_puk_tries), card.pukTriesLeft.toString())
                }
            }
            if (confirmed != null && minOf(card.pinTriesLeft, card.pukTriesLeft) < MAX_TRIES) {
                Notice(stringResource(R.string.set_up_fewer_tries))
            }
        }
        when {
            outcome == SetUpOutcome.DONE ->
                PillButton(stringResource(R.string.export_continue), onContinue, Modifier.fillMaxWidth())
            outcome == SetUpOutcome.FOUND ->
                PillButton(stringResource(R.string.enter_pin), onContinue, Modifier.fillMaxWidth())
            canReset -> PillButton(stringResource(R.string.menu_reset), onContinue, Modifier.fillMaxWidth())
            else -> PillButton(stringResource(R.string.action_done), onBack, Modifier.fillMaxWidth())
        }
    }
}
