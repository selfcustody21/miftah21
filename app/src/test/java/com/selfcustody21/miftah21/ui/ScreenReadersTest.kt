// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.preview.SampleSteps
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages themselves are read by SecretsOnEmulator, like an app with accessibility access does it. */
class ScreenReadersTest {
    @Test
    fun hiddenUntilTheUserAllowsItAndOnlyUntilTheAppIsLeft() {
        val old = ScreenReaders(isAndroidSafe = false)
        assertFalse(old.mayRead)
        assertFalse("no button without an accessibility app", old.isOffered)
        old.answer(true)
        assertFalse("an answer without the question", old.mayRead)
        old.isAnyOn = true
        assertTrue(old.isOffered)
        old.ask()
        old.answer(false)
        assertFalse(old.mayRead)
        assertTrue("the user can change it", old.isOffered)
        old.ask()
        assertTrue(old.isAsking)
        old.answer(true)
        assertTrue(old.mayRead)
        assertFalse(old.isOffered)
        assertFalse(old.isAsking)
        old.forget()
        assertFalse(old.mayRead)
        old.ask()
        old.forget()
        assertFalse(old.isAsking)
    }

    /** From Android 14, Android gives secrets only to real screen readers. Then nothing is asked. */
    @Test
    fun newerPhonesAreAsBefore() {
        val new = ScreenReaders(isAndroidSafe = true)
        new.isAnyOn = true
        assertTrue(new.mayRead)
        assertFalse(new.isOffered)
        new.ask()
        assertFalse(new.isAsking)
    }

    @Test
    fun theButtonIsOnEveryPageWithASecret() {
        val expected = setOf(
            Step.EnterPin::class, Step.ChoosePin::class, Step.RepeatPin::class, Step.TypeOldPin::class, Step.TypeNewPin::class,
            Step.RepeatNewPin::class, Step.ShowPuk::class, Step.RepeatPuk::class, Step.TypePuk::class, Step.TypeWord::class,
            Step.CheckWords::class, Step.TypePassphrase::class,
        )
        assertEquals(expected, SampleSteps.all.values.filter { it.hasSecret }.map { it::class }.toSet())
    }

    /** Only marking a secret for Android does nothing on an old phone. So pages use [secret], which also hides it. */
    @Test
    fun noPageOnlyMarksASecret() {
        val marked = File("src/main/java").walk().filter { it.extension == "kt" }
            .associate { it.name to Regex("isSensitiveData = true").findAll(it.readText()).count() }.filterValues { it > 0 }
        // The keys, the PIN box and the PUK letters are inside of something that is hidden. An xpub is no secret.
        assertEquals(mapOf("ScreenReaders.kt" to 1, "PinScreen.kt" to 3, "PukScreen.kt" to 1, "ExportScreens.kt" to 1), marked)
    }
}
