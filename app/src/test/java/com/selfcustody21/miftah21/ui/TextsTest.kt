// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Rules for the words on the screens. */
class TextsTest {
    private val texts = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        .findAll(File("src/main/res/values/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }

    /** How many taps a factory reset needs depends on the card, so no text has a fixed number. */
    @Test
    fun noFixedNumberOfTaps() =
        assertEquals(emptyList<String>(), names(Regex("\\b(five|5)[ -](more )?(taps?|times)\\b", RegexOption.IGNORE_CASE)))

    /** People think of the private key when they read "key". These other texts are warnings, or the key next to them is named. */
    @Test
    fun aKeyIsCalledPublicOrPrivate() {
        val others = setOf(
            "address_fake_card", "different_key", "different_only_now", "different_only_saved", "different_order", "export_warning",
            "payment_other_key", "payment_other_keys", "sign_other_key", "vault_key_count", "vault_repeated_key",
        )
        val bare = names(Regex("(?<!public |private )\\bkeys?\\b", RegexOption.IGNORE_CASE)) - others
        assertEquals(listOf("sign_read_key_info", "vault_whole_info"), bare)
    }

    /** "No change" alone would promise too much: a wallet app can forget to mark it, and then it looks like a normal receiver. */
    @Test
    fun missingChangeIsOnlyNotFound() {
        assertEquals("No change found in this payment", texts["change_none"])
        assertEquals(emptyList<String>(), names(Regex("no change in", RegexOption.IGNORE_CASE)))
    }

    /** Other apps are called "Miftah", so the short name is on no screen. */
    @Test
    fun theAppIsCalledMiftah21() {
        assertEquals("Miftah21", texts["app_name"])
        assertEquals("Miftah21 by SelfCustody21", texts["app_title_full"])
        assertEquals("github.com/" + "selfcustody21/miftah21", texts["source_address"])
        assertEquals(emptyList<String>(), names(Regex("miftah(?!21)", RegexOption.IGNORE_CASE)))
    }

    private fun names(pattern: Regex) = texts.filter { pattern.containsMatchIn(it.value) }.keys.sorted()
}
