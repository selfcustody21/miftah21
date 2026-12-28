// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.PublishedKeys.hex
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PsbtTest {
    private class Example(val kind: String, val name: String, val data: ByteArray)

    private val examples = javaClass.getResource("/psbt/bip174.txt")!!.readText().lines()
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line -> line.split("|").let { Example(it[0], it[1], hex(it[2])) } }

    private fun example(start: String) = examples.first { it.name.startsWith(start) }.data
    private val vaultPayment = example("PSBT with one P2SH-P2WSH input of a 2-of-2 multisig")
    private val twoInputs = example("PSBT with one P2PKH input and one P2SH-P2WPKH input both")

    private fun problem(data: ByteArray) = (Psbt.parse(data) as? PsbtResult.Invalid)?.problem
    private fun read(data: ByteArray) = (Psbt.parse(data) as PsbtResult.Valid).psbt

    private fun field(key: String, value: String) =
        ByteWriter().sizedBytes(hex(key)).sizedBytes(hex(value)).result()

    /** Writes a payment with one more entry in one of its parts: 0 is global, then inputs, then outputs. */
    private fun with(data: ByteArray, part: Int, key: String, value: String): ByteArray {
        val psbt = read(data)
        val writer = ByteWriter().bytes("psbt".toByteArray() + 0xFF.toByte())
        (listOf(psbt.global) + psbt.inputs + psbt.outputs).forEachIndexed { at, fields ->
            for (field in fields.all) writer.sizedBytes(field.key).sizedBytes(field.value)
            if (at == part) writer.bytes(field(key, value))
            writer.size(0)
        }
        return writer.result()
    }

    @Test
    fun officialInvalidExamples() {
        val invalid = examples.filter { it.kind == "invalid" }
        assertEquals(20, invalid.size)
        for (example in invalid) {
            val isOther = example.name.startsWith("Network transaction")
            val expected = if (isOther) PaymentProblem.NOT_A_PAYMENT else PaymentProblem.NOT_VALID
            assertEquals(example.name, expected, problem(example.data))
        }
    }

    @Test
    fun officialValidExamplesStayTheSameByteForByte() {
        val valid = examples.filter { it.kind != "invalid" }
        for (example in valid) {
            // A payment that spends nothing cannot be signed, so Miftah21 does not read it.
            if (example.name.contains("0 inputs")) {
                assertEquals(example.name, PaymentProblem.NOT_VALID, problem(example.data))
            } else {
                assertArrayEquals(example.name, example.data, read(example.data).bytes)
            }
        }
        assertEquals(14, valid.size)
    }

    @Test
    fun readsWhatIsInside() {
        val psbt = read(vaultPayment)
        assertEquals(1, psbt.transaction.inputs.size)
        assertEquals(199_908_000L, psbt.transaction.outputs.single().amount)
        assertEquals(1, psbt.inputs[0].allOf(InputField.SIGNATURE).size)
        val claims = psbt.inputs[0].claims(InputField.KEY)
        assertEquals(listOf("b4a6ba67", "b4a6ba67"), claims.map { it.fingerprint })
        assertEquals(listOf("0'/0'/4'", "0'/0'/5'"), claims.map { it.path.joinToString("/") })
        assertEquals("Psbt", psbt.toString())
    }

    /** The previous payment has SegWit signatures, which are not part of its hash. */
    @Test
    fun theHashOfThePreviousPaymentFits() {
        val psbt = read(twoInputs)
        val previous = Transaction.read(psbt.inputs[0].value(InputField.PREVIOUS_PAYMENT)!!, isSigned = true)
        assertTrue(psbt.transaction.inputs[0].spends.isFrom(previous))
        val segwit = read(example("PSBT with one P2PKH input. Outputs are empty"))
        val signed = Transaction.read(segwit.inputs[0].value(InputField.PREVIOUS_PAYMENT)!!, isSigned = true)
        assertTrue(segwit.transaction.inputs[0].spends.isFrom(signed))
        assertTrue(!psbt.transaction.inputs[0].spends.isFrom(signed))
    }

    @Test
    fun entriesThatChangeTheMeaningAreRefused() {
        val input = mapOf(
            PaymentProblem.NEW_VERSION to 0x0E..0x12, PaymentProblem.TAPROOT to 0x13..0x18,
            PaymentProblem.SPECIAL to (0x09..0x0D) + (0x1A..0x20),
        )
        for ((expected, types) in input) for (type in types) {
            assertEquals("input $type", expected, problem(with(vaultPayment, 1, "%02x".format(type), "00")))
        }
        for (type in 0x02..0x06) assertEquals(PaymentProblem.NEW_VERSION, problem(with(vaultPayment, 0, "%02x".format(type), "00")))
        for (type in 0x07..0x09) assertEquals(PaymentProblem.SPECIAL, problem(with(vaultPayment, 0, "%02x".format(type), "00")))
        for (type in 0x03..0x04) assertEquals(PaymentProblem.NEW_VERSION, problem(with(vaultPayment, 2, "%02x".format(type), "00")))
        for (type in 0x09..0x0A) assertEquals(PaymentProblem.SPECIAL, problem(with(vaultPayment, 2, "%02x".format(type), "00")))
        assertEquals(PaymentProblem.NEW_VERSION, problem(with(vaultPayment, 0, "fb", "02000000")))
        assertEquals(PaymentProblem.NOT_VALID, problem(with(vaultPayment, 0, "fb", "02")))
        assertEquals(null, problem(with(vaultPayment, 0, "fb", "00000000")))
    }

    @Test
    fun unknownEntriesStay() {
        for (part in 0..2) for (key in listOf("fc05aabbccddee00", "f0", "7711")) {
            val data = with(vaultPayment, part, key, "0102030405")
            assertArrayEquals(data, read(data).bytes)
        }
    }

    @Test
    fun noEntryTwiceAndNothingAfterTheEnd() {
        assertEquals(PaymentProblem.NOT_VALID, problem(with(with(vaultPayment, 1, "f0", "01"), 0, "f0", "01").let { with(it, 1, "f1", "00") + 0 }))
        val twice = read(vaultPayment).let { psbt ->
            val doubled = PsbtFields(psbt.inputs[0].all + PsbtField(hex("f0"), hex("01")) + PsbtField(hex("f0"), hex("02")))
            psbt.withInputs(listOf(doubled)).bytes
        }
        assertEquals(PaymentProblem.NOT_VALID, problem(twice))
        assertEquals(PaymentProblem.NOT_VALID, problem(vaultPayment + 0))
    }

    /** Cut off at every place, and every byte changed: never a crash, and never something half read. */
    @Test
    fun damagedDataNeverCrashes() {
        for (data in listOf(vaultPayment, twoInputs)) {
            for (size in data.indices) assertTrue(Psbt.parse(data.copyOf(size)) is PsbtResult.Invalid)
            for (at in data.indices) for (change in listOf(1, 0x80, 0xFF)) {
                val changed = data.copyOf().also { it[at] = (it[at].toInt() xor change).toByte() }
                (Psbt.parse(changed) as? PsbtResult.Valid)?.let { assertArrayEquals(changed, it.psbt.bytes) }
            }
        }
        val random = Random(1)
        repeat(20_000) { Psbt.parse("psbt".toByteArray() + 0xFF.toByte() + random.nextBytes(random.nextInt(200))) }
    }

    private fun payment(inputs: List<Pair<Int, Long>>, amounts: List<Long>, script: String = "", version: Long = 2): ByteArray {
        val tx = ByteWriter().number(version, 4).size(inputs.size)
        for ((hash, number) in inputs) tx.bytes(ByteArray(32) { hash.toByte() }).number(number, 4).sizedBytes(hex(script)).number(0xFFFFFFFF, 4)
        tx.size(amounts.size)
        for (amount in amounts) tx.number(amount, 8).sizedBytes(hex("0014" + "11".repeat(20)))
        return ByteWriter().bytes("psbt".toByteArray() + 0xFF.toByte())
            .bytes(field("00", tx.number(0, 4).result().joinToString("") { "%02x".format(it) }))
            .bytes(ByteArray(1 + inputs.size + amounts.size)).result()
    }

    @Test
    fun limits() {
        val most = 21_000_000L * 100_000_000L
        assertEquals(null, problem(payment(listOf(1 to 0L), listOf(most))))
        assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L), listOf(most + 1))))
        assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L), listOf(most, 1))))
        assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L), listOf(-1))))
        assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L, 1 to 0L), listOf(1))))
        assertEquals(null, problem(payment(listOf(1 to 0L, 1 to 1L), listOf(1))))
        assertEquals(null, problem(payment(List(100) { it to 0L }, List(100) { 1L })))
        assertEquals(PaymentProblem.TOO_LARGE, problem(payment(List(101) { it to 0L }, listOf(1))))
        assertEquals(PaymentProblem.TOO_LARGE, problem(payment(listOf(1 to 0L), List(101) { 1L })))
        assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L), listOf(1), script = "51")))
        for (version in listOf(0L, 4L, 0xFFFFFFFF)) {
            assertEquals(PaymentProblem.NOT_VALID, problem(payment(listOf(1 to 0L), listOf(1), version = version)))
        }
        val full = with(vaultPayment, 0, "f0", "00".repeat(Psbt.MAX_LENGTH - vaultPayment.size - 7))
        assertEquals(Psbt.MAX_LENGTH, full.size)
        assertEquals(null, problem(full))
        assertEquals(PaymentProblem.TOO_LARGE, problem(full + 0))
    }

    /** A length in more bytes than needed gives two ways to write the same thing. */
    @Test
    fun lengthsHaveOneForm() {
        assertEquals(0xFDL, ByteReader(hex("fdfd00")).size())
        for (text in listOf("fdfc00", "feffff0000", "ffffffffff00000000")) {
            assertTrue(text, runCatching { ByteReader(hex(text)).size() }.exceptionOrNull() is BadData)
        }
        for (size in listOf(0, 0xFC, 0xFD, 0xFFFF, 0x10000)) assertEquals(size.toLong(), ByteReader(ByteWriter().size(size).result()).size())
    }

    private fun scan(codes: Sequence<String>): PsbtResult {
        val reader = AnimatedPsbt()
        return codes.take(10_000).firstNotNullOf { reader.add(it) as? PsbtScan.Finished }.result
    }

    @Test
    fun animatedQrCodes() {
        for (data in listOf(vaultPayment, twoInputs)) {
            for (type in listOf("crypto-psbt", "psbt", "bytes")) {
                val ur = UR.fromBytes(type, data)
                // The sizes of Sparrow, and the smallest, first and largest one of Bitcoin Keeper.
                for (density in SparrowCodes.DENSITIES + listOf(10, 100, 200)) {
                    val result = scan(SparrowCodes.parts(ur, density).drop(1))
                    assertArrayEquals(data, (result as PsbtResult.Valid).psbt.bytes)
                }
                assertArrayEquals(data, (scan(sequenceOf(UREncoder.encode(ur).uppercase())) as PsbtResult.Valid).psbt.bytes)
            }
        }
    }

    @Test
    fun otherQrCodes() {
        fun first(text: String) = (scan(sequenceOf(text)) as PsbtResult.Invalid).problem
        assertEquals(PaymentProblem.NOT_A_PAYMENT, first("bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, first("B\$ZX0100AA"))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, first(UREncoder.encode(UR.fromBytes("crypto-output", ByteArray(20)))))
        assertEquals(PaymentProblem.NOT_A_PAYMENT, first(UREncoder.encode(UR.fromBytes("bytes", "wsh(...)".toByteArray()))))
        assertEquals(PaymentProblem.SECRET, first(UREncoder.encode(UR.fromBytes("crypto-seed", ByteArray(16)))))
        // Not exactly one byte string.
        for (cbor in listOf("60", "4501", "450102030405ff", "5b0000000000000001ff", "5affffffff00", "a0")) {
            assertEquals(PaymentProblem.NOT_VALID, first(UREncoder.encode(UR("crypto-psbt", hex(cbor)))))
        }
        val large = UR.fromBytes("crypto-psbt", ByteArray(Psbt.MAX_LENGTH + 1))
        assertEquals(PaymentProblem.TOO_LARGE, first(SparrowCodes.parts(large, 1000).first()))
        val one = SparrowCodes.parts(UR.fromBytes("psbt", vaultPayment), 50).take(20).toList()
        val other = SparrowCodes.parts(UR.fromBytes("psbt", twoInputs), 50).take(20).toList()
        val mixed = one.zip(other).flatMap { listOf(it.first, it.second) }
        assertEquals(PsbtResult.Invalid(PaymentProblem.MIXED), scan(mixed.asSequence()))
    }
}
