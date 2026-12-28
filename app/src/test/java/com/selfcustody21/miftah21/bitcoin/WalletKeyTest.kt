// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WalletKeyTest {
    private val path = WalletType.SINGLE_TAPROOT.path(0)
    private val xpub = PublishedKeys.BIP86_XPUB
    private fun key() = WalletKey.of("73C5DA0A", path, xpub)!!

    @Test
    fun fingerprintIsInSmallLetters() {
        assertEquals("[73c5da0a/86'/0'/0']$xpub", key().text)
    }

    @Test
    fun clearForgetsTheKey() {
        val key = key()
        key.clear()
        assertNull(key.text)
    }

    @Test
    fun keyStaysOutOfLogs() = assertEquals("WalletKey", key().toString())

    @Test
    fun anythingThatDoesNotFitIsRefused() {
        assertNotNull(WalletKey.of("73c5da0a", path, xpub))
        for (fingerprint in listOf("", "73c5da0", "73c5da0ab", "73c5da0g")) {
            assertNull(WalletKey.of(fingerprint, path, xpub))
        }
        // Another depth or another last step.
        for (other in listOf("m/84'/0'", "m/84'/0'/1'", "m/84'/0'/0", "m/84'/0'/0'/0")) {
            assertNull(other, WalletKey.of("73c5da0a", (KeyPath.parse(other) as PathResult.Valid).path, xpub))
        }
        for (bad in listOf("", xpub.dropLast(1), xpub + "1", "0" + xpub.drop(1), PublishedKeys.BIP84_ZPUB, PublishedKeys.BIP49_UPUB)) {
            assertNull(bad, WalletKey.of("73c5da0a", path, bad))
        }
        // One wrong letter anywhere is found.
        for (at in xpub.indices) {
            val wrong = if (xpub[at] == '2') '3' else '2'
            assertNull("$at", WalletKey.of("73c5da0a", path, xpub.replaceRange(at, at + 1, "$wrong")))
        }
    }

    @Test
    fun qrCodeReadsBackExactly() {
        for (text in PublishedKeys.EXPECTED_TEXTS.values) assertEquals(text, read(QrCode.of(text)))
        // The longest text that Miftah21 can export.
        val longest = "[73c5da0a" + "/2147483647'".repeat(10) + "]" + xpub
        assertEquals(longest, read(QrCode.of(longest)))
    }

    private fun read(qr: QrCode): String {
        val square = 4
        val side = (qr.size + 2 * QrCode.MARGIN) * square
        val pixels = IntArray(side * side) { at ->
            val x = at % side / square - QrCode.MARGIN
            val y = at / side / square - QrCode.MARGIN
            val isInside = x in 0 until qr.size && y in 0 until qr.size
            if (isInside && qr.isDark(x, y)) 0x000000 else 0xFFFFFF
        }
        assertFalse(qr.size > 97)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))).text
    }
}
