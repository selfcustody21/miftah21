// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.Fingerprint
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.ToSign
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.Xpub
import java.io.IOException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import org.satochip.client.SatochipParser
import org.satochip.client.SatochipCommandSet
import org.satochip.io.APDUCommand
import org.satochip.io.APDUResponse
import org.satochip.io.CardChannel

/** Set up gives the PIN and the PUK this many tries. */
const val MAX_TRIES = 5

internal class CardFailure(val error: CardError) : Exception(error.name)

private const val CLA = 0xB0
private const val INS_SETUP = 0x2A
private const val INS_VERIFY_PIN = 0x42
private const val INS_CHANGE_PIN = 0x44
private const val INS_UNBLOCK_PIN = 0x46
private const val INS_IMPORT_SEED = 0x6C
private const val INS_REMOVE_SEED = 0x77
private const val INS_RESET = 0xFD
private const val INS_CARD_LABEL = 0x3D
private const val INS_INIT_SECURE_CHANNEL = 0x81
private const val INS_SECURE_CHANNEL = 0x82

private const val SW_OK = 0x9000
internal const val SW_NO_SUCH_COMMAND = 0x6D00
private const val SW_PIN_NEEDED = 0x9C06

/**
 * Stands between the card library and the card, and decides what may be sent.
 *
 * Why it exists: the library is used unchanged, but it repeats commands by itself.
 * - After SW 9C21 (secure channel lost) it opens a new channel and sends the same command again,
 *   without a limit. That command could be the PIN.
 * - After SW 9C01 (card memory full) it repeats the key request, without a limit.
 * - It turns a lost card or a damaged reply into an empty reply with SW 0000, so the real reason is
 *   lost. This class remembers it in [error].
 *
 * The rules here:
 * - Every operation has a maximum number of sends.
 * - A session opens one secure channel, never a second one.
 * - After the first error, nothing more is sent in this session.
 */
internal class GuardedChannel(private val transport: CardTransport) : CardChannel {
    var error: CardError? = null
        private set

    /** The status word of the last real reply. */
    var lastSw = 0
        private set

    private var sendsLeft = 0
    private var encryptedOnly = false
    private var channelOpened = false

    fun allow(sends: Int, encryptedOnly: Boolean = false) {
        sendsLeft = sends
        this.encryptedOnly = encryptedOnly
        lastSw = 0
    }

    /** Keeps the first error: it is the real cause. */
    fun fail(reason: CardError) {
        if (error == null) error = reason
    }

    private fun refuse(reason: CardError): Nothing {
        fail(reason)
        throw IOException(reason.name)
    }

    override fun send(cmd: APDUCommand): APDUResponse {
        error?.let { refuse(it) }
        if (sendsLeft <= 0) refuse(CardError.BAD_REPLY)
        if (encryptedOnly && cmd.ins != INS_SECURE_CHANNEL) refuse(CardError.CARD_LOST)
        if (cmd.ins == INS_INIT_SECURE_CHANNEL) {
            if (channelOpened) refuse(CardError.CARD_LOST)
            channelOpened = true
        }
        sendsLeft--

        val reply = try {
            transport.transceive(cmd.serialize())
        } catch (_: IOException) {
            refuse(CardError.CARD_LOST)
        }
        if (reply.size < 2) refuse(CardError.BAD_REPLY)
        return APDUResponse(reply).also {
            lastSw = it.sw
            // Remember it before the library tries to answer with a PIN of its own.
            if (it.sw == SW_PIN_NEEDED) fail(CardError.PIN_NEEDED)
        }
    }

    override fun isConnected() = error == null
}

/** The library, with checked replies. The library's own cardVerifyPIN is never used: it stores the PIN. */
private class CheckedCommandSet(private val channel: GuardedChannel) : SatochipCommandSet(channel) {
    var expectData = false

    override fun cardTransmit(plainApdu: APDUCommand): APDUResponse {
        val reply = super.cardTransmit(plainApdu)
        // SW 0000 is the library's way of saying that something went wrong.
        val broken = reply.sw != channel.lastSw || reply.sw == 0
        val empty = expectData && reply.sw == SW_OK && reply.data.isEmpty()
        if (broken || empty) channel.fail(CardError.BAD_REPLY)
        return reply
    }
}

/** What the card answered to the PIN. */
internal sealed interface PinReply {
    data object Ok : PinReply

