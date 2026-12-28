// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.EnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordEntryTest {
    private val words = WordEntry()

    /** Also words that are the start of others, such as "act" and "action". */
    @Test
    fun everyWordCanBeReached() {
        for (word in EnglishWords.all) {
            words.edit(0)
            words.clear()
            word.forEach(words::add)
            assertEquals(word, words.suggestions.first())
            // The first four letters are enough for every word in this list.
            words.clear()
            word.take(4).forEach(words::add)
            assertTrue(word, word in words.suggestions)
        }
    }

    @Test
    fun onlyWordsFromTheList() {
        "zzz".forEach(words::add)
        assertEquals(emptyList<String>(), words.suggestions)
        for (wrong in listOf("", "zzz", "Abandon", "aband")) assertFalse(words.choose(0, wrong))
        assertNull(words[0])
        words.clear()
        "A1 é".forEach(words::add)
        assertEquals(0, words.typedLength)
    }

    @Test
    fun editAndClear() {
        words.choose(0, "zoo")
        words.edit(0)
        assertEquals("zoo", words.suggestions.single())
        repeat(5) { words.deleteLetter() }
        assertEquals(0, words.typedLength)
        assertEquals("zoo", words[0])
        words.clear()
        assertTrue(words.copy(24).all { it == -1 })
    }
}
