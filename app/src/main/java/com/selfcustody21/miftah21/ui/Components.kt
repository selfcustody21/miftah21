// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** Page background, safe areas and scrolling. Everything scrolls, so large text is never cut off. */
@Composable
fun Page(
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MiftahColors.Page)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Inside the scroll area, so the page slides under the bottom bar without a hard edge.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = MiftahSizes.MaxContentWidth),
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, maxLines: Int = Int.MAX_VALUE) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back), tint = MiftahColors.Ink)
        }
        val normal = MiftahText.Title.fontSize
        Text(
            title,
            style = MiftahText.Title,
            modifier = Modifier.padding(start = 4.dp).semantics { heading() },
            maxLines = maxLines,
            // Smaller if needed, but never below the size without large text.
            autoSize = if (maxLines < Int.MAX_VALUE) {
                TextAutoSize.StepBased(minFontSize = normal / LocalDensity.current.fontScale.coerceAtLeast(1f), maxFontSize = normal)
            } else {
                null
            },
        )
    }
}

/** White rounded card with a soft shadow. */
@Composable
fun WhiteCard(modifier: Modifier = Modifier, border: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                MiftahSizes.CardShadow,
                MiftahShapes.Card,
                ambientColor = MiftahColors.Shadow,
                spotColor = MiftahColors.Shadow,
            ),
        shape = MiftahShapes.Card,
        color = MiftahColors.Card,
        border = border?.let { BorderStroke(1.dp, it) },
    ) {
        Column(content = content)
    }
}

/** What a part of the screen says by its color. Only for tests: [GREEN] is never next to [RED]. */
enum class Tone {
    GREEN, RED,

    /** Only [ProvenLine]. It says one thing about one address, so it may be on a page with a warning about something else. */
    GREEN_LINE,
}

val ToneKey = SemanticsPropertyKey<Tone>("Tone")
internal var SemanticsPropertyReceiver.tone by ToneKey

/** Small navy pill with the card's status. The icon and words carry the meaning, not the color. */
@Composable
fun StatusBadge(text: String, @DrawableRes icon: Int) =
    Badge(text, icon, MiftahColors.OnNavy, MiftahColors.Navy, MiftahColors.BadgeBorder)

/** Red, for a locked card. */
@Composable
fun DangerBadge(text: String, @DrawableRes icon: Int) =
    Badge(text, icon, MiftahColors.Card, MiftahColors.Danger, MiftahColors.Danger, Tone.RED)

/** Green with a check mark, for a state that the card confirmed. */
@Composable
fun ConfirmedBadge(text: String) =
    Badge(text, R.drawable.ic_check, MiftahColors.Green, MiftahColors.GreenSoft, MiftahColors.Green, Tone.GREEN)

/** One green line of text with a check mark, for what Miftah21 itself proved. Smaller than every warning box. */
@Composable
fun ProvenLine(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { tone = Tone.GREEN_LINE },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), MiftahColors.Green)
        Text(text, style = MiftahText.Item, color = MiftahColors.Green)
    }
}

@Composable
private fun Badge(text: String, @DrawableRes icon: Int, onColor: Color, background: Color, border: Color, tone: Tone? = null) {
    Row(
        modifier = Modifier
            .semantics { tone?.let { this.tone = it } }
            .background(background, MiftahShapes.Pill)
            .border(1.dp, border, MiftahShapes.Pill)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(icon), null, tint = onColor, modifier = Modifier.size(16.dp))
        Text(text, style = MiftahText.Small, color = onColor)
    }
}

/** Red with a warning sign for danger. Orange with an "i" for something unusual. See also [Info]. */
@Composable
fun Notice(
    text: String,
    isError: Boolean = false,
    style: TextStyle = MiftahText.Body,
    padding: Dp = 14.dp,
) {
    if (isError) {
        NoticeBox(text, R.drawable.ic_warning, MiftahColors.Danger, MiftahColors.DangerSoft, style, padding, Tone.RED)
    } else {
        NoticeBox(text, R.drawable.ic_info, MiftahColors.Orange, MiftahColors.OrangeSoft, style, padding)
    }
}

