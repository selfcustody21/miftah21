// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinEntryTest {
    private fun entry(text: String) = PinEntry().apply { text.forEach(::add) }

    private fun PinEntry.memory(): ByteArray =
        PinEntry::class.java.getDeclaredField("typed").apply { isAccessible = true }.get(this) as ByteArray

    @Test
    fun keyboardHasEveryPrintableCharacterOnce() {
        val letters = PinKeys.Letters.joinToString("")
        val capitals = PinKeys.Capitals.joinToString("").filterNot { it.isDigit() }
        val keys = letters + capitals + PinKeys.Symbols.joinToString("") + PinKeys.SPACE
        assertEquals((' '..'~').toList(), keys.toList().sorted())
    }

    @Test
    fun hiddenUntilTheUserAsks() {
        val pin = entry("1234")
        assertFalse(pin.isShown)
        pin.toggleShown()
        assertTrue(pin.isShown)
        pin.clear()
        assertFalse(pin.isShown)
    }

    @Test
    fun completeFrom4To16Characters() {
        for (size in 0..20) assertEquals("$size", size in 4..16, entry("x".repeat(size)).isComplete)
    }

    @Test
    fun oneKeyTooManyIsSeenAndCanBeDeleted() {
        val pin = entry("0123456789abcdefX")
        assertTrue(pin.isTooLong)
        pin.deleteLast()
        assertTrue(pin.isComplete)
        assertArrayEquals("0123456789abcdef".toByteArray(), pin.copy())
    }

    @Test
    fun deletedAndClearedCharactersLeaveTheMemory() {
        val pin = entry("abcd")
        pin.deleteLast()
        assertArrayEquals("abc".toByteArray() + ByteArray(14), pin.memory())
        pin.clear()
        assertArrayEquals(ByteArray(17), pin.memory())
        assertEquals(0, pin.length)
        pin.deleteLast()
        assertEquals(0, pin.length)
    }

    @Test
    fun otherCharactersAreIgnored() = assertEquals(0, entry("é\n٣\u007F").length)

    @Test
    fun neverPrinted() = assertFalse("1234" in entry("1234").toString())
}
