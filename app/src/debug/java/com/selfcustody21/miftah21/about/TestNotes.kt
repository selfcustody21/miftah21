// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.about

import com.selfcustody21.miftah21.card.TapStep

/**
 * Only in the debug app: how long each step of the last taps took, and how the last animated QR code was read. In memory
 * only. The release app has another file with this name, which keeps nothing.
 */
object TestNotes {
    private const val MOST_TAPS = 4
    private val taps = ArrayDeque<MutableList<String>>()
    private var scan: String? = null

    @Synchronized
    fun startTap() {
        taps += mutableListOf<String>()
        if (taps.size > MOST_TAPS) taps.removeFirst()
    }

    @Synchronized
    fun add(step: TapStep, milliseconds: Long, isDone: Boolean) {
        val name = step.name.lowercase().replace('_', ' ')
        taps.lastOrNull()?.add("$name $milliseconds ms" + if (isDone) "" else " (stopped)")
    }

    /** [refused]: pictures of parts that could not be used. [isPlainOnly]: the mixed parts gave a wrong content. */
    @Synchronized
    fun scanned(read: Int, refused: Int, isPlainOnly: Boolean) {
        scan = "Last animated QR code: $read parts used, $refused refused" + if (isPlainOnly) ", mixed parts were wrong" else ""
    }

    @Synchronized
    fun lines(): List<String> =
        taps.filter { it.isNotEmpty() }.mapIndexed { at, steps -> "Tap ${at + 1}: ${steps.joinToString(", ")}" } + listOfNotNull(scan)

    @Synchronized
    fun clear() {
        taps.clear()
        scan = null
    }
}
