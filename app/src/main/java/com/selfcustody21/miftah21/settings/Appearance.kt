// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build

enum class Appearance {
    FOLLOW_PHONE, LIGHT, DARK;

    fun isDark(phoneIsDark: Boolean): Boolean = when (this) {
        FOLLOW_PHONE -> phoneIsDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        /** An unknown or missing value means the default. */
        fun fromSaved(name: String?): Appearance = entries.find { it.name == name } ?: FOLLOW_PHONE
    }
}

val Configuration.isNight: Boolean
    get() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** Light, dark, or like the phone. Besides this, only vaults that the user wants to keep are saved. */
class AppearanceSetting(private val context: Context) {
    private val saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Also tells the phone, because the phone can remember an old choice after the app data is cleared. */
    fun load(): Appearance = Appearance.fromSaved(saved.getString(KEY, null)).also(::tellPhone)

    fun save(choice: Appearance) {
        saved.edit().putString(KEY, choice.name).apply()
        tellPhone(choice)
    }

    /** From Android 12 the phone draws the start window, so it must know the choice. No white flash then. */
    private fun tellPhone(choice: Appearance) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        context.getSystemService(UiModeManager::class.java).setApplicationNightMode(
            when (choice) {
                // For one app, "auto" means: no own choice, so use the phone's mode.
                Appearance.FOLLOW_PHONE -> UiModeManager.MODE_NIGHT_AUTO
                Appearance.LIGHT -> UiModeManager.MODE_NIGHT_NO
                Appearance.DARK -> UiModeManager.MODE_NIGHT_YES
            },
        )
    }

    private companion object {
        const val KEY = "appearance"
    }
}
