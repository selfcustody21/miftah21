// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.nfc

import com.selfcustody21.miftah21.card.CardTransport

/**
 * The NFC part of a phone, with the rules of Android's own NfcService (Android 14): when the camera opens, the phone
 * stops looking for cards. When it closes, Android has forgotten that the app was looking. The app is never told.
 */
class FakePhone : NfcPhone {
    private var isOn = true
    private var isCameraOpen = false
    private var asked: ((CardTransport?) -> Unit)? = null
    private var onSwitch: (() -> Unit)? = null

    override val state get() = if (isOn) NfcState.ON else NfcState.OFF

    /** Only then a card on the phone is found. */
    val isLooking @Synchronized get() = asked != null

    /** While the camera is open, Android refuses without an answer. */
    @Synchronized
    override fun listen(onCard: (CardTransport?) -> Unit) {
        if (isOn && !isCameraOpen) asked = onCard
    }

    @Synchronized
    override fun stopListening() {
        asked = null
    }

    override fun watchSwitch(onChange: () -> Unit) {
        onSwitch = onChange
    }

    override fun stopWatching() {
        onSwitch = null
    }

    @Synchronized
    fun camera(isOpen: Boolean) {
        isCameraOpen = isOpen
        asked = null
    }

    fun switchNfc(on: Boolean) {
        synchronized(this) {
            isOn = on
            asked = null
        }
        onSwitch?.invoke()
    }

    /** False: the phone did not find the card, so the app knows nothing about it. */
    fun hold(card: CardTransport?): Boolean {
        val use = synchronized(this) { asked } ?: return false
        use(card)
        return true
    }
}
