// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.TapStep
import com.selfcustody21.miftah21.flow.PinTask
import com.selfcustody21.miftah21.flow.Reason
import com.selfcustody21.miftah21.flow.Work
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahText
import kotlinx.coroutines.delay

@StringRes
fun CardError.message(): Int = when (this) {
    CardError.NOT_SATOCHIP -> R.string.error_not_satochip
    CardError.NFC_OFF_ON_CARD -> R.string.error_nfc_off_on_card
    CardError.CARD_LOST -> R.string.error_lost
    CardError.NOT_ENCRYPTED -> R.string.error_not_encrypted
    CardError.BAD_REPLY, CardError.PIN_NEEDED -> R.string.error_bad_reply
    CardError.DIFFERENT_CARD -> R.string.error_different
    CardError.TOO_OLD -> R.string.error_too_old
    CardError.PATH_NOT_ALLOWED -> R.string.error_path
    CardError.BUSY -> R.string.error_busy
}

/** A card that moved away, or another card, is normal. A card that wants the PIN without encryption is not. */
val CardError.isDanger get() = this == CardError.NOT_ENCRYPTED

/** Why the last tap did not work, and [then] what that means. */
@Composable
fun CardProblem(problem: CardError, @StringRes then: Int? = null) {
    val texts = listOfNotNull(problem.message(), then).map { stringResource(it) }
    Refusal(texts.joinToString(" "), problem.isDanger)
}

/** A tap failed, and the card still lies on the phone. It is used again only after it was away. */
val LocalMustLift = compositionLocalOf { false }

/** Asks for a tap, or says why a tap cannot work now. */
@Composable
fun TapArea(nfc: NfcState, @StringRes title: Int, @StringRes body: Int, onNfcSettings: () -> Unit) =
    TapArea(nfc, stringResource(title), stringResource(body), onNfcSettings)

@Composable
fun TapArea(nfc: NfcState, title: String, body: String, onNfcSettings: () -> Unit) {
    when (nfc) {
        NfcState.ON -> TapHelp {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconBubble(R.drawable.ic_tap, MiftahColors.Orange, MiftahColors.OrangeSoft, size = 72.dp)
                Text(
                    title,
                    style = MiftahText.Title,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
                Text(body, style = MiftahText.Body, textAlign = TextAlign.Center)
            }
        }
        NfcState.OFF -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Refusal(stringResource(R.string.nfc_off), isDanger = false)
            PillButton(stringResource(R.string.nfc_settings), onNfcSettings)
        }
        NfcState.MISSING -> Refusal(stringResource(R.string.nfc_missing), isDanger = false)
    }
}

/** Help comes when no card is found for a while. It starts again after each tap. */
@Composable
private fun TapHelp(content: @Composable ColumnScope.() -> Unit) {
    var isLate by remember { mutableStateOf(false) }
    val mustLift = LocalMustLift.current
    LaunchedEffect(Unit) {
        delay(TAP_HELP_MS)
        isLate = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Above the card, so it is seen without scrolling when the text is large.
        if (mustLift) {
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Notice(stringResource(R.string.tap_lift), isError = false)
            }
        } else if (isLate) {
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Notice(stringResource(R.string.tap_help), isError = false)
            }
        }
        WhiteCard(content = content)
    }
}

const val TAP_HELP_MS = 15_000L

/** The second tap, with the PIN ready to be sent once. */
@Composable
fun PinTapScreen(
    task: PinTask,
    problem: CardError?,
    isPinRight: Boolean,
    nfc: NfcState,
    onBack: () -> Unit,
    onNfcSettings: () -> Unit,
) {
    Page {
        // The title says what this tap will do.
        val title = when (task) {
            PinTask.ShowCard -> R.string.tap_check_pin
            is PinTask.Export -> R.string.menu_export
            is PinTask.VerifyAddress -> R.string.menu_verify
            is PinTask.ReadKey -> R.string.sign_read_key
            is PinTask.Sign -> R.string.menu_sign
            is PinTask.RemoveSeed -> R.string.menu_remove_seed
            is PinTask.ImportSeed -> R.string.menu_import
            is PinTask.CompareSeed -> R.string.import_compare_title
            PinTask.FindPin -> R.string.tap_check_pin
            is PinTask.SetName -> if (task.name.isEmpty()) R.string.name_tap_remove else R.string.name_tap_save
        }
        TopBar(stringResource(title), onBack)
        if (problem != null) {
            CardProblem(problem, if (isPinRight) R.string.pin_was_right else R.string.pin_not_sent)
        }
        val body = when (task) {
            PinTask.ShowCard, PinTask.FindPin -> R.string.pin_tap_body
            is PinTask.Export -> R.string.export_tap_body
            is PinTask.VerifyAddress, is PinTask.ReadKey -> R.string.address_tap_body
            is PinTask.Sign -> R.string.sign_tap_body
            is PinTask.RemoveSeed -> R.string.remove_tap_body
            is PinTask.ImportSeed -> R.string.import_tap_body
            is PinTask.CompareSeed -> R.string.import_compare_body
            is PinTask.SetName -> if (task.name.isEmpty()) R.string.name_tap_remove_body else R.string.name_tap_save_body
        }
        TapArea(nfc, R.string.pin_tap_title, body, onNfcSettings)
    }
}

