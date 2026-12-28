// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import java.io.ByteArrayOutputStream

/** The data does not have the form that it must have. */
internal class BadData : Exception()

/** Reads Bitcoin data from the start to the end. It never reads outside of [data], and never believes a length. */
internal class ByteReader(private val data: ByteArray) {
    private var at = 0
    val left get() = data.size - at

    fun bytes(size: Long): ByteArray {
        if (size < 0 || size > left) throw BadData()
        return data.copyOfRange(at, at + size.toInt()).also { at += size.toInt() }
    }

    fun byte(): Int = bytes(1)[0].toInt() and 0xFF

    /** The next byte, which stays where it is. */
    fun peek(ahead: Int = 0): Int = if (ahead < left) data[at + ahead].toInt() and 0xFF else throw BadData()

    /** The lowest byte comes first. */
    fun number(size: Int): Long = bytes(size.toLong()).foldRight(0L) { byte, sum -> (sum shl 8) or (byte.toLong() and 0xFF) }

    /** A length in 1, 3, 5 or 9 bytes. A longer form than needed is refused, as Bitcoin nodes do. */
    fun size(): Long {
        val first = byte()
        val (bytes, smallest) = when (first) {
            0xFD -> 2 to 0xFDL
            0xFE -> 4 to 0x10000L
            0xFF -> 8 to 0x100000000L
            else -> return first.toLong()
        }
        return number(bytes).also { if (it < smallest) throw BadData() }
    }

    fun sizedBytes() = bytes(size())

    fun end() {
        if (left != 0) throw BadData()
    }
}

internal class ByteWriter {
    private val out = ByteArrayOutputStream()

    fun bytes(data: ByteArray) = apply { out.write(data, 0, data.size) }

    fun number(value: Long, size: Int) = apply { repeat(size) { out.write((value shr (8 * it)).toInt() and 0xFF) } }

    fun size(value: Int) = apply {
        when {
            value < 0xFD -> number(value.toLong(), 1)
            value < 0x10000 -> number(0xFD, 1).number(value.toLong(), 2)
            else -> number(0xFE, 1).number(value.toLong(), 4)
        }
    }

    fun sizedBytes(data: ByteArray) = size(data.size).bytes(data)

    fun result(): ByteArray = out.toByteArray()
}
