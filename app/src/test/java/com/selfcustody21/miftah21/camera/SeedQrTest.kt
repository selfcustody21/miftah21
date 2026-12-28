// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.google.zxing.ReaderException
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel as DecoderLevel
import com.google.zxing.qrcode.decoder.Version
import java.lang.reflect.InvocationTargetException
import java.util.Random
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.AddressResult
import com.selfcustody21.miftah21.bitcoin.AnimatedPsbt
import com.selfcustody21.miftah21.bitcoin.AnimatedVault
import com.selfcustody21.miftah21.bitcoin.BlueWalletCodes
import com.selfcustody21.miftah21.bitcoin.NunchukCodes
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.preview.SamplePayment
import com.selfcustody21.miftah21.bitcoin.SparrowCodes
import com.selfcustody21.miftah21.bitcoin.EnglishWords
import com.selfcustody21.miftah21.bitcoin.SeedPhrase
import com.selfcustody21.miftah21.bitcoin.SeedQr
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** From a picture of a QR code to the words. The nine examples are the official ones from SeedSigner. */
class SeedQrTest {
    private class Vector(line: String) {
        private val parts = line.split("|")
        val text = parts[0]
        val words = text.split(" ").map(EnglishWords.all::indexOf).toIntArray()
        val digits = parts[1]
        val bytes = parts[2].chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private val vectors = javaClass.getResource("/seedqr/vectors.txt")!!.readText().trim().lines().map(::Vector)

    /** Draws a QR code like a camera would see it: gray, with a wide border. */
    private fun scan(
        text: String,
        turned: Boolean = false,
        level: ErrorCorrectionLevel = ErrorCorrectionLevel.L,
        wanted: QrKind = QrKind.SEED,
        width: Int = 640,
        height: Int = 480,
        vault: AnimatedVault = AnimatedVault(),
        payment: AnimatedPsbt = AnimatedPsbt(),
    ): QrFound? {
        val matrix = Encoder.encode(text, level, mapOf(EncodeHintType.MARGIN to 4)).matrix
        val dot = (height - 80) / (matrix.width + 8)
        val light = ByteArray(width * height) { at ->
            val x = (at % width - 60) / dot - 4
            val y = (at / width - 40) / dot - 4
            val dark = x in 0 until matrix.width && y in 0 until matrix.width &&
                (if (turned) matrix.get(y, matrix.width - 1 - x) else matrix.get(x, y)).toInt() == 1
            (if (dark) 40 else 200).toByte()
        }
        return QrFrame.read(light, width, height, wanted, vault, payment).also {
            assertTrue("The picture is not wiped", light.all { point -> point == 0.toByte() })
        }
    }

    private fun bytes(data: ByteArray) = String(data, Charsets.ISO_8859_1)

    @Test
    fun officialExamplesInAllThreeForms() {
        assertEquals(9, vectors.size)
        for (vector in vectors) for (text in listOf(vector.digits, bytes(vector.bytes), vector.text)) for (turned in listOf(false, true)) {
            assertArrayEquals(vector.text, vector.words, (scan(text, turned) as QrFound.Seed).words)
            assertTrue(SeedPhrase.hasRightChecksum(vector.words))
        }
    }

    @Test
    fun plainWordsMayHaveCapitalsAndLines() {
        val vector = vectors.first()
        for (text in listOf(vector.text.uppercase(), vector.text.replace(" ", "\n") + "\n", "  " + vector.text.replace(" ", "\r\n"))) {
            assertArrayEquals(vector.words, (scan(text) as QrFound.Seed).words)
        }
    }

    @Test
    fun anyOtherQrCodeIsNotASeed() {
        val vector = vectors.first()
        val others = listOf(
            "https://example.org", "1234", "bitcoin:bc1qexample",
            // Text with the size of a CompactSeedQR.
            "sixteen letters!", "exactly 32 letters are in here!!",
            vector.text.substringBeforeLast(" "), vector.text + " zoo", vector.text.replace("attack", "attak"),
            vector.text.replace("attack", "atta"), "2048" + vector.digits.drop(4), vector.digits.dropLast(4), vector.digits + "0000",
            bytes(vector.bytes.copyOf(31)), bytes(vector.bytes + 1), bytes(vector.bytes.copyOf(20)),
        )
        for (other in others) assertEquals(other, QrFound.Other, scan(other))
    }

