// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.settings.Appearance
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun SettingsScreen(
    version: String,
    appearance: Appearance,
    onAppearance: (Appearance) -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onAbout: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.settings_title), onBack)
        AppearanceChoice(appearance, onAppearance)
        WhiteCard {
            LinkRow(R.drawable.ic_pin, stringResource(R.string.saved_title), stringResource(R.string.saved_row_info), onSaved)
        }
        WhiteCard {
            LinkRow(R.drawable.ic_info, stringResource(R.string.about_title), versionText(version), onAbout)
        }
    }
}

@Composable
internal fun LinkRow(@DrawableRes icon: Int?, title: String, info: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        icon?.let { IconBubble(it, MiftahColors.Orange, MiftahColors.OrangeSoft) }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MiftahText.Item)
            Text(info, style = MiftahText.Small)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, tint = MiftahColors.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AppearanceChoice(current: Appearance, onChoice: (Appearance) -> Unit) {
    WhiteCard {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp).selectableGroup()) {
            Text(
                stringResource(R.string.appearance_title),
                style = MiftahText.Heading,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).semantics { heading() },
            )
            Appearance.entries.forEach { choice ->
                val name = when (choice) {
                    Appearance.FOLLOW_PHONE -> R.string.appearance_follow
                    Appearance.LIGHT -> R.string.appearance_light
                    Appearance.DARK -> R.string.appearance_dark
                }
                ChoiceRow(stringResource(name), isSelected = choice == current) { onChoice(choice) }
            }
        }
    }
}
