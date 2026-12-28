// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.card.CardAction.CARD_NAME
import com.selfcustody21.miftah21.card.CardAction.CHANGE_PIN
import com.selfcustody21.miftah21.card.CardAction.EXPORT_WALLET
import com.selfcustody21.miftah21.card.CardAction.FACTORY_RESET
import com.selfcustody21.miftah21.card.CardAction.IMPORT_SEED
import com.selfcustody21.miftah21.card.CardAction.REMOVE_SEED
import com.selfcustody21.miftah21.card.CardAction.SET_UP
import com.selfcustody21.miftah21.card.CardAction.SIGN
import com.selfcustody21.miftah21.card.CardAction.UNBLOCK_PIN
import com.selfcustody21.miftah21.card.CardAction.VERIFY_ADDRESS
import org.junit.Assert.assertEquals
import org.junit.Test

class CardMenuTest {
    private val new = CardOverview(
        AppletVersion(0, 16, 0, 2), isSetUp = false, hasSeed = false, pinTriesLeft = 0, pukTriesLeft = 0,
    )
    private val noSeed = new.copy(isSetUp = true, pinTriesLeft = 5, pukTriesLeft = 5)
    private val withSeed = noSeed.copy(hasSeed = true)
    private val locked = withSeed.copy(pinTriesLeft = 0)

    @Test
    fun newCard() = assertEquals(listOf(SET_UP), menuFor(new))

    /** Set up is not offered again. The five-tap reset is, where the card has it. */
    @Test
    fun newCardThatRefusedSetUp() {
        val refused = new.copy(refusedSetUp = true)
        assertEquals(emptyList<CardAction>(), menuFor(refused))
        assertEquals(emptyList<CardAction>(), menuFor(refused.copy(version = AppletVersion(0, 12, 0, 3))))
        for (version in listOf(AppletVersion(0, 12, 0, 4), AppletVersion(0, 15, 0, 1))) {
            assertEquals(listOf(FACTORY_RESET), menuFor(refused.copy(version = version)))
        }
    }

    @Test
    fun beforeThePinOnlyTheReset() {
        assertEquals(listOf(FACTORY_RESET), menuFor(noSeed))
        assertEquals(listOf(FACTORY_RESET), menuFor(withSeed))
    }

    @Test
    fun cardWithoutSeed() = assertEquals(
        listOf(IMPORT_SEED, CHANGE_PIN, CARD_NAME, FACTORY_RESET),
        menuFor(noSeed.copy(pinEntered = true)),
    )

    @Test
    fun readyCard() = assertEquals(
        listOf(SIGN, EXPORT_WALLET, VERIFY_ADDRESS, CHANGE_PIN, CARD_NAME, REMOVE_SEED, FACTORY_RESET),
        menuFor(withSeed.copy(pinEntered = true)),
    )

    @Test
    fun lockedCard() = assertEquals(listOf(UNBLOCK_PIN, FACTORY_RESET), menuFor(locked))

    /** Unblock is shown only when a PUK can really be used. */
    @Test
    fun unblockOnlyWhenItCanWork() {
        for ((version, works) in listOf(
            AppletVersion(0, 12, 0, 3) to true, AppletVersion(0, 15, 0, 1) to true,
            AppletVersion(0, 16, 0, 0) to false, AppletVersion(0, 16, 0, 1) to true, AppletVersion(0, 17, 0, 0) to true,
        )) {
            val expected = if (works) listOf(UNBLOCK_PIN, FACTORY_RESET) else listOf(FACTORY_RESET)
            assertEquals("$version", expected, menuFor(locked.copy(version = version)))
            assertEquals(listOf(FACTORY_RESET), menuFor(locked.copy(version = version, pukTriesLeft = 0)))
        }
    }
}
