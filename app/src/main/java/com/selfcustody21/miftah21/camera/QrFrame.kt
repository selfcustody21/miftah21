// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.ResultMetadataType
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.google.zxing.qrcode.QRCodeReader
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.AddressResult
import com.selfcustody21.miftah21.bitcoin.AnimatedPsbt
import com.selfcustody21.miftah21.bitcoin.AnimatedVault
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.PsbtScan
import com.selfcustody21.miftah21.bitcoin.QrType
import com.selfcustody21.miftah21.bitcoin.SeedQr
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.VaultScan

/** What the camera looks for. */
enum class QrKind { SEED, ADDRESS, VAULT, PAYMENT }

/** What one camera picture shows. */
sealed interface QrFound {
    /** The [words] as numbers. Whoever takes them must wipe them. */
    class Seed(val words: IntArray) : QrFound

    /** A QR code, read as an address. When it is not one, only the reason is kept. */
    data class Address(val result: AddressResult) : QrFound

    /** A QR code, read as a multisig vault. When it is not one, only the reason is kept. */
    data class OfVault(val result: VaultResult) : QrFound

    /** An unsigned payment. When it is not one, only the reason is kept. */
    data class OfPayment(val result: PsbtResult, val type: QrType = QrType.UR) : QrFound

    /** One part of an animated QR code. The camera goes on. */
    data class Parts(val read: Int, val total: Int, val again: Int = 0) : QrFound

    /** There is a QR code, but it cannot be read. The camera goes on. */
    data object Unclear : QrFound

    /** A QR code, but not a seed. What it says is not kept. */
    data object Other : QrFound
}

/** Looks for a QR code in one camera picture. No Android code here, so tests can run it. */
object QrFrame {
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    /**
     * [light] is the brightness of each point, row by row. It is always wiped here. The QR library makes a text
     * of the code, which no app can wipe: it is used once, and never kept, shown or logged.
     * [vault] and [payment] remember the parts of an animated code from one picture to the next.
     */
    fun read(
        light: ByteArray, width: Int, height: Int, wanted: QrKind,
        vault: AnimatedVault = AnimatedVault(), payment: AnimatedPsbt = AnimatedPsbt(),
    ): QrFound? {
        val half = halved(light, width, height)
        // Several points of a large picture together have less noise, so the small one is easier to read. Only a very
        // dense code needs all points.
        val bitmaps = listOf(bitmap(half, width / 2, height / 2), bitmap(light, width, height))
        return try {
            val result = decode(bitmaps)
            try {
                orRefused(wanted) { content(result, wanted, vault, payment) }
            } finally {
                wipe(result)
            }
        } catch (_: NotFoundException) {
            null
        } catch (_: ReaderException) {
            QrFound.Unclear
        } catch (_: RuntimeException) {
            // The QR library stumbled over the picture. The next one can be better.
            QrFound.Unclear
        } finally {
            for (bitmap in bitmaps) {
                try {
                    bitmap.blackMatrix.clear()
                } catch (_: ReaderException) {
                    // There was no black and white copy of this picture.
                } catch (_: RuntimeException) {
                    // The same, and the light below is wiped in any case.
                }
            }
            half.fill(0)
            light.fill(0)
        }
    }

    private fun content(result: Result, wanted: QrKind, vault: AnimatedVault, payment: AnimatedPsbt): QrFound = when (wanted) {
        QrKind.SEED -> SeedQr.read(result.text, result.rawBytes)?.let { QrFound.Seed(it) } ?: QrFound.Other
        QrKind.ADDRESS -> QrFound.Address(BitcoinAddress.parse(result.text))
        QrKind.VAULT -> when (val scan = vault.add(result.text)) {
            is VaultScan.Parts -> QrFound.Parts(scan.read, scan.total, scan.again)
            is VaultScan.Finished -> QrFound.OfVault(scan.result)
            null -> QrFound.Unclear
        }
        QrKind.PAYMENT -> when (val scan = payment.add(result.text)) {
            is PsbtScan.Parts -> QrFound.Parts(scan.read, scan.total, scan.again)
            is PsbtScan.Finished -> QrFound.OfPayment(scan.result, scan.type)
            null -> QrFound.Unclear
        }
    }

    /** Anyone can make a QR code. If no reader expected what is in it, it is refused like any other wrong code. */
    internal fun orRefused(wanted: QrKind, read: () -> QrFound): QrFound = try {
        read()
    } catch (_: RuntimeException) {
        when (wanted) {
            QrKind.SEED -> QrFound.Other
            QrKind.ADDRESS -> QrFound.Address(AddressResult.Invalid(AddressProblem.NOT_VALID))
            QrKind.VAULT -> QrFound.OfVault(VaultResult.Invalid(VaultProblem.NOT_SUPPORTED))
            QrKind.PAYMENT -> QrFound.OfPayment(PsbtResult.Invalid(PaymentProblem.NOT_VALID))
        }
    }

    private fun bitmap(light: ByteArray, width: Int, height: Int) =
        BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(light, width, height, 0, 0, width, height, false)))

    /** Four points become one. */
    private fun halved(light: ByteArray, width: Int, height: Int): ByteArray {
        val half = ByteArray((width / 2) * (height / 2))
        var to = 0
        for (y in 0 until height / 2) {
            var at = y * 2 * width
            repeat(width / 2) {
                val sum = (light[at].toInt() and 0xFF) + (light[at + 1].toInt() and 0xFF) +
                    (light[at + width].toInt() and 0xFF) + (light[at + width + 1].toInt() and 0xFF)
                half[to++] = (sum / 4).toByte()
                at += 2
            }
        }
        return half
    }

    /**
     * The first reader misses about 1 of 60 codes, also in a perfect picture, because it takes something inside the
     * code for a corner. In an animated code that part would never be read. The second reader tries other corners.
     * A [NotFoundException] means that there is no code. Any other problem: there is one, but it is not clear.
     */
    private fun decode(bitmaps: List<BinaryBitmap>): Result {
        var problem: ReaderException = NotFoundException.getNotFoundInstance()
        for (bitmap in bitmaps) {
            try {
                return QRCodeReader().decode(bitmap, hints)
            } catch (found: ReaderException) {
                if (found !is NotFoundException) problem = found
            }
        }
        for (bitmap in bitmaps) {
            val found = try {
                QRCodeMultiReader().decodeMultiple(bitmap, hints)
            } catch (_: NotFoundException) {
                continue
            }
            found.drop(1).forEach(::wipe)
            // Empty when it sees the corners of a code but cannot read what is inside.
            found.firstOrNull()?.let { return it }
        }
        throw problem
    }

    /** The library also gives the content as bytes, twice. */
    internal fun wipe(result: Result) {
        result.rawBytes?.fill(0)
        (result.resultMetadata?.get(ResultMetadataType.BYTE_SEGMENTS) as? List<*>)?.forEach { (it as? ByteArray)?.fill(0) }
    }
}
