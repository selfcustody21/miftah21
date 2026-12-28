// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BitcoinAddressTest {
    private fun lines(name: String) =
        javaClass.getResource("/address/$name.txt")!!.readText().trim().lines().filter { !it.startsWith("#") }.map { it.split(" ") }

    private fun problem(text: String) = (BitcoinAddress.parse(text) as? AddressResult.Invalid)?.problem
    private fun valid(text: String) = (BitcoinAddress.parse(text) as? AddressResult.Valid)?.address

    private val native = "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"
    private val nested = "37VucYSaXLCAsxYyAPfbSi9eh4iEcbShgf"
    private val legacy = "1LqBGSKuX5yYUonjxT5qGfpUsXKYYWeabA"
    private val script = "bc1qrgc6p3kylfztu06ysl752gwwuekhvtfh9vr7zg43jvu60mutamcsv948ej"

    @Test
    fun officialSegwitAddresses() {
        val vectors = lines("segwit")
        assertEquals(8, vectors.count { it[0] == "valid" })
        for (vector in vectors) {
            val segwit = SegwitAddress.decode(vector[1])
            if (vector[0] == "valid" && !vector[1].startsWith("tc1")) {
                val version = segwit!!.version
                val program = segwit.program.joinToString("") { "%02x".format(it) }
                val start = "%02x%02x".format(if (version == 0) 0 else 0x50 + version, segwit.program.size)
                assertEquals(vector[1], vector[2], start + program)
                assertTrue(vector[1], problem(vector[1]) != AddressProblem.NOT_VALID)
            } else {
                assertNull(vector[1], valid(vector[1]))
                // Only the name of the network is wrong in "tc1", and that is for BitcoinAddress to see.
                if (!vector[1].startsWith("tc1")) assertNull(vector[1], segwit)
            }
        }
    }

    @Test
    fun everyKindIsKnown() {
        assertEquals(AddressKind.SEGWIT_KEY, valid(native)?.kind)
        assertEquals(AddressKind.SCRIPT, valid(nested)?.kind)
        assertEquals(AddressKind.LEGACY, valid(legacy)?.kind)
        assertEquals(AddressKind.SEGWIT_SCRIPT, valid(script)?.kind)
        // Many QR codes have capital letters, because they make a smaller code.
        assertEquals(native, valid(native.uppercase())?.text)
        assertEquals(native, valid(" $native\n")?.text)
    }

    @Test
    fun whatMiftahCannotCheckIsRefusedWithTheReason() {
        assertEquals(AddressProblem.TAPROOT, problem("bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0"))
        assertEquals(AddressProblem.TAPROOT, problem("bitcoin:BC1P0XLXVLHEMJA6C4DQV22UAPCTQUPFHLXM9H8Z3K2E72Q4K9HCZ7VQZK5JJ0"))
        assertEquals(AddressProblem.NEWER_TYPE, problem("bc1zw508d6qejxtdg4y5r3zarvaryvaxxpcs"))
        for (test in listOf(
            "tb1qrp33g0q5c5txsp9arysrx4k6zdkfs4nce4xj0gdcccefvpysxf3q0sl5k7",
            "tb1pqqqqp399et2xygdj5xreqhjjvcmzhxw4aywxecjdzew6hylgvsesf3hn0c",
            // From BIP49, and the same key hash as a "m" address.
            "2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2",
            Base58.encode(byteArrayOf(0x6F) + ByteArray(20)),
        )) assertEquals(test, AddressProblem.TESTNET, problem(test))
        val seed = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about"
        for (other in listOf("", "bitcoin:", "bitcoin:?amount=1", "hello", seed, "0".repeat(48), "lnbc1", "1", "11111", "x".repeat(5_000),
            "bitcoin:$native$native", "https://example.com/$native", "$native $native", PublishedKeys.BIP86_XPUB,
            Base58.encode(byteArrayOf(0) + ByteArray(19)), Base58.encode(byteArrayOf(9) + ByteArray(20)),
        )) assertEquals(other, AddressProblem.NOT_VALID, problem(other))
    }

    /** Every place in the address, with every other letter and digit. */
    @Test
    fun oneWrongCharacterIsAlwaysSeen() {
        val characters = ('0'..'9') + ('a'..'z') + ('A'..'Z')
        for (address in listOf(native, nested, legacy, script)) {
            for (place in address.indices) for (character in characters) {
                if (character == address[place]) continue
                val changed = address.replaceRange(place, place + 1, "$character")
                assertEquals(changed, AddressProblem.NOT_VALID, problem(changed))
            }
            for (place in address.indices) assertNull(valid(address.removeRange(place, place + 1)))
            assertNull(valid(address.dropLast(2) + address.last() + address[address.length - 2]))
        }
    }

    @Test
    fun links() {
        assertEquals(BitcoinAddress(native, AddressKind.SEGWIT_KEY), valid("bitcoin:$native"))
        assertEquals(BitcoinAddress(native, AddressKind.SEGWIT_KEY), valid("BITCOIN:${native.uppercase()}?AMOUNT=0.1&label=Rent%20May"))
        assertEquals(nested, valid("bitcoin:$nested?amount=1&message=a?b=c")?.text)
        // A wallet app may pay to these and not to the address.
        for (other in listOf("lightning=LNBC1", "bc=$script", "BC=$script", "amount=1&sp=sp1q", "pj=https://x", "req-new=1")) {
            assertEquals(other, true, valid("bitcoin:$native?$other")?.hasOtherWays)
        }
        assertEquals(AddressProblem.NOT_VALID, problem("bitcoin:${native.dropLast(1)}v?amount=1"))
        assertEquals(AddressProblem.TESTNET, problem("bitcoin:2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2"))
    }

    @Test
    fun base58KeepsZerosAtTheStart() {
        val data = ByteArray(3) + byteArrayOf(1, 2, -1)
        assertTrue(Base58.encode(data).startsWith("111"))
        assertTrue(data.contentEquals(Base58.decode(Base58.encode(data))))
        assertNotNull(Base58.decode(Base58.encode(ByteArray(21))))
    }
}