    @Test
    fun anAddress() {
        val address = "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"
        for (text in listOf(address, address.uppercase(), "bitcoin:$address?amount=0.5", "BITCOIN:${address.uppercase()}")) {
            val found = scan(text, wanted = QrKind.ADDRESS) as QrFound.Address
            assertEquals(address, (found.result as AddressResult.Valid).address.text)
        }
        // Of a seed, nothing is kept but the reason.
        for (seed in listOf(vectors[0].text, vectors[0].digits, bytes(vectors[0].bytes))) {
            assertEquals(QrFound.Address(AddressResult.Invalid(AddressProblem.NOT_VALID)), scan(seed, wanted = QrKind.ADDRESS))
        }
        assertEquals(QrFound.Other, scan(address))
    }

    /** A large QR code, in the largest picture that the camera gives. */
    @Test
    fun aVault() {
        val lines = javaClass.getResource("/address/vaults.txt")!!.readText().lines().filter { it.startsWith("wsh(") }
        for (text in listOf(lines[0], lines[4]).map { it.substringBefore("|") }) {
            val found = scan(text, wanted = QrKind.VAULT, width = 1280, height = 960) as QrFound.OfVault
            assertTrue((found.result as VaultResult.Valid).vault.hasChecksum)
            assertEquals(QrFound.Other, scan(text, width = 1280, height = 960))
        }
        assertEquals(QrFound.OfVault(VaultResult.Invalid(VaultProblem.NOT_A_VAULT)), scan(vectors[0].text, wanted = QrKind.VAULT))
    }

    /** Several pictures of an animated code, each with a whole QR code in it. */
    @Test
    fun anAnimatedVault() {
        val lines = javaClass.getResource("/address/vaults.txt")!!.readText().lines().filter { it.startsWith("wsh(") }
        val expected = (Vault.parse(lines[4].substringBefore("|")) as VaultResult.Valid).vault
        for (density in SparrowCodes.DENSITIES) {
            val parts = AnimatedVault()
            val found = SparrowCodes.parts(SparrowCodes.output(expected).toUR(), density)
                .map { scan(it.uppercase(), wanted = QrKind.VAULT, width = 1280, height = 960, vault = parts) }.take(100)
                .onEach { assertTrue("$density", it is QrFound.Parts || it is QrFound.OfVault) }
                .firstNotNullOf { it as? QrFound.OfVault }
            assertTrue("$density", (found.result as VaultResult.Valid).vault.isSame(expected))
        }
    }

    /** Both kinds of Nunchuk, and its text in one large code. */
    @Test
    fun aVaultFromNunchukAndBlueWallet() {
        val line = javaClass.getResource("/address/vaults.txt")!!.readText().lines().first { it.startsWith("wsh(") }
        val expected = (Vault.parse(line.substringBefore("|")) as VaultResult.Valid).vault
        val codes = listOf(NunchukCodes.legacy(expected), NunchukCodes.output(expected)).map(NunchukCodes::parts) +
            listOf(listOf(NunchukCodes.text(expected)), BlueWalletCodes.setup(expected))
        for (code in codes) {
            val parts = AnimatedVault()
            val found = code.map { scan(it, wanted = QrKind.VAULT, width = 1280, height = 960, vault = parts) }
                .firstNotNullOf { it as? QrFound.OfVault }
            assertTrue((found.result as VaultResult.Valid).vault.isSame(expected))
        }
    }

    /** The three sizes that Miftah21 itself shows, read by Miftah21's own camera code. */
    @Test
    fun animatedPayments() {
        val sample = SamplePayment.many
        val signed = sample.review.approval.finish(sample.signatures)!!
        for (size in QrSize.entries) {
            val parts = AnimatedPsbt()
            val found = signed.parts(size).map { scan(it, wanted = QrKind.PAYMENT, width = 1280, height = 960, payment = parts) }
            assertTrue("$size $found", found.dropLast(1).all { it is QrFound.Parts })
            val psbt = ((found.last() as QrFound.OfPayment).result as PsbtResult.Valid).psbt
            assertArrayEquals(signed.payment.psbt.bytes, psbt.bytes)
        }
        assertEquals(QrFound.OfPayment(PsbtResult.Invalid(PaymentProblem.NOT_A_PAYMENT)), scan("hello", wanted = QrKind.PAYMENT))
    }

