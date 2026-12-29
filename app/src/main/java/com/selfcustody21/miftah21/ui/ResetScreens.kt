// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.ResetStop
import com.selfcustody21.miftah21.card.ResetWay
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.PinKeys
import com.selfcustody21.miftah21.flow.ResetOutcome
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** What will be erased, and is there a backup? A locked older card is stopped here first. */
@Composable
fun ConfirmResetScreen(
    step: Step.ConfirmReset,
    onBackup: () -> Unit,
    onNoPuk: () -> Unit,
    onRisk: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val card = step.card
    Page {
        TopBar(stringResource(R.string.menu_reset), onBack)
        if (card.version.resetWay == ResetWay.NOT_SUPPORTED) {
            Info(stringResource(R.string.reset_not_supported))
            return@Page
        }
        if (card.resetIsRisky) {
            val locked = if (card.pukTriesLeft > 0) R.string.reset_locked else R.string.reset_locked_puk
            Notice(stringResource(locked), isError = true)
            if (!step.noPuk) {
                PillButton(stringResource(R.string.reset_no_puk), onNoPuk, Modifier.fillMaxWidth())
                return@Page
            }
            Notice(stringResource(R.string.reset_risk), isError = true)
            CheckRow(stringResource(R.string.reset_risk_accept), step.acceptsRisk, onRisk)
        }
        val warning = if (card.hasSeed) R.string.reset_warning else R.string.reset_warning_no_seed
        Notice(stringResource(warning), isError = true)
        if (card.hasSeed) {
            WhiteCard {
                Column(Modifier.padding(20.dp)) {
                    val fingerprint = card.visibleFingerprint
                    if (fingerprint != null) {
                        Fact(stringResource(R.string.overview_fingerprint), fingerprint, style = MiftahText.Code)
                    } else {
                        val isLocked = card.pinTriesLeft == 0
                        val info = if (isLocked) R.string.reset_fingerprint_locked else R.string.reset_fingerprint_info
                        Text(stringResource(info), style = MiftahText.Body)
                    }
                }
            }
            CheckRow(stringResource(R.string.remove_backup), step.hasBackup, onBackup)
        }
        Text(stringResource(R.string.reset_no_pin), style = MiftahText.Body)
        PillButton(
            stringResource(R.string.export_continue),
            onContinue,
            Modifier.fillMaxWidth(),
            enabled = step.canContinue,
        )
    }
}

/** Typed on Miftah21's own keys. As on the PIN screen, the keys always stay in place. */
@Composable
fun TypeResetScreen(
    typed: String,
    onLetter: (Char) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MiftahColors.Page)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        val scrollAll = maxHeight < 420.dp
        val outer = Modifier.fillMaxSize().widthIn(max = MiftahSizes.MaxContentWidth)
        Column(modifier = if (scrollAll) outer.verticalScroll(rememberScrollState()) else outer) {
            Box(Modifier.padding(horizontal = 20.dp)) { TopBar(stringResource(R.string.reset_type_title), onBack) }
            Column(
                modifier = (if (scrollAll) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                Text(stringResource(R.string.reset_type_info), style = MiftahText.Body)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .textBox(isEmpty = typed.isEmpty())
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (typed.isEmpty()) {
                    Text(stringResource(R.string.reset_typed_empty), style = MiftahText.Body)
                } else {
                    Text(typed, style = MiftahText.Code)
                }
            }
            PillButton(
                stringResource(R.string.export_continue),
                onContinue,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                enabled = typed == CardFlow.RESET_WORD,
            )
            LetterKeys(onLetter, onDelete)
        }
    }
}

