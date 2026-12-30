// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.PathProblem
import com.selfcustody21.miftah21.bitcoin.PathResult

enum class ExportField { ACCOUNT, PATH }

/** The account number or custom path while it is typed. Neither is a secret. */
class ExportEntry {
    private var kind = ExportField.ACCOUNT

    var text by mutableStateOf("")
        private set

    fun start(field: ExportField, choice: ExportChoice) {
        kind = field
        text = when (field) {
            // Empty for 0, so that typing 5 gives 5 and not 05.
            ExportField.ACCOUNT -> choice.account.takeIf { it > 0 }?.toString().orEmpty()
            ExportField.PATH -> choice.path.toString()
        }
    }

    fun add(key: Char) {
        val allowed = when (kind) {
            ExportField.ACCOUNT -> key in '0'..'9' && text.length < 10 && text != "0"
            ExportField.PATH -> (key in '0'..'9' || key == '\'' || key == '/') && text.length < MAX_PATH_LENGTH
        }
        if (allowed) text += key
    }

    /** The "m/" at the start of a path always stays. */
    fun deleteLast() {
        if (text.length > start.length) text = text.dropLast(1)
    }

    fun deleteAll() {
        text = start
    }

    private val start: String
        get() = if (kind == ExportField.PATH) "m/" else ""

    /** Null when what is typed can be used. */
    val problem: PathProblem?
        get() = when (kind) {
            ExportField.ACCOUNT -> if (account == null) PathProblem.NUMBER_TOO_BIG else null
            ExportField.PATH -> when (val result = KeyPath.parse(text)) {
                is PathResult.Valid -> PathProblem.TOO_LONG.takeIf { !result.path.fitsCard }
                is PathResult.Invalid -> result.problem
            }
        }

    private val account: Int?
        get() = if (text.isEmpty()) 0 else text.toIntOrNull()

    /** The new choice, or null while there is a problem. */
    fun result(choice: ExportChoice): ExportChoice? = when (kind) {
        ExportField.ACCOUNT -> account?.let { choice.copy(account = it, customPath = null) }
        ExportField.PATH -> (KeyPath.parse(text) as? PathResult.Valid)?.takeIf { it.path.fitsCard }?.let { choice.copy(customPath = it.path) }
    }

    private companion object {
        /** "m" and 8 steps of "/2147483647'". */
        const val MAX_PATH_LENGTH = 1 + KeyPath.MAX_ACCOUNT_STEPS * 12
    }
}
