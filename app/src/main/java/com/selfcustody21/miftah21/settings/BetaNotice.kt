// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import android.content.Context

/** Remembers only that the user has read the beta notice, so it is shown one time. */
class BetaNotice(context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val isRead: Boolean get() = saved.getBoolean(KEY, false)

    fun markRead() = saved.edit().putBoolean(KEY, true).apply()

    private companion object {
        const val KEY = "beta_notice_read"
    }
}

/** True for "0.1.0-beta.1". Not for a finished version or a release candidate. */
val String.isBetaVersion: Boolean get() = "-beta" in this
