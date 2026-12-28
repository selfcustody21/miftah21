// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.LegacyURDecoder
import com.sparrowwallet.hummingbird.LegacyUREncoder
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/** How a wallet app puts a payment or a vault into QR codes. It says nothing about what is inside. */
enum class QrType {
    /** "ur:...", version 2, in one code or animated. */
    UR,

    /** "B$...", in one code or animated. */
    BBQR,

    /** "ur:...", version 1, in one code or animated. */
    OLD_UR,

    /** "p1of5 ...": pieces of a text. */
    TEXT_PARTS,

    /** One code with the text: Base64 for a payment, or what the wallet app writes for a vault. */
    TEXT,

    /** One code with a payment in hex. */
    HEX,
}

/** What one more QR code brought. */
sealed interface QrScan {
    /** [read] of [total] are known. [again]: how many of them were seen once more, when that is needed. */
    data class Parts(val read: Int, val total: Int, val again: Int = 0) : QrScan
    data class Text(val type: QrType, val text: String) : QrScan

    /** [name] of the content: from "ur:", or the letter of BBQr. */
    class Data(val type: QrType, val name: String, val data: ByteArray) : QrScan
    data class Failed(val problem: PartProblem) : QrScan
}

/**
 * Recognises the type of every QR code and puts its parts together. Two types, or two codes of one type, are never put
 * together. [files]: the letters of BBQr that are wanted.
 */
class QrParts(private val types: Set<String>, private val files: Set<Char>, private val maxLength: Int, private val maxParts: Int) {
    private var ur = AnimatedParts(types, maxLength, maxParts)
    private var pieces: Pieces? = null
    private var started: QrType? = null
    private var changes = 0

    /** Null when [text] is damaged and nothing was read before. */
    fun add(text: String): QrScan? {
        val type = typeOf(text)
        // A plain text is a whole code. Whoever reads it decides if it is of any use, see [ignore].
        if (type == QrType.TEXT) return QrScan.Text(type, text)
        if (started != null && started != type) onOtherCode()?.let { return it }
        started = type
        return when (type) {
            QrType.BBQR -> bbqr(text)
            QrType.OLD_UR -> oldUr(text)
            QrType.TEXT_PARTS -> textPart(text)
            else -> when (val scan = ur.add(text)) {
                is PartScan.Parts -> QrScan.Parts(scan.read, scan.total)
                is PartScan.Whole -> QrScan.Data(QrType.UR, scan.type, scan.data)
                is PartScan.Failed -> QrScan.Failed(scan.problem)
                null -> null
            }
        }
    }

    /**
     * For a text that is of no use. While parts of another code are read it is ignored, and what is known so far comes
     * back. Null: nothing was read before.
     */
    fun ignore(): QrScan? {
        val known = known() ?: return null
        return onOtherCode(isForgotten = false) ?: known
    }

    private fun known(): QrScan.Parts? = pieces?.scan ?: ur.known?.let { QrScan.Parts(it.read, it.total) }

    private fun onOtherCode(isForgotten: Boolean = true): QrScan? {
        if (isForgotten) {
            ur = AnimatedParts(types, maxLength, maxParts)
            pieces = null
        }
        return if (++changes > AnimatedParts.MAX_CHANGES) QrScan.Failed(PartProblem.MIXED) else null
    }

    /**
     * Plain pieces of one text, without mixtures. [about]: what is the same in every piece.
     *
     * [isChecked]: there is a checksum over everything. Without one, every piece must come once more after all are
     * known, and must be the same. So a code that changes in the middle of the scan is always found.
     */
    private class Pieces(val about: String, val total: Int, private val isChecked: Boolean) {
        private val all = sortedMapOf<Int, String>()
        private val again = mutableSetOf<Int>()
        val isWhole get() = all.size == total && (total == 1 || isChecked || again.size == total)
        var length = 0
            private set
        val scan get() = QrScan.Parts(all.size, total, again.size)
        val texts get() = all.values.toList()

        /** False when this place already has another piece. */
        fun add(at: Int, piece: String): Boolean {
            val before = all.putIfAbsent(at, piece)
            if (before != null && before != piece) return false
            if (before == null) length += piece.length
            if (all.size == total && !isChecked) again += at
            return true
        }
    }

    /** Null when all pieces are there. */
    private fun collect(about: String, at: Int, total: Int, piece: String, isChecked: Boolean, letters: Int): QrScan? {
        if (total > maxParts || piece.length > letters) return QrScan.Failed(PartProblem.TOO_LARGE)
        var now = pieces?.takeIf { it.about == about && it.total == total }
        if (now == null || !now.add(at, piece)) {
            if (pieces != null) onOtherCode()?.let { return it }
            now = Pieces(about, total, isChecked).also { it.add(at, piece) }
            pieces = now
        }
        return when {
            now.length > letters -> QrScan.Failed(PartProblem.TOO_LARGE)
            now.isWhole -> null
            else -> now.scan
        }
    }

