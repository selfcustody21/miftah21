// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** The black and white squares of a QR code, without the white margin. */
class QrCode private constructor(val size: Int, private val dark: BooleanArray) {
    fun isDark(x: Int, y: Int) = dark[y * size + x]

    companion object {
        /** White squares needed on every side, from the QR standard. */
        const val MARGIN = 4

        /** Medium error correction: still readable with a reflection on the screen. */
        fun of(text: String): QrCode {
            val matrix = Encoder.encode(text, ErrorCorrectionLevel.M).matrix
            return QrCode(matrix.width, BooleanArray(matrix.width * matrix.height) { at ->
                matrix.get(at % matrix.width, at / matrix.width).toInt() == 1
            })
        }
    }
}
