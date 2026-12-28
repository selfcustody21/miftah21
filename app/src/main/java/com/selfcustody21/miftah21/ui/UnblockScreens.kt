// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.UnblockWay
import com.selfcustody21.miftah21.flow.PukEntry
import com.selfcustody21.miftah21.flow.PukMaker
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.UnblockOutcome
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun ExplainUnblockScreen(card: CardOverview, onBack: () -> Unit, onContinue: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_unblock), onBack)
        TriesLeft(card, withPin = false)
        if (card.version.unblockWay == UnblockWay.NEW_PIN) {
            Info(stringResource(R.string.unblock_new))
        } else {
            Notice(stringResource(R.string.unblock_old), isError = true)
            Text(stringResource(R.string.unblock_old_forgotten), style = MiftahText.Body)
        }
        Text(stringResource(R.string.unblock_use), style = MiftahText.Body)
        PillButton(stringResource(R.string.export_continue), onContinue, Modifier.fillMaxWidth())
    }
}

@Composable
private fun TriesLeft(card: CardOverview, withPin: Boolean) {
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (withPin) Fact(stringResource(R.string.overview_pin_tries), card.pinTriesLeft.toString())
            Fact(stringResource(R.string.overview_puk_tries), card.pukTriesLeft.toString())
        }
    }
}

/** A PUK from another app may have another form. Only the user can know that, so nothing is guessed. */
@Composable
fun TypePukScreen(
    puk: PukEntry,
    triesLeft: Int,
    isWrong: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onMaker: (PukMaker) -> Unit,
) {
    val isOther = puk.maker == PukMaker.OTHER_APP
    PukScreen(
        stringResource(R.string.unblock_type_title),
        puk,
        onBack,
        onContinue,
        message = {
            val warning = when {
                isWrong && triesLeft == 1 -> stringResource(R.string.unblock_wrong_last)
                isWrong -> pluralStringResource(R.plurals.unblock_wrong, triesLeft, triesLeft)
                triesLeft == 1 -> stringResource(R.string.unblock_last)
                else -> null
            }
            when {
                warning == null ->
                    Text(pluralStringResource(R.plurals.unblock_tries, triesLeft, triesLeft), style = MiftahText.Body)
                isWrong && !isOther -> Notice("$warning ${stringResource(R.string.unblock_other_app)}", isError = true)
                else -> Notice(warning, isError = true)
            }
        },
    ) {
        // The more important one first, because on a small screen the rest must be scrolled.
        if (puk.isNotFromMiftah21) Notice(stringResource(R.string.unblock_not_miftah))
        else Text(stringResource(R.string.unblock_check_all), style = MiftahText.Body)
        if (isOther) Text(stringResource(R.string.unblock_exact), style = MiftahText.Body)
        val link = if (isOther) R.string.unblock_from_miftah else R.string.unblock_from_other
        SmallButton(stringResource(link)) { onMaker(if (isOther) PukMaker.MIFTAH21 else PukMaker.OTHER_APP) }
    }
}

@Composable
fun LastPukScreen(card: CardOverview, onBack: () -> Unit, onConfirm: () -> Unit) {
    val isNew = card.version.unblockWay == UnblockWay.NEW_PIN
    Page {
        TopBar(stringResource(R.string.unblock_last_title), onBack)
        Notice(stringResource(if (isNew) R.string.unblock_last_new else R.string.unblock_last_old), isError = true)
        PillButton(stringResource(R.string.unblock_last_check), onBack, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.unblock_last_send), onConfirm, Modifier.fillMaxWidth())
    }
}

@Composable
fun UnblockTapScreen(
    card: CardOverview,
    problem: CardError?,
    nfc: NfcState,
    onBack: () -> Unit,
    onNfcSettings: () -> Unit,
) {
    val isNew = card.version.unblockWay == UnblockWay.NEW_PIN
    Page {
        TopBar(stringResource(R.string.menu_unblock), onBack)
        if (problem != null) {
            CardProblem(problem, R.string.unblock_not_sent)
        }
        val body = if (isNew) R.string.unblock_tap_new else R.string.unblock_tap_old
        TapArea(nfc, R.string.pin_tap_title, body, onNfcSettings)
    }
}

/** The card was lost after the PUK was sent. This tap only reads. */
@Composable
fun CheckUnblockScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.unblock_check_title), onBack)
        Notice(stringResource(R.string.unblock_unknown), isError = true)
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, R.string.unblock_check_body, onNfcSettings)
    }
}

@Composable
fun UnblockDoneScreen(step: Step.UnblockDone, onBack: () -> Unit, onContinue: () -> Unit) {
    val card = step.card
    val isLocked = step.outcome == UnblockOutcome.STILL_LOCKED
    val canUnblock = card?.canUnblock == true
    Page {
        TopBar(stringResource(if (isLocked) R.string.unblock_still_title else R.string.unblock_done_title), onBack)
        val confirmed = step.confirmedTexts()
        if (confirmed != null) {
            Confirmed(confirmed)
        } else {
            Notice(stringResource(if (canUnblock) R.string.unblock_still else R.string.unblock_still_puk), isError = true)
        }
        if (card != null) TriesLeft(card, withPin = true)
        val button = when {
            step.outcome == UnblockOutcome.OLD_PIN -> R.string.enter_pin
            isLocked && canUnblock -> R.string.action_try_again
            else -> R.string.action_done
        }
        PillButton(stringResource(button), onContinue, Modifier.fillMaxWidth())
    }
}
