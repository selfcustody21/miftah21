// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.CardState
import com.selfcustody21.miftah21.card.CardTitle
import com.selfcustody21.miftah21.card.MenuSection
import com.selfcustody21.miftah21.card.ResetWay
import com.selfcustody21.miftah21.card.menuFor
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun OverviewScreen(
    card: CardOverview,
    onBack: () -> Unit,
    onEnterPin: () -> Unit,
    onCheckAgain: () -> Unit,
    onAction: (CardAction) -> Unit,
    onExplain: () -> Unit = {},
) {
    Page {
        TopBar(stringResource(R.string.overview_title), onBack)
        if (card.isRed) {
            LinkNotice(
                stringResource(R.string.red_title), stringResource(R.string.red_text), stringResource(R.string.what_is_this),
                isError = true, onExplain,
            )
        }
        if (card.isRed && !card.isSetUp) return@Page
        CardSummary(card)
        if (card.canCheckAgain) {
            Notice(stringResource(if (card.version.isAtLeast(0, 16)) R.string.notice_not_checked else R.string.notice_not_checked_pin))
            PillButton(stringResource(R.string.check_again), onCheckAgain, Modifier.fillMaxWidth())
        }
        when (card.state) {
            CardState.NOT_SUPPORTED -> Info(stringResource(R.string.error_too_old))
            CardState.NEW ->
                if (card.refusedSetUp) Notice(stringResource(R.string.notice_refused), isError = true)
                else Info(stringResource(R.string.notice_new))
            CardState.NO_SEED -> if (!card.isRed) Info(stringResource(R.string.next_import))
            CardState.PIN_LOCKED -> Notice(stringResource(card.lockedNotice()), isError = true)
            CardState.PIN_NEEDED, CardState.READY -> Unit
        }
        if (card.canEnterPin) EnterPin(card.pinTriesLeft, onEnterPin)
        menuFor(card).groupBy { it.section }.forEach { (section, actions) ->
            Section(section, actions, onAction)
        }
    }
}

/** Both are normal for a DIY card, so this is plain text and no warning. The other results explain themselves. */
@StringRes
internal fun Authenticity.explanation() = when (this) {
    Authenticity.UNKNOWN_MAKER -> R.string.overview_unknown_maker_info
    Authenticity.NO_CERTIFICATE -> R.string.overview_no_certificate_info
    Authenticity.VERIFIED, Authenticity.MISMATCH, Authenticity.NOT_CHECKED, Authenticity.NEEDS_PIN -> null
}

@StringRes
private fun CardOverview.lockedNotice() = when {
    canUnblock -> R.string.notice_locked
    pukTriesLeft > 0 -> R.string.notice_locked_not_supported
    resetIsRisky -> R.string.notice_locked_puk_risk
    version.resetWay == ResetWay.NOT_SUPPORTED -> R.string.notice_locked_puk_no_reset
    else -> R.string.notice_locked_puk
}

@Composable
private fun CardSummary(card: CardOverview) {
    WhiteCard {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (card.state) {
                CardState.NOT_SUPPORTED ->
                    StatusBadge(stringResource(R.string.state_not_supported), R.drawable.ic_warning)
                CardState.NEW -> StatusBadge(stringResource(R.string.state_new), R.drawable.ic_info)
                CardState.NO_SEED -> StatusBadge(stringResource(R.string.state_no_seed), R.drawable.ic_info)
                CardState.PIN_NEEDED -> StatusBadge(stringResource(R.string.state_pin_needed), R.drawable.ic_pin)
                CardState.READY ->
                    if (card.isRed) StatusBadge(stringResource(R.string.state_red), R.drawable.ic_warning)
                    else if (card.isReadyGreen) ConfirmedBadge(stringResource(R.string.state_ready))
                    else StatusBadge(stringResource(R.string.state_ready), R.drawable.ic_info)
                CardState.PIN_LOCKED ->
                    DangerBadge(stringResource(R.string.state_locked), R.drawable.ic_pin)
            }
            Text(
                when (val title = card.title) {
                    CardTitle.Hidden -> stringResource(R.string.overview_name_hidden)
                    CardTitle.Unnamed -> stringResource(R.string.overview_unnamed)
                    is CardTitle.Named -> title.name
                },
                style = MiftahText.Heading,
                modifier = Modifier.semantics { heading() },
            )
            card.visibleFingerprint?.let {
                Fact(stringResource(R.string.overview_fingerprint), it, style = MiftahText.Code)
            }
            val isAllShown = card.isUnlocked || card.isTooOld
            if (isAllShown) {
                Fact(
                    stringResource(R.string.overview_pin_tries),
                    if (card.isSetUp) card.pinTriesLeft.toString() else stringResource(R.string.overview_pin_not_set),
                )
            }
            if (card.isSetUp && card.pinTriesLeft == 0) {
                Fact(stringResource(R.string.overview_puk_tries), card.pukTriesLeft.toString())
            }
            if (isAllShown) {
                Fact(
                    stringResource(R.string.overview_seed),
                    stringResource(if (card.hasSeed) R.string.overview_seed_present else R.string.overview_seed_missing),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact(
                    stringResource(R.string.overview_authenticity),
                    when (card.authenticity) {
                        Authenticity.VERIFIED -> stringResource(R.string.overview_verified, card.maker.orEmpty())
                        Authenticity.UNKNOWN_MAKER -> stringResource(R.string.overview_unknown_maker)
                        Authenticity.NO_CERTIFICATE -> stringResource(R.string.overview_no_certificate)
                        Authenticity.MISMATCH -> stringResource(R.string.overview_mismatch)
                        Authenticity.NOT_CHECKED -> stringResource(R.string.overview_not_checked)
                        Authenticity.NEEDS_PIN -> stringResource(R.string.overview_check_needs_pin)
                    },
                    isConfirmed = card.isMakerGreen,
                )
                card.authenticity.explanation()?.let { Note(stringResource(it), Modifier.padding(bottom = 4.dp)) }
            }
            if (isAllShown) Fact(stringResource(R.string.overview_applet), card.version.toString())
        }
    }
}

