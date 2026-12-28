// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui.theme

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb

/** Colors the window behind the app, and picks dark or light icons for the phone's own bars. */
fun ComponentActivity.colorWindow(isDark: Boolean) {
    val bars = if (isDark) {
        SystemBarStyle.dark(Color.TRANSPARENT)
    } else {
        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    }
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    val page = if (isDark) DarkPalette.Page else LightPalette.Page
    window.setBackgroundDrawable(ColorDrawable(page.toArgb()))
}
