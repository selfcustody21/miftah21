// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.flow.NewPinProblem
import com.selfcustody21.miftah21.flow.PinEntry
import com.selfcustody21.miftah21.flow.PinProblem
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.NfcState

@Composable
fun OldPinScreen(pin: PinEntry, triesLeft: Int, problem: PinProblem?, onBack: () -> Unit, onContinue: () -> Unit) =
    CodeScreen(
        stringResource(R.string.change_old_title),
        pin,
        pluralStringResource(R.plurals.pin_tries, triesLeft, triesLeft),
        pinWarning(triesLeft, problem),
        onBack,
        onContinue,
        isDanger = problem.isDanger,
    )

@Composable
fun NewPinScreen(pin: PinEntry, problem: NewPinProblem?, onBack: () -> Unit, onContinue: () -> Unit) = CodeScreen(
    stringResource(R.string.change_new_title),
    pin,
    stringResource(R.string.change_new_info),
    when (problem) {
        NewPinProblem.DIFFERENT -> stringResource(R.string.set_up_pin_different)
        NewPinProblem.SAME_AS_OLD -> stringResource(R.string.change_same)
        null -> null
    },
    onBack,
    onContinue,
    isDanger = false,
)

@Composable
fun ChangeTapScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_change_pin), onBack)
        if (problem != null) {
            CardProblem(problem, R.string.change_not_sent)
        }
        TapArea(nfc, R.string.pin_tap_title, R.string.change_tap_body, onNfcSettings)
    }
}

/** The card was lost after the PINs were sent. This tap only reads. */
@Composable
fun CheckChangeScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.tap_check_tries), onBack)
        Notice(stringResource(R.string.change_unknown), isError = true)
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, R.string.again_body, onNfcSettings)
    }
}

/** The tries come first. With few of them, it never says to try both PINs. */
@Composable
fun ChangeNotSureScreen(step: Step.ChangeNotSure, onBack: () -> Unit, onContinue: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.change_unsure_title), onBack)
        WhiteCard {
            Box(Modifier.padding(20.dp)) {
                Fact(stringResource(R.string.overview_pin_tries), step.card.pinTriesLeft.toString())
            }
        }
        val text = when {
            step.hasFewTries && step.isNewWrong -> R.string.change_unsure_few_wrong
            step.hasFewTries -> R.string.change_unsure_few
            step.isNewWrong -> R.string.change_unsure_wrong
            else -> R.string.change_unsure
        }
        Notice(stringResource(text), isError = true)
        PillButton(stringResource(R.string.enter_pin), onContinue, Modifier.fillMaxWidth())
    }
}

@Composable
fun ChangeDoneScreen(step: Step.ChangeDone, onBack: () -> Unit, onContinue: () -> Unit) {
    Page {
        TopBar(stringResource(if (step.isFound) R.string.change_found_title else R.string.change_done_title), onBack)
        step.confirmedTexts()?.let { Confirmed(it) }
        PillButton(stringResource(R.string.action_done), onContinue, Modifier.fillMaxWidth())
    }
}