    /** [triesLeft] is null when the card did not say. */
    data class Wrong(val triesLeft: Int?) : PinReply
    data object Locked : PinReply

    /** The card refused the format and did not check the PIN. */
    data object Refused : PinReply

    /** No clear answer. The card may or may not have checked the PIN. */
    data object Unknown : PinReply
}

/** One tap: from the moment the card is found until it is taken away. */
internal class CardSession(private val transport: CardTransport, private val watch: TapWatch = TapWatch.None) {
    private val channel = GuardedChannel(transport)
    private val library = CheckedCommandSet(channel)

    /** The card that holds the other end of the encrypted channel. */
    private var identity: CardIdentity? = null

    /** A key as the card gives it: 65 bytes, and 32 bytes for the keys below it. */
    private class CardKey(val key: ByteArray, val chainCode: ByteArray)

    /** The keys of this tap, by path. A slow card needs a long time for each one, so none is asked for twice. */
    private val keys = mutableMapOf<String, CardKey>()

    /** The path of the key that the card made last. */
    private var lastPath: String? = null

    private fun <T> timed(step: TapStep, block: () -> T): T {
        watch.onStart(step)
        val from = System.nanoTime()
        var isDone = false
        try {
            return block().also { isDone = true }
        } finally {
            watch.onEnd(step, (System.nanoTime() - from) / 1_000_000, isDone && channel.error == null)
        }
    }

    /** Runs one library call. Any problem becomes a [CardFailure] with the real reason. */
    private fun <T> call(maxSends: Int, block: () -> T): T {
        channel.allow(maxSends)
        library.expectData = true
        val result = try {
            block()
        } catch (_: Exception) {
            throw CardFailure(channel.error ?: CardError.BAD_REPLY)
        }
        channel.error?.let { throw CardFailure(it) }
        return result
    }

    fun select() = timed(TapStep.CONNECT) {
        when (call(1) { library.cardSelect("satochip") }.sw) {
            SW_OK -> Unit
            0x9C48, 0x9C49, 0x6999 -> throw CardFailure(CardError.NFC_OFF_ON_CARD)
            else -> throw CardFailure(CardError.NOT_SATOCHIP)
        }
    }

    fun readStatus(): CardOverview = timed(TapStep.STATUS, ::askStatus)

    private fun askStatus(): CardOverview {
        // The library asks twice the first time.
        val reply = call(2) { library.cardGetStatus() }
        if (reply.sw == 0x6D00 || reply.sw == 0x6E00) throw CardFailure(CardError.NOT_SATOCHIP)
        val data = reply.data
        if (reply.sw != SW_OK || data.size < 12) throw CardFailure(CardError.BAD_REPLY)
        val flags = data.slice(8..11)
        if (data[4] < 0 || data[5] < 0 || flags.any { it != 0.toByte() && it != 1.toByte() }) {
            throw CardFailure(CardError.BAD_REPLY)
        }
        // Without this flag the library would send the PIN unencrypted.
        if (data[11] != 1.toByte()) throw CardFailure(CardError.NOT_ENCRYPTED)
        return CardOverview(
            version = AppletVersion(
                data[0].toInt() and 0xFF, data[1].toInt() and 0xFF,
                data[2].toInt() and 0xFF, data[3].toInt() and 0xFF,
            ),
            isSetUp = data[10] == 1.toByte(),
            hasSeed = data[9] == 1.toByte(),
            pinTriesLeft = data[4].toInt(),
            pukTriesLeft = data[5].toInt(),
            has2FA = data[8] == 1.toByte(),
        )
    }

    /** Opens the encrypted channel. The card signs it with its own key, which tells us which card it is. */
    fun openSecureChannel(): CardIdentity = timed(TapStep.SECURE_CONNECTION, ::askSecureChannel)

    private fun askSecureChannel(): CardIdentity {
        val keys = call(1) { library.cardInitiateSecureChannel() }.filterNotNull()
        if (keys.isEmpty()) throw CardFailure(CardError.BAD_REPLY)
        return CardIdentity(keys.map(::keyText).toSet(), transport.fixedNfcNumber).also { identity = it }
    }

    /** Sends the PIN once, encrypted. Never repeated, and never stored in the library. */
    fun sendPin(pin: ByteArray): PinReply = timed(TapStep.PIN) { sendCode(INS_VERIFY_PIN, pin) }

