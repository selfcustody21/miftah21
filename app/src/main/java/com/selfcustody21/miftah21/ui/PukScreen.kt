// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.card.Puk
import com.selfcustody21.miftah21.flow.PukEntry
import com.selfcustody21.miftah21.flow.PukMaker
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahText
import kotlin.math.abs

@Composable
private fun pukTexts(maker: PukMaker) = CodeTexts(
    stringResource(if (maker == PukMaker.MIFTAH21) R.string.set_up_puk_length else R.string.pin_length),
    stringResource(R.string.set_up_puk_show),
    stringResource(R.string.set_up_puk_hide),
    stringResource(R.string.set_up_puk_hidden),
    stringResource(R.string.set_up_puk_keys_hidden),
    stringResource(R.string.pin_too_long),
)

/** Like the [CodeScreen], with more under the box. The buttons and the keyboard stay in place, the rest scrolls. */
@Composable
internal fun PukScreen(
    title: String,
    puk: PukEntry,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    message: @Composable () -> Unit,
    below: @Composable ColumnScope.() -> Unit,
) {
    val texts = pukTexts(puk.maker)
    val scroll = rememberScrollState()
    val box = remember { BringIntoViewRequester() }
    var boxTop by remember { mutableIntStateOf(0) }
    // On a small screen, what was typed is always seen, and with it the reason to stop.
    LaunchedEffect(puk.length, puk.isNotFromMiftah21) {
        if (puk.isNotFromMiftah21) scroll.scrollTo(boxTop) else if (puk.length > 0) box.bringIntoView()
    }
    KeyboardPage(
        title,
        onBack,
        scroll,
        keys = {
            CodeButtons(puk, texts, onContinue)
            PinKeyboard(puk, texts.keysHidden, capitals = true)
        },
    ) {
        Box(Modifier.padding(horizontal = 20.dp)) { message() }
        Box(Modifier.onPlaced { boxTop = it.positionInParent().y.toInt() }.bringIntoViewRequester(box)) {
            if (puk.isShown) PukBox(puk, texts) else PinBox(puk, texts)
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (puk.isTooLong && !puk.isNotFromMiftah21) {
                Text(texts.tooLong, style = MiftahText.Item, color = MiftahColors.OrangeText)
            }
            below()
        }
    }
}

/** The title and the [keys] stay in place, and the [content] between them scrolls. A phone held sideways scrolls all. */
@Composable
internal fun KeyboardPage(
    title: String,
    onBack: () -> Unit,
    scroll: ScrollState,
    keys: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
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
            Box(Modifier.padding(horizontal = 20.dp)) { TopBar(title, onBack, maxLines = 1) }
            Column(
                modifier = (if (scrollAll) Modifier else Modifier.weight(1f).verticalScroll(scroll))
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
            keys()
        }
    }
}

/**
 * The visible PUK, each character drawn alone. A hyphen after each full group is only drawn here. It is not part of the
 * PUK, so screen readers skip it. A tap puts the cursor at that place.
 */
@Composable
private fun PukBox(puk: PukEntry, texts: CodeTexts) {
    val places = remember { arrayOfNulls<Rect>(puk.maxLength + 1) }
    val box = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun place(index: Int) = Modifier.onGloballyPositioned { places[index] = box[0]?.localBoundingBoxOf(it) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .textBox(isEmpty = puk.length == 0)
                .onGloballyPositioned { box[0] = it }
                .pointerInput(puk) { detectTapGestures { puk.moveTo(cursorAt(it, places, puk.length)) } }
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { isSensitiveData = true },
            contentAlignment = Alignment.Center,
        ) {
            val length = puk.length
            // A group is never split. A PUK from another app has no groups that Miftah21 could know.
            val group = if (puk.maker == PukMaker.MIFTAH21) PukEntry.GROUP else 1
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (length == 0) {
                    Cursor(true)
                    Text(texts.length, style = MiftahText.Body)
                }
                for (start in 0 until length step group) key(start) {
                    val end = minOf(start + group, length)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        for (index in start until end) PukCharacter(puk, index, place(index))
                        val hasHyphen = group > 1 && end - start == group && end < Puk.LENGTH
                        if (hasHyphen) {
                            Text(PukEntry.HYPHEN.toString(), Modifier.clearAndSetSemantics { }, style = MiftahText.Code)
                        }
                        if (end == length) Cursor(puk.cursor == length)
                    }
                }
            }
        }
    }
}

@Composable
private fun PukCharacter(puk: PukEntry, index: Int, modifier: Modifier) {
    val ink = MiftahColors.Ink
    val hasCursor = puk.cursor == index
    val isForeign = puk.isForeign(index)
    val label = stringResource(R.string.puk_cursor)
    Text(
        keyLabel(puk[index]),
        style = MiftahText.Code.copy(
            color = if (isForeign) MiftahColors.OrangeText else MiftahText.Code.color,
            textDecoration = if (isForeign) TextDecoration.Underline else null,
        ),
        modifier = modifier
            // In the gap before the character, so nothing moves.
            .drawBehind { if (hasCursor) drawRect(ink, Offset(-2.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) }
            .semantics {
                isSensitiveData = true
                onClick(label) {
                    puk.moveTo(index + 1)
                    true
                }
            },
    )
}

/** Always takes the same place, also when the cursor is somewhere else. */
@Composable
private fun Cursor(isHere: Boolean) {
    val ink = MiftahColors.Ink
    Text(
        "\u2009",
        Modifier
            .clearAndSetSemantics { }
            .drawBehind { if (isHere) drawRect(ink, size = Size(2.dp.toPx(), size.height)) },
        style = MiftahText.Code,
    )
}

/** Before or after the nearest character, on the nearest line. */
internal fun cursorAt(tap: Offset, places: Array<Rect?>, length: Int): Int {
    fun distance(from: Rect): Float {
        val lines = maxOf(from.top - tap.y, tap.y - from.bottom, 0f)
        return lines * 1000 + abs(tap.x - from.center.x)
    }
    val nearest = (0 until length).filter { places[it] != null }.minByOrNull { distance(places[it]!!) } ?: return length
    return if (tap.x > places[nearest]!!.center.x) nearest + 1 else nearest
}
