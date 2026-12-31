// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.StringRes
import android.view.HapticFeedbackConstants
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.PinRules
import com.selfcustody21.miftah21.flow.PinEntry
import com.selfcustody21.miftah21.flow.PinKeys
import com.selfcustody21.miftah21.flow.PinProblem
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** Words for one kind of secret on the [CodeScreen]. */
class CodeTexts(
    val length: String,
    /** Null: not a secret, so it is always shown. */
    val show: String?,
    val hide: String,
    val hidden: String,
    val keysHidden: String,
    val tooLong: String,
) {
    /** May this be read out now? A secret only after "Show", and only if screen readers may read secrets. */
    @Composable
    internal fun isReadable(pin: PinEntry) = show == null || (pin.isShown && LocalMayRead.current)
}

@Composable
fun pinTexts() = CodeTexts(
    stringResource(R.string.pin_length),
    stringResource(R.string.pin_show),
    stringResource(R.string.pin_hide),
    stringResource(R.string.pin_hidden),
    keysHidden(R.string.key_hidden_info, R.string.key_hidden_ask),
    stringResource(R.string.pin_too_long),
)

@Composable
fun PinScreen(
    pin: PinEntry,
    triesLeft: Int,
    problem: PinProblem?,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    @StringRes title: Int = R.string.enter_pin,
    note: String? = null,
) =
    CodeScreen(
        stringResource(title),
        pin,
        pluralStringResource(R.plurals.pin_tries, triesLeft, triesLeft),
        pinWarning(triesLeft, problem),
        onBack,
        onContinue,
        isDanger = problem.isDanger,
        note = note,
    )

/** Types one secret, such as a PIN. A PUK has its own [PukScreen]. A [warning] replaces the [info]. It is red if it [isDanger]. */
@Composable
fun CodeScreen(
    title: String,
    pin: PinEntry,
    info: String,
    warning: String?,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    texts: CodeTexts = pinTexts(),
    capitals: Boolean = false,
    isDanger: Boolean = true,
    /** One quiet line under the [info]. A [warning] is more important, so then it is not shown. */
    note: String? = null,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MiftahColors.Page)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        // The title, PIN box, buttons and whole keyboard always stay in place. Only the message between
        // them gets smaller or scrolls. A phone held sideways is too low for that, so there all scrolls.
        val scrollAll = maxHeight < 420.dp
        val outer = Modifier.fillMaxSize().widthIn(max = MiftahSizes.MaxContentWidth)
        Column(modifier = if (scrollAll) outer.verticalScroll(rememberScrollState()) else outer) {
            Box(Modifier.padding(horizontal = 20.dp)) { TopBar(title, onBack, maxLines = 1) }
            Box(
                modifier = (if (scrollAll) Modifier else Modifier.weight(1f))
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                when {
                    // One short line, so it is never cut off, also with the largest text.
                    pin.isTooLong -> Text(
                        texts.tooLong,
                        style = MiftahText.Item,
                        color = MiftahColors.OrangeText,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    note != null && warning == null -> Column(
                        if (scrollAll) Modifier else Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(info, style = MiftahText.Body)
                        Text(note, style = MiftahText.Small)
                    }
                    scrollAll && warning == null -> Text(info, style = MiftahText.Body)
                    scrollAll -> Refusal(warning!!, isDanger)
                    else -> FittingMessage(warning ?: info, isWarning = warning != null, isDanger)
                }
            }
            PinBox(pin, texts)
            CodeButtons(pin, texts, onContinue)
            PinKeyboard(pin, texts, capitals)
        }
    }
}

/** "Show" or "Hide", and "Continue". */
@Composable
internal fun CodeButtons(pin: PinEntry, texts: CodeTexts, onContinue: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (texts.show != null) {
            val show = if (pin.isShown) texts.hide else texts.show
            PillButton(show, pin::toggleShown, Modifier.weight(1f), compact = true)
        }
        PillButton(
            stringResource(R.string.pin_continue),
            onContinue,
            Modifier.weight(1f),
            enabled = pin.isComplete,
            compact = true,
        )
    }
}

