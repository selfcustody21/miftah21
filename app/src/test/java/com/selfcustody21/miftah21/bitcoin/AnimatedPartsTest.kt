// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.selfcustody21.miftah21.camera.Clarity
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.camera.QrFrame
import com.selfcustody21.miftah21.camera.QrKind
import com.sparrowwallet.hummingbird.Bytewords
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.fountain.FountainEncoder
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Payments with the parts, the sizes and the pictures that Nunchuk makes, see [NunchukCodes]. */
class AnimatedPartsTest {
    private val densities = listOf(50, 100, 200, 1000)
    private val payment = Random(7).nextBytes(735)
    private val ur = UR.fromBytes("crypto-psbt", payment)
    private val content = ur.cborBytes

    private fun reader() = AnimatedParts(setOf("crypto-psbt"), Psbt.MAX_LENGTH, AnimatedPsbt.MAX_PARTS)

    /** Nunchuk shows its parts again and again. */
    private fun shown(codes: List<String>, start: Int) = generateSequence(start) { (it + 1) % codes.size }.map(codes::get)

    private fun AnimatedParts.end(codes: Sequence<String>) =
        codes.take(3_000).firstNotNullOf { code -> add(code).takeIf { it !is PartScan.Parts } }

    @Test
    fun everyDensityFromEveryStart() {
        for (density in densities) {
            val codes = NunchukCodes.parts(ur, density)
            for (start in codes.indices) {
                val slow = shown(codes, start).flatMap { code -> List(20) { code } }
                assertArrayEquals("$density $start", content, (reader().end(slow) as PartScan.Whole).data)
            }
        }
    }

    @Test
    fun missedParts() {
        for (density in densities) {
            val codes = NunchukCodes.parts(ur, density)
            for (missed in listOf(10, 20, 30, 40)) for (start in codes.indices) for (seed in 1..10) {
                val random = Random(seed * 1_000 + start)
                val seen = shown(codes, start).filter { random.nextInt(100) >= missed }
                assertArrayEquals("$density $missed $start", content, (reader().end(seen) as PartScan.Whole).data)
            }
        }
    }

    private fun code(number: Long, parts: Int, length: Int, checksum: Long, data: ByteArray): String {
        val body = Bytewords.encode(FountainEncoder.Part(number, parts, length, checksum, data).toCborBytes(), Bytewords.Style.MINIMAL)
        return "ur:crypto-psbt/$number-$parts/$body"
    }

    /** Some app could mix the parts by another rule. Then the plain parts are still right, and they are enough. */
    @Test
    fun wrongMixturesDoNotStopTheScan() {
        val encoder = FountainEncoder(content, 50, 10, 0)
        val parts = List(2 * encoder.seqLen + 1) { encoder.nextPart() }
        val total = encoder.seqLen
        val codes = parts.map {
            // The mixture of the next number, under this number.
            val data = if (it.seqNum <= total) it.data else FountainEncoder(content, 50, 10, it.seqNum + 6).nextPart().data
            code(it.seqNum, total, content.size, it.checksum, data)
        }
        for (start in codes.indices) {
            val slow = shown(codes, start).flatMap { code -> List(20) { code } }
            assertArrayEquals("$start", content, (reader().end(slow) as PartScan.Whole).data)
        }
        // When the plain parts are wrong, there is nothing left to try.
        val wrong = codes.toMutableList().also { it[3] = code(4, total, content.size, parts[0].checksum, ByteArray(parts[0].data.size)) }
        assertEquals(PartScan.Failed(PartProblem.DAMAGED), reader().end(shown(wrong, 0)))
    }

    /** One part that is refused is shown for a second. Before, that alone ended the scan. */
    @Test
    fun refusedPartsAndOtherCodesInBetween() {
        val codes = NunchukCodes.parts(ur, 50)
        val broken = codes.mapIndexed { at, code -> if (at % 5 == 4) code.dropLast(2) + "AA" else code }
        val slow = shown(broken, 9).flatMap { code -> List(40) { code } }
        assertArrayEquals(content, (reader().end(slow) as PartScan.Whole).data)
        val reader = reader()
        reader.add(codes[0])
        assertEquals(PartScan.Parts(1, 15), reader.add("ur:crypto-output/1-9/aeae"))
        assertEquals(PartScan.Failed(PartProblem.OTHER_KIND), reader().add("ur:crypto-output/1-9/aeae"))
        assertNull(reader().add("ur:crypto-psbt/0-1/" + code(0, 1, 9, 5, ByteArray(9)).substringAfterLast("/")))
    }

    @Test
    fun everyByteInLetters() {
        val all = ByteArray(256) { it.toByte() }
        val text = Bytewords.encode(all, Bytewords.Style.MINIMAL)
        assertArrayEquals(all, ByteWords.decode(text))
        for (wrong in listOf("", "ae", "aeaeaeae", text.dropLast(1), text.dropLast(2), text.replaceRange(4, 6, "aa"), "$text ")) {
            assertNull(ByteWords.decode(wrong))
        }
    }

    /** As Nunchuk draws them, in a square camera picture with [noise]. */
    private fun picture(text: String, side: Int, noise: Int, random: Random): ByteArray {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 2, EncodeHintType.CHARACTER_SET to "UTF-8")
        val code: BitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1, hints)
        val width = side * 0.85
        val start = (side - width) / 2
        return ByteArray(side * side) {
            val x = ((it % side - start) / width * code.width).let(Math::floor).toInt()
            val y = ((it / side - start) / width * code.width).let(Math::floor).toInt()
            val light = if (x !in 0 until code.width || y !in 0 until code.width) 120 else if (code.get(x, y)) 45 else 215
            (light + random.nextInt(-noise, noise + 1)).coerceIn(0, 255).toByte()
        }
    }

    @Test
    fun theCameraReadsEveryDensity() {
        val random = Random(3)
        for (density in densities) for (side in listOf(720, 1080, 1440)) for (noise in listOf(3, 14)) {
            val codes = NunchukCodes.parts(ur, density)
            var read = 0
            for (code in codes) {
                val light = picture(code, side, noise, random)
                val found = QrFrame.read(light, side, side, QrKind.PAYMENT)
                assertTrue(light.all { it == 0.toByte() })
                if (found is QrFound.Parts || found is QrFound.OfPayment) read++
            }
            assertTrue("$density $side $noise: $read of ${codes.size}", read * 10 >= codes.size * 8)
        }
    }

    @Test
    fun anUnclearCodeGivesAHintAfterSomeSeconds() {
        val clarity = Clarity()
        val part = QrFound.Parts(1, 2)
        assertNull(clarity.after(null, 0))
        for (time in 100L until 4_000L step 100) assertNull(clarity.after(QrFound.Unclear, time))
        assertEquals(true, clarity.after(QrFound.Unclear, 4_000))
        assertNull(clarity.after(QrFound.Unclear, 5_000))
        assertNull(clarity.after(null, 5_500))
        assertEquals(false, clarity.after(part, 6_000))
        assertNull(clarity.after(part, 20_000))
        // No code at all is no reason for a hint, also when it takes long.
        repeat(100) { assertNull(clarity.after(null, 20_000L + it * 1_000)) }
        assertNull(clarity.after(QrFound.Unclear, 200_000))
    }
}