    private fun bbqr(text: String): QrScan? {
        val (encoding, file, count, place, piece) = BBQR.matchEntire(text)?.destructured ?: return known()
        val total = count.toInt(36)
        val at = place.toInt(36)
        if (at >= total) return known()
        when (file.single()) {
            in files -> Unit
            FINISHED -> return QrScan.Failed(PartProblem.FINISHED)
            PAYMENT -> return QrScan.Failed(PartProblem.PAYMENT)
            else -> return QrScan.Failed(PartProblem.OTHER_KIND)
        }
        // Every part has whole bytes, and only the last one may be shorter.
        val block = if (encoding == "H") 2 else 8
        if (at < total - 1 && piece.length % block != 0) return known()
        collect("$encoding$file", at, total, piece, isChecked = false, maxLength * 2 + block)?.let { return it }
        val parts = pieces!!.texts
        val isRight = parts.dropLast(1).all { it.length == parts[0].length } && parts.last().length <= parts[0].length
        val packed = (if (isRight) parts.joinToString("") else null)?.let { if (encoding == "H") hex(it) else Base32.decode(it) }
            ?: return QrScan.Failed(PartProblem.DAMAGED)
        if (encoding != "Z") return data(file, packed)
        return when (val size = inflate(packed)) {
            is ByteArray -> data(file, size)
            else -> QrScan.Failed(size as PartProblem)
        }
    }

    private fun data(file: String, data: ByteArray) =
        if (data.size > maxLength) QrScan.Failed(PartProblem.TOO_LARGE) else QrScan.Data(QrType.BBQR, file, data)

    /** The bytes, or the [PartProblem]. A few packed bytes can hold very many, so it stops at the limit. */
    private fun inflate(packed: ByteArray): Any {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(packed)
            val out = ByteArray(maxLength + 1)
            var size = 0
            while (!inflater.finished()) {
                val more = inflater.inflate(out, size, out.size - size)
                size += more
                if (size > maxLength) return PartProblem.TOO_LARGE
                if (more == 0 && !inflater.finished()) return PartProblem.DAMAGED
            }
            if (inflater.remaining > 0) PartProblem.DAMAGED else out.copyOf(size)
        } catch (_: DataFormatException) {
            PartProblem.DAMAGED
        } finally {
            inflater.end()
        }
    }

    /** The library calls these classes old, because the QR type is old. It checks the digest over everything. Before that, all parts must have the same one. */
    @Suppress("DEPRECATION")
    private fun oldUr(text: String): QrScan? {
        val small = text.lowercase()
        val (name, place, count, digest, piece) = OLD_UR.matchEntire(small)?.destructured ?: return known()
        if (name in AnimatedParts.SECRETS) return QrScan.Failed(PartProblem.SECRET)
        if (name !in types) return QrScan.Failed(PartProblem.OTHER_KIND)
        val at = place.ifEmpty { "1" }.toInt()
        val total = count.ifEmpty { "1" }.toInt()
        if (at !in 1..total) return known()
        // Five bits in each letter.
        collect("$name/$digest", at, total, piece, isChecked = digest.isNotEmpty(), maxLength * 2)?.let { return it }
        val parts = pieces!!.texts
        val one = "ur:$name/" + (if (digest.isEmpty()) "" else "$digest/") + parts[0]
        val whole = if (total == 1) listOf(one) else parts.mapIndexed { i, part -> "ur:$name/${i + 1}of$total/$digest/$part" }
        return try {
            val data = LegacyURDecoder.decode(whole.toTypedArray()).cborBytes
            if (data.size > maxLength) QrScan.Failed(PartProblem.TOO_LARGE) else QrScan.Data(QrType.OLD_UR, name, data)
        } catch (_: UR.InvalidTypeException) {
            QrScan.Failed(PartProblem.OTHER_KIND)
        } catch (_: RuntimeException) {
            // The library has no other answer for a wrong checksum.
            QrScan.Failed(PartProblem.DAMAGED)
        }
    }

    private fun textPart(text: String): QrScan? {
        val (place, count, piece) = TEXT_PART.matchEntire(text)?.destructured ?: return known()
        val at = place.toInt()
        val total = count.toInt()
        if (at !in 1..total) return known()
        return collect("", at, total, piece, isChecked = false, maxLength * 2 + 10) ?: QrScan.Text(QrType.TEXT_PARTS, pieces!!.texts.joinToString(""))
    }

    companion object {
        private const val FINISHED = 'T'
        private const val PAYMENT = 'P'
        private val BBQR = Regex("B\\$([H2Z])([A-Z])([0-9A-Z]{2})([0-9A-Z]{2})([0-9A-Z]+)")
        private const val BC32 = "[ac-hj-np-z02-9]"
        private val OLD_UR = Regex("ur:([a-z0-9-]{1,40})/(?:(?:([0-9]{1,5})of([0-9]{1,5})/)?($BC32{58})/)?($BC32+)")
        private val TEXT_PART = Regex("p([0-9]{1,4})of([0-9]{1,4}) (.+)", RegexOption.DOT_MATCHES_ALL)
        private val HEX = Regex("(?:[0-9a-fA-F]{2})+")

        fun typeOf(text: String): QrType = when {
            text.startsWith("B$") -> QrType.BBQR
            TEXT_PART.matches(text) -> QrType.TEXT_PARTS
            !AnimatedParts.isPart(text) -> QrType.TEXT
            // The letters of version 2 are never digits. In version 1, a text without any digit is too rare to happen.
            !AnimatedParts.isNew(text) && OLD_UR.matches(text.lowercase()) -> QrType.OLD_UR
            else -> QrType.UR
        }

        internal fun hex(text: String): ByteArray? =
            if (HEX.matches(text)) ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() } else null
    }
}

