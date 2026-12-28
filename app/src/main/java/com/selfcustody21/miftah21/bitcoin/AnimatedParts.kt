// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import co.nstant.`in`.cbor.CborException
import com.selfcustody21.miftah21.about.TestNotes
import com.sparrowwallet.hummingbird.Bytewords
import com.sparrowwallet.hummingbird.ResultType
import com.sparrowwallet.hummingbird.fountain.FountainDecoder
import com.sparrowwallet.hummingbird.fountain.FountainEncoder
import java.util.zip.CRC32

/** What one more part of an encoded QR code ("ur:...") brought. */
sealed interface PartScan {
    /** [read] of [total] are known. */
    data class Parts(val read: Int, val total: Int) : PartScan

    /** Everything is there. [data] is still in CBOR form. */
    class Whole(val type: String, val data: ByteArray) : PartScan
    data class Failed(val problem: PartProblem) : PartScan
}

enum class PartProblem {
    /** A kind that was not asked for. */
    OTHER_KIND,

    /** It holds a seed or a private key. */
    SECRET,
    DAMAGED,

    /** Parts of different codes. */
    MIXED,
    TOO_LARGE,

    /** A finished transaction, where only a payment to sign or a vault is of use. */
    FINISHED,

    /** A payment, where a vault is wanted. */
    PAYMENT,
}

/**
 * Puts the parts of an animated QR code together, with the library. Everything is limited here before the library sees
 * it, because anyone can make a QR code.
 *
 * The first parts are plain pieces of the content. Later ones are mixtures of several pieces, so a scan can start
 * anywhere and miss some. A picture that is damaged or read wrong is ignored. If the content is wrong after mixtures
 * were used, it is put together again from plain pieces only.
 */
class AnimatedParts(private val types: Set<String>, private val maxLength: Int, private val maxParts: Int) {
    /** Every part says to which code it belongs. Parts of different codes are never mixed. */
    private data class Code(val type: String, val parts: Int, val length: Int, val checksum: Long, val partLength: Int)

    private var code: Code? = null
    private var decoder = FountainDecoder()
    private val numbers = mutableSetOf<Long>()
    private val plain = sortedMapOf<Long, FountainEncoder.Part>()
    private var isPlainOnly = false

    /** Pictures of parts that could not be used. */
    private var refused = 0
    private var changes = 0

    /** The camera sees the same picture many times. */
    private var last: String? = null
    private var lastScan: PartScan? = null

    /** Null when [text] is damaged and nothing was read before. */
    fun add(text: String): PartScan? {
        if (text == last) return lastScan
        val before = numbers.size
        return read(text).also {
            if (numbers.size == before && it is PartScan.Parts) refused++
            TestNotes.scanned(numbers.size, refused, isPlainOnly)
            last = text
            lastScan = it
        }
    }

    private fun read(text: String): PartScan? {
        val (type, number, parts, body) = CODE.matchEntire(text.lowercase())?.destructured ?: return progress()
        if (type in SECRETS) return PartScan.Failed(PartProblem.SECRET)
        if (type !in types) return if (code == null) PartScan.Failed(PartProblem.OTHER_KIND) else onOtherCode() ?: progress()
        // Two letters for each byte, and four bytes for the checksum. A part also has a few bytes about itself.
        if (body.length > (maxLength + 100) * 2) return PartScan.Failed(PartProblem.TOO_LARGE)
        val data = ByteWords.decode(body) ?: return progress()
        if (number.isEmpty()) {
            return if (data.size > maxLength) PartScan.Failed(PartProblem.TOO_LARGE) else PartScan.Whole(type, data)
        }
        return try {
            val part = FountainEncoder.Part.fromCborBytes(data)
            if (part.seqNum != number.toLong() || part.seqLen != parts.toInt()) progress() else add(type, part)
        } catch (_: CborException) {
            progress()
        } catch (_: RuntimeException) {
            // The library has no other answer for wrong content.
            progress()
        }
    }

    private fun add(type: String, part: FountainEncoder.Part): PartScan? {
        val size = part.data.size
        if (part.seqLen > maxParts || part.messageLen > maxLength) return PartScan.Failed(PartProblem.TOO_LARGE)
        if (part.seqNum < 1 || size == 0 || part.seqLen != (part.messageLen + size - 1) / size) return progress()
        val now = Code(type, part.seqLen, part.messageLen, part.checksum, size)
        if (code != now) {
            if (code != null) onOtherCode()?.let { return it }
            code = now
            decoder = FountainDecoder()
            numbers.clear()
            plain.clear()
            isPlainOnly = false
        }
        if (numbers.add(part.seqNum)) {
            // Real codes need far fewer. More only fill the memory.
            if (numbers.size > part.seqLen * 4 + 20) return PartScan.Failed(PartProblem.DAMAGED)
            val isPlain = part.seqNum <= part.seqLen
            if (isPlain) plain[part.seqNum] = part
            if (isPlain || !isPlainOnly) decoder.receivePart(part)
        }
        if (decoder.result?.type == ResultType.FAILURE && !isPlainOnly) {
            isPlainOnly = true
            decoder = FountainDecoder()
            plain.values.forEach(decoder::receivePart)
        }
        val result = decoder.result ?: return progress()
        return if (result.type == ResultType.SUCCESS) PartScan.Whole(type, result.data) else PartScan.Failed(PartProblem.DAMAGED)
    }

    /** One picture can be of something else. Many changes mean that two codes are shown at once. */
    private fun onOtherCode() = if (++changes > MAX_CHANGES) PartScan.Failed(PartProblem.MIXED) else null

    /** What was read so far. */
    internal val known: PartScan.Parts? get() = progress()

    private fun progress() = code?.let { PartScan.Parts(decoder.recievedPartIndexes.size, it.parts) }

    companion object {
        const val MAX_CHANGES = 5

        /** They hold a seed or a part of one. */
        internal val SECRETS = setOf("crypto-seed", "seed", "crypto-bip39", "crypto-sskr", "sskr")
        private val CODE = Regex("ur:([a-z0-9-]{1,40})/(?:([0-9]{1,10})-([0-9]{1,6})/)?([a-z]+)")

        /** Version 2, and not the older one. */
        internal fun isNew(text: String) = CODE.matches(text.lowercase())

        fun isPart(text: String) = text.startsWith("ur:", ignoreCase = true)
    }
}

/**
 * The letters inside "ur:...": two for each byte, and at the end a checksum. The library can read them too, but it makes
 * its list of words again for every byte. For one dense QR code that takes too long on a phone.
 */
internal object ByteWords {
    private const val CHECKSUM = 4
    private val values = (0..255).associateBy { Bytewords.encode(byteArrayOf(it.toByte()), Bytewords.Style.MINIMAL).take(2) }

    /** Null when a letter or the checksum is wrong. [text] is in small letters. */
    fun decode(text: String): ByteArray? {
        if (text.length % 2 != 0 || text.length / 2 <= CHECKSUM) return null
        val all = ByteArray(text.length / 2) { (values[text.substring(it * 2, it * 2 + 2)] ?: return null).toByte() }
        val data = all.copyOf(all.size - CHECKSUM)
        val sum = CRC32().apply { update(data) }.value
        val isRight = (0 until CHECKSUM).all { all[data.size + it] == (sum shr (24 - 8 * it)).toByte() }
        return data.takeIf { isRight }
    }
}
