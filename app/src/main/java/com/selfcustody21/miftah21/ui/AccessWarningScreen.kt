// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.settings.ListedApp
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahText

/**
 * Other apps with accessibility access. Their names are untrusted, so each one has its own lines, apart from the words of
 * Miftah21. The Back button of the phone leaves the app here, as on the first page.
 */
@Composable
internal fun AccessWarningScreen(apps: List<ListedApp>, onSettings: () -> Unit, onContinue: () -> Unit) {
    val title = stringResource(R.string.access_title)
    Page {
        // Screen readers say the title when the page comes, also in the middle of something else.
        Text(title, style = MiftahText.Title, modifier = Modifier.semantics { heading(); paneTitle = title })
        Row(
            Modifier
                .fillMaxWidth()
                .background(MiftahColors.OrangeSoft, MiftahShapes.Notice)
                .border(1.dp, MiftahColors.OrangeSoft, MiftahShapes.Notice)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_info), null, tint = MiftahColors.Orange)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.access_apps), style = MiftahText.Body)
                apps.forEach { app ->
                    Column(Modifier.semantics(mergeDescendants = true) {}) {
                        Text(app.name ?: stringResource(R.string.access_no_name), style = MiftahText.Item)
                        Text(app.packageName, style = MiftahText.Small)
                    }
                }
                Text(stringResource(R.string.access_info), style = MiftahText.Body)
            }
        }
        PillButton(stringResource(R.string.access_settings), onSettings, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.access_continue), onContinue, Modifier.fillMaxWidth())
    }
}
