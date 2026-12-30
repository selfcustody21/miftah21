// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.PathProblem
import com.selfcustody21.miftah21.bitcoin.QrCode
import com.selfcustody21.miftah21.bitcoin.TaprootStatus
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.bitcoin.taprootStatus
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.flow.ExportEntry
import com.selfcustody21.miftah21.flow.ExportField
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText
import com.selfcustody21.miftah21.ui.theme.QrBlack
import com.selfcustody21.miftah21.ui.theme.QrWhite

@StringRes
internal fun WalletType.title(): Int = when (this) {
    WalletType.SINGLE_NATIVE_SEGWIT, WalletType.MULTISIG_NATIVE_SEGWIT -> R.string.export_native
    WalletType.SINGLE_NESTED_SEGWIT, WalletType.MULTISIG_NESTED_SEGWIT -> R.string.export_nested
    WalletType.SINGLE_LEGACY -> R.string.export_legacy
    WalletType.SINGLE_TAPROOT -> R.string.export_taproot
}

@StringRes
private fun taprootReason(card: CardOverview): Int = when (taprootStatus(card.version)) {
    TaprootStatus.CARD_CANNOT_SIGN -> R.string.export_taproot_card
    TaprootStatus.NOT_AVAILABLE_YET -> R.string.export_taproot_later
}

/** Not every wallet app supports these. */
@StringRes
private fun ExportChoice.advice(): Int? = when {
    isUnknownSingle -> R.string.export_path_single
    customPath != null -> R.string.export_check_path
    type.title() == R.string.export_native -> null
    else -> R.string.export_check_type
}

@Composable
fun ChooseExportScreen(
    card: CardOverview,
    choice: ExportChoice,
    onChoice: (ExportChoice) -> Unit,
    onEdit: (ExportField) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val isCustom = choice.customPath != null
    Page {
        TopBar(stringResource(R.string.menu_export), onBack)
        Choices(R.string.export_kind) {
            for (isMultisig in listOf(false, true)) {
                ChoiceRow(
                    stringResource(if (isMultisig) R.string.export_multisig else R.string.export_single),
                    isSelected = !isCustom && choice.type.isMultisig == isMultisig,
                    info = stringResource(
                        if (isMultisig) R.string.export_multisig_info else R.string.export_single_info,
                    ),
                ) {
                    val first = WalletType.entries.first { it.isMultisig == isMultisig }
                    onChoice(choice.copy(type = first, customPath = null))
                }
            }
        }
        Choices(R.string.export_type) {
            WalletType.entries.filter { it.isMultisig == choice.type.isMultisig }.forEach { type ->
                val option = choice.copy(type = type, customPath = null)
                val title = type.title()
                ChoiceRow(
                    stringResource(title),
                    isSelected = !isCustom && type == choice.type,
                    info = when {
                        type.isTaproot -> stringResource(taprootReason(card))
                        else -> option.path.toString() + "\n" +
                            stringResource(option.advice() ?: R.string.export_recommended)
                    },
                    isAvailable = !type.isTaproot,
                ) { onChoice(option) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(R.string.export_advanced)
            WhiteCard {
                EditRow(
                    R.string.export_account,
                    if (isCustom) stringResource(R.string.export_custom_none) else choice.account.toString(),
                ) { onEdit(ExportField.ACCOUNT) }
                HorizontalDivider(color = MiftahColors.Page, thickness = 2.dp)
                EditRow(
                    R.string.export_custom,
                    choice.customPath?.toString() ?: stringResource(R.string.export_custom_none),
                ) { onEdit(ExportField.PATH) }
            }
        }
        if (isCustom) choice.advice()?.let { Notice(stringResource(it)) }
        Text(stringResource(R.string.export_next), style = MiftahText.Body)
        PillButton(stringResource(R.string.export_continue), onContinue, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun SectionTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MiftahText.Section,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
    )
}

@Composable
private fun Choices(@StringRes title: Int, rows: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        WhiteCard { Column(Modifier.padding(vertical = 8.dp).selectableGroup(), content = rows) }
    }
}

@Composable
internal fun EditRow(@StringRes title: Int, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(title), style = MiftahText.Item)
            Text(value, style = MiftahText.Small)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, tint = MiftahColors.Muted, modifier = Modifier.size(20.dp))
    }
}

/** Types the account number or a custom path. As on the PIN screen, the keys always stay in place. */
@Composable
fun EditExportScreen(
    card: CardOverview,
    field: ExportField,
    entry: ExportEntry,
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    val isPath = field == ExportField.PATH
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
            Box(Modifier.padding(horizontal = 20.dp)) {
                TopBar(stringResource(if (isPath) R.string.export_custom else R.string.export_account), onBack)
            }
            Column(
                modifier = (if (scrollAll) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                EntryBox(entry.text.ifEmpty { "0" })
                val problem = entry.problem
                if (problem == null || problem == PathProblem.NOT_COMPLETE) {
                    val info = if (isPath) R.string.export_custom_info else R.string.export_account_info
                    if (problem != null) Text(stringResource(R.string.export_path_incomplete), style = MiftahText.Item)
                    Text(stringResource(info), style = MiftahText.Body)
                } else {
                    Info(stringResource(problem.message(card)))
                }
            }
            PillButton(
                stringResource(R.string.export_save),
                onSave,
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                enabled = entry.problem == null,
            )
            NumberKeys(entry, isPath)
        }
    }
}

