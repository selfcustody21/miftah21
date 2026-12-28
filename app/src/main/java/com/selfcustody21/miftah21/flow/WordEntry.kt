// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.bitcoin.EnglishWords

/**
 * The seed words while the user types them. Kept only as numbers in the word list and as the letters of one
 * word, in arrays that [clear] wipes. Android can still keep short-lived copies that no app can wipe.
 */
class WordEntry {
    private val chosen = IntArray(24) { NONE }
    private val letters = CharArray(EnglishWords.LONGEST)
    private var letterCount = 0

    /** Tells the screen to draw again. The arrays cannot do that. */
    private var changes by mutableIntStateOf(0)

    val typedLength: Int
        get() = changes.let { letterCount }

    fun typed(index: Int): Char = changes.let { letters[index] }

    /** The word at this place, or null when it is not chosen yet. */
    operator fun get(place: Int): String? = changes.let { chosen[place].takeIf { it != NONE }?.let(EnglishWords.all::get) }

    /** Words that start with the typed letters. When a whole word is typed, that word is the first. */
    val suggestions: List<String>
        get() = if (typedLength == 0) emptyList() else EnglishWords.all.asSequence().filter(::fits).take(4).toList()

    private fun fits(word: String) = word.length >= letterCount && (0 until letterCount).all { word[it] == letters[it] }

    /** Starts typing the word at this [place], with the letters of the word that is already there. */
    fun edit(place: Int) {
        clearLetters()
        this[place]?.forEach(::add)
        changes++
    }

    fun add(letter: Char) {
        if (letterCount == letters.size || letter !in 'a'..'z') return
        letters[letterCount++] = letter
        changes++
    }

    fun deleteLetter() {
        if (letterCount == 0) return
        letters[--letterCount] = ' '
        changes++
    }

    /** Only a word from the list can be chosen, and only by the user. */
    fun choose(place: Int, word: String): Boolean {
        val number = EnglishWords.all.binarySearch(word)
        if (number < 0) return false
        chosen[place] = number
        clearLetters()
        return true
    }

    /** Takes all words from a scanned QR code. */
    fun load(numbers: IntArray) {
        clear()
        numbers.copyInto(chosen)
        changes++
    }

    /** The numbers of the first [count] words. Whoever takes it must wipe it. */
    fun copy(count: Int): IntArray = chosen.copyOf(count)

    private fun clearLetters() {
        letters.fill(' ')
        letterCount = 0
        changes++
    }

    fun clear() {
        chosen.fill(NONE)
        clearLetters()
    }

    private companion object {
        const val NONE = -1
    }
}
