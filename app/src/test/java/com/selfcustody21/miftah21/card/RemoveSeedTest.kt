// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.FakeCard.Companion.V12
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V15
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Remove seed, from the encrypted card commands to the final answer. */
class RemoveSeedTest {
    private val reader = testReader()

    /** Makes a fresh card each time: both kinds of 0.12-0.5, one that changes its identity and one that does not. */
    private val kinds: Map<String, () -> FakeCard> = mapOf(
        "0.12-0.4" to { FakeCard(V12, changesIdentity = true) },
        "early 0.12-0.5" to { FakeCard(V12_5, changesIdentity = true) },
        "0.12-0.5" to { FakeCard(V12_5) },
        "0.15" to { FakeCard(V15) },
        "0.16" to { FakeCard(V16) },
    )

    private fun FakeCard.identity() = (reader.read(newTap()) as ReadResult.Card).identity

    private fun FakeCard.remove(
        pin: String = "1234",
        fingerprint: String = FakeCard.FINGERPRINT,
        confirmed: Boolean = false,
        identity: CardIdentity = identity(),
    ): PinResult {
        val before = removesSent
        val bytes = pin.toByteArray()
        val result = reader.removeSeed(newTap(), identity, bytes, fingerprint, confirmed)
        assertTrue("sent more than once", removesSent - before <= 1)
        assertFalse("PIN sent unencrypted", "unencrypted" in pinsSent)
        assertTrue("PIN not wiped", bytes.all { it == 0.toByte() })
        return result
    }

    @Test
    fun removesOnEveryVersion() {
        for ((kind, make) in kinds) {
            val card = make()
            val result = card.remove() as PinResult.Removed
            assertFalse(kind, card.hasSeed)
            assertFalse(kind, result.overview.hasSeed)
            assertTrue(kind, result.overview.isSetUp)
            assertEquals(kind, kind == "0.12-0.4" || kind == "early 0.12-0.5", result.identityChanged)
            assertEquals(kind, 5, card.pinTries)
        }
    }

    /** The order is what keeps a try, or the wrong seed, from being lost. */
    @Test
    fun removeIsSentOnlyAfterEveryCheck() {
        for ((kind, make) in kinds) {
            val card = make()
            card.remove()
            val start = listOf("SELECT", "STATUS", "CHANNEL", "PIN", "STATUS", "KEY", "REMOVE", "STATUS")
            // The library asks for the first status twice.
            val sent = card.sent.filterIndexed { index, name -> index == 0 || name != "STATUS" || card.sent[index - 1] != name }
            assertEquals(kind, start, sent.take(start.size))
        }
    }

    private fun assertNothingRemoved(where: String, card: FakeCard) {
        assertEquals(where, 0, card.removesSent)
        assertTrue(where, card.hasSeed)
    }

    @Test
    fun stopsBeforeRemoving() {
        for ((kind, make) in kinds) {
            var card = make()
            assertEquals(kind, PinResult.Wrong(4), card.remove(pin = "9999"))
            assertNothingRemoved(kind, card)
            assertEquals("only one try is used", 4, card.pinTries)

            card = make()
            assertEquals(kind, PinResult.Invalid, card.remove(pin = "123"))
            assertNothingRemoved(kind, card)

            card = make().apply { has2FA = true }
            assertEquals(kind, PinResult.TwoFactorOn, card.remove())
            assertNothingRemoved(kind, card)

            card = make()
            assertEquals(kind, PinResult.OtherSeed, card.remove(fingerprint = "00000000"))
            assertNothingRemoved(kind, card)

            card = make().apply { pinTries = 1 }
            assertEquals(kind, PinResult.ConfirmLastTry, card.remove())
            assertEquals(0, card.pinsSent.size)
            assertNothingRemoved(kind, card)
            assertTrue(kind, card.remove(confirmed = true) is PinResult.Removed)

            card = make().apply { pinTries = 0 }
            assertEquals(kind, PinResult.Locked, card.remove())
            assertNothingRemoved(kind, card)

            card = make()
            val other = FakeCard(card.version, name = "card B")
            assertEquals(kind, PinResult.Failed(CardError.DIFFERENT_CARD), card.remove(identity = other.identity()))
            assertEquals(0, card.pinsSent.size)
            assertNothingRemoved(kind, card)
        }
    }