    /** A code whose corners can be seen but not its content, such as between two pictures of an animated code, and noise. */
    @Test
    fun unreadablePictures() {
        val random = Random(8)
        val text = "UR:CRYPTO-PSBT/3-22/" + String(CharArray(200) { 'A' + random.nextInt(26) })
        val matrix = Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.MARGIN to 4)).matrix
        val (width, height) = 640 to 480
        val dot = 5
        repeat(60) { round ->
            // The three corners stay, and more and more of the rest is something else.
            val changed = Array(matrix.height) { y ->
                BooleanArray(matrix.width) { x ->
                    val isCorner = (x < 9 && y < 9) || (x >= matrix.width - 9 && y < 9) || (x < 9 && y >= matrix.height - 9)
                    if (!isCorner && random.nextInt(60) < round) random.nextBoolean() else matrix[x, y].toInt() == 1
                }
            }
            for (wanted in QrKind.entries) {
                val light = ByteArray(width * height) { at ->
                    val x = (at % width) / dot - 6
                    val y = (at / width) / dot - 6
                    val isDark = y in changed.indices && x in changed[0].indices && changed[y][x]
                    if (isDark) 20 else 235.toByte()
                }
                QrFrame.read(light, width, height, wanted)
                assertTrue(light.all { it == 0.toByte() })
            }
            assertNull(QrFrame.read(ByteArray(width * height).also(random::nextBytes), width, height, QrKind.VAULT))
        }
    }

    /** The QR library's first reader misses about 1 of 60 codes like these. */
    @Test
    fun noCodeIsMissed() {
        val random = Random(5)
        repeat(300) {
            val text = "UR:CRYPTO-PSBT/3-22/" + String(CharArray(100 + random.nextInt(130)) { 'A' + random.nextInt(26) })
            assertNotNull(text, scan(text, level = ErrorCorrectionLevel.M))
        }
    }

    @Test
    fun aWrongChecksumIsKeptForTheUserToSee() {
        val wrong = "0000".repeat(12)
        val words = (scan(wrong) as QrFound.Seed).words
        assertArrayEquals(IntArray(12), words)
        assertEquals(false, SeedPhrase.hasRightChecksum(words))
    }

    /** Whatever a hostile QR code contains, the QR library may only say that it cannot read it. */
    @Test
    fun hostileContentNeverStopsTheApp() {
        val decode = Class.forName("com.google.zxing.qrcode.decoder.DecodedBitStreamParser").getDeclaredMethod(
            "decode", ByteArray::class.java, Version::class.java, DecoderLevel::class.java, Map::class.java,
        ).apply { isAccessible = true }
        val random = Random(1)
        // The four bits at the start say what comes next: numbers, letters, bytes, Kanji and so on.
        val modes = listOf(0x10, 0x20, 0x30, 0x40, 0x50, 0x70, 0x80, 0x90, 0xD0)
        repeat(50_000) {
            val content = ByteArray(1 + random.nextInt(60)).also(random::nextBytes)
            if (it % 2 == 0) content[0] = (modes[random.nextInt(modes.size)] or random.nextInt(16)).toByte()
            try {
                decode.invoke(null, content, Version.getVersionForNumber(1 + random.nextInt(40)), DecoderLevel.L, null)
            } catch (failure: InvocationTargetException) {
                assertTrue("${failure.targetException}", failure.targetException is ReaderException)
            }
        }
    }

    @Test
    fun aPictureWithoutAQrCode() {
        for (gray in listOf(0, 90, 255)) {
            val light = ByteArray(640 * 480) { gray.toByte() }
            assertNull(QrFrame.read(light, 640, 480, QrKind.SEED))
            assertTrue(light.all { it == 0.toByte() })
        }
    }

    @Test
    fun damagedCodewordsAreRefused() {
        assertNull(SeedQr.read("x", null))
        assertNull(SeedQr.read("x", ByteArray(0)))
        assertNull(SeedQr.read("x", byteArrayOf(0x41, 0x00)))
        // More data after the 16 bytes.
        assertNull(SeedQr.read("x", byteArrayOf(0x41, 0x00) + ByteArray(15) { 1 } + 0x14 + 0x11))
    }

    /** The QR library gives the content as bytes too. They are a seed as well. */
    @Test
    fun theBytesOfTheLibraryAreWiped() {
        val raw = ByteArray(20) { 7 }
        val segments = listOf(ByteArray(16) { 8 }, ByteArray(4) { 9 })
        val result = com.google.zxing.Result("text", raw, null, com.google.zxing.BarcodeFormat.QR_CODE)
        result.putMetadata(com.google.zxing.ResultMetadataType.BYTE_SEGMENTS, segments)
        QrFrame.wipe(result)
        assertTrue((segments + raw).all { bytes -> bytes.all { it == 0.toByte() } })
        QrFrame.wipe(com.google.zxing.Result("text", null, null, com.google.zxing.BarcodeFormat.QR_CODE))
    }
}
