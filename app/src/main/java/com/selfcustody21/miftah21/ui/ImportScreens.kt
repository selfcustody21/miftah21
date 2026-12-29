// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.SeedPhrase
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.flow.ImportOutcome
import com.selfcustody21.miftah21.flow.PinEntry
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.WordEntry
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText


/** A card from an unknown maker or without a certificate is normal, so it gets no note. A false certificate is refused before. */
@Composable
private fun MakerNote(card: CardOverview) = when (card.authenticity) {
    Authenticity.VERIFIED, Authenticity.UNKNOWN_MAKER, Authenticity.NO_CERTIFICATE -> Unit
    Authenticity.MISMATCH -> Notice(stringResource(R.string.import_mismatch), isError = true)
    Authenticity.NOT_CHECKED, Authenticity.NEEDS_PIN -> Notice(stringResource(R.string.import_not_checked))
}

@Composable
fun ImportRefusedScreen(onBack: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_import), onBack)
        Refusal(stringResource(R.string.import_mismatch), isDanger = true)
        PillButton(stringResource(R.string.action_done), onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun ChooseWordCountScreen(card: CardOverview, onBack: () -> Unit, onCount: (Int) -> Unit, onScan: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.menu_import), onBack)
        MakerNote(card)
        Notice(stringResource(R.string.import_private), isError = true)
        Text(stringResource(R.string.import_count), style = MiftahText.Body)
        SeedPhrase.LENGTHS.forEach { count ->
            PillButton(stringResource(R.string.import_words, count), { onCount(count) }, Modifier.fillMaxWidth())
        }
        Text(stringResource(R.string.import_or_scan), style = MiftahText.Body)
        PillButton(stringResource(R.string.scan_title), onScan, Modifier.fillMaxWidth())
    }
}

/** One word: letters, and up to four words from the list that start with them. */
@Composable
fun TypeWordScreen(place: Int, count: Int, words: WordEntry, onBack: () -> Unit, onWord: (String) -> Unit) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MiftahColors.Page)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        // As on the PIN screen: the keyboard stays in place, except on a phone held sideways.
        val scrollAll = maxHeight < 420.dp
        val outer = Modifier.fillMaxSize().widthIn(max = MiftahSizes.MaxContentWidth)
        Column(if (scrollAll) outer.verticalScroll(rememberScrollState()) else outer) {
            Box(Modifier.padding(horizontal = 20.dp)) {
                TopBar(stringResource(R.string.import_word, place + 1, count), onBack, maxLines = 1)
            }
            Column(
                modifier = (if (scrollAll) Modifier else Modifier.weight(1f).verticalScroll(rememberScrollState()))
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TypedLetters(words)
                val suggestions = words.suggestions
                when {
                    words.typedLength == 0 -> Text(stringResource(R.string.import_word_info), style = MiftahText.Body)
                    suggestions.isEmpty() -> Info(stringResource(R.string.import_no_word))
                    else -> suggestions.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { PillButton(it, { onWord(it) }, Modifier.weight(1f).secret(), compact = true) }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            LetterKeys(words::add, words::deleteLetter, capitals = false, stringResource(R.string.import_word_keys_ask))
        }
    }
}

/** Each letter is drawn alone, so no extra text of the word is made. */
@Composable
private fun TypedLetters(words: WordEntry) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .secret(stringResource(R.string.import_letters_hidden))
                .fillMaxWidth()
                .textBox(isEmpty = words.typedLength == 0)
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(words.typedLength) { Text(words.typed(it).toString(), style = MiftahText.Code, modifier = Modifier.secret()) }
        }
    }
}

@Composable
fun CheckWordsScreen(
    count: Int,
    isWrong: Boolean,
    words: WordEntry,
    onBack: () -> Unit,
    onFix: (Int) -> Unit,
    onContinue: () -> Unit,
) {
    Page {
        TopBar(stringResource(R.string.import_check_title), onBack)
        if (isWrong) Notice(stringResource(R.string.import_wrong))
        Text(stringResource(R.string.import_check_info), style = MiftahText.Body)
        val columns = if (LocalDensity.current.fontScale > 1.3f) 1 else 2
        // Numbers and English words always go from left to right.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            WhiteCard {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                    val rows = count / columns
                    repeat(columns) { column ->
                        Column(Modifier.weight(1f)) {
                            repeat(rows) { row -> WordRow(column * rows + row, words, onFix) }
                        }
                    }
                }
            }
        }
        PillButton(stringResource(R.string.export_continue), onContinue, Modifier.fillMaxWidth())
    }
}

@Composable
private fun WordRow(place: Int, words: WordEntry, onFix: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MiftahShapes.Notice)
            .clickable(onClickLabel = stringResource(R.string.import_fix), role = Role.Button) { onFix(place) }
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text((place + 1).toString(), style = MiftahText.Body, modifier = Modifier.widthIn(min = 22.dp))
        Text(words[place].orEmpty(), style = MiftahText.Item, modifier = Modifier.secret(stringResource(R.string.import_word_hidden)))
    }
}

