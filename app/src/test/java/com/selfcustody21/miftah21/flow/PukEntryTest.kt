// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.selfcustody21.miftah21.card.Puk
import com.selfcustody21.miftah21.ui.cursorAt
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PukEntryTest {
    private fun entry(text: String, maker: PukMaker = PukMaker.MIFTAH21) = PukEntry().apply {
        use(maker)
        text.forEach(::add)
    }

    private fun PukEntry.text() = String(copy())

    private fun PinEntry.memory(): ByteArray =
        PinEntry::class.java.getDeclaredField("typed").apply { isAccessible = true }.get(this) as ByteArray

    @Test
    fun everyPukOfMiftah21IsAccepted() = repeat(200) {
        val puk = StringBuilder().also { text -> Puk.make(onCharacter = text::append) }.toString()
        val typed = entry(puk)
        assertTrue(puk, typed.isComplete)
        assertFalse(puk, typed.isNotFromMiftah21)
        assertArrayEquals(puk.toByteArray(), typed.copy())
    }

    /** Also when a whole text comes at once. */
    @Test
    fun hyphensAndSpacesAreIgnored() {
        for (text in listOf("ACDE-FGHJ-KMNP", "ACDE FGHJ KMNP", "--A-C D-E---FGHJKMNP--", "acde-fghj-kmnp")) {
            val puk = entry(text)
            assertEquals("ACDEFGHJKMNP", puk.text())
            assertTrue(puk.isComplete)
        }
        assertEquals(0, entry("- - -").length)
    }

    @Test
    fun onlyACompletePukCanBeUsed() {
        for (length in 0..11) assertFalse("$length", entry("ACDEFGHJKMNP".take(length)).isComplete)
    }

    /** It is seen until it is deleted. So nothing is lost without the user knowing. */
    @Test
    fun whatAMiftah21PukNeverHasStops() {
        for (key in ('!'..'~').filter { it != '-' && it.uppercaseChar() !in Puk.CHARACTERS }) {
            val puk = entry("ACDE$key")
            assertTrue("$key", puk.isNotFromMiftah21)
            assertTrue("$key", puk.isForeign(4))
            "FGHJKMN".forEach(puk::add)
            assertEquals(12, puk.length)
            assertFalse("$key", puk.isComplete)
            puk.moveTo(5)
            puk.deleteLast()
            assertFalse("$key", puk.isNotFromMiftah21)
            puk.add('P')
            assertEquals("ACDEPFGHJKMN", puk.text())
            assertTrue(puk.isComplete)
        }
    }

    @Test
    fun oneTooManyStopsToo() {
        val puk = entry("ACDEFGHJKMNPQRT")
        assertEquals(13, puk.length)
        assertTrue(puk.isNotFromMiftah21)
        assertFalse(puk.isComplete)
        puk.deleteLast()
        assertTrue(puk.isComplete)
        assertEquals("ACDEFGHJKMNP", puk.text())
    }

    @Test
    fun anotherAppKeepsEveryCharacterAndTheOldLimits() {
        val all = (' '..'~').toList()
        for (part in all.chunked(16)) {
            val text = part.joinToString("")
            val puk = entry(text, PukMaker.OTHER_APP)
            assertEquals(text, puk.text())
            assertFalse(puk.isNotFromMiftah21)
        }
        for (size in 0..20) {
            val old = PinEntry().apply { repeat(size) { add('x') } }
            val puk = entry("x".repeat(size), PukMaker.OTHER_APP)
            assertEquals(old.isComplete, puk.isComplete)
            assertEquals(old.isTooLong, puk.isTooLong)
            assertArrayEquals(old.copy(), puk.copy())
        }
    }

    @Test
    fun theCursorStaysWhereTheUserCorrects() {
        for (maker in PukMaker.entries) {
            val puk = entry("ACDEFGHJ", maker)
            assertEquals(8, puk.cursor)
            puk.moveTo(4)
            puk.deleteLast()
            assertEquals("ACDFGHJ", puk.text())
            assertEquals(3, puk.cursor)
            puk.add('K')
            puk.add('M')
            assertEquals("ACDKMFGHJ", puk.text())
            assertEquals(5, puk.cursor)
            puk.moveTo(0)
            puk.deleteLast()
            assertEquals("ACDKMFGHJ", puk.text())
            puk.add('9')
            assertEquals("9ACDKMFGHJ", puk.text())
            puk.moveTo(99)
            assertEquals(10, puk.cursor)
        }
        val ignored = entry("ACDEFGHJ")
        ignored.moveTo(2)
        ignored.add('-')
        assertEquals(2, ignored.cursor)
    }

    @Test
    fun hidingPutsTheCursorAtTheEnd() {
        val puk = entry("ACDE")
        assertTrue(puk.isShown)
        puk.moveTo(1)
        puk.toggleShown()
        assertFalse(puk.isShown)
        assertEquals(4, puk.cursor)
    }

    @Test
    fun deletedAndChangedMakerLeaveNothingInMemory() {
        val puk = entry("ACDEFG")
        puk.moveTo(3)
        repeat(2) { puk.deleteLast() }
        assertArrayEquals("AEFG".toByteArray() + ByteArray(13), puk.memory())
        for (maker in listOf(PukMaker.OTHER_APP, PukMaker.MIFTAH21)) {
            puk.add('A')
            puk.use(maker)
            assertEquals(0, puk.length)
            assertEquals(0, puk.cursor)
            assertArrayEquals(ByteArray(17), puk.memory())
        }
    }

    @Test
    fun aTapFindsTheNearestPlace() {
        // Two lines with three characters each, 10 wide and 20 high.
        val places = Array<Rect?>(17) { if (it < 6) Rect(Offset(it % 3 * 10f, it / 3 * 20f), Offset(it % 3 * 10f + 10, it / 3 * 20f + 20)) else null }
        assertEquals(0, cursorAt(Offset(1f, 5f), places, 6))
        assertEquals(1, cursorAt(Offset(9f, 5f), places, 6))
        assertEquals(3, cursorAt(Offset(200f, 5f), places, 6))
        assertEquals(4, cursorAt(Offset(12f, 25f), places, 6))
        assertEquals(6, cursorAt(Offset(200f, 90f), places, 6))
        assertEquals(0, cursorAt(Offset(5f, 5f), places, 0))
    }

    /** The message names every character that a PUK from Miftah21 never has. */
    @Test
    fun theMessageIsTrue() {
        val text = File("src/main/res/values/strings.xml").readText().substringAfter("\"set_up_type_puk_foreign\">").substringBefore("<")
        val never = (('0'..'9') + ('A'..'Z')).filter { it !in Puk.CHARACTERS }
        assertTrue(text, "never ${never.dropLast(1).joinToString(", ")} or ${never.last()}." in text)
    }
}
