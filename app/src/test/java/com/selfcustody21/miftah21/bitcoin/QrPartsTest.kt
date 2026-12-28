// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.LegacyUREncoder
import com.sparrowwallet.hummingbird.UR
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every type of QR code, with right and with bad data. The codes are made here, by the rules that each type has. */
@Suppress("DEPRECATION")
class QrPartsTest {
    private val payment = javaClass.getResource("/psbt/bip174.txt")!!.readText().lines()
        .filter { it.startsWith("valid|") }.map { QrParts.hex(it.substringAfterLast("|").trim())!! }
        .maxBy { it.size }
    private val vault = javaClass.getResource("/address/vaults.txt")!!.readText().lines()
        .map { it.substringBefore("|") }.first { it.startsWith("wsh(") }

    private fun number(value: Int) = value.toString(36).uppercase().padStart(2, '0')

    private fun pack(data: ByteArray): ByteArray = ByteArrayOutputStream().also { out ->
        DeflaterOutputStream(out, Deflater(9, true)).use { it.write(data) }
    }.toByteArray()

    private fun bbqr(data: ByteArray, encoding: Char, file: Char = 'P', letters: Int = 80): List<String> {
        val text = when (encoding) {
            'H' -> data.joinToString("") { "%02X".format(it) }
            'Z' -> Base32.encode(pack(data))
            else -> Base32.encode(data)
        }
        val pieces = text.chunked(letters)
        return pieces.mapIndexed { at, piece -> "B$$encoding$file${number(pieces.size)}${number(at)}$piece" }
    }

    private fun parts(text: String, size: Int = 60) =
        text.chunked(size).let { all -> all.mapIndexed { at, piece -> "p${at + 1}of${all.size} $piece" } }

    private fun old(data: ByteArray, name: String = "bytes", size: Int = 90) =
        LegacyUREncoder(UR.fromBytes(name, data), size).encode().toList()

    /** Every type that a wallet app can use for a payment. */
    private fun ways(data: ByteArray): Map<QrType, List<List<String>>> {
        val base64 = Base64.getEncoder().encodeToString(data)
        val hex = data.joinToString("") { "%02x".format(it) }
        return mapOf(
            QrType.UR to listOf("crypto-psbt", "psbt", "bytes").flatMap { name ->
                listOf(NunchukCodes.parts(UR.fromBytes(name, data), 100), listOf(com.sparrowwallet.hummingbird.UREncoder.encode(UR.fromBytes(name, data))))
            },
            QrType.BBQR to "H2Z".flatMap { listOf(bbqr(data, it), bbqr(data, it, letters = 8_000)) },
            QrType.OLD_UR to listOf("crypto-psbt", "bytes").flatMap { listOf(old(data, it), old(data, it, 9_000), old(data, it).map(String::uppercase)) },
            QrType.TEXT_PARTS to listOf(parts(base64), parts(hex)),
            QrType.TEXT to listOf(listOf(base64), listOf(" $base64\n")),
            QrType.HEX to listOf(listOf(hex), listOf(hex.uppercase())),
        )
    }

    private fun shown(codes: List<String>, start: Int = 0) = generateSequence(start) { (it + 1) % codes.size }.map(codes::get)

    private fun scan(codes: Sequence<String>): PsbtScan.Finished {
        val reader = AnimatedPsbt()
        return codes.take(3_000).firstNotNullOf { reader.add(it) as? PsbtScan.Finished }
    }

    private fun problem(codes: Sequence<String>) = (scan(codes).result as PsbtResult.Invalid).problem
    private fun problem(codes: List<String>) = problem(shown(codes))

    private fun scanVault(codes: List<String>): VaultResult {
        val reader = AnimatedVault()
        return shown(codes).take(3_000).firstNotNullOf { reader.add(it) as? VaultScan.Finished }.result
    }

    private fun assertPayment(expected: ByteArray, type: QrType, scan: PsbtScan.Finished) {
        assertEquals(type, scan.type)
        assertArrayEquals(expected, (scan.result as PsbtResult.Valid).psbt.bytes)
    }

