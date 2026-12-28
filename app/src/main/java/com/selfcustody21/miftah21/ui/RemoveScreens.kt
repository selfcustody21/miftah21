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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** Which seed will be removed, and is there a backup? With 2FA on, it explains and stops. */
@Composable
fun ConfirmRemoveScreen(
    card: CardOverview,
    hasBackup: Boolean,
    onBackup: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.menu_remove_seed), onBack)
        if (card.has2FA) {
            Info(stringResource(R.string.remove_2fa))
            return@Page
        }
        Notice(stringResource(R.string.remove_warning), isError = true)
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                card.visibleFingerprint?.let {
                    Fact(stringResource(R.string.overview_fingerprint), it, style = MiftahText.Code)
                }
                Text(stringResource(R.string.remove_stays), style = MiftahText.Body)
            }
        }
        CheckRow(stringResource(R.string.remove_backup), hasBackup, onBackup)
        Text(stringResource(R.string.remove_next), style = MiftahText.Body)
        PillButton(
            stringResource(R.string.export_continue),
            onContinue,
            Modifier.fillMaxWidth(),
            enabled = hasBackup,
        )
    }
}

/** The card was lost after the remove command was sent. This tap only reads. */
@Composable
fun CheckRemovedScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.tap_check_seed), onBack)
        Notice(stringResource(R.string.remove_unknown), isError = true)
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, R.string.remove_check_body, onNfcSettings)
    }
}

@Composable
fun RemoveResultScreen(step: Step.RemoveResult, onDone: () -> Unit) {
    val confirmed = step.confirmedTexts()
    val isRemoved = confirmed != null
    Page {
        TopBar(stringResource(if (isRemoved) R.string.remove_done_title else R.string.remove_still_title), onDone)
        if (confirmed != null) Confirmed(confirmed) else Notice(stringResource(R.string.remove_still), isError = true)
        SeedStatus(step.card)
        if (isRemoved) Text(stringResource(R.string.remove_stays), style = MiftahText.Body)
        PillButton(stringResource(R.string.action_done), onDone, Modifier.fillMaxWidth())
    }
}

/** Another identity after a lost card: say what this card is, and never call it a success. */
@Composable
fun RemoveNotSureScreen(now: CardOverview, onBack: () -> Unit, onCheckAnother: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.remove_unsure_title), onBack)
        val text = if (now.hasSeed) R.string.remove_unsure_seed else R.string.remove_unsure_empty
        Notice(stringResource(text), isError = true)
        SeedStatus(now)
        Text(stringResource(R.string.remove_unsure_info), style = MiftahText.Body)
        PillButton(stringResource(R.string.remove_unsure_again), onCheckAnother, Modifier.fillMaxWidth())
    }
}

/** What the card says now. */
@Composable
internal fun SeedStatus(card: CardOverview) {
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact(
                stringResource(R.string.overview_seed),
                stringResource(if (card.hasSeed) R.string.overview_seed_present else R.string.overview_seed_missing),
            )
            Fact(
                stringResource(R.string.overview_pin_tries),
                if (card.isSetUp) card.pinTriesLeft.toString() else stringResource(R.string.overview_pin_not_set),
            )
            Fact(stringResource(R.string.overview_applet), card.version.toString())
        }
    }
}
