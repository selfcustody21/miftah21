// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.nfc

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcA
import android.os.Build
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.fixedNfcNumber
import java.io.IOException

enum class NfcState { MISSING, OFF, ON }

/** The NFC part of the phone. Tests use a made-up phone that follows the same rules as Android. */
interface NfcPhone {
    val state: NfcState

    /**
     * Asks Android to look for cards. It is safe to ask again. Each card goes to [onCard], on a background thread, with
     * an open connection that closes when [onCard] returns. A card that is not a smart card gives null.
     */
    fun listen(onCard: (CardTransport?) -> Unit)

    fun stopListening()

    /** [onChange] is called when NFC is turned on or off. */
    fun watchSwitch(onChange: () -> Unit)

    fun stopWatching()
}

/**
 * Keeps card reading on while the app is in front. Android can turn it off without telling the app: some phones do
 * that while the camera is open, and Android then forgets that the app was looking for cards. So every tap screen
 * calls [keepListening].
 *
 * After a tap that failed, the phone finds a card that still lies there at once, again and again. So then nothing is sent
 * until the card was taken away.
 */
class NfcCardReader(
    private val phone: NfcPhone,
    /** Milliseconds, only to measure how long ago something was. */
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: (Long) -> Unit = Thread::sleep,
) {
    private val lock = Any()
    private var isCardHere = false
    private var onState: ((NfcState) -> Unit)? = null
    @Volatile
    private var onCard: ((CardTransport?) -> Boolean)? = null
    @Volatile
    private var onMustLift: (Boolean) -> Unit = {}

    /** The last tap failed. The next one counts only after the card was away. */
    @Volatile
    private var mustLift = false
    @Volatile
    private var goneAt = 0L
    @Volatile
    private var isWaiting = false

    val state: NfcState
        get() = phone.state

    /**
     * Call it when the app is in front. Calls [onState] now and each time NFC is turned on or off. [onCard] answers true
     * when the tap failed. [onMustLift] says when a card must first be taken away, and when it is gone.
     */
    fun start(onState: (NfcState) -> Unit, onMustLift: (Boolean) -> Unit = {}, onCard: (CardTransport?) -> Boolean) {
        this.onState = onState
        this.onCard = onCard
        this.onMustLift = onMustLift
        keepListening()
        if (state != NfcState.MISSING) phone.watchSwitch(::keepListening)
    }

    /** Asks for cards again. Does nothing in the background, and never disturbs a card that is being used. */
    fun keepListening() {
        val report = onState ?: return
        val state = phone.state
        report(state)
        if (state != NfcState.ON) return
        synchronized(lock) { if (!isCardHere) phone.listen(::useCard) }
    }

    fun stop() {
        onState = null
        onCard = null
        mustLift = false
        onMustLift(false)
        onMustLift = {}
        phone.stopWatching()
        phone.stopListening()
    }

    private fun useCard(card: CardTransport?) {
        // The phone lost the card and found it again before the wait for the lift was over.
        while (isWaiting) pause(LOOK_MS)
        val use = onCard ?: return
        synchronized(lock) { isCardHere = true }
        try {
            val isStillTheSameTap = mustLift && clock() - goneAt < LIFT_MS
            if (!isStillTheSameTap) mustLift = use(card)
            if (mustLift && card != null) waitUntilGone(card)
        } finally {
            goneAt = clock()
            synchronized(lock) { isCardHere = false }
        }
    }

    private fun waitUntilGone(card: CardTransport) {
        val from = clock()
        isWaiting = true
        try {
            while (onCard != null && clock() - from < MOST_MS && card.isHere) {
                onMustLift(true)
                pause(LOOK_MS)
            }
        } finally {
            isWaiting = false
            onMustLift(false)
        }
    }

    companion object {
        /** While a tap screen waits, it asks at once and then after these times. The last one repeats. */
        val WAITS_MS = listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)

        /** Nobody takes a card away and puts it back in a shorter time. */
        const val LIFT_MS = 500L
        private const val LOOK_MS = 100L

        /** If a phone never says that the card is gone, reading must still work again. */
        const val MOST_MS = 60_000L
    }
}

