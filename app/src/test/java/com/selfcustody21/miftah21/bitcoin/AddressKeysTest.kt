// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AddressKeysTest {
    /** The five keys of the BIP32 test vectors that are made from a public key. */
    @Test
    fun publishedPublicKeys() {
        var count = 0
        val byPath = PublishedKeys.BIP32.associateBy { it.seed.toList() to it.path }
        for (vector in PublishedKeys.BIP32) {
            val number = vector.path.substringAfterLast("/").toIntOrNull() ?: continue
            val parent = byPath[vector.seed.toList() to vector.path.substringBeforeLast("/")] ?: continue
            val child = Xpub.node(parent.xpub)!!.child(number)!!
            val expected = Xpub.node(vector.xpub)!!
            assertArrayEquals(vector.path, expected.publicKey, child.publicKey)
            // Also the hidden part: it decides the keys below.
            assertArrayEquals(expected.child(7)!!.publicKey, child.child(7)!!.publicKey)
            count++
        }
        assertEquals(5, count)
        assertThrows(IllegalArgumentException::class.java) { Xpub.node(PublishedKeys.BIP86_XPUB)!!.child(-1) }
    }

    @Test
    fun aKeyThatIsNoPointIsRefused() {
        // x = 5 is not on the curve.
        assertNull(PublicNode.of(ByteArray(32), byteArrayOf(2) + ByteArray(31) + 5))
        assertNull(PublicNode.of(ByteArray(32), byteArrayOf(2) + ByteArray(32) { -1 }))
        assertNull(PublicNode.of(ByteArray(32), byteArrayOf(0)))
        assertNull(PublicNode.of(ByteArray(32), ByteArray(0)))
    }

    /** From BIP49: the first address of its test key. Only the network byte is different. */
    @Test
    fun publishedNestedAddress() {
        val data = Base58.decode(PublishedKeys.BIP49_UPUB)!!
        val keys = SingleKeys(WalletType.SINGLE_NESTED_SEGWIT, PublicNode.of(data.copyOfRange(13, 45), data.copyOfRange(45, 78))!!)
        val address = Base58.decode(keys.addressAt(AddressPlace(false, 0))!!.text)!!
        val published = Base58.decode("2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2")!!
        assertArrayEquals(published.drop(1).toByteArray(), address.drop(1).toByteArray())
    }

    @Test
    fun findsOnlyInsideTheNumbers() {
        val xpub = PublishedKeys.EXPECTED_TEXTS.getValue(ExportChoice()).substringAfter("]")
        val keys = SingleKeys(WalletType.SINGLE_NATIVE_SEGWIT, Xpub.node(xpub)!!)
        // Published in BIP84: receive 0, receive 1 and change 0.
        for ((place, text) in mapOf(
            AddressPlace(false, 0) to "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu",
            AddressPlace(false, 1) to "bc1qnjg0jd8228aq7egyzacy8cys3knf9xvrerkf9g",
            AddressPlace(true, 0) to "bc1q8c6fshw2dlwun7ekn9qwf37cu2rn755upcp6el",
        )) {
            val address = (BitcoinAddress.parse(text) as AddressResult.Valid).address
            assertEquals(place, keys.find(address, 0 until 2))
            assertNull(keys.find(address, 2 until 5))
        }
        val last = keys.addressAt(AddressPlace(true, 9))!!
        assertEquals(AddressPlace(true, 9), keys.find(last, 0 until 10))
        assertNull(keys.find(last, 0 until 9))
        assertNull(keys.find(last, 0 until 10) { false })
        assertEquals("AddressKeys", keys.toString())
    }
}