@StringRes
private fun PathProblem.message(card: CardOverview): Int = when (this) {
    PathProblem.NOT_COMPLETE -> R.string.export_path_incomplete
    PathProblem.TOO_LONG -> R.string.export_path_too_long
    PathProblem.NUMBER_TOO_BIG -> R.string.export_number_too_big
    PathProblem.TAPROOT -> taprootReason(card)
    PathProblem.OTHER_COIN -> R.string.export_other_coin
}

@Composable
private fun EntryBox(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .textBox(isEmpty = text.isEmpty())
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        // A long path scrolls inside the box, so what was typed last is always visible.
        val scroll = rememberScrollState()
        LaunchedEffect(text, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Text(text, style = MiftahText.Code, modifier = Modifier.heightIn(max = 84.dp).verticalScroll(scroll))
    }
}

/** Miftah21's own keys, so the phone's keyboard is never opened. */
@Composable
private fun NumberKeys(entry: ExportEntry, isPath: Boolean) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 6.dp)) {
            for (row in listOf("123", "456", "789")) {
                KeyRow { row.forEach { key -> TextKey(key.toString(), null, 1f) { entry.add(key) } } }
            }
            KeyRow {
                if (isPath) {
                    TextKey("'", stringResource(R.string.key_hardened), 1f, special = true) { entry.add('\'') }
                    TextKey("/", stringResource(R.string.key_slash), 1f, special = true) { entry.add('/') }
                }
                TextKey("0", null, 1f) { entry.add('0') }
                IconKey(
                    R.drawable.ic_backspace,
                    stringResource(R.string.key_delete),
                    1f,
                    onHold = entry::deleteAll,
                    onHoldName = stringResource(R.string.key_delete_all),
                    onPress = entry::deleteLast,
                )
            }
        }
    }
}

/** The exported key. It stays hidden until the user asks for it, and there is no copy button. */
@Composable
fun ShowExportScreen(
    choice: ExportChoice,
    key: WalletKey?,
    isShown: Boolean,
    onToggle: () -> Unit,
    onBack: () -> Unit,
) {
    Page {
        TopBar(stringResource(if (isShown) R.string.export_shown_title else R.string.menu_export), onBack)
        Text(stringResource(R.string.export_warning), style = MiftahText.Body)
        val text = key?.text ?: return@Page
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val isCustom = choice.customPath != null
                if (!isCustom) {
                    val kind = if (choice.type.isMultisig) R.string.export_multisig else R.string.export_single
                    Fact(stringResource(R.string.export_kind), stringResource(kind))
                }
                val type = if (isCustom) R.string.export_custom else choice.type.title()
                Fact(stringResource(R.string.export_fact_type), stringResource(type))
                Fact(stringResource(R.string.export_fingerprint), key.fingerprint, style = MiftahText.Code)
                Fact(stringResource(R.string.export_fact_path), key.path.toString(), style = MiftahText.Code)
            }
        }
        choice.advice()?.let { Notice(stringResource(it)) }
        PillButton(
            stringResource(if (isShown) R.string.export_hide else R.string.export_show),
            onToggle,
            Modifier.fillMaxWidth(),
        )
        // People fear that this is their private key, so the note is next to the button and next to the QR code.
        if (!isShown) Text(stringResource(R.string.export_note), style = MiftahText.Small)
        if (isShown) {
            QrPanel(text)
            Text(stringResource(R.string.export_note), style = MiftahText.Small)
            Text(stringResource(R.string.export_scan), style = MiftahText.Body)
            KeyText(text)
        }
    }
}

/** Black on white with the full white margin, in light and in dark mode. */
@Composable
internal fun QrPanel(text: String, @StringRes description: Int = R.string.export_qr) {
    val qr = remember(text) { QrCode.of(text) }
    val name = stringResource(description)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(QrWhite, MiftahShapes.Notice)
                .semantics { contentDescription = name },
        ) {
            // Whole pixels only, so every square has the same size and sharp edges.
            val square = (size.minDimension / (qr.size + 2 * QrCode.MARGIN)).toInt().toFloat()
            val start = ((size.minDimension - square * qr.size) / 2).toInt().toFloat()
            for (y in 0 until qr.size) for (x in 0 until qr.size) {
                if (qr.isDark(x, y)) {
                    drawRect(QrBlack, Offset(start + x * square, start + y * square), Size(square, square))
                }
            }
        }
    }
}

@Composable
private fun KeyText(text: String) {
    WhiteCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.export_text), style = MiftahText.Item)
            Text(
                text,
                style = MiftahText.Code.merge(TextStyle(fontSize = MiftahText.Small.fontSize)),
                modifier = Modifier.semantics { isSensitiveData = true },
            )
        }
    }
}
