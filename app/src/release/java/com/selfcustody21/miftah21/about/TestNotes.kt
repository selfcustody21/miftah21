// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.about

import com.selfcustody21.miftah21.card.TapStep

/** The release app measures and keeps nothing. The debug app has another file with this name. */
@Suppress("UNUSED_PARAMETER")
object TestNotes {
    fun startTap() = Unit
    fun add(step: TapStep, milliseconds: Long, isDone: Boolean) = Unit
    fun scanned(read: Int, refused: Int, isPlainOnly: Boolean) = Unit
    fun lines(): List<String> = emptyList()
}
