// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** The first screen of a beta version, one time only. Neutral: it is information, not a danger. */
@Composable
fun BetaNoticeScreen(onUnderstand: () -> Unit) {
    Page(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        MiftahHeader()
        Text(
            stringResource(R.string.beta_title), style = MiftahText.Heading, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Info(stringResource(R.string.beta_notice))
        PillButton(stringResource(R.string.beta_understand), onUnderstand, modifier = Modifier.fillMaxWidth())
    }
}
