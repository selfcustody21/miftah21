// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.SparrowCodes.DENSITIES
import com.selfcustody21.miftah21.bitcoin.SparrowCodes.parts
import com.sparrowwallet.hummingbird.Bytewords
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import com.sparrowwallet.hummingbird.fountain.FountainEncoder
import com.sparrowwallet.hummingbird.registry.CryptoCoinInfo
import com.sparrowwallet.hummingbird.registry.CryptoHDKey
import com.sparrowwallet.hummingbird.registry.CryptoKeypath
import com.sparrowwallet.hummingbird.registry.CryptoOutput
import com.sparrowwallet.hummingbird.registry.MultiKey
import com.sparrowwallet.hummingbird.registry.ScriptExpression
import com.sparrowwallet.hummingbird.registry.pathcomponent.IndexPathComponent
import com.sparrowwallet.hummingbird.registry.pathcomponent.PairPathComponent
import com.sparrowwallet.hummingbird.registry.pathcomponent.PathComponent
import com.sparrowwallet.hummingbird.registry.pathcomponent.WildcardPathComponent
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedVaultTest {
    private val vaults = javaClass.getResource("/address/vaults.txt")!!.readText().lines()
        .map { it.substringBefore("|") }.filter { it.startsWith("wsh(") || it.startsWith("sh(") }
        .map { (Vault.parse(it) as VaultResult.Valid).vault }
    private val small = vaults[0]
    private val large = vaults.maxBy { it.keys.size }
    private val wsh = ScriptExpression.WITNESS_SCRIPT_HASH
    private val sorted = ScriptExpression.SORTED_MULTISIG

    private fun problem(problem: VaultProblem) = VaultScan.Finished(VaultResult.Invalid(problem))
    private fun one(ur: UR) = AnimatedVault().add(UREncoder.encode(ur))
    private fun one(output: CryptoOutput) = one(output.toUR())

    /** Shows [codes] until the reader ends. */
    private fun AnimatedVault.read(codes: Sequence<String>): VaultScan.Finished =
        codes.take(5_000).firstNotNullOf { add(it) as? VaultScan.Finished }

    private fun assertSame(expected: Vault, scan: VaultScan?) {
        val found = ((scan as VaultScan.Finished).result as VaultResult.Valid).vault
        assertTrue(expected.isSame(found))
        assertTrue(found.hasChecksum)
        for (place in listOf(AddressPlace(false, 0), AddressPlace(true, 7))) {
            assertEquals(VaultKeys(expected).addressAt(place)!!.text, VaultKeys(found).addressAt(place)!!.text)
        }
    }

    @Test
    fun everyVaultInEveryDensity() {
        assertEquals(21, vaults.size)
        for (vault in vaults) {
            val ur = SparrowCodes.output(vault).toUR()
            for (density in DENSITIES) assertSame(vault, AnimatedVault().read(parts(ur, density)))
            assertSame(vault, one(ur))
        }
    }

    /** Capital letters make a smaller QR code, so many apps use them. */
    @Test
    fun capitalLettersAreTheSame() =
        assertSame(small, AnimatedVault().read(parts(SparrowCodes.output(small).toUR(), 80).map { it.uppercase() }))

    @Test
    fun theProgressGrowsToTheEnd() {
        val total = UREncoder(SparrowCodes.output(large).toUR(), 80, 10, 0).seqLen
        val reader = AnimatedVault()
        val steps = parts(SparrowCodes.output(large).toUR(), 80).take(total).map(reader::add).toList()
        assertEquals((1 until total).map { VaultScan.Parts(it, total) }, steps.dropLast(1))
        assertSame(large, steps.last())
    }

    /** Parts are missed, come many times and in any order, as with a real camera. */
    @Test
    fun missingRepeatedAndMovedParts() {
        val ur = SparrowCodes.output(large).toUR()
        val total = UREncoder(ur, 80, 10, 0).seqLen
        for (seed in 1..20) {
            val random = Random(seed)
            val shown = parts(ur, 80).take(total * 6).filter { random.nextInt(3) > 0 }.toList()
            assertSame(large, AnimatedVault().read(shown.flatMap { code -> List(1 + random.nextInt(4)) { code } }.asSequence()))
            assertSame(large, AnimatedVault().read(shown.shuffled(random).asSequence()))
        }
        // The first part never comes. Later parts are mixtures and bring it back.
        assertSame(large, AnimatedVault().read(parts(ur, 80).drop(1)))
        // The same part again and again is no progress, and no error.
        val reader = AnimatedVault()
        val first = parts(ur, 80).first()
        repeat(1_000) { assertEquals(VaultScan.Parts(1, total), reader.add(first)) }
    }

    @Test
    fun differentCodesAreNeverMixed() {
        val one = parts(SparrowCodes.output(small).toUR(), 80).take(40).toList()
        val other = parts(SparrowCodes.output(vaults[4]).toUR(), 80).take(40).toList()
        val otherSize = parts(SparrowCodes.output(small).toUR(), 60).take(40).toList()
        for (second in listOf(other, otherSize)) {
            // Both at once.
            val turns = one.zip(second).flatMap { listOf(it.first, it.second) }
            assertEquals(problem(VaultProblem.MIXED), AnimatedVault().read(turns.asSequence()))
        }
        // First a wrong code, then the right one: the first is forgotten.
        val reader = AnimatedVault()
        val before = reader.add(one[0]) as VaultScan.Parts
        reader.add(one[1])
        assertEquals(1, (reader.add(other[0]) as VaultScan.Parts).read)
        assertEquals(1, before.read)
        assertSame(vaults[4], reader.read(other.drop(1).asSequence()))
        // A vault in a text ends the scan, but any other text is ignored.
        assertEquals(1, (AnimatedVault().apply { add(other[0]) }.add("hello") as VaultScan.Parts).read)
        assertSame(small, AnimatedVault().apply { add(other[0]) }.add(small.descriptor))
    }

    @Test
    fun oneChangedLetterIsNeverUsed() {
        val codes = parts(SparrowCodes.output(small).toUR(), 80).take(12).toList()
        for (at in codes[0].indices) {
            val letter = if (codes[0][at] == 'a') 'b' else 'a'
            val wrong = codes[0].replaceRange(at, at + 1, "$letter")
            val reader = AnimatedVault()
            val result = reader.add(wrong)
            assertTrue("$at", result == null || result is VaultScan.Finished && result.result is VaultResult.Invalid)
        }
        // One damaged picture between good ones changes nothing.
        val reader = AnimatedVault()
        assertNotNull(reader.add(codes[0]))
        assertEquals(1, (reader.add(codes[1].dropLast(2) + "aa") as VaultScan.Parts).read)
        assertSame(small, reader.read(codes.drop(1).asSequence()))
        // Also many damaged ones never stop the scan.
        val patient = AnimatedVault()
        repeat(500) { assertNull(patient.add("ur:crypto-output/1-9/aaaaaaaaaaaaaaa${'a' + it % 26}")) }
        assertSame(small, patient.read(codes.asSequence()))
    }

    private fun part(number: Long, parts: Int, length: Int, checksum: Long, data: ByteArray, type: String = "crypto-output"): String {
        val body = Bytewords.encode(FountainEncoder.Part(number, parts, length, checksum, data).toCborBytes(), Bytewords.Style.MINIMAL)
        return "ur:$type/$number-$parts/$body"
    }

    /** Each part is right alone, but together they are not what the checksum promised. */
    @Test
    fun aWrongPartWithARightChecksum() {
        val codes = listOf(part(1, 2, 200, 5, ByteArray(100)), part(2, 2, 200, 5, ByteArray(100) { 1 }))
        assertEquals(problem(VaultProblem.DAMAGED), AnimatedVault().read(codes.asSequence()))
        // The number outside and inside are different.
        assertNull(AnimatedVault().add(codes[0].replace("/1-2/", "/2-2/")))
        assertNull(AnimatedVault().add(codes[0].replace("/1-2/", "/1-3/")))
        // The sizes do not fit together.
        assertNull(AnimatedVault().add(part(1, 3, 200, 5, ByteArray(100))))
        assertNull(AnimatedVault().add(part(1, 1, 200, 5, ByteArray(100))))
        assertNull(AnimatedVault().add(part(1, 1, 1, 5, ByteArray(0))))
    }

    @Test
    fun largeCodesStopAtTheFirstPart() {
        val tooLarge = problem(VaultProblem.TOO_LARGE)
        val most = AnimatedVault.MAX_LENGTH
        val data = Random(1).nextBytes(most + 1)
        assertEquals(tooLarge, AnimatedVault().add(parts(UR("crypto-output", data), 1000).first()))
        assertEquals(tooLarge, AnimatedVault().add(UREncoder.encode(UR("crypto-output", data))))
        // Each part is small, but there are too many.
        assertEquals(tooLarge, AnimatedVault().add(part(1, 513, 5130, 5, ByteArray(10))))
        assertEquals(tooLarge, AnimatedVault().add(part(1, 65_536, 655_360, 5, ByteArray(10))))
        assertEquals(tooLarge, AnimatedVault().add(part(1, 1, Int.MAX_VALUE, 5, ByteArray(10))))
        // The largest one that is read. It is no vault.
        val largest = UR("crypto-output", data.copyOf(most))
        assertEquals(problem(VaultProblem.NOT_SUPPORTED), AnimatedVault().read(parts(largest, 80)))
    }

    /** A code that never ends must not fill the memory. */
    @Test
    fun aCodeThatNeverEnds() {
        // Only mixtures of parts, and all of them empty, so nothing can be solved.
        val endless = generateSequence(101L) { it + 1 }.map { part(it, 100, 10_000, 5, ByteArray(100)) }
        assertEquals(problem(VaultProblem.DAMAGED), AnimatedVault().read(endless))
    }

    @Test
    fun otherKindsOfCodes() {
        for (type in listOf("crypto-seed", "seed", "crypto-bip39", "crypto-sskr", "sskr")) {
            assertEquals(problem(VaultProblem.PRIVATE_KEY), one(UR(type, byteArrayOf(1))))
        }
        for (type in listOf("crypto-psbt", "psbt", "crypto-account", "crypto-hdkey", "output-descriptor", "unknown")) {
            assertEquals(problem(VaultProblem.ANIMATED), one(UR(type, byteArrayOf(1))))
        }
        assertEquals(problem(VaultProblem.ANIMATED), AnimatedVault().add("B\$2X0100ABCD"))
        assertSame(small, one(UR.fromBytes(small.descriptor.toByteArray())))
        assertEquals(problem(VaultProblem.FIELDS), one(UR.fromBytes("Name: Family\nPolicy: 2 of 3".toByteArray())))
    }

    @Test
    fun vaultsThatCannotBeUsed() {
        val first = small.keys[0]
        val second = SparrowCodes.key(small.keys[1])
        fun two(key: CryptoHDKey) = CryptoOutput(listOf(wsh, sorted), MultiKey(2, null, listOf(key, second)))
        fun with(vararg steps: PathComponent) =
            two(SparrowCodes.key(first, children = CryptoKeypath(steps.toList(), null)))
        assertEquals(problem(VaultProblem.PRIVATE_KEY), one(two(SparrowCodes.key(first, isPrivate = true))))
        assertEquals(problem(VaultProblem.TESTNET), one(SparrowCodes.output(small, CryptoCoinInfo.Network.TESTNET)))
        assertEquals(
            problem(VaultProblem.NOT_A_VAULT),
            one(CryptoOutput(listOf(ScriptExpression.WITNESS_PUBLIC_KEY_HASH), SparrowCodes.key(first))),
        )
        assertEquals(problem(VaultProblem.TAPROOT), one(CryptoOutput(listOf(ScriptExpression.TAPROOT), SparrowCodes.key(first))))
        // The same key twice, another script, and other places for the addresses.
        assertEquals(problem(VaultProblem.REPEATED_KEY), one(two(second)))
        assertEquals(
            problem(VaultProblem.NOT_SUPPORTED),
            one(CryptoOutput(listOf(ScriptExpression.PUBLIC_KEY_HASH, sorted), MultiKey(1, null, listOf(second)))),
        )
        assertEquals(problem(VaultProblem.NOT_SUPPORTED), one(with(IndexPathComponent(5, false), WildcardPathComponent(false))))
        val pair = PairPathComponent(IndexPathComponent(0, false), IndexPathComponent(1, false))
        assertEquals(problem(VaultProblem.NOT_SUPPORTED), one(with(pair, WildcardPathComponent(false))))
        val both = small.keys.map { SparrowCodes.key(it, children = CryptoKeypath(listOf(pair, WildcardPathComponent(false)), null)) }
        assertSame(small, one(CryptoOutput(listOf(wsh, sorted), MultiKey(2, null, both))))
    }

    /** The five published examples of "crypto-output" (BCR-2020-010). None is a vault that Miftah21 can use. */
    @Test
    fun publishedExamples() {
        val lines = javaClass.getResource("/address/crypto-output.txt")!!.readText().lines().filter { it.startsWith("ur:") }
        val expected = List(2) { VaultProblem.NOT_A_VAULT } + VaultProblem.NOT_SUPPORTED + VaultProblem.NOT_A_VAULT + VaultProblem.NOT_SUPPORTED
        assertEquals(expected.map(::problem), lines.map(AnimatedVault()::add))
    }
}