    /** Lost or damaged at every command. Never a wrong answer, and never a second remove command. */
    @Test
    fun everyFaultAtEveryStage() {
        for ((kind, make) in kinds) {
            val stages = make().apply { remove() }.sent.toList()
            val removeStage = stages.indexOf("REMOVE")
            for (fault in Fault.entries) for ((stage, command) in stages.withIndex()) {
                val card = make()
                val identity = card.identity()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = card.remove(identity = identity)
                val where = "$kind $fault at $stage $command -> $result"
                val lost = fault == Fault.LOST_BEFORE || fault == Fault.LOST_AFTER
                when (result) {
                    is PinResult.Removed -> assertFalse(where, card.hasSeed)
                    is PinResult.NotRemoved -> assertTrue(where, card.hasSeed)
                    PinResult.MayBeRemoved -> assertEquals(where, 1, card.removesSent)
                    else -> assertNothingRemoved(where, card)
                }
                if (lost && stage < removeStage) assertNothingRemoved(where, card)
                if (lost && (stage == removeStage || stage == removeStage + 1)) {
                    assertEquals(where, PinResult.MayBeRemoved, result)
                }

                // The next tap only reads, and never claims more than it can know.
                if (result == PinResult.MayBeRemoved) {
                    card.faultAt = { _, _ -> null }
                    val check = reader.checkErased(card.newTap(), identity, card.version)
                    val changed = !card.hasSeed && kind in listOf("0.12-0.4", "early 0.12-0.5")
                    when {
                        card.hasSeed -> assertTrue(where, check is EraseCheck.NotErased)
                        changed -> assertFalse(where, (check as EraseCheck.NotSure).overview.hasSeed)
                        else -> assertTrue(where, check is EraseCheck.Erased)
                    }
                    assertTrue(where, card.sent.all { it in listOf("SELECT", "STATUS", "CHANNEL") })
                    assertEquals(where, 1, card.removesSent)
                }
            }
        }
    }

    /** Whatever the card answers to the remove command, only its status counts. */
    @Test
    fun anErrorToTheRemoveCommandIsNotSuccess() {
        for ((kind, make) in kinds) {
            for (sw in listOf(0x63C4, 0x9C02, 0x9C06, 0x9C0B, 0x9C0C, 0x9C14, 0x9C20, 0x9C21, 0x9C23, 0x6700, 0x6F00)) {
                val card = make()
                card.answerWith = { if (it == "REMOVE") sw else null }
                val result = card.remove()
                val where = "$kind %04X $result".format(sw)
                assertTrue(where, result is PinResult.NotRemoved || result == PinResult.MayBeRemoved)
                assertEquals(where, 1, card.removesSent)
            }
        }
    }

    @Test
    fun afterALossAnotherCardIsNeverASuccess() {
        for ((kind, make) in kinds) for (otherHasSeed in listOf(true, false)) {
            val card = make()
            val other = FakeCard(card.version, name = "card B", hasSeed = otherHasSeed)
            val result = reader.checkErased(other.newTap(), card.identity(), card.version)
            if (card.version.mayChangeIdentity) {
                assertEquals(kind, otherHasSeed, (result as EraseCheck.NotSure).overview.hasSeed)
            } else {
                // These versions keep their identity, so this is another card for sure.
                assertEquals(kind, EraseCheck.Failed(CardError.DIFFERENT_CARD), result)
            }
        }
    }

    @Test
    fun problemsWhileCheckingAfterALoss() {
        for ((kind, make) in kinds) {
            val identity = make().identity()
            for (fault in listOf(Fault.LOST_BEFORE, Fault.LOST_AFTER)) for (stage in 0..2) {
                val card = make()
                card.faultAt = { index, _ -> fault.takeIf { index == stage } }
                val result = reader.checkErased(card.newTap(), identity, card.version)
                assertEquals("$kind $fault $stage", EraseCheck.Failed(CardError.CARD_LOST), result)
            }
        }
    }

    /** The fake cards themselves: remove, import and reset give the old ones a new identity. */
    @Test
    fun identityAfterRemoveImportAndReset() {
        val otherSeed = ByteArray(16) { 7 }
        for ((kind, make) in kinds) {
            val changes = kind in listOf("0.12-0.4", "early 0.12-0.5")
            val card = make()
            var last = card.identity()
            fun check(step: String) {
                val now = card.identity()
                assertEquals("$kind after $step", !changes, now.isSameCardAs(last))
                last = now
            }
            card.remove()
            check("remove")
            card.importSeed(otherSeed)
            check("import")
            card.factoryReset()
            check("reset")
            assertEquals(CardState.NEW, (reader.read(card.newTap()) as ReadResult.Card).overview.state)
        }
    }

    @Test
    fun versionsThatMayChangeTheirIdentity() {
        val expected = mapOf(
            AppletVersion(0, 12, 0, 1) to true, AppletVersion(0, 12, 0, 3) to true,
            V12 to true, V12_5 to true, AppletVersion(0, 12, 0, 6) to false,
            AppletVersion(0, 14, 0, 1) to false, V15 to false, V16 to false, AppletVersion(1, 12, 0, 4) to false,
        )
        for ((version, may) in expected) assertEquals("$version", may, version.mayChangeIdentity)
    }
}
