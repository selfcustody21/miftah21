// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.PathStep
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.MessageDigest
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.params.ECDomainParameters
import org.bouncycastle.crypto.params.ECPrivateKeyParameters
import org.bouncycastle.crypto.signers.ECDSASigner
import org.bouncycastle.crypto.signers.HMacDSAKCalculator
import org.bouncycastle.jce.ECNamedCurveTable

/** What goes wrong with one command. */
enum class Fault {
    /** The card is gone before the command arrives. */
    LOST_BEFORE,

    /** The card did the work, but is gone before the reply arrives. */
    LOST_AFTER,
    EMPTY, ONE_BYTE, ZEROS, HALF, GARBAGE,

    /** "OK" with nothing in it, and the card did nothing. */
    BARE_OK,
}

/**
 * A made-up Satochip card. Written for these tests from the behavior of the SatochipApplet
 * v0.12-0.4, v0.12-0.5, v0.15-0.1 and v0.16-0.2 source, with the real encryption, so the real card library
 * talks to it. All keys come from fixed words. None of them ever held money.
 */
class FakeCard(
    val version: AppletVersion,
    isSetUp: Boolean = true,
    hasSeed: Boolean = true,
    var pinTries: Int = 5,
    var pukTries: Int = 5,
    var label: ByteArray = "Sample card".toByteArray(),
    name: String = "card A",
    private val isSatochip: Boolean = true,
    seed: ByteArray = SEED,
    var has2FA: Boolean = false,
    /** Like 0.12-0.4 and older: a new identity after each remove, import and reset. */
    private val changesIdentity: Boolean = false,
    /** Some chips keep a locked PIN locked after the old factory reset. */
    private val staysLockedAfterReset: Boolean = false,
    override var fixedNfcNumber: String? = null,
    /** Older cards keep the try limit of the PUK from their first set up. */
    private val oldPukLimit: Int? = null,
    private val certificate: (publicKey: ByteArray) -> ByteArray = TestCertificates::trusted,
    /** A fake card that asks a genuine card, with this name, to answer the authenticity question. */
    private val asksGenuineCard: String? = null,
) : CardTransport {
    /** Before set up, this is the public start PIN. */
    var pin = if (isSetUp) "1234".toByteArray() else START_PIN
        private set
    var puk = "87654321".toByteArray()

    /** "PIN PUK" of every set up command that left the phone, in all taps. */
    val setUpsSent = mutableListOf<String>()

    /** The next set up is cut off after the PIN is stored. The card then looks new, but its start PIN is gone. */
    var cutOffInSetUp = false
    private val isV16 = version.isAtLeast(0, 16)

    /** The applet has the certificate commands since 0.12-0.5. */
    private val knowsCertificates = version.isAtLeast(0, 13) || version.appletMinor >= 5
    private var authentikey = privateKey(name)
    private val certificateBytes by lazy { certificate(publicKey(authentikey)) }
    private val random = Random(7)
    private var master = TestSeed(seed)

    var isSetUp = isSetUp
        private set
    var hasSeed = hasSeed
        private set

    /** Remove commands that left the phone, in all taps. */
    var removesSent = 0
        private set

    /** The paths that were asked for in this tap, as the card gets them. */
    val pathsRead = mutableListOf<List<Int>>()

    /** Commands that left the phone in this tap, by name. The PIN is counted even if it got lost. */
    val sent = mutableListOf<String>()

    /** Every PIN that left the phone, in all taps. */
    val pinsSent = mutableListOf<String>()

    /** "old new" of every change command that left the phone, in all taps. */
    val changesSent = mutableListOf<String>()

    /** "PUK" or "PUK newPIN" of every unblock command that left the phone, in all taps. */
    val unblocksSent = mutableListOf<String>()

    /** The next unblock is cut off after the card is unlocked, before it has the new PIN. */
    var cutOffInUnblock = false

    /** Every name that left the phone, in all taps. */
    val labelsSent = mutableListOf<String>()

    /** The card says "changed", but keeps the old PIN. */
    var liesAboutChange = false

    /** PIN checks the card really did. */
    var pinChecks = 0
        private set

    /** How long the card thinks about a command, in milliseconds. No test really waits: see [waited]. */
    var answersAfter: (command: String) -> Long = { 0 }
    var waited = 0L
        private set

    /** Like the phone: after this time for one command it gives up. */
    var phoneGivesUpAfter = Long.MAX_VALUE

    /** The card stays on the phone after a tap. */
    var staysHere = false
    override val isHere get() = staysHere

    var faultAt: (index: Int, command: String) -> Fault? = { _, _ -> null }

    /** Makes the card always answer this command with this status word. */
    var answerWith: (command: String) -> Int? = { null }
    var selectAnswer: Int? = null

    /** A false card: it gives the key of another path, or another chain code. */
    var changesPath: (List<Int>) -> List<Int> = { it }
    var changesChain: (List<Int>, ByteArray) -> ByteArray = { _, chain -> chain }
    var saysNoSecureChannel = false

    /** Every hash that the card signed, in all taps. */
    val hashesSigned = mutableListOf<List<Byte>>()

    /** What a bad card gives in place of the right signature. */
    var changesSignature: (ByteArray) -> ByteArray = { it }
    private var lastKey: BigInteger? = null
    private var gone = false
    private var pinOk = false
    private var sessionKey: ByteArray? = null
    private var macKey = ByteArray(0)
    private var counter = 0

    fun eraseSeed() {
        hasSeed = false
        if (changesIdentity) authentikey = BigInteger(1, ByteArray(32).also(random::nextBytes)).mod(CURVE.n)
    }

    /** Every seed that left the phone, in all taps. */
    val importsSent = mutableListOf<String>()

    /** The card keeps another seed than the one it gets. */
    var damagesSeed = false

    /** The result of an import. */
    fun importSeed(seed: ByteArray) {
        check(isSetUp && !hasSeed)
        master = TestSeed(seed)
        hasSeed = true
        // The old cards calculate this key from the seed.
        if (changesIdentity) authentikey = BigInteger(1, hmac512("old identity".toByteArray(), seed).copyOf(32)).mod(CURVE.n)
    }

    fun factoryReset() {
        eraseSeed()
        has2FA = false
        isSetUp = false
        pin = START_PIN
        if (!staysLockedAfterReset || isV16) pinTries = 3
    }

    /** Set up first checks the start PIN, and refuses when no try is left. */
    val refusesSetUp get() = !isSetUp && pinTries == 0

    /** Stays in the card without power, so taps can add up. */
    var tapsLeft = 5

    /** Forgotten without power: was any command sent since the card is on the phone? */
    private var usedSincePower = false

    /** Reset commands that left the phone, in all taps. */
    var resetsSent = 0
        private set

    /** The card stays on the phone, and a new connection is opened. */
    fun sameTapAgain() = apply {
        sent.clear()
        closeSession()
    }

    fun newTap() = apply {
        gone = false
        usedSincePower = false
        sent.clear()
        pathsRead.clear()
        closeSession()
    }

    private fun closeSession() {
        pinOk = false
        sessionKey = null
        lastKey = null
    }

    private class Refused(val sw: Int) : Exception()

    override fun transceive(command: ByteArray): ByteArray {
        if (gone) throw IOException("Card lost")
        check(sent.size < 500) { "The app never stops sending" }
        val ins = command[1].toInt() and 0xFF
        val inner = if (ins == 0x82) decrypt(command) else null
        val name = when {
            command[0] == 0.toByte() && ins == 0xA4 -> "SELECT"
            ins == 0x3C -> "STATUS"
            ins == 0x81 -> "CHANNEL"
            ins == 0x82 -> if (inner == null) "UNREADABLE" else if (inner[1] == 0x3D.toByte() && inner[3] == 0.toByte()) "SET LABEL" else NAMES[inner[1].toInt() and 0xFF] ?: "OTHER"
            ins == 0xFF -> "COUNT"
            ins == 0x2A -> "PLAIN SETUP"
            ins == 0x6C -> "PLAIN IMPORT"
            ins == 0x42 -> "PLAIN PIN"
            else -> "PLAIN $ins"
        }
        if (name == "PIN") pinsSent += String(inner!!, 5, inner[4].toInt())
        if (name == "SETUP") {
            val data = inner!!.drop(5 + 9)
            val size = data[2].toInt()
            val codes = listOf(data.subList(3, 3 + size), data.subList(4 + size, 4 + size + data[3 + size]))
            setUpsSent += codes.joinToString(" ") { String(it.toByteArray()) }
        }
        if (name == "SET LABEL") labelsSent += String(inner!!, 6, inner[5].toInt())
        if (name == "CHANGE") {
            val old = inner!![5].toInt()
            changesSent += String(inner, 6, old) + " " + String(inner, 7 + old, inner[6 + old].toInt())
        }
        if (name == "UNBLOCK") {
            val data = inner!!.drop(5).take(inner[4].toInt())
            val codes = if (!isV16) listOf(data) else data.drop(1).let { listOf(it.take(data[0].toInt()), it.drop(data[0] + 1)) }
            unblocksSent += codes.joinToString(" ") { String(it.toByteArray()) }
        }
        if (name == "PLAIN 70") unblocksSent += "unencrypted"
        if (name == "PLAIN 68") changesSent += "unencrypted"
        if (name == "IMPORT") importsSent += inner!!.drop(5).take(inner[4].toInt()).joinToString("") { "%02x".format(it) }
        if (name == "PLAIN IMPORT") importsSent += "unencrypted"
        if (name == "PLAIN SETUP") setUpsSent += "unencrypted"
        if (name == "REMOVE") removesSent++
        if (name == "COUNT" || name == "RESET") resetsSent++
        if (name == "PLAIN PIN") pinsSent += "unencrypted"
        val fault = faultAt(sent.size, name)
        sent += name

        if (fault == Fault.LOST_BEFORE) {
            gone = true
            throw IOException("Card lost")
        }
        if (fault == Fault.BARE_OK) return sw(0x9000)
        val reply = try {
            answerWith(name)?.let { throw Refused(it) }
            run(name, command, inner) + sw(0x9000)
        } catch (refused: Refused) {
            sw(refused.sw)
        }
        waited += answersAfter(name)
        if (answersAfter(name) > phoneGivesUpAfter) {
            gone = true
            throw IOException("Timeout")
        }
        return when (fault) {
            Fault.LOST_AFTER -> {
                gone = true
                throw IOException("Card lost")
            }
            Fault.EMPTY -> ByteArray(0)
            Fault.ONE_BYTE -> byteArrayOf(0x90.toByte())
            Fault.ZEROS -> ByteArray(2)
            Fault.HALF -> reply.copyOf(reply.size / 2)
            Fault.GARBAGE -> ByteArray(maxOf(reply.size - 2, 20)).also(random::nextBytes) + sw(0x9000)
            else -> reply
        }
    }

    /** What every command except SELECT does to the count on the old cards. */
    private fun count(name: String) {
        if (name == "SELECT" || version.resetWay != ResetWay.FIVE_TAPS) return
        if (name == "COUNT" && !usedSincePower) {
            usedSincePower = true
            tapsLeft--
            if (tapsLeft == 0) {
                tapsLeft = 5
                factoryReset()
                throw Refused(0xFF00)
            }
            throw Refused(0xFF00 + tapsLeft)
        }
        tapsLeft = 5
        usedSincePower = true
        if (name == "COUNT") throw Refused(0xFFFF)
    }

    private fun run(name: String, command: ByteArray, inner: ByteArray?): ByteArray {
        count(name)
        return runCommand(name, command, inner)
    }

    private fun runCommand(name: String, command: ByteArray, inner: ByteArray?): ByteArray = when (name) {
        "SELECT" -> {
            closeSession()
            selectAnswer?.let { throw Refused(it) }
            val aid = String(command, 5, command[4].toInt())
            if (!isSatochip || aid != "SatoChip") throw Refused(0x6A82)
            // v0.16 already sends the status here.
            if (isV16) status() else ByteArray(0)
        }
        "STATUS" -> status()
        "CHANNEL" -> openChannel(command.copyOfRange(5, 70))
        "COUNT" -> throw Refused(if (isV16) 0x9C20 else 0x6D00)
        "UNREADABLE" -> throw Refused(if (sessionKey == null) 0x9C21 else 0x9C23)
        else -> {
            if (inner == null) throw Refused(0x9C20)
            val out = runInner(name, inner)
            if (out.isEmpty()) out else encrypt(out)
        }
    }

    private fun status(): ByteArray {
        val tries = if (isSetUp) listOf(pinTries, pukTries, if (isV16) 0 else 5, if (isV16) 0 else 5) else listOf(0, 0, 0, 0)
        val flags = listOf(has2FA, hasSeed, isSetUp, !saysNoSecureChannel).map { if (it) 1 else 0 }
        // NFC and feature settings: none in v0.12, five in v0.15, six in v0.16.
        val settings = List(if (isV16) 6 else if (version.isAtLeast(0, 15)) 5 else 0) { 0 }
        val numbers = listOf(version.protocolMajor, version.protocolMinor, version.appletMajor, version.appletMinor)
        return (numbers + tries + flags + settings).map { it.toByte() }.toByteArray()
    }

    private fun openChannel(phoneKey: ByteArray): ByteArray {
        // Only v0.16 forgets the PIN when a new channel is opened.
        if (isV16) pinOk = false
        lastKey = null
        val key = BigInteger(1, ByteArray(32).also(random::nextBytes)).mod(CURVE.n)
        val shared = CURVE.curve.decodePoint(phoneKey).multiply(key).normalize().affineXCoord.encoded
        sessionKey = hmac(shared, "sc_key".toByteArray()).copyOf(16)
        macKey = hmac(shared, "sc_mac".toByteArray())
        counter = 0
        var out = withSize(publicKey(key).copyOfRange(1, 33))
        out += withSize(sign(key, out))
        out += withSize(sign(authentikey, out))
        if (isV16) out += withSize(publicKey(authentikey).copyOfRange(1, 33))
        return out
    }

    private fun runInner(name: String, command: ByteArray): ByteArray {
        val data = command.copyOfRange(5, 5 + command[4])
        if (name == "SETUP") return setUp(data)
        if (!isSetUp) throw Refused(0x9C04)
        return when (name) {
            "PIN" -> {
                if (data.size !in 4..16) throw Refused(0x9C0F)
                if (pinTries == 0) throw Refused(0x9C0C)
                pinChecks++
                if (!data.contentEquals(pin)) {
                    pinOk = false
                    pinTries--
                    throw Refused(0x63C0 + pinTries)
                }
                pinTries = 5
                pinOk = true
                ByteArray(0)
            }
            // Checks the old PIN by itself, and forgets the PIN check of this tap. The same in every version.
            "CHANGE" -> {
                val old = data.copyOfRange(1, 1 + data[0])
                val new = data.copyOfRange(2 + old.size, 2 + old.size + data[1 + old.size])
                check(data.size == 2 + old.size + new.size) { "Wrong length" }
                if (pinTries == 0) throw Refused(0x9C0C)
                if (new.size !in 4..16) throw Refused(0x9C0F)
                pinOk = false
                if (!old.contentEquals(pin)) {
                    pinTries--
                    throw Refused(0x63C0 + pinTries)
                }
                if (!liesAboutChange) pin = new
                pinTries = 5
                ByteArray(0)
            }
            // Up to 0.15 the data is only the PUK, without a size. From 0.16-0.1 it has sizes and a new PIN.
            "UNBLOCK" -> {
                if (pinTries != 0) throw Refused(0x9C03)
                val code = if (isV16) data.copyOfRange(1, 1 + data[0]) else data
                val new = if (isV16) data.copyOfRange(2 + code.size, 2 + code.size + data[1 + code.size]) else null
                if (new != null) check(data.size == 2 + code.size + new.size) { "Wrong length" }
                if (pukTries == 0) throw Refused(0x9C0C)
                if (!code.contentEquals(puk)) {
                    pukTries--
                    throw Refused(0x63C0 + pukTries)
                }
                pinTries = 5
                pukTries = 5
                if (cutOffInUnblock) {
                    cutOffInUnblock = false
                    gone = true
                    throw IOException("Card lost")
                }
                if (new != null && !liesAboutChange) pin = new
                ByteArray(0)
            }
            "RESET" -> {
                if (!isV16) throw Refused(0x6D00)
                if (command[2] != 0xAA.toByte() || command[3] != 0x55.toByte()) throw Refused(0x6A86)
                factoryReset()
                closeSession()
                ByteArray(0)
            }
            // Checks the PIN by itself. It does not ask if the PIN was checked before.
            "IMPORT" -> {
                needPin()
                if (hasSeed) throw Refused(0x9C17)
                if (command[2].toInt() !in 16..64 || data.size < command[2]) throw Refused(0x6700)
                importSeed(data.copyOf(command[2].toInt()).also { if (damagesSeed) it[0]++ })
                val key = withSize(publicKey(authentikey).copyOfRange(1, 33))
                key + withSize(sign(authentikey, key))
            }
            "REMOVE" -> {
                val size = command[2].toInt()
                if (data.size < size) throw Refused(0x6700)
                if (size !in 4..16) throw Refused(0x9C0F)
                if (pinTries == 0) throw Refused(0x9C0C)
                if (!data.copyOf(size).contentEquals(pin)) {
                    pinOk = false
                    pinTries--
                    throw Refused(0x63C0 + pinTries)
                }
                pinTries = 5
                if (!hasSeed) throw Refused(0x9C14)
                if (has2FA) throw Refused(if (data.size < size + 20) 0x6700 else 0x9C0B)
                eraseSeed()
                pinOk = false
                ByteArray(0)
            }
            "SET LABEL" -> {
                needPin()
                if (data[0] !in 0..64) throw Refused(0x6700)
                check(data.size == 1 + data[0]) { "Wrong length" }
                label = data.copyOfRange(1, data.size)
                ByteArray(0)
            }
            "LABEL" -> {
                needPin()
                byteArrayOf(label.size.toByte()) + label
            }
            "KEY" -> {
                needPin()
                if (!hasSeed) throw Refused(0x9C14)
                val path = data.toList().chunked(4) { it.fold(0) { sum, byte -> (sum shl 8) or (byte.toInt() and 0xFF) } }
                if (path.size != command[2].toInt() || path.size > 10) throw Refused(0x9C0F)
                pathsRead += path
                val (key, chain) = derive(changesPath(path))
                lastKey = key
                val out = changesChain(path, chain) + withSize(publicKey(key).copyOfRange(1, 33))
                val signed = out + withSize(sign(key, out))
                signed + withSize(sign(authentikey, signed))
            }
            "SIGN" -> {
                needPin()
                val key = lastKey ?: throw Refused(0x9C0F)
                if (command[2] != 0xFF.toByte()) throw Refused(0x9C10)
                if (data.size < 32) throw Refused(0x6700)
                if (has2FA) throw Refused(0x6700)
                hashesSigned += data.toList()
                // Real cards give the higher form about half of the time.
                changesSignature(TestSeed.sign(key, data, isHigh = hashesSigned.size % 2 == 1))
            }
            "CERTIFICATE" -> {
                if (!knowsCertificates) throw Refused(0x6D00)
                if (!isV16) needPin()
                if (command[3] == 1.toByte()) {
                    byteArrayOf((certificateBytes.size shr 8).toByte(), certificateBytes.size.toByte())
                } else {
                    val start = number(data, 0)
                    certificateBytes.copyOfRange(start, start + number(data, 2))
                }
            }
            "CHALLENGE" -> {
                if (!knowsCertificates) throw Refused(0x6D00)
                if (!isV16) needPin()
                val own = ByteArray(32).also(random::nextBytes)
                own + withSize(sign(asksGenuineCard?.let(::privateKey) ?: authentikey, "Challenge:".toByteArray() + own + data))
            }
            else -> throw Refused(0x6D00)
        }
    }

    private fun setUp(data: ByteArray): ByteArray {
        if (isSetUp) throw Refused(0x9C07)
        var at = 0
        fun next(size: Int) = data.copyOfRange(at, at + size).also { at += size }
        fun code() = next(next(1)[0].toInt()).also { if (it.size !in 4..16) throw Refused(0x9C0F) }
        val start = code()
        // v0.16 ignores the start PIN. The others check it, and count each wrong one.
        if (!isV16) {
            if (pinTries == 0) throw Refused(0x9C0C)
            if (!start.contentEquals(pin)) {
                pinTries--
                throw Refused(0x63C0 + pinTries)
            }
        }
        val tries = next(2)
        val newPin = code()
        val newPuk = code()
        next(2)
        code()
        code()
        check(data.size - at == 7) { "Wrong length" }
        pin = newPin
        pinTries = tries[0].toInt()
        if (cutOffInSetUp) {
            cutOffInSetUp = false
            gone = true
            throw IOException("Card lost")
        }
        puk = newPuk
        pukTries = oldPukLimit ?: tries[1].toInt()
        isSetUp = true
        pinOk = false
        return ByteArray(0)
    }

    /** Private key and chain code at [path], as BIP32 describes it. */
    private fun derive(path: List<Int>) = master.derive(path.map { PathStep(it and Int.MAX_VALUE, it < 0) })

    private fun needPin() {
        if (!pinOk) throw Refused(0x9C06)
    }

    private fun decrypt(command: ByteArray): ByteArray? {
        val key = sessionKey ?: return null
        val size = number(command, 21)
        val signed = command.copyOfRange(5, 23 + size)
        val mac = command.copyOfRange(25 + size, 45 + size)
        val newCounter = number(command, 17) * 65536 + number(command, 19)
        if (!hmac(macKey, signed).contentEquals(mac) || newCounter % 2 != 1 || newCounter <= counter) return null
        counter = newCounter + 1
        return aes(Cipher.DECRYPT_MODE, key, command.copyOfRange(5, 21), command.copyOfRange(23, 23 + size))
    }

    private fun encrypt(data: ByteArray): ByteArray {
        val iv = ByteArray(16).also(random::nextBytes)
        return iv + withSize(aes(Cipher.ENCRYPT_MODE, sessionKey!!, iv, data))
    }

    companion object {
        val V12 = AppletVersion(0, 12, 0, 4)
        val V12_5 = AppletVersion(0, 12, 0, 5)
        val V15 = AppletVersion(0, 15, 0, 1)
        val V16 = AppletVersion(0, 16, 0, 2)
        val VERSIONS = listOf(V12, V12_5, V15, V16)

        /** The versions that can have a certificate. */
        val WITH_CERTIFICATE = VERSIONS - V12

        private val START_PIN = "Muscle00".toByteArray()
        private val NAMES = mapOf(
            0x2A to "SETUP", 0x6C to "IMPORT",
            0x42 to "PIN", 0x44 to "CHANGE", 0x46 to "UNBLOCK", 0x77 to "REMOVE", 0x7A to "SIGN", 0xFD to "RESET", 0x3D to "LABEL", 0x6D to "KEY", 0x93 to "CERTIFICATE", 0x9A to "CHALLENGE",
        )
        val CURVE = ECNamedCurveTable.getParameterSpec("secp256k1")!!
        private val DOMAIN = ECDomainParameters(CURVE.curve, CURVE.g, CURVE.n, CURVE.h)

        // Test vector 1 of BIP32: seed 00 01 02 ... 0f, published fingerprint 3442193E.
        val SEED = ByteArray(16) { it.toByte() }
        const val FINGERPRINT = "3442193E"

        fun privateKey(words: String): BigInteger =
            BigInteger(1, MessageDigest.getInstance("SHA-256").digest("Miftah test: $words".toByteArray())).mod(CURVE.n)

        fun publicKey(key: BigInteger): ByteArray = CURVE.g.multiply(key).getEncoded(false)

        fun sign(key: BigInteger, message: ByteArray): ByteArray {
            val signer = ECDSASigner(HMacDSAKCalculator(SHA256Digest()))
            signer.init(true, ECPrivateKeyParameters(key, DOMAIN))
            val parts = signer.generateSignature(MessageDigest.getInstance("SHA-256").digest(message))
            return DERSequence(parts.map { ASN1Integer(it) }.toTypedArray()).encoded
        }

        private fun hmac512(key: ByteArray, data: ByteArray) =
            Mac.getInstance("HmacSHA512").run { init(SecretKeySpec(key, "HmacSHA512")); doFinal(data) }

        private fun hmac(key: ByteArray, data: ByteArray) =
            Mac.getInstance("HmacSHA1").run { init(SecretKeySpec(key, "HmacSHA1")); doFinal(data) }

        private fun aes(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray) =
            Cipher.getInstance("AES/CBC/PKCS5Padding").run {
                init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                doFinal(data)
            }

        private fun withSize(data: ByteArray) = byteArrayOf((data.size shr 8).toByte(), data.size.toByte()) + data
        private fun number(data: ByteArray, at: Int) = (data[at].toInt() and 0xFF) * 256 + (data[at + 1].toInt() and 0xFF)
        private fun sw(value: Int) = byteArrayOf((value shr 8).toByte(), value.toByte())
    }
}
