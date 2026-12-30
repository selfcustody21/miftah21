// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.AddressResult
import com.selfcustody21.miftah21.bitcoin.AnimatedPsbt
import com.selfcustody21.miftah21.bitcoin.AnimatedVault
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.PsbtScan
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SeedQr
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.SparrowCodes
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.VaultScan
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.ReadResult
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.SignStep
import com.sparrowwallet.hummingbird.LegacyUREncoder
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Random
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Anyone can make a QR code. Whatever is in it, Miftah21 says that it cannot be used, and goes on. */
class DamagedCodesTest {
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val vault = listOf(anna, ben).joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
        .let { (Vault.parse("wsh(sortedmulti(2,$it))") as VaultResult.Valid).vault }
    private val payment = PaymentMaker(SigningWallet.of(vault)).input(0, 100_000).input(1, 100_000)
        .pay(PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6"), 40_000).change(2, 159_000).bytes()
    private val output = SparrowCodes.output(vault).toUR().cborBytes
    private val card: CardOverview
    private val identity: CardIdentity

    init {
        val read = testReader().read(FakeCard(FakeCard.V12_5, seed = PublishedKeys.ABANDON_SEED).newTap()) as ReadResult.Card
        card = read.overview.copy(masterFingerprint = anna.fingerprint)
        identity = read.identity
    }

    private fun Random.bytes(size: Int) = ByteArray(size).also(::nextBytes)

    /** A few bytes are changed, missing or added. Often it is a small number, because most lengths and types are small. */
    private fun Random.damaged(data: ByteArray): ByteArray {
        var now = data.copyOf()
        repeat(1 + nextInt(3)) {
            if (now.isEmpty()) return now
            val at = nextInt(now.size)
            when (nextInt(6)) {
                0 -> now[at] = nextInt().toByte()
                1 -> now[at] = nextInt(4).toByte()
                2 -> now[at] = (now[at].toInt() xor (1 shl nextInt(8))).toByte()
                3 -> now = now.copyOf(at)
                4 -> now = now.copyOf(at) + bytes(1 + nextInt(4)) + now.copyOfRange(at, now.size)
                else -> now = now.copyOf(at) + now.copyOfRange(minOf(at + 1 + nextInt(8), now.size), now.size)
            }
        }
        return now
    }

    private fun packed(data: ByteArray) = ByteArrayOutputStream().also { out ->
        DeflaterOutputStream(out, Deflater(9, true)).use { it.write(data) }
    }.toByteArray()

    private fun hex(data: ByteArray) = data.joinToString("") { "%02X".format(it) }

    /** The same content in every type of QR code. */
    @Suppress("DEPRECATION")
    private fun codes(name: String, data: ByteArray, file: Char): List<List<String>> {
        val text = Base64.getEncoder().encodeToString(data)
        val half = text.length / 2
        val raw = String(data, Charsets.ISO_8859_1)
        return listOf(
            listOf(text), listOf(hex(data)), listOf(raw), listOf("B\$H${file}0100${hex(data)}"),
            listOf("B\$H${file}0100${hex(packed(data))}"),
            listOf("p1of2 ${text.take(half)}", "p2of2 ${text.drop(half)}", "p1of2 ${text.take(half)}", "p2of2 ${text.drop(half)}"),
            listOf(UREncoder.encode(UR(name, data))), listOf(UREncoder.encode(UR("bytes", data))),
            listOf(UREncoder.encode(UR.fromBytes(name, data))), listOf(UREncoder.encode(UR.fromBytes("bytes", data))),
            LegacyUREncoder(UR(name, data), 200).encode().toList(),
        )
    }

    /** Also what comes after the camera: the pages take what was read. */
    private fun read(codes: List<String>) {
        val vaults = AnimatedVault()
        val payments = AnimatedPsbt()
        for (code in codes) {
            (vaults.add(code) as? VaultScan.Finished)?.let { scan ->
                flow(SignStep.ScanVault(card, identity, good)).onScanned(QrFound.OfVault(scan.result))
            }
            (payments.add(code) as? PsbtScan.Finished)?.let { scan ->
                flow(SignStep.Scan(card, identity)).onScanned(QrFound.OfPayment(scan.result, scan.type))
            }
            BitcoinAddress.parse(code)
            SeedQr.read(code, code.toByteArray(Charsets.ISO_8859_1))?.fill(0)
        }
    }

    private val good = (AnimatedPsbt().add(Base64.getEncoder().encodeToString(payment)) as PsbtScan.Finished)
        .let { (it.result as PsbtResult.Valid).psbt }

    private fun flow(start: SignStep) =
        CardFlow(start = start, inBackground = { it() }, startVaults = listOf(SavedVault("Family", vault)))

    private fun assertRead(codes: List<String>) = try {
        read(codes)
    } catch (problem: Throwable) {
        throw AssertionError("Not refused: ${codes.map { it.take(3_000) }}", problem)
    }

    @Test
    fun theUnchangedCodesAreRight() {
        assertTrue(good.bytes.contentEquals(payment))
        assertTrue((AnimatedVault().add(UREncoder.encode(UR("crypto-output", output))) as VaultScan.Finished).result is VaultResult.Valid)
    }

    /** The form of the code is right, but the network of a key is a number that does not exist. */
    @Test
    fun aVaultWithAnUnknownNetwork() {
        // The tag of the coin, one entry, and its number: 2 is the network, 0 the real one.
        val at = output.toList().windowed(4).indexOfFirst { it.takeLast(2) == listOf<Byte>(2, 0) && it[1] in listOf<Byte>(-95, -94) }
            .let { if (it >= 0) it + 3 else output.toList().windowed(2).indexOf(listOf<Byte>(2, 0)) + 1 }
        // 1 is the network with play money, so this is the right place.
        for ((number, problem) in listOf(1 to VaultProblem.TESTNET, 9 to VaultProblem.NOT_SUPPORTED)) {
            val wrong = output.copyOf().also { it[at] = number.toByte() }
            assertEquals(
                VaultScan.Finished(VaultResult.Invalid(problem)), AnimatedVault().add(UREncoder.encode(UR("crypto-output", wrong))),
            )
        }
    }

    /** Whatever a reader or the library throws: a normal answer, and the same for each kind of code as for any other wrong one. */
    @Test
    fun aReaderThatFails() {
        val notSupported = VaultResult.Invalid(VaultProblem.NOT_SUPPORTED)
        val expected = mapOf(
            QrKind.SEED to QrFound.Other, QrKind.ADDRESS to QrFound.Address(AddressResult.Invalid(AddressProblem.NOT_VALID)),
            QrKind.VAULT to QrFound.OfVault(notSupported), QrKind.PAYMENT to QrFound.OfPayment(PsbtResult.Invalid(PaymentProblem.NOT_VALID)),
        )
        val problems = listOf(
            NullPointerException(), ClassCastException(), IllegalArgumentException(), IllegalStateException(), ArithmeticException(),
            IndexOutOfBoundsException(), NegativeArraySizeException(),
        )
        for (problem in problems) {
            for (kind in QrKind.entries) assertEquals(expected[kind], QrFrame.orRefused(kind) { throw problem })
            assertEquals(notSupported, AnimatedVault.orNotSupported { throw problem })
        }
        // A picture without a size makes the QR library itself fail. It is wiped also then.
        for (kind in QrKind.entries) {
            val light = ByteArray(PIXELS) { 1 }
            assertEquals(QrFound.Unclear, QrFrame.read(light, 0, 0, kind))
            assertTrue(light.all { it == 0.toByte() })
        }
    }

    /** Real pictures of codes with random content, and with wrong dots. */
    @Test
    fun picturesOfDamagedCodes() {
        val random = Random(5)
        val texts = listOf("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", "0000".repeat(11) + "0003", "ur:crypto-output/1-2/", "wsh(sortedmulti(2,[")
        repeat(600) { round ->
            val text = if (round % 2 == 0) String(random.bytes(1 + random.nextInt(60)), Charsets.ISO_8859_1) else texts[random.nextInt(4)]
            val dots = Encoder.encode(text, ErrorCorrectionLevel.L).matrix
            repeat(random.nextInt(12)) { dots.set(random.nextInt(dots.width), random.nextInt(dots.width), random.nextInt(2)) }
            val size = SIDE / (dots.width + 8)
            val light = ByteArray(SIDE * SIDE) { at ->
                val x = (at % SIDE) / size - 4
                val y = (at / SIDE) / size - 4
                if (x in 0 until dots.width && y in 0 until dots.width && dots.get(x, y).toInt() == 1) 40 else 200.toByte()
            }
            for (kind in QrKind.entries) (QrFrame.read(light.copyOf(), SIDE, SIDE, kind) as? QrFound.Seed)?.words?.fill(0)
        }
    }

    @Test
    fun damagedVaults() {
        val random = Random(1)
        repeat(4_000) { assertRead(listOf(UREncoder.encode(UR("crypto-output", random.damaged(output))))) }
        repeat(100) { codes("crypto-output", random.damaged(output), 'U').forEach(::assertRead) }
        val setup = "Name: Family\nPolicy: 2 of 2\nFormat: P2WSH\nDerivation: m/48'/0'/0'/2'\n" +
            vault.keys.joinToString("\n") { "${it.fingerprint}: ${it.xpub}" }
        assertTrue(Vault.parse(setup) is VaultResult.Valid)
        for (text in listOf(vault.descriptor, setup)) repeat(1_000) {
            assertRead(listOf(String(random.damaged(text.toByteArray()), Charsets.ISO_8859_1)))
        }
    }

    @Test
    fun damagedPayments() {
        val random = Random(2)
        repeat(3_000) { assertRead(listOf(Base64.getEncoder().encodeToString(random.damaged(payment)))) }
        repeat(100) { codes("crypto-psbt", random.damaged(payment), 'P').forEach(::assertRead) }
    }

    @Test
    fun damagedAddressesAndSeeds() {
        val random = Random(3)
        val texts = listOf(
            "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", "bitcoin:bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu?amount=0.5&label=a",
            "1BvBMSEYstWetqTFn5Au4m4GFg7xJaNVN2", "3J98t1WpEZ73CNmQviecrnyiWrnqRhWNLy",
            "abandon ".repeat(11) + "about", "0000".repeat(11) + "0003",
        )
        for (text in texts) repeat(1_500) { assertRead(listOf(String(random.damaged(text.toByteArray()), Charsets.ISO_8859_1))) }
    }

    @Test
    fun randomContent() {
        val random = Random(4)
        val starts = listOf(
            "", "ur:", "ur:crypto-output/", "ur:crypto-psbt/", "ur:bytes/", "ur:bytes/1-2/", "ur:bytes/1of2/", "UR:CRYPTO-OUTPUT/", "B$", "B\$2P0200",
            "B\$ZU0100", "B\$HP0201", "p1of1 ", "p1of9999 ", "p0of0 ", "bitcoin:", "bitcoin:?", "bc1", "wsh(", "sh(wsh(sortedmulti(2,[", "addwallet ",
            "Name:", "# derivation:", "seed:", "[", "psbt", "cHNidP8",
        )
        val letters = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ:/$-,()[]<>;*'#&? \n\r\t\u0000\u00ff\u2028"
        repeat(6_000) {
            val more = String(CharArray(random.nextInt(80)) { letters[random.nextInt(letters.length)] })
            assertRead(listOf(starts[random.nextInt(starts.size)] + more))
        }
        repeat(2_000) {
            val data = random.bytes(random.nextInt(60))
            for (name in listOf("crypto-output", "crypto-psbt", "bytes")) if (data.isNotEmpty()) assertRead(listOf(UREncoder.encode(UR(name, data))))
        }
        for (text in listOf("", " ", "\u0000", "a".repeat(8_000), "[".repeat(8_000), "/0'".repeat(2_500))) assertRead(listOf(text))
    }

    /** Things inside of things, and lengths that are not true. */
    @Test
    fun deepAndFalseLengths() {
        val deep = listOf(0x81, 0xA1, 0xC1, 0x9F, 0xBF, 0xD8, 0x5F).map { ByteArray(8_000) { _ -> it.toByte() } }
        val long = listOf("5a7fffffff", "5b7fffffffffffffff", "9a7fffffff", "9b7fffffffffffffff", "ba7fffffff", "7a7fffffff", "5affffffff")
            .map(PublishedKeys::hex)
        for (data in deep + long + long.map { byteArrayOf(0x85.toByte(), 1, 2, 3, 4) + it }) {
            for (name in listOf("crypto-output", "crypto-psbt", "bytes")) {
                assertRead(listOf(UREncoder.encode(UR(name, data))))
                val part = UREncoder.encode(UR(name, data)).substringAfterLast('/')
                assertRead(listOf("ur:$name/1-2/$part"))
            }
        }
    }

    private companion object {
        const val SIDE = 160
        const val PIXELS = 100
    }
}
