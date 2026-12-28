// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.content.ClipboardManager
import android.content.Context

/**
 * The only place where Miftah21 reads the clipboard: when the user presses "Paste address". Other apps can read the
 * clipboard too, so nothing secret is ever taken from it.
 */
internal fun copiedAddress(context: Context): String? = context.getSystemService(ClipboardManager::class.java)
    .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