/** Neutral: normal information, a next step, or a normal reason why something cannot go on. */
@Composable
fun Info(text: String, style: TextStyle = MiftahText.Body, padding: Dp = 14.dp) =
    NoticeBox(text, R.drawable.ic_info, MiftahColors.Muted, MiftahColors.Card, style, padding, border = MiftahColors.KeyBorder)

/**
 * Why something cannot go on. Red only for danger: something false or changed, a secret, or money that would be lost.
 * A normal situation is refused just the same, but in neutral colors, so that red keeps its meaning.
 */
@Composable
fun Refusal(text: String, isDanger: Boolean, style: TextStyle = MiftahText.Body, padding: Dp = 14.dp) {
    if (isDanger) {
        Notice(text, isError = true, style = style, padding = padding)
    } else {
        Info(text, style, padding)
    }
}

/** What the card confirmed in green, then the next step in its own box: neutral, or orange when it is unusual. */
@Composable
fun Confirmed(texts: ResultTexts) {
    val style = MiftahText.Item.copy(color = MiftahColors.Green)
    NoticeBox(
        stringResource(texts.confirmed), R.drawable.ic_check, MiftahColors.Green, MiftahColors.GreenSoft, style, 14.dp,
        Tone.GREEN,
    )
    texts.next?.let { if (texts.isUnusual) Notice(stringResource(it)) else Info(stringResource(it)) }
}

@Composable
private fun NoticeBox(
    text: String,
    @DrawableRes icon: Int,
    iconColor: Color,
    background: Color,
    style: TextStyle,
    padding: Dp,
    tone: Tone? = null,
    border: Color = background,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background, MiftahShapes.Notice)
            .border(1.dp, border, MiftahShapes.Notice)
            .padding(padding)
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                tone?.let { this.tone = it }
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, tint = iconColor)
        Text(text, style = style, modifier = Modifier.weight(1f))
    }
}

/** A box with a title, a short text and a link to a page that explains more. */
@Composable
fun LinkNotice(title: String, text: String, link: String, isError: Boolean, onLink: () -> Unit) {
    val color = if (isError) MiftahColors.Danger else MiftahColors.Orange
    val background = if (isError) MiftahColors.DangerSoft else MiftahColors.OrangeSoft
    Row(
        modifier = Modifier.fillMaxWidth().background(background, MiftahShapes.Notice).padding(start = 14.dp, end = 14.dp, top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(if (isError) R.drawable.ic_warning else R.drawable.ic_info), null, tint = color)
        Column(Modifier.weight(1f)) {
            Column(
                Modifier.semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    if (isError) tone = Tone.RED
                },
            ) {
                Text(title, style = MiftahText.Item)
                Text(text, style = MiftahText.Body, modifier = Modifier.padding(top = 2.dp))
            }
            Box(
                Modifier.padding(bottom = 4.dp).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onLink).padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(link, style = MiftahText.Item.copy(textDecoration = TextDecoration.Underline))
            }
        }
    }
}

/** One question and its answers on a page that explains something. */
@Composable
fun Explained(title: String, vararg texts: String) {
    WhiteCard {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MiftahText.Item, modifier = Modifier.semantics { heading() })
            texts.forEach { Text(it, style = MiftahText.Body) }
        }
    }
}

/** A short, quiet explanation that belongs to the row above it. The screen reader reads only the text. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) {
    val style = MiftahText.Note
    val firstLine = with(LocalDensity.current) { style.lineHeight.toDp() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MiftahColors.SpecialKey, MiftahShapes.Note)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.heightIn(min = firstLine), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_info), null, tint = style.color, modifier = Modifier.size(16.dp))
        }
        Text(text, style = style, modifier = Modifier.weight(1f))
    }
}

/**
 * Every text box looks like this: a thin gray line when it is empty, and a thicker one in the color of the text once
 * something is typed. Only buttons have an orange line, so nobody takes a text box for a button.
 */
