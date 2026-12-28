// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** What one more QR code brought. */
sealed interface PsbtScan {
    /** The code has more parts. [read] of [total] are known. */
    data class Parts(val read: Int, val total: Int, val again: Int = 0) : PsbtScan

    /** [type]: how it came. The signed payment goes back in the same way. */
    data class Finished(val result: PsbtResult, val type: QrType = QrType.UR) : PsbtScan
}

/** Reads a payment from one QR code or from the parts of an animated one, of every [QrType]. */
class AnimatedPsbt {
    private val parts = QrParts(setOf(OLD_NAME, NEW_NAME, BYTES), setOf('P'), Psbt.MAX_LENGTH, MAX_PARTS)

    /** Null when [text] is damaged and nothing was read before. */
    fun add(text: String): PsbtScan? = when (val scan = parts.add(text)) {
        is QrScan.Parts -> PsbtScan.Parts(scan.read, scan.total, scan.again)
        is QrScan.Data -> {
            val data = if (scan.type == QrType.BBQR) scan.data else content(scan.data)
            data?.let { payment(it, scan.type) } ?: problem(PaymentProblem.NOT_VALID)
        }
        is QrScan.Text -> text(scan)
        is QrScan.Failed -> problem(
            when (scan.problem) {
                PartProblem.OTHER_KIND, PartProblem.PAYMENT -> PaymentProblem.NOT_A_PAYMENT
                PartProblem.SECRET -> PaymentProblem.SECRET
                PartProblem.DAMAGED -> PaymentProblem.DAMAGED
                PartProblem.MIXED -> PaymentProblem.MIXED
                PartProblem.TOO_LARGE -> PaymentProblem.TOO_LARGE
                PartProblem.FINISHED -> PaymentProblem.FINISHED
            },
        )
        null -> null
    }

    /** A payment in Base64 or hex. Any other text is ignored while the parts of a payment are read. */
    private fun text(scan: QrScan.Text): PsbtScan {
        val text = scan.text.trim()
        val hex = QrParts.hex(text)
        val data = hex ?: base64(text)
        if (data != null && Psbt.isOne(data)) {
            return payment(data, if (hex != null && scan.type == QrType.TEXT) QrType.HEX else scan.type)
        }
        if (Vault.hasSecret(text)) return problem(PaymentProblem.SECRET)
        if (scan.type == QrType.TEXT) (parts.ignore() as? QrScan.Parts)?.let { return PsbtScan.Parts(it.read, it.total, it.again) }
        return problem(PaymentProblem.NOT_A_PAYMENT)
    }

    private fun base64(text: String): ByteArray? = try {
        java.util.Base64.getDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }

    /** The backup of a whole wallet can come in the same kind of QR code. */
    private fun payment(data: ByteArray, type: QrType) = when {
        Psbt.isOne(data) -> PsbtScan.Finished(Psbt.parse(data), type)
        Vault.hasSecret(String(data, Charsets.ISO_8859_1)) -> problem(PaymentProblem.SECRET)
        else -> problem(PaymentProblem.NOT_A_PAYMENT)
    }

    private fun problem(problem: PaymentProblem) = PsbtScan.Finished(PsbtResult.Invalid(problem))

    companion object {
        const val MAX_PARTS = 1_024

        /** The name that wallet apps use now, and the one that replaces it. */
        const val OLD_NAME = "crypto-psbt"
        private const val NEW_NAME = "psbt"
        private const val BYTES = "bytes"

        /** The bytes inside: one CBOR byte string, and nothing after it. Null when it is anything else. */
        private fun content(data: ByteArray): ByteArray? = try {
            val reader = ByteReader(data)
            val first = reader.byte()
            val sizeBytes = when (first) {
                in 0x40..0x57 -> 0
                0x58 -> 1
                0x59 -> 2
                0x5A -> 4
                else -> throw BadData()
            }
            // Here the highest byte comes first.
            val size = if (sizeBytes == 0) (first - 0x40).toLong() else
                (0 until sizeBytes).fold(0L) { sum, _ -> (sum shl 8) or reader.byte().toLong() }
            reader.bytes(size).also { reader.end() }
        } catch (_: BadData) {
            null
        }
    }
}