    @Test
    fun everyTypeOfPayment() {
        val ways = ways(payment)
        assertEquals(QrType.entries.toSet(), ways.keys)
        for ((type, all) in ways) for (codes in all) {
            for (start in codes.indices) assertPayment(payment, type, scan(shown(codes, start)))
            // Pictures come many times, and some are missed.
            for (seed in 1..10) {
                val random = Random(seed)
                val seen = shown(codes, random.nextInt(codes.size)).filter { random.nextInt(10) > 2 }
                assertPayment(payment, type, scan(seen.flatMap { code -> List(1 + random.nextInt(4)) { code } }))
                assertPayment(payment, type, scan(generateSequence { codes[random.nextInt(codes.size)] }))
            }
        }
    }

    @Test
    fun everyTypeOfVault() {
        val expected = (Vault.parse(vault) as VaultResult.Valid).vault
        val data = vault.toByteArray()
        val ways = listOf(listOf(vault), parts(vault), old(data), NunchukCodes.parts(UR.fromBytes("bytes", data))) +
            "H2Z".flatMap { listOf(bbqr(data, it, 'U'), bbqr(data, it, 'U', 8_000)) } +
            "H2Z".map { bbqr(NunchukCodes.text(expected).toByteArray(), it, 'U') } +
            listOf(old(NunchukCodes.output(expected).cborBytes).let { LegacyUREncoder(NunchukCodes.output(expected), 90).encode().toList() })
        for (codes in ways) assertTrue(codes[0].take(10), expected.isSame((scanVault(codes) as VaultResult.Valid).vault))
    }

    /** Published with BBQr (public domain): a real scan by its authors. */
    @Test
    fun aRealBbqrScan() {
        val codes = javaClass.getResource("/bbqr/real-scan.txt")!!.readText().trim().lines()
        assertEquals(8, codes.size)
        val reader = QrParts(emptySet(), setOf('U'), 16_384, 512)
        val data = shown(codes).take(20).firstNotNullOf { reader.add(it) as? QrScan.Data }
        assertEquals("U", data.name)
        assertTrue(String(data.data).startsWith("#"))
        assertEquals(VaultResult.Invalid(VaultProblem.ANIMATED), scanVault(codes))
    }

    /** RFC 4648. */
    @Test
    fun base32() {
        val published = listOf("" to "", "f" to "MY", "fo" to "MZXQ", "foo" to "MZXW6", "foob" to "MZXW6YQ", "fooba" to "MZXW6YTB", "foobar" to "MZXW6YTBOI")
        for ((plain, text) in published) {
            assertEquals(text, Base32.encode(plain.toByteArray()))
            assertArrayEquals(plain.toByteArray(), Base32.decode(text))
        }
        for (wrong in listOf("M", "MZX", "MZXW6Y", "M1", "mzxq", "MZ", "MZXQ====")) assertNull(wrong, Base32.decode(wrong))
        val data = Random(1).nextBytes(1_003)
        assertArrayEquals(data, Base32.decode(Base32.encode(data)))
    }

