// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.bitcoin.NameRules

enum class NameProblem { SECRET, TOO_LONG }

/** A name while it is typed with the phone's own keyboard. It is not a secret. [sizeOf]: what counts for [max]. */
class NameEntry(val max: Int, private val mayBeEmpty: Boolean, private val sizeOf: (String) -> Int) {
    var text by mutableStateOf("")
        private set

    /** What will be used. */
    val name: String get() = NameRules.clean(text)
    val size: Int get() = sizeOf(name)

    /** Null when what is typed can be used, or is still empty. */
    val problem: NameProblem?
        get() = when {
            NameRules.looksSecret(text) -> NameProblem.SECRET
            size > max -> NameProblem.TOO_LONG
            else -> null
        }

    val isComplete: Boolean get() = problem == null && (mayBeEmpty || name.isNotEmpty())

    fun type(value: String) {
        text = NameRules.visible(value.take(MAX_TYPED))
    }

    fun clear() {
        text = ""
    }

    private companion object {
        /** Somebody can paste a whole book. */
        const val MAX_TYPED = 1_000
    }
}
