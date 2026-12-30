// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.Step

/**
 * The pages where a name is typed, and nothing else. On old phones, Android's own copy and paste bar and the drop at the
 * cursor count as something that covers the page. With the strict rule of [TouchGuard], nobody could save a name then.
 *
 * Never add a page with a secret, an address, a payment, the keys of a vault, or a question about security.
 */
val Step.isNamePage: Boolean
    get() = this is AddressStep.NameVault || this is SavedStep.Rename || this is Step.TypeName || this is Step.NameNewCard

/**
 * Only for Android 8 to 11, where another app can show a window over Miftah21. Android says with each touch if something
 * covers the page, but not what. Then the whole touch is ignored, and [isCovered] says why, until a touch comes that
 * nothing covers. The Back button of the phone is not a touch of the page, so it always works.
 */
class TouchGuard {
    enum class Answer { USE, IGNORE, CANCEL }

    var isCovered by mutableStateOf(false)
        private set
    private var isIgnored = false
    private var refused = STRICT

    /** [CANCEL][Answer.CANCEL]: what the page already got of this touch must not count. */
    fun check(action: Int, flags: Int, isNamePage: Boolean): Answer {
        val isNew = action == MotionEvent.ACTION_DOWN
        if (isNew) {
            isIgnored = false
            // For the whole touch, also when the page changes before it ends.
            refused = if (isNamePage) MotionEvent.FLAG_WINDOW_IS_OBSCURED else STRICT
        }
        if (isIgnored) return Answer.IGNORE
        isIgnored = flags and refused != 0
        isCovered = isIgnored
        return when {
            !isIgnored -> Answer.USE
            isNew -> Answer.IGNORE
            else -> Answer.CANCEL
        }
    }

    companion object {
        /** [MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED]. The name is from Android 10, but Android 8 and 9 send it too. */
        const val PARTLY = 0x2
        const val STRICT = MotionEvent.FLAG_WINDOW_IS_OBSCURED or PARTLY
    }
}