    /**
     * Sends both PINs once, encrypted. The card checks the old one by itself, and a wrong one uses a try.
     * Only [PinReply.Unknown] leaves open whether the PIN was changed.
     */
    fun sendChangePin(old: ByteArray, new: ByteArray): PinReply {
        val data = oneArray(byteArrayOf(old.size.toByte()), old, byteArrayOf(new.size.toByte()), new)
        return try {
            sendCode(INS_CHANGE_PIN, data)
        } finally {
            data.fill(0)
        }
    }

    /**
     * Sends the PUK once, encrypted. A wrong one uses a PUK try. The caller chooses the format:
     * without [newPin] for [UnblockWay.OLD_PIN], and with it for [UnblockWay.NEW_PIN].
     */
    fun sendUnblock(puk: ByteArray, newPin: ByteArray?): PinReply {
        val data = if (newPin == null) {
            puk.copyOf()
        } else {
            oneArray(byteArrayOf(puk.size.toByte()), puk, byteArrayOf(newPin.size.toByte()), newPin)
        }
        return try {
            sendCode(INS_UNBLOCK_PIN, data)
        } finally {
            data.fill(0)
        }
    }

    /** Joins secrets without leaving copies of them behind, as the plus sign would. The caller wipes the result. */
    private fun oneArray(vararg parts: ByteArray): ByteArray {
        val all = ByteArray(parts.sumOf { it.size })
        var at = 0
        for (part in parts) {
            part.copyInto(all, at)
            at += part.size
        }
        return all
    }

    /** The caller wipes [secret]. This wipes the copies that the library asked for. */
    private fun sendSecret(ins: Int, p1: Int, secret: ByteArray): APDUResponse {
        val command = SecretCommand(CLA, ins, p1, 0, secret)
        return try {
            library.cardTransmit(command)
        } finally {
            command.wipe()
        }
    }

    private fun sendCode(ins: Int, data: ByteArray): PinReply {
        channel.allow(sends = 1, encryptedOnly = true)
        library.expectData = false
        val reply = sendSecret(ins, 0, data)
        channel.error?.let { if (it == CardError.PIN_NEEDED) throw CardFailure(it) else return PinReply.Unknown }
        return when (val sw = reply.sw) {
            SW_OK -> PinReply.Ok
            in 0x63C0..0x63CF -> PinReply.Wrong(sw and 0x0F)
            0x9C02 -> PinReply.Wrong(null)
            0x9C0C -> PinReply.Locked
            0x9C0F -> PinReply.Refused
            else -> PinReply.Unknown
        }
    }

    /**
     * Sends the new PIN and PUK once, encrypted. Gives the status word, or null when there was no clear answer.
     * The library has a function for this too, but it keeps a copy of the PIN.
     */
    fun sendSetUp(pin: ByteArray, puk: ByteArray): Int? {
        // The applet also wants a second PIN and PUK, which nothing uses. They get random values.
        val unused = ByteArray(32).also(SecureRandom()::nextBytes)
        val data = oneArray(
            byteArrayOf(START_PIN.size.toByte()), START_PIN,
            byteArrayOf(SET_UP_TRIES, SET_UP_TRIES, pin.size.toByte()), pin, byteArrayOf(puk.size.toByte()), puk,
            byteArrayOf(1, 1, 16), unused.copyOfRange(0, 16), byteArrayOf(16), unused.copyOfRange(16, 32),
            // Memory sizes and access rules from the first applets. Newer ones ignore them.
            byteArrayOf(0, 32, 0, 32, 1, 1, 1),
        )
        return try {
            channel.allow(sends = 1, encryptedOnly = true)
            library.expectData = false
            val reply = sendSecret(INS_SETUP, 0, data)
            if (channel.error == null) reply.sw else null
        } finally {
            data.fill(0)
        }
    }

    /**
     * Sends the seed once, encrypted. Needs the PIN. The answer is not used: only the status and the
     * fingerprint that the card gives afterwards count.
     */
    fun sendImportSeed(seed: ByteArray) {
        channel.allow(sends = 1, encryptedOnly = true)
        library.expectData = false
        keys.clear()
        sendSecret(INS_IMPORT_SEED, seed.size, seed)
    }

