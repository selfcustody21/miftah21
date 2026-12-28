// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.about

import com.selfcustody21.miftah21.card.AppletVersion

/**
 * All that "Copy report info" puts on the clipboard: four facts that say nothing about the user's bitcoin.
 * Never add anything about a card but its [applet] version, and nothing that names the user or this one phone.
 */
data class ReportInfo(
    val app: String,
    val android: String,
    val phone: String,
    val applet: AppletVersion?,
    /** Only in the debug app: see [TestNotes]. */
    val notes: List<String> = emptyList(),
) {
    val text: String
        get() = listOfNotNull(
            "Miftah21: $app",
            "Android: $android",
            "Phone: $phone",
            applet?.let { "Card version: $it" },
        ).plus(notes).joinToString("\n")
}

/** "Google Pixel 8". Some makers already put their own name in the model. */
fun phoneName(maker: String, model: String): String =
    if (model.startsWith(maker, ignoreCase = true)) model else "${maker.replaceFirstChar(Char::uppercase)} $model"
