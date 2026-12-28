// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

/** Finds out if a QR code is there for some seconds, but cannot be read. No Android code here, so tests can run it. */
class Clarity {
    private var since: Long? = null
    private var unclear = 0
    private var isUnclear = false

    /** What one picture showed at the time [now], in milliseconds. The answer is null when nothing changed. */
    fun after(found: QrFound?, now: Long): Boolean? {
        val start = since ?: now.also { since = it }
        when (found) {
            // A picture without a code says nothing: the hand moved, or the focus was not ready.
            null -> return null
            QrFound.Unclear -> unclear++
            else -> {
                since = now
                unclear = 0
                return if (isUnclear) false.also { isUnclear = false } else null
            }
        }
        if (isUnclear || unclear < PICTURES || now - start < WAIT_MS) return null
        isUnclear = true
        return true
    }

    companion object {
        const val WAIT_MS = 4_000L
        const val PICTURES = 5
    }
}