/** Shows the whole message: with smaller text if needed, but never below the normal size. Then it scrolls. */
@Composable
internal fun FittingMessage(text: String, isWarning: Boolean, isDanger: Boolean = true) {
    BoxWithConstraints {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val body = MiftahText.Body
        val padding = when {
            !isWarning -> 0.dp
            maxHeight < 100.dp -> 8.dp
            else -> 14.dp
        }
        val icon = if (isWarning) 36.dp else 0.dp
        // The icon is 24 dp wide, with 12 dp between it and the text.
        val width = with(density) { (maxWidth - padding * 2 - icon).roundToPx() }
        val height = with(density) { (maxHeight - padding * 2).roundToPx() }
        val style = remember(text, width, height, density, body) {
            val styles = generateSequence(1f) { it - 0.05f }
                .takeWhile { it == 1f || it * density.fontScale >= 1f }
                .map { body.copy(fontSize = body.fontSize * it, lineHeight = body.lineHeight * it) }
                .toList()
            styles.firstOrNull {
                measurer.measure(text, it, constraints = Constraints(maxWidth = width)).size.height <= height
            } ?: styles.last()
        }
        Box(Modifier.verticalScroll(rememberScrollState())) {
            if (isWarning) Refusal(text, isDanger, style, padding) else Text(text, style = style)
        }
    }
}

/** In these two cases no try was used, so nothing is lost. Null: only the warning before the last try. */
internal val PinProblem?.isDanger get() = this != PinProblem.CARD_GONE && this != PinProblem.NOT_ACCEPTED

@Composable
internal fun pinWarning(triesLeft: Int, problem: PinProblem?): String? = when {
    problem == PinProblem.WRONG && triesLeft == 1 -> stringResource(R.string.pin_wrong_last_try)
    problem == PinProblem.WRONG -> pluralStringResource(R.plurals.pin_wrong, triesLeft, triesLeft)
    problem == PinProblem.NOT_ACCEPTED -> stringResource(R.string.pin_not_accepted)
    problem == PinProblem.CARD_GONE -> stringResource(R.string.pin_card_gone)
    triesLeft == 1 -> stringResource(R.string.pin_last_try)
    else -> null
}

/** Dots, or the characters after "Show PIN". Each character is drawn alone, so no full PIN text is made. */
@Composable
internal fun PinBox(pin: PinEntry, texts: CodeTexts) {
    val box = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .textBox(isEmpty = pin.length == 0)
        .heightIn(min = 56.dp)
        .padding(horizontal = 14.dp, vertical = 8.dp)
    // While hidden, accessibility services get only words such as "The PIN is hidden", not even its length.
    val access = if (texts.isReadable(pin)) {
        Modifier.semantics { isSensitiveData = true }
    } else {
        Modifier.clearAndSetSemantics { contentDescription = texts.hidden }
    }
    // A long passphrase scrolls inside the box, and its end is always seen.
    val scroll = rememberScrollState()
    val inside = if (pin.maxLength > PinRules.MAX_LENGTH) {
        LaunchedEffect(pin.length, pin.isShown, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Modifier.heightIn(max = 72.dp).verticalScroll(scroll)
    } else {
        Modifier
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = box.then(access).then(inside), contentAlignment = Alignment.Center) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    if (pin.isShown) 2.dp else 6.dp,
                    Alignment.CenterHorizontally,
                ),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    pin.length == 0 -> Text(texts.length, style = MiftahText.Body)
                    pin.isShown -> repeat(pin.length) {
                        val sensitive = Modifier.semantics { isSensitiveData = true }
                        Text(keyLabel(pin[it]), style = MiftahText.Code, modifier = sensitive)
                    }
                    else -> repeat(pin.length) {
                        Box(Modifier.padding(vertical = 7.dp).size(10.dp).background(MiftahColors.Ink, MiftahShapes.Pill))
                    }
                }
            }
        }
    }
}

/** An empty space would be invisible, so it is shown as a small open box. */
internal fun keyLabel(key: Char) = if (key == PinKeys.SPACE) "\u2423" else key.toString()

private enum class Shift { OFF, ONCE, LOCKED }

/**
 * Miftah21's own keyboard. The phone's keyboard is never opened, so nothing can suggest, learn or fill
 * in a PIN. Pressed keys do not light up or pop up: only a small vibration and a new dot.
 */