@Composable
private fun EnterPin(triesLeft: Int, onClick: () -> Unit) {
    WhiteCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(R.string.enter_pin_info),
                style = MiftahText.Body,
                textAlign = TextAlign.Center,
            )
            if (triesLeft <= 2) {
                Text(
                    if (triesLeft == 1) stringResource(R.string.pin_last_try)
                    else pluralStringResource(R.plurals.pin_tries, triesLeft, triesLeft),
                    textAlign = TextAlign.Center,
                    style = MiftahText.Item,
                    color = MiftahColors.OrangeText,
                )
            }
            PillButton(stringResource(R.string.enter_pin), onClick)
        }
    }
}

/** Name on one side, value on the other. The value moves to its own line when the text is large. */
@Composable
internal fun Fact(name: String, value: String, style: TextStyle = MiftahText.Item, isConfirmed: Boolean = false) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = MiftahText.Body, modifier = Modifier.padding(end = 16.dp))
        if (isConfirmed) {
            Row(
                modifier = Modifier.semantics { tone = Tone.GREEN },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(painterResource(R.drawable.ic_check), null, tint = MiftahColors.Green, modifier = Modifier.size(20.dp))
                Text(value, style = style, color = MiftahColors.Green)
            }
        } else {
            Text(value, style = style)
        }
    }
}

@Composable
private fun Section(section: MenuSection, actions: List<CardAction>, onAction: (CardAction) -> Unit) {
    val danger = section == MenuSection.DANGER
    val title = when (section) {
        MenuSection.WALLET -> R.string.section_wallet
        MenuSection.SECURITY -> R.string.section_security
        MenuSection.DANGER -> R.string.section_danger
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (danger) {
                Icon(
                    painterResource(R.drawable.ic_warning),
                    null,
                    tint = MiftahColors.Danger,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                stringResource(title),
                style = MiftahText.Section,
                color = if (danger) MiftahColors.Danger else MiftahColors.OrangeText,
                modifier = Modifier.semantics { heading() },
            )
        }
        WhiteCard(border = if (danger) MiftahColors.DangerBorder else null) {
            actions.forEachIndexed { index, action ->
                if (index > 0) HorizontalDivider(color = MiftahColors.Page, thickness = 2.dp)
                MenuRow(action, danger) { onAction(action) }
            }
        }
    }
}

private data class MenuText(@StringRes val title: Int, @StringRes val info: Int, @DrawableRes val icon: Int)

private fun CardAction.text() = when (this) {
    CardAction.SET_UP -> MenuText(R.string.menu_setup, R.string.menu_setup_info, R.drawable.ic_card_add)
    CardAction.SIGN -> MenuText(R.string.menu_sign, R.string.menu_sign_info, R.drawable.ic_sign)
    CardAction.IMPORT_SEED -> MenuText(R.string.menu_import, R.string.menu_import_info, R.drawable.ic_import)
    CardAction.EXPORT_WALLET -> MenuText(R.string.menu_export, R.string.menu_export_info, R.drawable.ic_export)
    CardAction.VERIFY_ADDRESS -> MenuText(R.string.menu_verify, R.string.menu_verify_info, R.drawable.ic_verify)
    CardAction.CHANGE_PIN -> MenuText(R.string.menu_change_pin, R.string.menu_change_pin_info, R.drawable.ic_pin)
    CardAction.UNBLOCK_PIN -> MenuText(R.string.menu_unblock, R.string.menu_unblock_info, R.drawable.ic_unlock)
    CardAction.CARD_NAME -> MenuText(R.string.menu_card_name, R.string.menu_card_name_info, R.drawable.ic_label)
    CardAction.REMOVE_SEED ->
        MenuText(R.string.menu_remove_seed, R.string.menu_remove_seed_info, R.drawable.ic_remove)
    CardAction.FACTORY_RESET -> MenuText(R.string.menu_reset, R.string.menu_reset_info, R.drawable.ic_reset)
}

@Composable
private fun MenuRow(action: CardAction, danger: Boolean, onClick: () -> Unit) {
    val text = action.text()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (danger) {
            IconBubble(text.icon, MiftahColors.Danger, MiftahColors.DangerSoft)
        } else {
            IconBubble(text.icon, MiftahColors.Orange, MiftahColors.OrangeSoft)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(text.title),
                style = MiftahText.Item,
                color = if (danger) MiftahColors.Danger else MiftahColors.Ink,
            )
            Text(stringResource(text.info), style = MiftahText.Small)
        }
        Icon(
            painterResource(R.drawable.ic_chevron),
            null,
            tint = MiftahColors.Muted,
            modifier = Modifier.size(20.dp),
        )
    }
}
