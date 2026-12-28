// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.card.PinRules

/**
 * A PIN, PUK or passphrase while the user types it. It lives only in this small array, never in a String, and is
 * wiped by [clear]. Android can still keep short-lived copies that no app can wipe.
 */
open class PinEntry(
    private val minLength: Int = PinRules.MIN_LENGTH,
    val maxLength: Int = PinRules.MAX_LENGTH,
) {
    // One more than allowed: an extra key press must be seen, not silently dropped.
    private val typed = ByteArray(maxLength + 1)
    private var count = 0

    /** Keys go in here. Only a PUK can move it. For everything else it is always at the end. */
    private var place = 0

    /** Tells the screen to draw again. The array itself cannot do that. */
    private var changes by mutableIntStateOf(0)

    /** Hidden by default. */
    var isShown by mutableStateOf(false)
        protected set

    val cursor: Int
        get() = changes.let { place }

    val length: Int
        get() = changes.let { count }

    open val isTooLong: Boolean
        get() = length > maxLength

    open val isComplete: Boolean
        get() = length in minLength..maxLength

    operator fun get(index: Int): Char = changes.let { typed[index].toInt().toChar() }

    open fun add(key: Char) {
        if (count == typed.size || key.code !in 0x20..0x7E) return
        typed.copyInto(typed, place + 1, place, count)
        typed[place++] = key.code.toByte()
        count++
        changes++
    }

    /** Deletes the character before the cursor. */
    fun deleteLast() {
        if (place == 0) return
        typed.copyInto(typed, place - 1, place, count)
        place--
        typed[--count] = 0
        changes++
    }

    protected fun moveCursor(to: Int) {
        place = to.coerceIn(0, count)
        changes++
    }

    open fun toggleShown() {
        isShown = !isShown
    }

    fun hide() {
        isShown = false
    }

    /** Deletes everything, but leaves "Show PIN" as it is. */
    fun clearTyped() {
        typed.fill(0)
        count = 0
        place = 0
        changes++
    }

    open fun clear() {
        clearTyped()
        hide()
    }

    fun copyFrom(other: PinEntry) {
        clear()
        other.typed.copyInto(typed)
        count = other.count
        place = count
        changes++
    }

    fun isSameAs(other: PinEntry) = count == other.count && typed.contentEquals(other.typed)

    /** A copy for one tap. Whoever takes it must wipe it. */
    fun copy(): ByteArray = typed.copyOf(count)
}