@Composable
fun PinKeyboard(pin: PinEntry, texts: CodeTexts, capitals: Boolean) {
    var symbols by remember { mutableStateOf(false) }
    var shift by remember { mutableStateOf(if (capitals) Shift.LOCKED else Shift.OFF) }
    // The name of a pressed or touched key would give the PIN away, so the keys are hidden too.
    val access = if (texts.isReadable(pin)) Modifier else Modifier.clearAndSetSemantics { contentDescription = texts.keysHidden }
    val type = { key: Char ->
        pin.add(key)
        if (shift == Shift.ONCE) shift = Shift.OFF
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = access.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 6.dp)) {
            if (symbols) {
                PinKeys.Symbols.forEach { row -> KeyRow { row.forEach { CharKey(it, type) } } }
            } else {
                val rows = if (shift == Shift.OFF) PinKeys.Letters else PinKeys.Capitals
                rows.dropLast(1).forEach { row -> KeyRow { row.forEach { CharKey(it, type) } } }
                KeyRow {
                    val name = when (shift) {
                        Shift.OFF -> R.string.key_shift
                        Shift.ONCE -> R.string.key_shift_once
                        Shift.LOCKED -> R.string.key_shift_locked
                    }
                    val icon = if (shift == Shift.LOCKED) R.drawable.ic_shift_lock else R.drawable.ic_shift
                    IconKey(icon, stringResource(name), weight = 1.6f, active = shift != Shift.OFF) {
                        shift = Shift.entries[(shift.ordinal + 1) % Shift.entries.size]
                    }
                    rows.last().forEach { CharKey(it, type) }
                }
            }
            KeyRow {
                val name = stringResource(if (symbols) R.string.key_letters else R.string.key_symbols)
                TextKey(if (symbols) "ABC" else "#+=", name, weight = 2.2f, special = true) {
                    symbols = !symbols
                    shift = Shift.OFF
                }
                val space = stringResource(R.string.key_space)
                TextKey(keyLabel(PinKeys.SPACE), space, weight = 4f) { type(PinKeys.SPACE) }
                IconKey(
                    R.drawable.ic_backspace,
                    stringResource(R.string.key_delete),
                    weight = 2.2f,
                    onHold = pin::clearTyped,
                    onHoldName = stringResource(R.string.key_delete_all),
                    onPress = pin::deleteLast,
                )
            }
        }
    }
}

@Composable
internal fun KeyRow(keys: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(MiftahSizes.KeyHeight),
        horizontalArrangement = Arrangement.Center,
        content = keys,
    )
}

@Composable
internal fun RowScope.CharKey(key: Char, onKey: (Char) -> Unit) = TextKey(key.toString(), null, 1f) { onKey(key) }

@Composable
internal fun RowScope.TextKey(
    label: String,
    name: String?,
    weight: Float,
    special: Boolean = false,
    onPress: () -> Unit,
) {
    Key(name, weight, special, onPress = onPress) {
        Text(label, style = MiftahText.Code.copy(fontSize = keyTextSize(if (special) 16 else 20)), softWrap = false)
    }
}

@Composable
internal fun RowScope.IconKey(
    @DrawableRes icon: Int,
    name: String,
    weight: Float,
    active: Boolean = false,
    onHold: (() -> Unit)? = null,
    onHoldName: String? = null,
    onPress: () -> Unit,
) {
    Key(name, weight, special = true, active, onHold, onHoldName, onPress) {
        Icon(painterResource(icon), null, tint = MiftahColors.Ink, modifier = Modifier.size(24.dp))
    }
}

/** Grows with the phone's text size, but only as far as the key allows. */
@Composable
private fun keyTextSize(size: Int): TextUnit = with(LocalDensity.current) {
    (size * fontScale.coerceIn(1f, 1.3f)).dp.toSp()
}

/** The whole cell can be pressed, also the thin gap around the key. */
@Composable
private fun RowScope.Key(
    name: String?,
    weight: Float,
    special: Boolean,
    active: Boolean = false,
    onHold: (() -> Unit)? = null,
    onHoldName: String? = null,
    onPress: () -> Unit,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    fun withTick(action: () -> Unit) = {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        action()
    }
    Box(
        modifier = Modifier
            .weight(weight)
            .height(MiftahSizes.KeyHeight)
            .combinedClickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onLongClick = onHold?.let(::withTick),
                onLongClickLabel = onHoldName,
                onClick = withTick(onPress),
            )
            .semantics {
                isSensitiveData = true
                if (name != null) contentDescription = name
            }
            .padding(horizontal = 1.5.dp, vertical = 2.5.dp)
            .background(if (special) MiftahColors.SpecialKey else MiftahColors.Card, MiftahShapes.Key)
            .border(
                if (active) 2.dp else 1.dp,
                if (active) MiftahColors.Orange else MiftahColors.KeyBorder,
                MiftahShapes.Key,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