    /** The kind that Miftah21 refuses with a text that says what it is. */
    @Test
    fun otherContent() {
        assertEquals(PaymentProblem.FINISHED, problem(bbqr(payment, 'Z', 'T')))
        assertEquals(VaultResult.Invalid(VaultProblem.PAYMENT), scanVault(bbqr(payment, 'Z', 'T')))
        assertEquals(VaultResult.Invalid(VaultProblem.PAYMENT), scanVault(bbqr(payment, 'Z')))
        for (file in "UJCBX") assertEquals(PaymentProblem.NOT_A_PAYMENT, problem(bbqr(payment, '2', file)))
        for (file in "JCBX") assertEquals(VaultResult.Invalid(VaultProblem.ANIMATED), scanVault(bbqr(vault.toByteArray(), '2', file)))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, problem(bbqr(vault.toByteArray(), 'Z')))
        val key = "xprv9s21ZrQH143K3QTDL4LXw2F7HEK3wJUD2nW2nRk4stbPy6cq3jPPqjiChkVvvNKmPGJxWUtg6LnF5kejMRNNU3TGtRBeJgk33yuGBxrMPHi"
        for (codes in listOf(bbqr(key.toByteArray(), 'Z'), parts(key), old(key.toByteArray()), listOf(key))) {
            assertEquals(PaymentProblem.SECRET, problem(codes))
        }
        assertEquals(PaymentProblem.SECRET, problem(old(ByteArray(16), "crypto-seed")))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, problem(old(ByteArray(16), "crypto-account")))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, problem(listOf("hello")))
    }

    /** A small code can hold a very large content. */
    @Test
    fun packedDataThatGrows() {
        val huge = bbqr(ByteArray(200_000_000), 'Z', letters = 4_000)
        assertTrue(huge.size < 100)
        val before = System.nanoTime()
        assertEquals(PaymentProblem.TOO_LARGE, problem(huge))
        assertTrue("It must stop at the limit", System.nanoTime() - before < 3_000_000_000)
        assertEquals(VaultResult.Invalid(VaultProblem.TOO_LARGE), scanVault(bbqr(ByteArray(AnimatedVault.MAX_LENGTH + 1), 'Z', 'U')))
        // The largest one is still read.
        assertEquals(VaultResult.Invalid(VaultProblem.ANIMATED), scanVault(bbqr(ByteArray(AnimatedVault.MAX_LENGTH), 'Z', 'U')))
    }

    @Test
    fun tooLarge() {
        val data = Random(1).nextBytes(AnimatedVault.MAX_LENGTH + 1)
        val large = listOf(
            bbqr(data, '2', 'U', 800), bbqr(data, 'H', 'U', 800), bbqr(data, 'Z', 'U', 800), old(data, size = 800),
            listOf("B$2UZZ00AAAAAAAA"), listOf("B$2UE900AAAAAAAA"),
            parts(Base64.getEncoder().encodeToString(data + data), 800), parts("A".repeat(600 * 5), 5),
        )
        for (codes in large) assertEquals(codes[0].take(12), VaultResult.Invalid(VaultProblem.TOO_LARGE), scanVault(codes))
    }

    /** What is wrong in one code is ignored. The scan goes on, and never gives a wrong payment. */
    @Test
    fun falseNumbersAndLetters() {
        val good = bbqr(payment, '2')
        val total = number(good.size)
        val bad = listOf(
            "B$2P${total}ZZAAAAAAAA", "B$2P$total$total" + "AAAAAAAA", "B$2P0000AAAAAAAA", "B$9P${total}00AAAAAAAA", "B$2P${total}00AAAA",
            "B$2P$total", "B$", "B$2P${total}00aaaaaaaa", "B$2p${total}00AAAAAAAA",
        )
        for (code in bad) {
            assertNull(code, AnimatedPsbt().add(code))
            val reader = AnimatedPsbt().apply { add(good[1]) }
            assertEquals(code, PsbtScan.Parts(1, good.size), reader.add(code))
        }
        for (code in listOf("p0of5 abc", "p6of5 abc", "p1of0 abc", "ur:bytes/0of5/${"q".repeat(58)}/qqqqqqqq", "ur:bytes/9of5/${"q".repeat(58)}/qqqqqqqq")) {
            assertNull(code, AnimatedPsbt().add(code))
        }
        // The last part may not be longer, and the others must all have the same length.
        val uneven = good.toMutableList().also { it[1] = it[1].dropLast(8) }
        assertEquals(PaymentProblem.DAMAGED, problem(uneven))
    }

    /** Each letter of each part, changed. Only the right payment or an error may come out. */
    @Test
    fun changedLetters() {
        val random = Random(5)
        for ((type, all) in ways(payment)) for (codes in all) repeat(60) {
            val at = random.nextInt(codes.size)
            val place = random.nextInt(codes[at].length)
            val letter = (if (codes[at][place].isUpperCase()) ('A'..'Z') else ('a'..'z')).random(random)
            val wrong = codes.toMutableList().also { it[at] = it[at].replaceRange(place, place + 1, "$letter") }
            val reader = AnimatedPsbt()
            val end = shown(wrong).take(codes.size * 4).firstNotNullOfOrNull { reader.add(it) as? PsbtScan.Finished }
            val valid = (end?.result as? PsbtResult.Valid)?.psbt
            // These have a checksum of their own.
            if (valid != null && type in listOf(QrType.UR, QrType.OLD_UR)) assertArrayEquals(payment, valid.bytes)
        }
        // A missing part is never made up.
        for (codes in listOf(bbqr(payment, 'Z'), old(payment), parts(Base64.getEncoder().encodeToString(payment)))) {
            val reader = AnimatedPsbt()
            for (code in shown(codes.drop(1)).take(500)) assertTrue(reader.add(code) is PsbtScan.Parts)
        }
    }

    @Test
    fun differentTypesAndPaymentsAreNeverMixed() {
        val other = payment.copyOf().also { it[60]++ }
        val animated = ways(payment).filterKeys { it != QrType.TEXT && it != QrType.HEX }.mapValues { it.value[0] }
        val second = ways(other).mapValues { it.value[0] }
        for ((type, codes) in animated) for ((otherType, others) in second) {
            if (otherType == QrType.TEXT || otherType == QrType.HEX) continue
            // Both at once.
            val size = minOf(codes.size, others.size)
            val turns = (0 until size).flatMap { listOf(codes[it], others[it]) }
            assertEquals("$type $otherType", PaymentProblem.MIXED, problem(turns))
            // The code changes in the middle, before the first one is complete.
            // Animated "ur:" codes have more parts than needed.
            val needed = if (type == QrType.UR) codes.size / 2 else codes.size
            for (half in 1 until needed) {
                val end = scan(codes.take(half).asSequence() + shown(others, minOf(half, others.size - 1)))
                (end.result as? PsbtResult.Valid)?.let { assertArrayEquals("$type $otherType $half", other, it.psbt.bytes) }
            }
        }
        // Two pieces are different, and the code changes between them.
        val far = payment.copyOf().also { it[60]++; it[it.size - 9]++ }
        for (all in listOf(bbqr(payment, '2') to bbqr(far, '2'), parts(Base64.getEncoder().encodeToString(payment)) to parts(Base64.getEncoder().encodeToString(far)))) {
            for (half in 1 until all.first.size * 2 - 1) {
                val end = scan(shown(all.first).take(half) + shown(all.second, half % all.second.size))
                val read = (end.result as PsbtResult.Valid).psbt.bytes
                // The first one only if all of it was read before the change.
                assertTrue("$half", read.contentEquals(far) || half >= all.first.size && read.contentEquals(payment))
            }
        }
        // Another QR code on the table does not matter.
        val reader = AnimatedPsbt()
        val codes = bbqr(payment, 'Z')
        reader.add(codes[0])
        assertEquals(PsbtScan.Parts(1, codes.size), reader.add("https://example.com"))
        assertNotNull(shown(codes).take(codes.size * 3).firstNotNullOfOrNull { reader.add(it) as? PsbtScan.Finished }?.result as? PsbtResult.Valid)
    }

    @Test
    fun writtenAndReadBack() {
        for (data in listOf(payment, payment.copyOf(400))) for (type in QrType.entries) for (size in QrSize.entries) {
            val codes = QrWriter.parts(data, type, size)
            assertTrue(codes.isNotEmpty())
            if (data === payment) assertPayment(payment, type, scan(shown(codes)))
            if (type == QrType.BBQR) assertTrue(codes.all { it.startsWith("B$2P") && it.all { letter -> letter in "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:" } })
        }
        val large = ByteArray(Psbt.MAX_LENGTH)
        assertEquals(emptyList<String>(), QrWriter.parts(large, QrType.TEXT, QrSize.SMALL))
        assertEquals(emptyList<String>(), QrWriter.parts(large, QrType.HEX, QrSize.SMALL))
        for (type in listOf(QrType.UR, QrType.BBQR, QrType.TEXT_PARTS, QrType.OLD_UR)) {
            assertTrue("$type", QrWriter.parts(large, type, QrSize.SMALL).size in 2..510)
        }
    }
}