/** Another tap to read the tries left. */
@Composable
fun CheckAgainScreen(
    reason: Reason,
    problem: CardError?,
    nfc: NfcState,
    onBack: () -> Unit,
    onNfcSettings: () -> Unit,
) {
    Page {
        val isMaker = reason == Reason.MAKER_NOT_CHECKED
        TopBar(stringResource(if (isMaker) R.string.tap_check_maker else R.string.tap_check_tries), onBack)
        val text = when (reason) {
            Reason.MAKER_NOT_CHECKED -> R.string.again_maker
            Reason.TRY_MAY_BE_USED -> R.string.again_may_be_used
            Reason.WRONG_PIN -> R.string.again_wrong_pin
            Reason.RIGHT_PIN_NOT_READ -> R.string.again_right_pin
            Reason.PIN_ASKED_AGAIN -> R.string.again_asked
            Reason.NOT_REMOVED -> R.string.again_not_removed
            Reason.OTHER_SEED -> R.string.again_other_seed
            Reason.NOT_IMPORTED -> R.string.again_not_imported
            Reason.NAME_NOT_SURE -> R.string.again_name
        }
        // Red only when a try is gone, or when the seed is not the expected one. In the others nothing was lost.
        Notice(stringResource(text), isError = reason in setOf(Reason.TRY_MAY_BE_USED, Reason.WRONG_PIN, Reason.OTHER_SEED))
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, if (isMaker) R.string.again_maker_body else R.string.again_body, onNfcSettings)
    }
}

@Composable
fun LastTryScreen(onBack: () -> Unit, onConfirm: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.last_try_title), onBack)
        Notice(stringResource(R.string.last_try_body), isError = true)
        PillButton(stringResource(R.string.last_try_check), onBack, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.last_try_send), onConfirm, Modifier.fillMaxWidth())
    }
}

/** Fills the screen while the card works, so nobody takes it away too early. */
@Composable
fun WorkScreen(work: Work, inputsSigned: Int = 0, inputs: Int = 0, step: TapStep? = null) {
    val title = when (work) {
        Work.READING -> R.string.work_reading
        Work.CHECKING_PIN -> R.string.work_pin
        Work.EXPORTING -> R.string.work_export
        Work.SIGNING -> R.string.work_sign
        Work.REMOVING -> R.string.work_remove
        Work.RESETTING -> R.string.work_reset
        Work.SETTING_UP -> R.string.work_set_up
        Work.IMPORTING -> R.string.work_import
        Work.CHANGING_PIN -> R.string.work_change
        Work.NAMING -> R.string.work_name
        Work.UNBLOCKING -> R.string.work_unblock
        Work.SAVED_VAULTS -> R.string.work_saved
    }
    val info = if (work == Work.SAVED_VAULTS) R.string.work_saved_info else R.string.work_hold
    val hold = stringResource(info)
    val text = if (work == Work.SIGNING && inputsSigned > 0) {
        stringResource(R.string.work_signed, inputsSigned.toString(), inputs.toString()) + "\n" + hold
    } else {
        listOfNotNull(step?.text()?.let { stringResource(it) }, hold).joinToString("\n")
    }
    BusyScreen(stringResource(title), text)
}

/** Shows that the card is still working. Steps that take no time have no text. */
@StringRes
private fun TapStep.text(): Int? = when (this) {
    TapStep.SECURE_CONNECTION -> R.string.step_channel
    TapStep.PIN -> R.string.step_pin
    TapStep.KEY -> R.string.step_key
    TapStep.CERTIFICATE -> R.string.step_certificate
    TapStep.CONNECT, TapStep.STATUS, TapStep.SIGNATURE, TapStep.OTHER -> null
}

/** Something takes a while. [button] is only for work that can be stopped. */
@Composable
fun BusyScreen(title: String, text: String, button: @Composable () -> Unit = {}) {
    Page(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(88.dp),
            color = MiftahColors.Orange,
            trackColor = MiftahColors.OrangeSoft,
            strokeWidth = 8.dp,
        )
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MiftahText.Title, textAlign = TextAlign.Center)
            Text(text, style = MiftahText.Item, textAlign = TextAlign.Center)
        }
        button()
    }
}