/** RFC 4648, without the "=" at the end. */
internal object Base32 {
    private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun encode(data: ByteArray): String = buildString {
        for (from in data.indices step 5) {
            val size = minOf(5, data.size - from)
            val bits = (0 until 5).fold(0L) { all, i -> (all shl 8) or if (i < size) (data[from + i].toLong() and 0xFF) else 0 }
            repeat((size * 8 + 4) / 5) { append(LETTERS[((bits shr (35 - it * 5)) and 31).toInt()]) }
        }
    }

    /** Null when a letter is wrong, or when the letters are not whole bytes. */
    fun decode(text: String): ByteArray? {
        if (text.length % 8 in listOf(1, 3, 6)) return null
        val out = ByteWriter()
        var bits = 0
        var count = 0
        for (letter in text) {
            val value = LETTERS.indexOf(letter)
            if (value < 0) return null
            bits = ((bits shl 5) or value) and 0xFFF
            count += 5
            if (count >= 8) {
                count -= 8
                out.bytes(byteArrayOf((bits shr count).toByte()))
            }
        }
        return out.result().takeIf { bits and ((1 shl count) - 1) == 0 }
    }
}

/** Writes a signed payment as every [QrType]. */
internal object QrWriter {
    /** More would take too long to show. */
    private const val MOST_PARTS = 500
    private const val SMALLEST_PART = 10

    /** How many letters fit in one code that a phone can still read. */
    private const val ONE_TEXT = 1_200
    private const val ONE_HEX = 1_800

    /** Empty when it does not fit. */
    @Suppress("DEPRECATION")
    fun parts(data: ByteArray, type: QrType, size: QrSize): List<String> {
        val length = maxOf(size.partLength, data.size / MOST_PARTS + 1)
        return when (type) {
            QrType.UR -> {
                val encoder = UREncoder(UR.fromBytes(AnimatedPsbt.OLD_NAME, data), length, SMALLEST_PART, 0)
                List(encoder.seqLen) { encoder.nextPart().uppercase() }
            }
            QrType.BBQR -> {
                // Whole blocks of 5 bytes, which are 8 letters.
                val pieces = Base32.encode(data).chunked((length + 4) / 5 * 8)
                pieces.mapIndexed { at, piece -> "B$2P${number(pieces.size)}${number(at)}$piece" }
            }
            QrType.OLD_UR -> LegacyUREncoder(UR.fromBytes("bytes", data), length * 8 / 5).encode().map { it.uppercase() }
            QrType.TEXT_PARTS -> {
                val pieces = base64(data).chunked((length + 2) / 3 * 4)
                pieces.mapIndexed { at, piece -> "p${at + 1}of${pieces.size} $piece" }
            }
            QrType.TEXT -> listOf(base64(data)).filter { it.length <= ONE_TEXT }
            QrType.HEX -> listOf(data.joinToString("") { "%02X".format(it) }).filter { it.length <= ONE_HEX }
        }
    }

    private fun base64(data: ByteArray): String = java.util.Base64.getEncoder().encodeToString(data)

    private fun number(value: Int) = value.toString(36).uppercase().padStart(2, '0')
}
