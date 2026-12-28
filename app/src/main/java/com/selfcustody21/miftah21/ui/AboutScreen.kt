// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.about.OWN_LICENSE
import com.selfcustody21.miftah21.about.OWN_LICENSE_FILE
import com.selfcustody21.miftah21.about.OWN_NOTICE_FILE
import com.selfcustody21.miftah21.about.OtherWork
import com.selfcustody21.miftah21.about.ReportInfo
import com.selfcustody21.miftah21.about.TestNotes
import com.selfcustody21.miftah21.about.phoneName
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.settings.isBetaVersion
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
internal fun versionText(version: String): String =
    stringResource(if (version.isBetaVersion) R.string.about_version_beta else R.string.about_version, version)

@Composable
fun AboutScreen(
    version: String,
    lastCard: AppletVersion?,
    onLicense: () -> Unit,
    onOtherLicenses: () -> Unit,
    onBack: () -> Unit,
) {
    Page(horizontalAlignment = Alignment.CenterHorizontally) {
        TopBar(stringResource(R.string.about_title), onBack)
        MiftahHeader()
        WhiteCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(versionText(version), style = MiftahText.Item, textAlign = TextAlign.Center)
                Text(stringResource(R.string.about_satochip), style = MiftahText.Body, textAlign = TextAlign.Center)
                Text(stringResource(R.string.opening_offline), style = MiftahText.Body, textAlign = TextAlign.Center)
            }
        }
        WhiteCard {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Plain text. Miftah21 opens no links.
                Fact(stringResource(R.string.about_website), stringResource(R.string.website_address))
                Fact(stringResource(R.string.about_source), stringResource(R.string.source_address))
            }
        }
        WhiteCard {
            LinkRow(null, stringResource(R.string.about_license), OWN_LICENSE, onLicense)
            LinkRow(
                null, stringResource(R.string.about_other_licenses),
                stringResource(R.string.about_other_licenses_info), onOtherLicenses,
            )
        }
        ReportCard(ReportInfo(version, Build.VERSION.RELEASE, phoneName(Build.MANUFACTURER, Build.MODEL), lastCard, TestNotes.lines()))
    }
}

/** Shows all that will be copied, so the user can see that nothing else goes along. */
@Composable
private fun ReportCard(info: ReportInfo) {
    val context = LocalContext.current
    var isCopied by remember { mutableStateOf(false) }
    WhiteCard {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.report_title), style = MiftahText.Heading, modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.report_info), style = MiftahText.Body)
            Text(info.text, style = MiftahText.Small)
            PillButton(
                stringResource(if (isCopied) R.string.report_copied else R.string.report_copy),
                onClick = {
                    copy(context, info)
                    isCopied = true
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The only use of the clipboard in Miftah21. It takes a [ReportInfo] and no other text, so no secret can get here. */
private fun copy(context: Context, info: ReportInfo) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Miftah21", info.text))

@Composable
fun LicensesScreen(onOpen: (OtherWork) -> Unit, onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.about_other_licenses), onBack)
        WhiteCard {
            OtherWork.entries.forEach { work -> LinkRow(null, work.title, work.license) { onOpen(work) } }
        }
    }
}

/** Null [work]: the license of Miftah21, below its notice. */
@Composable
fun LicenseTextScreen(work: OtherWork?, onBack: () -> Unit) {
    val context = LocalContext.current
    val texts = remember(work) {
        (if (work == null) listOf(OWN_NOTICE_FILE, OWN_LICENSE_FILE) else listOf(work.file))
            .map { file -> context.assets.open(file).bufferedReader().use { it.readText() }.trim('\n') }
    }
    Page {
        TopBar(work?.title ?: stringResource(R.string.about_license), onBack)
        texts.forEach { text ->
            WhiteCard {
                // Paragraph by paragraph: one very long text can be too high for Android with large letters.
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    text.split("\n\n").forEach { Text(it.trim('\n'), style = MiftahText.Small) }
                }
            }
        }
    }
}
