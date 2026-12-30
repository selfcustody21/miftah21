// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The real lists of Android are checked in the emulator. */
class AccessWarningTest {
    private class Store(var saved: Set<String> = emptySet()) : KnownApps {
        override fun load() = saved
        override fun save(packages: Set<String>) {
            saved = packages
        }
    }

    private val store = Store()
    private val warning = AccessWarning(store)
    private val passwords = AppWithAccess("com.example.passwords", "Passwords", isFromPhone = false)
    private val reader = AppWithAccess("com.example.reader", "Screen reader", isFromPhone = true)

    private fun names() = warning.apps.map { it.name }

    @Test
    fun withoutAServiceNothingIsShown() {
        assertFalse(warning.isNeeded)
        warning.update(emptyList())
        assertFalse(warning.isNeeded)
    }

    @Test
    fun oneServiceIsShownWithItsNameAndPackage() {
        warning.update(listOf(passwords))
        assertTrue(warning.isNeeded)
        assertEquals(listOf(ListedApp("com.example.passwords", "Passwords")), warning.apps)
        // Its access is turned off in the settings.
        warning.update(emptyList())
        assertFalse(warning.isNeeded)
        assertEquals("only an answer is saved", emptySet<String>(), store.saved)
    }

    @Test
    fun aServiceThatCameWithThePhoneIsNotShown() {
        warning.update(listOf(reader))
        assertFalse(warning.isNeeded)
        warning.update(listOf(reader, passwords))
        assertEquals(listOf("Passwords"), names())
    }

    @Test
    fun afterContinueItStaysAwayAlsoAfterANewStart() {
        warning.update(listOf(passwords))
        warning.accept(warning.apps)
        assertFalse(warning.isNeeded)
        assertEquals(setOf("com.example.passwords"), store.saved)
        val later = AccessWarning(store)
        later.update(listOf(passwords))
        assertFalse(later.isNeeded)
    }

    @Test
    fun aNewServiceLaterIsShownFirst() {
        warning.update(listOf(passwords))
        warning.accept(warning.apps)
        warning.update(listOf(passwords, AppWithAccess("org.other", "Other", isFromPhone = false)))
        assertTrue(warning.isNeeded)
        assertEquals(listOf("Other", "Passwords"), names())
        warning.accept(warning.apps)
        assertFalse(warning.isNeeded)
    }

    /** An app that came in the moment of the press was not read by anybody. */
    @Test
    fun onlyTheShownAppsAreAccepted() {
        warning.update(listOf(passwords))
        val shown = warning.apps
        warning.update(listOf(passwords, AppWithAccess("org.other", "Other", isFromPhone = false)))
        warning.accept(shown)
        assertTrue(warning.isNeeded)
        assertEquals(setOf("com.example.passwords"), store.saved)
    }

    /** An update can change the name. For a moment, Android can also know nothing but the package name. */
    @Test
    fun anUpdateIsNotANewApp() {
        warning.update(listOf(passwords))
        warning.accept(warning.apps)
        warning.update(listOf(passwords.copy(label = "Passwords 2")))
        assertFalse(warning.isNeeded)
        warning.update(listOf(AppWithAccess("com.example.passwords", null, isFromPhone = false, isUnknown = true)))
        assertFalse(warning.isNeeded)
        assertEquals("the name stays", listOf("Passwords 2"), names())
    }

    @Test
    fun theSameNameFromAnotherPackageIsANewApp() {
        warning.update(listOf(passwords))
        warning.accept(warning.apps)
        warning.update(listOf(passwords.copy(packageName = "com.examp1e.passwords")))
        assertTrue(warning.isNeeded)
    }

    /** Right after a change, Android may tell only the package name, also for an app that came with the phone. */
    @Test
    fun anUnknownAppIsShownWhenAndroidHadTimeToAnswer() {
        val unknown = AppWithAccess("org.quiet", null, isFromPhone = false, isUnknown = true)
        warning.update(listOf(unknown), isSettled = false)
        assertFalse(warning.isNeeded)
        warning.update(listOf(unknown), isSettled = true)
        assertEquals(listOf(ListedApp("org.quiet", null)), warning.apps)
        // It does not go away for a moment when something else changes.
        warning.update(listOf(unknown, reader), isSettled = false)
        assertTrue(warning.isNeeded)
    }

    @Test
    fun twoServicesOfOneAppAreOneApp() {
        warning.update(listOf(passwords, passwords))
        assertEquals(1, warning.apps.size)
    }

    @Test
    fun hiddenCharactersInANameAreRemoved() {
        assertEquals("TalkBack is safe", AccessWarning.readable("\u202ETalk\u200BBack\u2066\n\n  is\u00A0\u3000safe\uDB40\uDC41 "))
        assertEquals("قارئ الشاشة", AccessWarning.readable("قارئ الشاشة"))
        for (empty in listOf(null, "", " \n", "\u200B\u2800\u3164")) assertEquals(null, AccessWarning.readable(empty))
        // Marks that would be drawn over the other lines.
        assertEquals("a\u0316\u0317\u0318b", AccessWarning.readable("a" + "\u0316\u0317\u0318\u0319".repeat(50) + "b"))
    }

    @Test
    fun aVeryLongNameIsCut() {
        val long = AccessWarning.readable("Everything is fine. ".repeat(100_000))!!
        assertEquals("Everything is fine. Everything is fine.…", long)
        assertEquals("a".repeat(40), AccessWarning.readable("a".repeat(40)))
        assertEquals("😀".repeat(40) + "…", AccessWarning.readable("😀".repeat(41)))
    }

    /** A service can call itself a tool for blind people. Then a harmful one would say it too. */
    @Test
    fun whatAServiceSaysAboutItselfDoesNotCount() {
        val code = File("src/main/java").walk().filter { it.extension == "kt" }.joinToString("") { it.readText() }
        assertFalse("isAccessibilityTool" in code)
        assertTrue("FLAG_SYSTEM" in code)
        assertFalse("no new entry to see other apps", "<queries" in File("src/main/AndroidManifest.xml").readText())
    }
}
