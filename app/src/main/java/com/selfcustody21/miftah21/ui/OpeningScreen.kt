// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.flow.NotKnown
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.LogoWhite
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun OpeningScreen(
    problem: CardError?,
    pinCheckStopped: Boolean,
    notKnown: NotKnown?,
    countStopped: Boolean,
    isSignedGone: Boolean,
    nfc: NfcState,
    onNfcSettings: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MiftahColors.Page)) {
        // Above the page and not on it, so it never covers large text.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onSettings) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title), tint = MiftahColors.Ink)
            }
        }
        Page(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        ) {
            MiftahHeader()
            if (pinCheckStopped) Notice(stringResource(R.string.error_pin_stopped), isError = true)
            when (notKnown) {
                NotKnown.REMOVED -> Notice(stringResource(R.string.error_remove_stopped), isError = true)
                NotKnown.RESET -> Notice(stringResource(R.string.error_reset_stopped), isError = true)
                NotKnown.SET_UP -> Notice(stringResource(R.string.error_set_up_stopped), isError = true)
                NotKnown.IMPORTED -> Notice(stringResource(R.string.error_import_stopped), isError = true)
                NotKnown.PIN_CHANGED -> Notice(stringResource(R.string.error_change_stopped), isError = true)
                NotKnown.NAMED -> Notice(stringResource(R.string.error_name_stopped))
                NotKnown.UNBLOCKED -> Notice(stringResource(R.string.error_unblock_stopped), isError = true)
                null -> Unit
            }
            if (countStopped) Notice(stringResource(R.string.error_count_stopped))
            if (isSignedGone) Note(stringResource(R.string.signed_gone))
            if (problem != null) CardProblem(problem)
            TapArea(nfc, R.string.opening_tap_title, R.string.opening_tap_body, onNfcSettings)
            Text(stringResource(R.string.opening_offline), style = MiftahText.Small, textAlign = TextAlign.Center)
        }
    }
}

/** The Miftah21 icon and the name. For the opening screen, the beta notice and the About screen. */
@Composable
fun MiftahHeader() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MiftahIcon()
        Text(stringResource(R.string.app_title_full), style = MiftahText.Heading, textAlign = TextAlign.Center)
    }
}

/** Always the original icon. In dark mode it stands on a white circle. The picture has its own clear space around it. */
@Composable
private fun MiftahIcon() {
    val circle = if (MiftahColors.isDark) Modifier.background(LogoWhite, MiftahShapes.Pill) else Modifier
    Box(modifier = Modifier.size(MiftahSizes.LogoCircle).then(circle), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.logo_miftah),
            stringResource(R.string.miftah_icon_description),
            modifier = Modifier.size(MiftahSizes.IconOnCircle),
        )
    }
}