/** The box, "Continue", and well below it the way without a passphrase. An empty box never means "no passphrase". */
@Composable
fun TypePassphraseScreen(
    passphrase: PinEntry,
    isRepeat: Boolean,
    isDifferent: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onNone: () -> Unit,
) {
    val texts = CodeTexts(
        stringResource(R.string.import_passphrase_length),
        stringResource(R.string.import_passphrase_show),
        stringResource(R.string.import_passphrase_hide),
        stringResource(R.string.import_passphrase_hidden),
        keysHidden(R.string.import_passphrase_keys, R.string.import_passphrase_keys_ask),
        stringResource(R.string.import_passphrase_long),
    )
    val title = if (isRepeat) R.string.import_passphrase_repeat else R.string.menu_import
    val scroll = rememberScrollState()
    LaunchedEffect(isRepeat, isDifferent, passphrase.length == 0) { scroll.scrollTo(0) }
    KeyboardPage(
        stringResource(title), onBack, scroll,
        keys = { PinKeyboard(passphrase, texts, capitals = false) },
    ) {
        val wide = Modifier.padding(horizontal = 20.dp)
        if (isDifferent) Box(wide) { Info(stringResource(R.string.import_passphrase_different)) }
        Row(wide.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.import_passphrase), Modifier.weight(1f).semantics { heading() }, style = MiftahText.Heading)
            TextButton(passphrase::toggleShown, Modifier.heightIn(min = 48.dp)) {
                Text(
                    if (passphrase.isShown) texts.hide else texts.show!!,
                    style = MiftahText.Item.copy(textDecoration = TextDecoration.Underline),
                )
            }
        }
        PinBox(passphrase, texts)
        val help = if (isRepeat) R.string.import_passphrase_again else R.string.import_passphrase_exact
        if (passphrase.isTooLong) Text(texts.tooLong, wide, MiftahColors.OrangeText, style = MiftahText.Item)
        else Text(stringResource(help), wide, style = MiftahText.Body)
        Box(wide) { MainButton(stringResource(R.string.pin_continue), onContinue, enabled = passphrase.isComplete) }
        if (!isRepeat) Column(wide.padding(top = 24.dp), Arrangement.spacedBy(14.dp)) {
            // Not while something is typed, because that would then be ignored.
            PillButton(
                stringResource(R.string.import_passphrase_no), onNone, Modifier.fillMaxWidth(), enabled = passphrase.length == 0,
            )
            Text(stringResource(R.string.import_passphrase_info), style = MiftahText.Body)
            Notice(stringResource(R.string.import_passphrase_wrong), isError = true)
            Info(stringResource(R.string.import_passphrase_letters))
        }
    }
}

@Composable
fun ConfirmFingerprintScreen(step: Step.ConfirmFingerprint, onBack: () -> Unit, onContinue: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.import_fingerprint_title), onBack)
        MakerNote(step.card)
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact(stringResource(R.string.overview_fingerprint), step.fingerprint, style = MiftahText.Code)
                Fact(
                    stringResource(R.string.import_passphrase),
                    stringResource(if (step.hasPassphrase) R.string.import_used else R.string.import_not_used),
                )
            }
        }
        Text(stringResource(R.string.import_fingerprint_compare), style = MiftahText.Body)
        Text(stringResource(R.string.import_fingerprint_write), style = MiftahText.Item)
        Notice(stringResource(R.string.import_fingerprint_other), isError = true)
        PillButton(stringResource(R.string.import_fingerprint_right), onContinue, Modifier.fillMaxWidth())
    }
}

/** The card was lost after the seed was sent. This tap only reads. */
@Composable
fun CheckImportScreen(problem: CardError?, nfc: NfcState, onBack: () -> Unit, onNfcSettings: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.tap_check_seed), onBack)
        Notice(stringResource(R.string.import_unknown), isError = true)
        if (problem != null) CardProblem(problem)
        TapArea(nfc, R.string.again_title, R.string.import_check_body, onNfcSettings)
    }
}

@Composable
fun NotImportedScreen(card: CardOverview, onBack: () -> Unit, onTryAgain: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.import_none_title), onBack)
        Notice(stringResource(R.string.import_none))
        SeedStatus(card)
        PillButton(stringResource(R.string.action_try_again), onTryAgain, Modifier.fillMaxWidth())
    }
}

@Composable
fun ImportNotSureScreen(now: CardOverview, onBack: () -> Unit, onCheckAnother: () -> Unit) {
    Page {
        TopBar(stringResource(R.string.remove_unsure_title), onBack)
        Notice(stringResource(R.string.remove_unsure_empty), isError = true)
        SeedStatus(now)
        Text(stringResource(R.string.import_unsure_info), style = MiftahText.Body)
        PillButton(stringResource(R.string.remove_unsure_again), onCheckAnother, Modifier.fillMaxWidth())
    }
}

@Composable
fun ImportResultScreen(step: Step.ImportResult, onBack: () -> Unit, onContinue: () -> Unit) {
    val confirmed = step.confirmedTexts()
    val (title, text) = when (step.outcome) {
        ImportOutcome.DONE -> R.string.import_done_title to null
        ImportOutcome.WRONG_SEED -> R.string.import_bad_title to R.string.import_bad
        ImportOutcome.OTHER_SEED -> R.string.remove_unsure_title to R.string.import_other
        ImportOutcome.ALREADY_SEEDED -> R.string.import_none_title to R.string.import_already
    }
    val canRemove = step.outcome == ImportOutcome.WRONG_SEED && step.identity != null
    Page {
        TopBar(stringResource(title), onBack)
        if (confirmed != null) Confirmed(confirmed)
        if (text != null) Notice(stringResource(text), isError = true)
        WhiteCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                step.card.visibleFingerprint?.let {
                    Fact(stringResource(R.string.overview_fingerprint), it, style = MiftahText.Code)
                }
                Fact(stringResource(R.string.overview_seed), stringResource(R.string.overview_seed_present))
            }
        }
        if (step.outcome == ImportOutcome.WRONG_SEED && !canRemove) {
            Text(stringResource(R.string.import_bad_tap), style = MiftahText.Body)
        }
        val button = if (canRemove) R.string.menu_remove_seed else R.string.action_done
        PillButton(stringResource(button), onContinue, Modifier.fillMaxWidth())
    }
}
