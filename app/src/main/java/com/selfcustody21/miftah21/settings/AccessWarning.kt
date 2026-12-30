// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.bitcoin.NameRules

/** An app with accessibility access, as Android tells it. [isUnknown]: Android gave only the package name. */
data class AppWithAccess(val packageName: String, val label: String?, val isFromPhone: Boolean, val isUnknown: Boolean = false)

/** An app for the page of the warning. [name] is null when nothing readable is left of it. */
data class ListedApp(val packageName: String, val name: String?)

/**
 * Must the user be warned about apps with accessibility access? They can read the page, press buttons and cover it. It is
 * only a warning: such an app could also press the button of the warning itself. What a service says about itself, for
 * example that it is a tool for blind people, does not count. Only Android knows which apps came with the phone.
 */
class AccessWarning(private val store: KnownApps) {
    private var known by mutableStateOf(store.load())

    /** New apps first. */
    var apps by mutableStateOf(emptyList<ListedApp>())
        private set

    val isNeeded get() = apps.any { it.packageName !in known }

    /**
     * [isSettled]: false right after a change. For a moment, Android can tell only the package name then, so an app that came
     * with the phone would look like another one.
     */
    fun update(found: List<AppWithAccess>, isSettled: Boolean = true) {
        val before = apps.associate { it.packageName to it.name }
        apps = found.asSequence()
            .filter { !it.isFromPhone && (!it.isUnknown || isSettled || it.packageName in before) }
            .distinctBy { it.packageName }
            .map { ListedApp(it.packageName, if (it.isUnknown) before[it.packageName] else readable(it.label)) }
            .sortedWith(compareBy({ it.packageName in known }, { it.packageName }))
            .toList()
    }

    /** "I know these apps". Only for the apps that were really on the page. */
    fun accept(shown: List<ListedApp>) {
        known = known + shown.map { it.packageName }
        store.save(known)
    }

    companion object {
        private const val MAX_NAME = 40
        private val SPACES = Regex("[\\s\\p{Z}]+")

        /** More marks than any language puts on one letter. They would be drawn over the lines above and below. */
        private val PILED_MARKS = Regex("(\\p{M}{3})\\p{M}+")

        /** The name comes from the other app, so it can be anything. */
        fun readable(label: String?): String? {
            val name = NameRules.clean(label.orEmpty().take(1_000)).replace(SPACES, " ").replace(PILED_MARKS, "$1").trim()
            if (name.codePointCount(0, name.length) <= MAX_NAME) return name.ifEmpty { null }
            return name.substring(0, name.offsetByCodePoints(0, MAX_NAME)).trim() + "…"
        }
    }
}