    /**
     * Sends the remove command once, encrypted. It contains the PIN, and a wrong one would use a try,
     * so call it only after the card accepted this same PIN in this session.
     * Says nothing about the answer: only the status, read afterwards, tells whether the seed is gone.
     */
    fun sendRemoveSeed(pin: ByteArray) {
        channel.allow(sends = 1, encryptedOnly = true)
        library.expectData = false
        keys.clear()
        sendSecret(INS_REMOVE_SEED, pin.size, pin)
    }

    /**
     * One of the five taps of the old factory reset (v0.12-0.4 to v0.15). Not encrypted: it has no secret,
     * and opening the channel would cancel the count. Send nothing before it except SELECT.
     * Gives the status word, or null when no answer came back.
     */
    fun sendResetCount(): Int? = try {
        call(1) { library.cardSendResetCommand() }.sw
    } catch (_: CardFailure) {
        null
    }

    /** The whole factory reset of v0.16, sent once and encrypted. Only the status tells if it worked. */
    fun sendReset() {
        channel.allow(sends = 1, encryptedOnly = true)
        library.expectData = false
        keys.clear()
        library.cardTransmit(APDUCommand(CLA, INS_RESET, 0xAA, 0x55, ByteArray(0)))
    }

    /**
     * Sends the card name once. Needs the PIN. An empty [label] removes the name. Gives the status word, or null
     * when there was no clear answer. Only the name that the card gives back afterwards counts.
     */
    fun sendLabel(label: ByteArray): Int? {
        channel.allow(sends = 1, encryptedOnly = true)
        library.expectData = false
        val reply = library.cardTransmit(APDUCommand(CLA, INS_CARD_LABEL, 0, 0, byteArrayOf(label.size.toByte()) + label))
        return if (channel.error == null) reply.sw else null
    }

    /** Needs the PIN, so a good answer also proves that the card accepted it. */
    fun readLabel(): String? = shownLabel(readRawLabel())

    /** Hidden control and direction characters could make the screen lie. */
    fun shownLabel(label: ByteArray): String? = String(label, Charsets.UTF_8)
        .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
        .trim().ifEmpty { null }

    /** Exactly the bytes on the card. */
    fun readRawLabel(): ByteArray {
        val reply = call(1) { library.cardTransmit(APDUCommand(CLA, INS_CARD_LABEL, 0, 1, ByteArray(0))) }
        val data = reply.data
        if (reply.sw != SW_OK || data.isEmpty() || data[0].toInt() != data.size - 1) {
            throw CardFailure(CardError.BAD_REPLY)
        }
        return data.copyOfRange(1, data.size)
    }

    /** Asks the card, also when the key is known. The library checks that the answer is signed by the very key in it. */
    private fun makeKey(path: String): CardKey = timed(TapStep.KEY) {
        lastPath = null
        // At most: ask, clear the card's memory, ask again.
        val answer = call(3) { library.cardBip32GetExtendedKey(path, null, null) }
        val key = answer[0]
        val chainCode = answer[1]
        if (key == null || key.size != 65 || chainCode == null || chainCode.size != 32) throw CardFailure(CardError.BAD_REPLY)
        // Two places in one wallet never have the same key. A card that says so gives false keys.
        val isRepeated = keys.any { (other, known) ->
            other != path && (known.key.contentEquals(key) || known.chainCode.contentEquals(chainCode))
        }
        if (isRepeated) throw CardFailure(CardError.BAD_REPLY)
        lastPath = path
        CardKey(key, chainCode).also { keys[path] = it }
    }

    private fun key(path: String): CardKey = keys[path] ?: makeKey(path)

    /** Needs the PIN and a seed. */
    fun readFingerprint(): String = Fingerprint.of(key(ROOT).key)

    /**
     * Needs the PIN and a seed. Reads only: nothing on the card changes.
     *
     * [isForExport]: the text of an xpub also names the key above it, which takes one more key from the card. Without it
     * the key itself is the same, but its text must never leave Miftah21.
     * [fingerprint]: when this card already gave it.
     */
    fun readWalletKey(path: KeyPath, isForExport: Boolean, fingerprint: String = readFingerprint()): WalletKey {
        val key = key(path.toString())
        val above = if (!isForExport) null
        else Fingerprint.of(key(path.steps.dropLast(1).let { if (it.isEmpty()) ROOT else KeyPath(it).toString() }).key)
        return WalletKey.of(fingerprint, path, Xpub.of(path, above, key.chainCode, key.key))
            ?: throw CardFailure(CardError.BAD_REPLY)
    }

