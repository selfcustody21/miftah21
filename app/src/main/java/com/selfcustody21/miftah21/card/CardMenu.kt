// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

enum class MenuSection { WALLET, SECURITY, DANGER }

enum class CardAction(val section: MenuSection) {
    SET_UP(MenuSection.WALLET),
    SIGN(MenuSection.WALLET),
    IMPORT_SEED(MenuSection.WALLET),
    EXPORT_WALLET(MenuSection.WALLET),
    VERIFY_ADDRESS(MenuSection.WALLET),
    CHANGE_PIN(MenuSection.SECURITY),
    UNBLOCK_PIN(MenuSection.SECURITY),
    CARD_NAME(MenuSection.SECURITY),
    REMOVE_SEED(MenuSection.DANGER),
    FACTORY_RESET(MenuSection.DANGER),
}

/** The actions that make sense for this card, in menu order. */
fun menuFor(card: CardOverview): List<CardAction> {
    if (card.isRed) return redMenuFor(card)
    // Everything except the reset needs the PIN first.
    if (card.isWaitingForPin && !card.isTooOld) return listOf(CardAction.FACTORY_RESET)
    return when (card.state) {
        CardState.NOT_SUPPORTED -> emptyList()
        CardState.NEW -> when {
            !card.refusedSetUp -> listOf(CardAction.SET_UP)
            card.version.resetWay == ResetWay.FIVE_TAPS -> listOf(CardAction.FACTORY_RESET)
            else -> emptyList()
        }
        CardState.NO_SEED -> listOf(
            CardAction.IMPORT_SEED,
            CardAction.CHANGE_PIN,
            CardAction.CARD_NAME,
            CardAction.FACTORY_RESET,
        )
        CardState.PIN_NEEDED -> listOf(CardAction.FACTORY_RESET)
        CardState.READY -> listOf(
            CardAction.SIGN,
            CardAction.EXPORT_WALLET,
            CardAction.VERIFY_ADDRESS,
            CardAction.CHANGE_PIN,
            CardAction.CARD_NAME,
            CardAction.REMOVE_SEED,
            CardAction.FACTORY_RESET,
        )
        CardState.PIN_LOCKED ->
            if (card.canUnblock) listOf(CardAction.UNBLOCK_PIN, CardAction.FACTORY_RESET)
            else listOf(CardAction.FACTORY_RESET)
    }
}

/** A card whose certificate does not match can only be unlocked and emptied. "Enter PIN" is not a menu row. */
private fun redMenuFor(card: CardOverview): List<CardAction> = when {
    !card.isSetUp -> emptyList()
    card.canUnblock -> listOf(CardAction.UNBLOCK_PIN, CardAction.FACTORY_RESET)
    card.isUnlocked && card.hasSeed -> listOf(CardAction.REMOVE_SEED, CardAction.FACTORY_RESET)
    else -> listOf(CardAction.FACTORY_RESET)
}
