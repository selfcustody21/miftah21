// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

/** What happens during a tap. These names are all that anyone outside learns: never a key, an address or a number. */
enum class TapStep { CONNECT, STATUS, SECURE_CONNECTION, PIN, KEY, CERTIFICATE, SIGNATURE, OTHER }

/** Hears about every step of a tap, for the text on the screen. It cannot change anything. */
interface TapWatch {
    fun onStart(step: TapStep) = Unit

    /** [isDone]: false when the card was lost, or gave no clear answer. */
    fun onEnd(step: TapStep, milliseconds: Long, isDone: Boolean) = Unit

    object None : TapWatch
}