class AndroidNfcPhone(private val activity: Activity) : NfcPhone {
    private val adapter: NfcAdapter? = NfcAdapter.getDefaultAdapter(activity)
    private var switchWatcher: BroadcastReceiver? = null
    private var timesAsked = 0

    override val state: NfcState
        get() = when {
            adapter == null -> NfcState.MISSING
            adapter.isEnabled -> NfcState.ON
            else -> NfcState.OFF
        }

    override fun listen(onCard: (CardTransport?) -> Unit) {
        val flags = NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
            // Android vibrates when it finds a card, before the card has answered. That would be a false
            // "done". Miftah21 gives its own signal when the work is finished.
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS
        adapter?.enableReaderMode(activity, { tag -> withCard(tag, onCard) }, flags, null)
        timesAsked++
    }

    /** Once for each time it asked. Android counts them, and a leftover could later stop another app's reading. */
    override fun stopListening() {
        repeat(timesAsked) { adapter?.disableReaderMode(activity) }
        timesAsked = 0
    }

    override fun watchSwitch(onChange: () -> Unit) {
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange()
        }
        val filter = IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // "Exported" lets Android's NFC service reach it. No other app is allowed to send this message.
            activity.registerReceiver(watcher, filter, Context.RECEIVER_EXPORTED)
        } else {
            activity.registerReceiver(watcher, filter)
        }
        switchWatcher = watcher
    }

    override fun stopWatching() {
        switchWatcher?.let(activity::unregisterReceiver)
        switchWatcher = null
    }

    private fun withCard(tag: Tag, onCard: (CardTransport?) -> Unit) {
        val card = IsoDep.get(tag) ?: return onCard(null)
        val transport = SmartCardTransport(IsoDepCard(card), fixedNfcNumber(tag.id, NfcA::class.java.name in tag.techList))
        try {
            onCard(transport)
        } finally {
            transport.close()
        }
    }
}

/** The parts of Android's IsoDep that Miftah21 uses, so tests can check the order. */
internal interface SmartCard {
    val isConnected: Boolean
    fun connect()
    fun setTimeout(milliseconds: Int)
    fun transceive(command: ByteArray): ByteArray
    fun close()
}

private class IsoDepCard(private val card: IsoDep) : SmartCard {
    override val isConnected get() = card.isConnected
    override fun connect() = card.connect()
    override fun setTimeout(milliseconds: Int) {
        card.timeout = milliseconds
    }
    override fun transceive(command: ByteArray): ByteArray = card.transceive(command)
    override fun close() = card.close()
}

internal class SmartCardTransport(private val card: SmartCard, override val fixedNfcNumber: String?) : CardTransport {
    private var opened = false

    override fun transceive(command: ByteArray): ByteArray = lostCardAsIoException {
        if (!card.isConnected) open()
        card.transceive(command)
    }

    /** Connect only once: a second connection would be a new card session. */
    private fun open() {
        if (opened) throw IOException("Card lost")
        opened = true
        card.connect()
        card.setTimeout(TIMEOUT_MS)
    }

    override val isHere: Boolean
        get() = try {
            lostCardAsIoException {
                if (!opened) open()
                card.isConnected
            }
        } catch (_: IOException) {
            false
        }

    fun close() {
        try {
            lostCardAsIoException { card.close() }
        } catch (_: IOException) {
            // The card is already gone.
        }
    }

    /** Android reports an old tag as a SecurityException or an IllegalStateException. */
    private inline fun <T> lostCardAsIoException(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw IOException(e)
    } catch (e: IllegalStateException) {
        throw IOException(e)
    }

    companion object {
        /**
         * For one command, set after every new connection. Opening the secure channel takes over a second on some cards,
         * more than Android's usual limit. A card that is gone is noticed much earlier: this is only for one that is still
         * there and does not answer.
         */
        const val TIMEOUT_MS = 20_000
    }
}
