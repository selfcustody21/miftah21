// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import android.content.Context

/** Remembers only the package names of the apps that the user knows, so the warning about them is not shown again. */
interface KnownApps {
    fun load(): Set<String>
    fun save(packages: Set<String>)
}

class SavedKnownApps(context: Context) : KnownApps {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    override fun load(): Set<String> = saved.getStringSet(KEY, null).orEmpty().toSet()

    override fun save(packages: Set<String>) = saved.edit().putStringSet(KEY, packages).apply()

    private companion object {
        const val KEY = "known_accessibility_apps"
    }
}
