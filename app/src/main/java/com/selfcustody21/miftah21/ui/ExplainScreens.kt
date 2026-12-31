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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.MakerQuestion
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** Behind the link in the red box: the certificate does not match the card. */
@Composable
fun ExplainRedScreen(onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.what_is_this), onBack)
        Explained(stringResource(R.string.explain_happened), stringResource(R.string.red_happened))
        Explained(stringResource(R.string.red_bought), stringResource(R.string.red_bought_info))
        Explained(stringResource(R.string.red_made), stringResource(R.string.red_made_info))
        Explained(stringResource(R.string.red_seed), stringResource(R.string.red_seed_info))
    }
}

/** Behind the link in the orange box: the wallet app did not send the proof for the amounts. */
@Composable
fun ExplainAmountsScreen(onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.what_is_this), onBack)
        Explained(stringResource(R.string.explain_happened), stringResource(R.string.amounts_happened))
        Explained(stringResource(R.string.amounts_sure), stringResource(R.string.amounts_sure_info))
        Explained(stringResource(R.string.amounts_wrong), stringResource(R.string.amounts_wrong_info))
        Explained(
            stringResource(R.string.amounts_do), stringResource(R.string.amounts_do_once),
            stringResource(R.string.amounts_do_again), stringResource(R.string.amounts_do_stop),
        )
        Explained(stringResource(R.string.amounts_avoid), stringResource(R.string.amounts_avoid_one), stringResource(R.string.amounts_avoid_proof))
    }
}

/** Behind the link in the orange box: an own address with a very high number. [from]: before or after signing. */
@Composable
fun ExplainAddressScreen(from: SignStep, onBack: () -> Unit) {
    val review = (from as? SignStep.Done)?.review ?: (from as? SignStep.Summary)?.review ?: return
    val signed = (from as? SignStep.Done)?.signed
    val payment = signed?.payment ?: review.payment
    val isScanned = payment.isVault && !review.isVaultTrusted
    Page {
        TopBar(stringResource(R.string.what_is_this), onBack)
        payment.farAway.forEachIndexed { at, output ->
            val place = output.place ?: return@forEachIndexed
            WhiteCard {
                Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
                    val count = payment.farAway.size
                    Text(
                        if (count == 1) stringResource(R.string.far_address) else stringResource(R.string.far_address_of, at + 1, count),
                        style = MiftahText.Item, modifier = Modifier.semantics { heading() },
                    )
                    WholeAddress(output.address.orEmpty())
                    Fact(stringResource(R.string.far_number), sats(place.number.toLong()))
                    if (payment.isVault) {
                        Fact(stringResource(R.string.vault_title), vaultName(review))
                        Fact(stringResource(R.string.far_place), place.toString(), style = MiftahText.Code)
                    } else {
                        Fact(stringResource(R.string.far_path), ownPath(payment, place), style = MiftahText.Code)
                    }
                }
            }
        }
        Explained(
            stringResource(R.string.explain_happened),
            stringResource(if (isScanned) R.string.far_happened_scanned else R.string.far_happened),
        )
        Explained(stringResource(R.string.amounts_wrong), stringResource(R.string.far_wrong))
        val write = stringResource(if (payment.isVault) R.string.far_do_write_vault else R.string.far_do_write)
        if (signed != null) {
            Explained(stringResource(R.string.amounts_do), write)
        } else {
            Explained(
                stringResource(R.string.amounts_do), stringResource(R.string.far_do_before),
                stringResource(R.string.far_do_signed) + " " + write,
            )
        }
    }
}

/** Before a seed goes into a card whose maker is not known. */
@Composable
fun AskMakerScreen(question: MakerQuestion, onYes: () -> Unit, onNo: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.maker_question), onNo)
        Note(
            stringResource(
                when (question) {
                    MakerQuestion.NO_CERTIFICATE -> R.string.maker_question_none
                    MakerQuestion.UNKNOWN_MAKER -> R.string.maker_question_unknown
                    MakerQuestion.NOT_CHECKED -> R.string.maker_question_not_checked
                },
            ),
        )
        // The same look for both, so that the page does not push to one of them.
        PillButton(stringResource(R.string.maker_yes), onYes, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.maker_no), onNo, Modifier.fillMaxWidth())
    }
}
