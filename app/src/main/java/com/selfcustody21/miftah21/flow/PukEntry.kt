// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.card.Puk

enum class PukMaker { MIFTAH21, OTHER_APP }

/**
 * A PUK while the user types it. It is shown from the start, because it is copied from paper and a mistake uses a try.
 *
 * [PukMaker.MIFTAH21]: only the form of [Puk]. The hyphens on the screen are not in here, so they are never sent.
 * [PukMaker.OTHER_APP]: every character stays exactly as typed.
 */
class PukEntry : PinEntry() {
    var maker by mutableStateOf(PukMaker.MIFTAH21)
        private set

    private val isFromMiftah21 get() = maker == PukMaker.MIFTAH21

    init {
        isShown = true
    }

    /** Something that a PUK from Miftah21 never has. It stays visible until the user deletes it. */
    val isNotFromMiftah21: Boolean
        get() = isFromMiftah21 && (length > Puk.LENGTH || (0 until length).any(::isForeign))

    override val isTooLong: Boolean
        get() = if (isFromMiftah21) length > Puk.LENGTH else super.isTooLong

    override val isComplete: Boolean
        get() = if (isFromMiftah21) length == Puk.LENGTH && !isNotFromMiftah21 else super.isComplete

    fun isForeign(index: Int) = isFromMiftah21 && this[index] !in Puk.CHARACTERS

    override fun add(key: Char) = when {
        !isFromMiftah21 -> super.add(key)
        key == HYPHEN || key == PinKeys.SPACE || length > Puk.LENGTH -> Unit
        else -> super.add(key.uppercaseChar())
    }

    fun moveTo(index: Int) = moveCursor(index)

    /** Hidden characters look all the same, so then the cursor is at the end. */
    override fun toggleShown() {
        super.toggleShown()
        moveCursor(length)
    }

    override fun clear() {
        super.clear()
        isShown = true
    }

    /** Wipes what was typed. */
    fun use(maker: PukMaker) {
        clear()
        this.maker = maker
    }

    companion object {
        const val HYPHEN = '-'

        /** As the PUK is shown during set up. */
        const val GROUP = 4
    }
}