    /**
     * Lets the card sign one hash with the key at its path. Needs the PIN. Null when the card has another key there,
     * or gives a false signature. Nothing on the card changes.
     *
     * The key is made just before, in this same tap: a card always signs with the last key it made.
     */
    fun sign(one: ToSign): ByteArray? {
        val path = one.path.toString()
        val key = if (lastPath == path) keys.getValue(path) else makeKey(path)
        if (!one.isKey(key.key)) return null
        // The second one is for the library, which tries to open a lost channel again. GuardedChannel stops that.
        val signature = timed(TapStep.SIGNATURE) { call(2) { library.cardSignTransactionHash(LAST_KEY, one.hash, null) }.data }
        return signature.takeIf(one::isRight)
    }

    /**
     * Reads the certificate and finds out who made the card. Null when the card did not answer everything.
     *
     * The library has a check of its own, but it knows only one maker, and says "FAIL" for a lost card, a card
     * without a certificate and a fake one alike. It also does not look whose certificate it is.
     */
    fun checkCertificate(makers: List<CardMaker>): CertificateCheck? {
        if (!isCertificateAsked) {
            isCertificateAsked = true
            certificate = timed(TapStep.CERTIFICATE) { askCertificate(makers) }
        }
        return certificate
    }

    /** At most once in a tap, also when there was no clear answer. */
    private var isCertificateAsked = false
    private var certificate: CertificateCheck? = null

    /** The key in the certificate, after the card proved that it has it. */
    var certificateKey: String? = null
        private set

    /** After this, nothing more can be sent in this session. */
    val error get() = channel.error

    private fun askCertificate(makers: List<CardMaker>): CertificateCheck? = try {
        val text = readCertificateText()
        if (text.isEmpty()) {
            CertificateCheck.None
        } else {
            val certificate = try {
                readCertificate(text.toByteArray())
            } catch (_: Exception) {
                null
            }
            when {
                // Not readable, so it proves nothing, and claims nothing.
                certificate == null -> CertificateCheck.UnknownMaker
                !answersFor(certificate) -> CertificateCheck.Mismatch
                else -> judge(certificate, makers) { identity?.has(keyText(it)) == true }.also {
                    if (it != CertificateCheck.Mismatch) certificateKey = keyText(certificate.cardKey())
                }
            }
        }
    } catch (failure: CardFailure) {
        if (failure.error == CardError.CARD_LOST) throw failure
        null
    }

    /** Empty when the card has no certificate. */
    private fun readCertificateText(): String = try {
        call(MAX_CERTIFICATE_SENDS) { library.cardExportPersoCertificate() }
    } catch (failure: CardFailure) {
        // Up to applet 0.12-0.4 there is no such command. The card answered clearly: it has no certificate.
        if (channel.error == null && channel.lastSw == SW_NO_SUCH_COMMAND) "" else throw failure
    }

    /** The card signs a random number with the key from its certificate. */
    private fun answersFor(certificate: X509Certificate): Boolean {
        val question = ByteArray(32).also(SecureRandom()::nextBytes)
        // The second one is for the library, which tries to open a lost channel again. GuardedChannel stops that.
        val reply = call(2) { library.cardChallengeResponsePerso(question) }
        if (reply.sw != SW_OK) throw CardFailure(CardError.BAD_REPLY)
        return try {
            val parser = SatochipParser()
            val (own, signature) = parser.parseVerifyChallengeResponsePerso(reply)
            parser.verifySig("Challenge:".toByteArray() + own + question, signature, certificate.cardKey())
        } catch (_: Exception) {
            false
        }
    }

    private fun keyText(key: ByteArray) = key.joinToString("") { "%02x".format(it) }

    private companion object {
        const val ROOT = "m"

        /** Every new Satochip card has this public start PIN. Set up replaces it. */
        val START_PIN = "Muscle00".toByteArray()
        const val SET_UP_TRIES = MAX_TRIES.toByte()

        /** A certificate takes about 8 sends. This leaves room for one of almost 6 KB. */
        const val MAX_CERTIFICATE_SENDS = 48

        /** Not one of the numbered keys of older wallets, but the one from the seed that was made last. */
        const val LAST_KEY = 0xFF.toByte()
    }
}
