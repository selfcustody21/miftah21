// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.flow.NameEntry
import com.selfcustody21.miftah21.flow.NameOutcome
import com.selfcustody21.miftah21.flow.NameProblem
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText

@Composable
fun NameScreen(name: NameEntry, onBack: () -> Unit, onContinue: () -> Unit) = NameFieldScreen(
    stringResource(R.string.menu_card_name),
    name,
    stringResource(R.string.name_info),
    cardNameWarning(name),
    hint = stringResource(R.string.name_empty),
    button = stringResource(R.string.pin_continue),
    onBack,
    onContinue,
)

/** The same field, as a step of the set up. */
@Composable
fun NameNewCardScreen(name: NameEntry, onBack: () -> Unit, onContinue: () -> Unit, onSkip: () -> Unit) = NameFieldScreen(
    stringResource(R.string.set_up_name_title),
    name,
    stringResource(R.string.set_up_name_info),
    cardNameWarning(name),
    hint = stringResource(R.string.name_empty),
    button = stringResource(R.string.pin_continue),
    onBack,
    onContinue,
    onSkip,
)

@Composable
private fun cardNameWarning(name: NameEntry): String? = when (name.problem) {
    NameProblem.SECRET -> stringResource(R.string.name_secret)
    NameProblem.TOO_LONG -> stringResource(R.string.name_too_long, "${name.size}", "${name.max}")
    null -> null
}

/**
 * A normal text field with the phone's own keyboard, only for names. The field and the button always stay above the
 * keyboard. Only the message gets smaller or scrolls. When there is almost no room, everything scrolls.
 */
@Composable
internal fun NameFieldScreen(
    title: String,
    name: NameEntry,
    info: String,
    warning: String?,
    hint: String,
    button: String,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    /** For a name that is not needed now. The longer title then gets two lines. */
    onSkip: (() -> Unit)? = null,
) {
    BoxWithConstraints(
        // The safe area ends above the keyboard.
        Modifier.fillMaxSize().background(MiftahColors.Page).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        val scrollAll = maxHeight < 280.dp
        // A name that is too long is not dangerous. A secret in a name is.
        val isDanger = name.problem == NameProblem.SECRET
        val outer = Modifier.fillMaxSize().widthIn(max = MiftahSizes.MaxContentWidth).padding(horizontal = 20.dp)
        Column(if (scrollAll) outer.verticalScroll(rememberScrollState()) else outer) {
            TopBar(title, onBack, maxLines = if (onSkip == null) 1 else 2)
            when {
                !scrollAll -> Box(Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 8.dp)) {
                    FittingMessage(warning ?: info, isWarning = warning != null, isDanger)
                }
                warning != null -> Refusal(warning, isDanger)
                else -> Text(info, style = MiftahText.Body)
            }
            val lines = when {
                this@BoxWithConstraints.maxHeight >= 420.dp -> 3
                // Below the longer title, the warning needs the room more than the name.
                onSkip != null && warning != null -> 1
                else -> 2
            }
            val field = @Composable { width: Modifier ->
                NameField(name, title, hint, isDanger, lines, width, onDone = { if (name.isComplete) onContinue() })
            }
            val save = @Composable { width: Modifier ->
                PillButton(button, onContinue, width.padding(vertical = 8.dp), enabled = name.isComplete, compact = true)
            }
            val skip = @Composable { width: Modifier ->
                if (onSkip != null) {
                    PillButton(stringResource(R.string.action_skip), onSkip, width.padding(vertical = 8.dp), compact = true)
                }
            }
            if (scrollAll) {
                // A phone held sideways: next to each other, so the keyboard covers neither.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    field(Modifier.weight(1f))
                    skip(Modifier)
                    save(Modifier)
                }
            } else if (onSkip != null) {
                field(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    skip(Modifier.weight(1f))
                    save(Modifier.weight(1f))
                }
            } else {
                field(Modifier.fillMaxWidth())
                save(Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NameField(
    name: NameEntry,
    label: String,
    hint: String,
    isDanger: Boolean,
    lines: Int,
    modifier: Modifier,
    onDone: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // The cursor starts at the end of a name that is already there.
    fun atEnd() = TextFieldValue(name.text, TextRange(name.text.length))
    var typed by remember { mutableStateOf(atEnd()) }
    // The keyboard must not learn from what is typed here. Most keyboards follow this wish.
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            next.startInputMethod { info ->
                request.createInputConnection(info).also {
                    info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
            }
        },
    ) {
        BasicTextField(
            value = if (typed.text == name.text) typed else atEnd(),
            onValueChange = {
                name.type(it.text)
                typed = if (it.text == name.text) it else atEnd()
            },
            modifier = modifier
                .focusRequester(focus)
                // The Enter key of a real keyboard.
                .onPreviewKeyEvent {
                    val isEnter = it.key == Key.Enter || it.key == Key.NumPadEnter
                    if (isEnter && it.type == KeyEventType.KeyDown) onDone()
                    isEnter
                }
                .semantics {
                    contentDescription = label
                    // No autofill. The block for the whole window does not stop Compose text fields.
                    contentDataType = ContentDataType.None
                },
            // A long name stays readable. A line break becomes a space.
            maxLines = lines,
            textStyle = MiftahText.Item,
            cursorBrush = SolidColor(MiftahColors.Ink),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { onDone() },
            decorationBox = { field ->
                Box(
                    Modifier
                        .textBox(isEmpty = name.text.isEmpty(), isError = isDanger)
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (name.text.isEmpty()) Text(hint, style = MiftahText.Body)
                    // As wide as the box, so that Arabic starts at its right side.
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { field() }
                }
            },
        )
    }
}

/** Shows the name that the card itself gave back. */
@Composable
fun NameResultScreen(step: Step.NameResult, onDone: () -> Unit) {
    val title = when (step.outcome) {
        NameOutcome.SAVED -> R.string.name_saved_title
        NameOutcome.REMOVED -> R.string.name_removed_title
        NameOutcome.NOT_SAVED -> R.string.name_not_saved_title
    }
    val confirmed = step.confirmedTexts()
    Page {
        TopBar(stringResource(title), onDone)
        if (confirmed != null) Confirmed(confirmed) else Notice(stringResource(R.string.name_not_saved))
        if (step.outcome != NameOutcome.REMOVED) {
            WhiteCard {
                Box(Modifier.padding(20.dp)) {
                    Fact(stringResource(R.string.menu_card_name), step.card.label ?: stringResource(R.string.name_empty))
                }
            }
        }
        PillButton(stringResource(R.string.action_done), onDone, Modifier.fillMaxWidth())
    }
}
