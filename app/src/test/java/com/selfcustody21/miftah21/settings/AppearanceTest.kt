// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {
    @Test
    fun followsThePhoneUntilTheUserChooses() {
        for (saved in listOf(null, "", "BLUE")) assertEquals(Appearance.FOLLOW_PHONE, Appearance.fromSaved(saved))
        for (choice in Appearance.entries) assertEquals(choice, Appearance.fromSaved(choice.name))
    }

    @Test
    fun ownChoiceWinsOverThePhone() {
        for (phoneIsDark in listOf(true, false)) {
            assertEquals(phoneIsDark, Appearance.FOLLOW_PHONE.isDark(phoneIsDark))
            assertFalse(Appearance.LIGHT.isDark(phoneIsDark))
            assertTrue(Appearance.DARK.isDark(phoneIsDark))
        }
    }

    /** Looks through the whole app: only the appearance, that the beta notice was read, which accessibility apps the user knows, and the encrypted file with vaults that the user saves. */
    @Test
    fun nothingElseIsSaved() {
        val waysToSave = Regex(
            "getSharedPreferences|getPreferences|putString|putInt|putBoolean|putStringSet|openFileOutput|FileOutputStream|" +
                "FileWriter|writeText|writeBytes|SQLite|Room|DataStore|[fF]ilesDir|Files\\.(?!move)\\w+|Files\\.move|FileProvider|RandomAccessFile|cacheDir|rememberSaveable|onSaveInstanceState",
        )
        val found = File("src/main/java").walk().filter { it.isFile }
            .flatMap { file -> waysToSave.findAll(file.readText()).map { file.name to it.value } }.toList()
        val expected = setOf(
            "Appearance.kt" to "getSharedPreferences", "Appearance.kt" to "putString",
            "BetaNotice.kt" to "getSharedPreferences", "BetaNotice.kt" to "putBoolean",
            "KnownApps.kt" to "getSharedPreferences", "KnownApps.kt" to "putString",
            "MainActivity.kt" to "FilesDir",
            "VaultFile.kt" to "FileOutputStream", "VaultFile.kt" to "Files.move",
        )
        assertEquals(expected, found.toSet())
    }
}
