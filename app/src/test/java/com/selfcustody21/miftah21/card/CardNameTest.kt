// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Card name, from the card commands to the final answer. */
class CardNameTest {
    private val reader = testReader()
    private val versions = listOf(AppletVersion(0, 12, 0, 3), V12, V12_5, V15, V16)

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity
    private fun FakeCard.setName(identity: CardIdentity, name: String, pin: String = "1234") =
        reader.setName(newTap(), identity, pin.toByteArray(), name)

    @Test
    fun everyVersion() {
        for (version in versions) for (name in listOf("A", "My card #1", "~".repeat(64), "caf\u00e9", "\u062e".repeat(32), "")) {
            val card = FakeCard(version)
            assertEquals("$version", PinResult.Named(name.ifEmpty { null }, 5), card.setName(card.identity(), name))
            assertEquals(name, String(card.label))
            assertEquals(listOf(name), card.labelsSent)
            assertEquals(1, card.pinsSent.size)
        }
    }

    @Test
    fun badNamesAreNotSent() {
        val card = FakeCard(V16)
        val identity = card.identity()
        for (name in listOf("x".repeat(65), "\u062e".repeat(33), "a\nb", "a\u202eb", "legal winner thank year wave sausage")) {
            assertEquals(PinResult.Failed(CardError.BAD_REPLY), card.setName(identity, name))
        }
        assertEquals(0, card.pinsSent.size + card.labelsSent.size)
    }

    @Test
    fun onlyWithTheRightPinAndCard() {
        for (version in versions) {
            val card = FakeCard(version)
            val identity = card.identity()
            assertEquals(PinResult.Wrong(4), card.setName(identity, "New", pin = "9999"))
            val other = FakeCard(version, name = "card B")
            assertEquals(PinResult.Failed(CardError.DIFFERENT_CARD), other.setName(identity, "New"))
            assertEquals(0, card.labelsSent.size + other.labelsSent.size + other.pinsSent.size)
            assertEquals("Sample card", String(card.label))
        }
    }

    /** Success only when the card gives back the same name. */
    @Test
    fun theCardKeepsTheOldName() {
        for (version in versions) for (name in listOf("New", "")) {
            val card = FakeCard(version)
            card.answerWith = { if (it == "SET LABEL") 0x9000 else null }
            assertEquals(PinResult.NotNamed("Sample card", 5), card.setName(card.identity(), name))
        }
    }

    @Test
    fun everyFaultAtEveryStage() {
        for (version in versions) for (name in listOf("New", "")) {
            val healthy = FakeCard(version)
            healthy.setName(healthy.identity(), name)
            for (fault in Fault.entries) for ((stage, command) in healthy.sent.toList().withIndex()) {
                val card = FakeCard(version)
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.setName(identity, name)
                val where = "$version '$name' $fault at $stage $command -> $result"
                assertTrue(where, card.labelsSent.size <= 1 && card.pinsSent.size <= 1)
                when (result) {
                    is PinResult.Named -> assertEquals(where, name, String(card.label))
                    is PinResult.NotNamed -> assertEquals(where, "Sample card", String(card.label))
                    PinResult.MayBeNamed -> assertEquals(where, 1, card.labelsSent.size)
                    else -> assertEquals(where, 0, card.labelsSent.size)
                }
            }
        }
    }
}