/** [hidden]: for letters of a secret, what screen readers are told instead. Null for the word RESET, which is no secret. */
@Composable
internal fun LetterKeys(onLetter: (Char) -> Unit, onDelete: () -> Unit, capitals: Boolean = true, hidden: String? = null) {
    val rows = (if (capitals) PinKeys.Capitals else PinKeys.Letters).map { row -> row.filter { it.isLetter() } }.filter { it.isNotEmpty() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val access = if (hidden == null) Modifier else Modifier.secret(hidden)
        Column(access.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 6.dp)) {
            rows.forEachIndexed { index, row ->
                KeyRow {
                    row.forEach { CharKey(it, onLetter) }
                    if (index == rows.lastIndex) {
                        IconKey(
                            R.drawable.ic_backspace,
                            stringResource(R.string.key_delete),
                            weight = 1.6f,
                            onPress = onDelete,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ResetTapScreen(step: Step.ResetTap, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    val taps = step.confirmed.card.version.resetWay.taps
    Page {
        TopBar(stringResource(R.string.menu_reset), onBack)
        step.problem?.let {
            CardProblem(it, R.string.reset_not_sent)
        }
        if (taps == 1) {
            TapArea(nfc, R.string.pin_tap_title, R.string.reset_one_body, onNfcSettings)
            return@Page
        }
        // First on the screen, so it is seen at once, also when the phone does not vibrate.
        if (step.done > 0 && step.problem == null) TakeAway()
        // Above the tap area, so it is seen first even with very large text.
        Notice(stringResource(R.string.reset_keep_away), isError = true)
        val body = when (step.done) {
            0 -> stringResource(R.string.reset_first_body, taps)
            taps - 1 -> stringResource(R.string.reset_last_body)
            else -> stringResource(R.string.reset_next_body)
        }
        TapArea(nfc, stringResource(R.string.reset_progress, step.done + 1, taps), body, onNfcSettings)
    }
}

/** Shown only after the card has answered. */
@Composable
private fun TakeAway() {
    Text(
        stringResource(R.string.reset_take_away),
        style = MiftahText.Title.copy(fontSize = MiftahText.Title.fontSize * 1.4f, lineHeight = MiftahText.Title.lineHeight * 1.4f),
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Assertive
        },
    )
}

/** The reset stopped. This tap only reads. */
@Composable
fun CheckResetScreen(step: Step.CheckReset, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.reset_check_title), onBack)
        val reason = when (step.reason) {
            ResetStop.NO_ANSWER -> R.string.reset_stop_no_answer
            ResetStop.WRONG_NUMBER -> R.string.reset_stop_number
            ResetStop.OTHER_NFC_NUMBER -> R.string.reset_stop_other
            ResetStop.CANCELLED -> R.string.reset_stop_cancelled
        }
        val next = if (step.mayBeReset) R.string.reset_may_be_done else R.string.reset_count_cancel
        Notice(stringResource(reason) + " " + stringResource(next), isError = true)
        step.problem?.let { CardProblem(it) }
        TapArea(nfc, R.string.again_title, R.string.reset_check_body, onNfcSettings)
    }
}

@Composable
fun ResetResultScreen(step: Step.ResetResult, onDone: () -> Unit) {
    val (title, text) = when (step.outcome) {
        ResetOutcome.RESET, ResetOutcome.RESET_NEW_IDENTITY -> R.string.reset_done_title to null
        ResetOutcome.EMPTY_NOT_CONFIRMED -> R.string.remove_unsure_title to R.string.reset_not_confirmed
        ResetOutcome.ANOTHER_CARD_RESET -> R.string.reset_other_title to R.string.reset_other
        ResetOutcome.CANNOT_SEE -> R.string.remove_unsure_title to R.string.reset_cannot_see
        ResetOutcome.NOT_RESET -> R.string.reset_still_title to R.string.reset_still
    }
    val confirmed = step.confirmedTexts()
    Page {
        TopBar(stringResource(title), onDone)
        if (confirmed != null) Confirmed(confirmed)
        if (text != null) Notice(stringResource(text), isError = true)
        if (step.mayRefuseSetUp) Notice(stringResource(R.string.reset_done_risk), isError = confirmed == null)
        SeedStatus(step.card)
        if (step.outcome == ResetOutcome.EMPTY_NOT_CONFIRMED) {
            Text(stringResource(R.string.reset_unsure_info), style = MiftahText.Body)
        }
        PillButton(stringResource(R.string.action_done), onDone, Modifier.fillMaxWidth())
    }
}

/** Another identity after a lost card: say what this card is, and never call it a success. */
@Composable
fun ResetNotSureScreen(now: CardOverview, onBack: () -> Unit, onCheckAnother: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.remove_unsure_title), onBack)
        val text = if (now.isNew) R.string.reset_unsure_new else R.string.reset_unsure_used
        Notice(stringResource(text), isError = true)
        SeedStatus(now)
        Text(stringResource(R.string.reset_unsure_info), style = MiftahText.Body)
        PillButton(stringResource(R.string.remove_unsure_again), onCheckAnother, Modifier.fillMaxWidth())
    }
}