@Composable
internal fun Modifier.textBox(isEmpty: Boolean, isError: Boolean = false): Modifier {
    val line = when {
        isError -> MiftahColors.Danger
        isEmpty -> MiftahColors.FieldLine
        else -> MiftahColors.Ink
    }
    return background(MiftahColors.Card, MiftahShapes.Notice)
        .border(if (isEmpty && !isError) 1.dp else 2.dp, line, MiftahShapes.Notice)
}

/** Pill button with an orange outline and dark text. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** For two buttons side by side: less space at the sides, and text that grows only so far. */
    compact: Boolean = false,
) {
    val scale = LocalDensity.current.fontScale
    val size = if (compact) MiftahText.Item.fontSize * (minOf(scale, 1.4f) / scale) else MiftahText.Item.fontSize
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = MiftahShapes.Pill,
        border = BorderStroke(2.dp, if (enabled) MiftahColors.Orange else MiftahColors.KeyBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MiftahColors.Ink,
            disabledContentColor = MiftahColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = if (compact) 8.dp else 28.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            style = MiftahText.Item.copy(fontSize = size),
            color = if (enabled) MiftahColors.Ink else MiftahColors.Muted,
            textAlign = TextAlign.Center,
        )
    }
}

/** The one thing to do next on this screen. A full orange button with dark text. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        enabled = enabled,
        shape = MiftahShapes.Pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = MiftahColors.Orange,
            contentColor = MiftahColors.OnOrange,
            disabledContainerColor = MiftahColors.KeyBorder,
            disabledContentColor = MiftahColors.Ink,
        ),
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
    ) {
        Text(
            text, style = MiftahText.Item, color = if (enabled) MiftahColors.OnOrange else MiftahColors.Ink,
            textAlign = TextAlign.Center,
        )
    }
}

/** For something that few people need. It looks like a link, but it is as easy to press as any other button. */
@Composable
fun SmallButton(text: String, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick, Modifier.heightIn(min = 48.dp), shape = MiftahShapes.Pill) {
            Text(
                text, style = MiftahText.Body.copy(textDecoration = TextDecoration.Underline), color = MiftahColors.Ink,
                textAlign = TextAlign.Center,
            )
        }
    }

/** One choice out of several. An unavailable one stays readable, and [info] says why. */
@Composable
fun ChoiceRow(
    text: String,
    isSelected: Boolean,
    info: String? = null,
    isAvailable: Boolean = true,
    onChoose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(isSelected, isAvailable, Role.RadioButton, onClick = onChoose)
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = if (info == null) 0.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            enabled = isAvailable,
            colors = RadioButtonDefaults.colors(
                selectedColor = MiftahColors.OrangeText,
                unselectedColor = MiftahColors.Muted,
                disabledUnselectedColor = MiftahColors.KeyBorder,
            ),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text, style = MiftahText.Item, color = if (isAvailable) MiftahColors.Ink else MiftahColors.Muted)
            if (info != null) Text(info, style = MiftahText.Small)
        }
    }
}

/** Something the user must confirm. The whole card can be pressed. */
@Composable
fun CheckRow(text: String, isChecked: Boolean, onToggle: () -> Unit) {
    WhiteCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(isChecked, role = Role.Checkbox) { onToggle() }
                .heightIn(min = 64.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = MiftahColors.OrangeText,
                    checkmarkColor = MiftahColors.Card,
                    uncheckedColor = MiftahColors.Muted,
                ),
            )
            Text(text, style = MiftahText.Item, modifier = Modifier.weight(1f))
        }
    }
}

/** Round soft background behind an icon. */
@Composable
fun IconBubble(@DrawableRes icon: Int, tint: Color, background: Color, size: Dp = 44.dp) {
    Box(
        modifier = Modifier.size(size).background(background, MiftahShapes.Pill),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}
