// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.ui.Tone
import com.selfcustody21.miftah21.ui.ToneKey

/** Looks at every text on the screen, also below the fold, and reports anything cut off or overlapping. */
object LayoutAudit {
    private class Item(val text: String, val area: Rect)

    /** The keyboard must end above the phone's bottom bar, without scrolling. */
    private fun keyboardEnd(view: View, node: SemanticsNode): String? {
        val names = listOf(R.string.key_hidden_info, R.string.key_hidden_ask, R.string.import_word_keys_ask, R.string.key_delete).map(view.context::getString)
        val found = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it in names }
        if (!found) return node.children.firstNotNullOfOrNull { keyboardEnd(view, it) }
        val bar = ViewCompat.getRootWindowInsets(view)!!.getInsets(WindowInsetsCompat.Type.systemBars()).bottom
        val end = (node.positionInRoot.y + node.size.height).toInt()
        val limit = view.height - bar
        return (if (end <= limit) "RESULT" else "OUTSIDE") + ": keyboard ends at $end of $limit"
    }

    private fun scrolling(node: SemanticsNode): List<String> {
        val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f
        val own = if (range > 0) listOf("RESULT: scrolls ${range.toInt()} px") else emptyList()
        return own + node.children.flatMap(::scrolling)
    }

    private fun tonesOf(node: SemanticsNode): Set<Tone> =
        setOfNotNull(node.config.getOrNull(ToneKey)) + node.children.flatMap(::tonesOf)

    /** Only a name can be typed there: no box to tick, no other field, and no button that is not about the name. */
    private fun namePage(view: View, root: SemanticsNode): List<String> {
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val nodes = all(root).map { it.config }
        val fields = nodes.count { SemanticsActions.SetText in it }
        val ticks = nodes.count { SemanticsProperties.ToggleableState in it }
        val presses = nodes.count { SemanticsActions.OnClick in it && SemanticsActions.SetText !in it }
        val allowed = listOf(R.string.action_back, R.string.pin_continue, R.string.saved_name_save, R.string.action_skip)
            .map(view.context::getString)
        val names = all(root).filter { SemanticsActions.OnClick in it.config && SemanticsActions.SetText !in it.config }.count { button ->
            all(button).any { node ->
                val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
                texts.any { it in allowed }
            }
        }
        return if (fields == 1 && ticks == 0 && presses == names) emptyList()
        else listOf("NOT ONLY A NAME: $fields fields, $ticks boxes, ${presses - names} other buttons")
    }

    fun run(view: View, isNamePage: Boolean = false): List<String> {
        val root = (view as RootForTest).semanticsOwner.unmergedRootSemanticsNode
        val items = mutableListOf<Item>()
        val problems = mutableListOf<String>()
        fun visit(node: SemanticsNode) {
            val layouts = mutableListOf<TextLayoutResult>()
            val found = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) == true
            layouts.firstOrNull()?.takeIf { found }?.let { layout ->
                val text = layout.layoutInput.text.text
                val at = node.positionInRoot
                val area = Rect(at.x, at.y, at.x + node.size.width, at.y + node.size.height)
                // An empty text field lies over its own hint.
                if (text.isNotEmpty()) items += Item(text, area)
                // Compares the drawn letters with the space they got. hasVisualOverflow is not used,
                // because it also reports short texts that fit.
                val lines = 0 until layout.lineCount
                val drawnWidth = lines.maxOf { layout.getLineRight(it) } - lines.minOf { layout.getLineLeft(it) }
                val drawnHeight = layout.getLineBottom(layout.lineCount - 1)
                val tooBig = drawnWidth > node.size.width + 1 || drawnHeight > node.size.height + 1
                if (tooBig || layout.multiParagraph.didExceedMaxLines) problems += "CUT OFF: $text"
                if (area.left < 0 || area.right > view.width) problems += "OUTSIDE THE SCREEN: $text"
                for (line in 0 until layout.lineCount - 1) {
                    val end = layout.getLineEnd(line)
                    if (text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) problems += "WORD SPLIT: $text"
                }
            }
            node.children.forEach(::visit)
        }
        visit(root)
        for (i in items.indices) for (j in i + 1 until items.size) {
            // A message lies over the page until the next touch.
            if (view.context.getString(R.string.screen_covered) in listOf(items[i].text, items[j].text)) continue
            val shared = items[i].area.intersect(items[j].area)
            if (shared.width > 1 && shared.height > 1) problems += "OVERLAP: ${items[i].text} / ${items[j].text}"
        }
        val tones = tonesOf(root)
        if (tones.containsAll(listOf(Tone.GREEN, Tone.RED))) problems += "GREEN NEXT TO RED"
        if (isNamePage) problems += namePage(view, root)
        val keyboard = keyboardEnd(view, root)
        if (keyboard?.startsWith("OUTSIDE") == true) problems += keyboard
        return problems + listOfNotNull(keyboard).filter { it !in problems } + scrolling(root) +
            "RESULT: ${items.size} texts, ${problems.size} problems"
    }
}
