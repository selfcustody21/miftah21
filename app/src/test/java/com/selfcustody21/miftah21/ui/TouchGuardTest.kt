// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.ui.TouchGuard.Answer.CANCEL
import com.selfcustody21.miftah21.ui.TouchGuard.Answer.IGNORE
import com.selfcustody21.miftah21.ui.TouchGuard.Answer.USE
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What happens with a touch while something covers a part of the page. The numbers are from Android. */
class TouchGuardTest {
    private val guard = TouchGuard()
    private val down = 0
    private val up = 1
    private val move = 2
    private val secondDown = 5
    private val here = 1
    private val partly = 2

    private fun touch(flags: Int, isNamePage: Boolean = false) =
        listOf(down, move, up).map { guard.check(it, flags, isNamePage) }.distinct().single()

    @Test
    fun everyTouchIsIgnoredWhileThePageIsCovered() {
        assertEquals(USE, touch(0))
        assertFalse(guard.isCovered)
        for (flags in listOf(here, partly, here or partly, partly or 0x40)) {
            assertEquals(IGNORE, touch(flags))
            assertTrue(guard.isCovered)
        }
        // The next touch that nothing covers takes the message away, and is used at once.
        assertEquals(USE, guard.check(down, 0, false))
        assertFalse(guard.isCovered)
        assertEquals(USE, touch(0x40))
    }

    /** The copy and paste bar covers a part of a name page. Only the covered place itself is refused there. */
    @Test
    fun aNamePageRefusesOnlyTheCoveredPlace() {
        assertEquals(USE, touch(partly, isNamePage = true))
        assertFalse(guard.isCovered)
        assertEquals(IGNORE, touch(here, isNamePage = true))
        assertTrue(guard.isCovered)
    }

    @Test
    fun aTouchThatIsCoveredLaterDoesNotCount() {
        assertEquals(USE, guard.check(down, 0, false))
        assertEquals(CANCEL, guard.check(secondDown, partly, false))
        assertEquals(IGNORE, guard.check(up, 0, false))
        assertEquals(USE, touch(0))
        // The name page is left before the finger is lifted: still one touch, with one rule.
        assertEquals(USE, guard.check(down, partly, true))
        assertEquals(USE, guard.check(up, partly, false))
        assertFalse(guard.isCovered)
        assertEquals(IGNORE, touch(partly))
    }

    /** The weaker rule is only for these four steps. A new page has the strict one until somebody adds it here. */
    @Test
    fun onlyTheNamePagesHaveTheWeakerRule() {
        val pages = SampleSteps.all.values.filter { it.isNamePage }.map { it::class }.toSet()
        assertEquals(setOf(AddressStep.NameVault::class, SavedStep.Rename::class, Step.TypeName::class, Step.NameNewCard::class), pages)
        // The question with the keys and the tick, and the warning about a vault that looks like it, are pages of their own.
        for (name in listOf("save_ask", "save_ask_not_confirmed", "save_conflict", "save_conflict_name")) {
            assertFalse(name, SampleSteps.all.getValue(name).isNamePage)
        }
        // They all show the same page, which knows only words, the name and its buttons.
        val app = File("src/main/java/com/selfcustody21/miftah21/ui/MiftahApp.kt").readText()
        for ((step, screen) in listOf(
            "AddressStep.NameVault" to "VaultNameScreen(", "SavedStep.Rename" to "VaultNameScreen(",
            "Step.TypeName" to "NameScreen(", "Step.NameNewCard" to "NameNewCardScreen(",
        )) assertTrue(step, "is $step -> $screen" in app)
        val names = File("src/main/java/com/selfcustody21/miftah21/ui/NameScreens.kt").readText()
        val page = names.substringAfter("internal fun NameFieldScreen(").substringBefore("/** Shows the name that the card itself")
        for (other in listOf("Vault", "ConfirmKeys", "CheckRow", "Differences", "SecondVaults", "PinBox", "LetterKeys", "content:")) {
            assertFalse(other, other in page)
        }
    }

    /** A window of its own would cover the page, also for Android. */
    @Test
    fun messagesAreAPartOfThePage() {
        val code = File("src/main/java").walk().filter { it.extension == "kt" }.associate { it.name to it.readText() }
        for (window in listOf("Toast", "Dialog(", "Popup(", "PopupWindow", "DropdownMenu", "TYPE_APPLICATION")) {
            assertEquals(window, emptyList<String>(), code.filterValues { window in it }.keys.toList())
        }
    }
}
