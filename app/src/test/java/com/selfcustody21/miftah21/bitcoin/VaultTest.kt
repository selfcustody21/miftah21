// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultTest {
    private fun lines(name: String) =
        javaClass.getResource("/address/$name.txt")!!.readText().trim().lines().filter { !it.startsWith("#") }.map { it.split("|") }

    private fun vault(text: String) = (Vault.parse(text) as VaultResult.Valid).vault
    private fun problem(text: String) = (Vault.parse(text) as? VaultResult.Invalid)?.problem
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    private fun withSum(body: String) = "$body#${DescriptorChecksum.of(body)}"

    private val vaults = lines("vaults")
    private val places = listOf("0/0", "0/1", "1/0", "1/99", "0/99", "0/100")
        .map { it.split("/").let { (chain, number) -> AddressPlace(chain == "1", number.toInt()) } }

    /** 2-of-3, sorted, Native SegWit. Without its checksum. */
    private val body = vaults[0][0].substringBefore("#")

    @Test
    fun publishedVaults() {
        val published = lines("bip129")
        assertEquals(3, published.size)
        for ((text, address) in published) assertEquals(address, VaultKeys(vault(text)).addressAt(AddressPlace(false, 0))?.text)
    }

    @Test
    fun publishedScripts() {
        for ((keys, script, address) in lines("bip67")) {
            val made = Multisig.script(2, Multisig.sort(keys.split(",").map(PublishedKeys::hex)))
            assertEquals(script, hex(made))
            assertEquals(address, BitcoinAddress.ofOutput(OutputScript.ofScript(made))?.text)
        }
        // 16 is the last number with its own code.
        val (keys, expected) = lines("bip383").single()
        val script = Multisig.script(16, keys.split(",").map(PublishedKeys::hex))
        assertEquals(expected, "a914" + hex(Hashes.hash160(byteArrayOf(0, 32) + Hashes.sha256(script))) + "87")
    }

    @Test
    fun publishedChecksum() {
        assertEquals("89f8spxm", DescriptorChecksum.of("raw(deadbeef)"))
        assertNotEquals("89f8spxm", DescriptorChecksum.of("raw(deedbeef)"))
        assertNull(DescriptorChecksum.of("raw(Ü)"))
    }

    /** 2-of-3, 3-of-5 and others, in all three script types, against the separate calculation. */
    @Test
    fun everyVaultAndPlace() {
        assertEquals(21, vaults.size)
        for (line in vaults) {
            val vault = vault(line[0])
            assertTrue(vault.hasChecksum)
            val keys = VaultKeys(vault)
            for ((place, address) in places.zip(line.drop(1))) {
                assertEquals("${line[0].take(24)} $place", address, keys.addressAt(place)?.text)
                val parsed = (BitcoinAddress.parse(address) as AddressResult.Valid).address
                assertEquals(vault.script.kind, parsed.kind)
            }
        }
        val first = vault(vaults[0][0])
        assertEquals(listOf(2, 3), listOf(first.threshold, first.keys.size))
        assertEquals(listOf("73c5da0a", "3442193e", "bd16bee5"), first.keys.map { it.fingerprint })
        assertEquals("m/48'/0'/0'/2'", first.keys[0].path.toString())
        assertEquals(20, vaults.maxOf { vault(it[0]).keys.size })
    }

    /** Sorted vaults do not care about the order of the keys. Others do. */
    @Test
    fun keysInAnotherOrder() {
        for (at in listOf(0, 6, 12)) {
            assertEquals(vaults[at].drop(1), vaults[at + 1].drop(1))
            assertNotEquals(vaults[at + 2].drop(1), vaults[at + 3].drop(1))
            assertTrue(vault(vaults[at][0]).isSorted)
            assertFalse(vault(vaults[at + 2][0]).isSorted)
        }
    }

    /** What wallet apps show: with and without a name, a checksum or the last part. */
    @Test
    fun everyWayToWriteTheSameVault() {
        val plain = body.replace("/<0;1>/*", "")
        val ways = listOf(
            body, withSum(body), " $body\n", "addwallet My vault&$body", "addwallet A & B&$plain", withSum(plain), plain,
            withSum(body.replace("48h/0h/0h/2h]", "48'/0'/0'/2']")), body.replace("/<0;1>/*", "/{0,1}/*"), body.replace("/<0;1>/*", "/**"),
            body.replace("73c5da0a", "73C5DA0A"),
        )
        for (text in ways) {
            val vault = vault(text)
            assertEquals(text.contains("#"), vault.hasChecksum)
            assertEquals(vaults[0][1], VaultKeys(vault).addressAt(places[0])?.text)
        }
    }

    /** Any changed character is seen by the checksum. Without one, it never gives the old addresses. */
    @Test
    fun oneChangedCharacter() {
        val whole = withSum(body)
        for (at in whole.indices) {
            val other = if (whole[at] == '2') '3' else '2'
            assertNotEquals("$at", null, problem(whole.replaceRange(at, at + 1, "$other")))
        }
        for (at in body.indices) {
            val other = if (body[at] == '2') '3' else '2'
            val result = Vault.parse(body.replaceRange(at, at + 1, "$other")) as? VaultResult.Valid ?: continue
            // Only the number of signatures, a fingerprint or a path. All are on the screen, and the card checks its own.
            val (old, new) = listOf(vault(body), result.vault)
            assertEquals("$at", old.keys.map { it.xpub }, new.keys.map { it.xpub })
            fun shown(vault: Vault) = vault.threshold to vault.keys.map { it.fingerprint to it.path }
            assertNotEquals("$at", shown(old), shown(new))
        }
        for (length in body.indices) assertNotEquals(null, problem(body.take(length)))
        for (sum in listOf("", "89f8spx", "89f8spxmx", "89f8spxm", "${DescriptorChecksum.of(body)}#")) {
            assertEquals(sum, VaultProblem.WRONG_CHECKSUM, problem("$body#$sum"))
        }
    }

    @Test
    fun aSwappedKeyGivesOtherAddresses() {
        val attacker = vaults[4][0].substringAfter("73c5da0a").substringAfter(",[").substringAfter("]").substringBefore("/<")
        val own = vault(body).keys[1].xpub
        val swapped = vault(body.replace(own, attacker))
        assertNotEquals(own, attacker)
        // The fingerprint and the path look the same, so only the whole key shows it.
        assertEquals(vault(body).keys.map { it.fingerprint to it.path }, swapped.keys.map { it.fingerprint to it.path })
        for (place in places) assertNotEquals(VaultKeys(vault(body)).addressAt(place), VaultKeys(swapped).addressAt(place))
    }

    @Test
    fun whatIsNotAVault() {
        val single = "[73c5da0a/84h/0h/0h]" + vault(body).keys[0].xpub
        for (text in listOf("", "hello", "addwallet ", "addwallet name", "wpkh($single/<0;1>/*)", single, "pkh($single)", "multi", "BSMS 1.0\n$body",
            "# comment", "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu", "WSH(${body.drop(4)}", "x".repeat(10_000), "wsh(".repeat(2_000),
        )) assertEquals(text.take(40), VaultProblem.NOT_A_VAULT, problem(text))
        for (text in listOf("ur:crypto-output/taadmetaadmtoe", "UR:BYTES/1-3/LPADAXCFAOCY", "B\$HP0100ABCD", "p1of3 abc")) {
            assertEquals(VaultProblem.ANIMATED, problem(text))
        }
        assertEquals(VaultProblem.TAPROOT, problem("tr($single/<0;1>/*)"))
        assertEquals(VaultProblem.TAPROOT, problem(body.replaceFirst("/2h]", "/3h]")))
        assertEquals(VaultProblem.TESTNET, problem(body.replace("]xpub", "]tpub")))
        assertEquals(VaultProblem.TESTNET, problem(body.replaceFirst("]xpub", "]Vpub")))
        assertEquals(VaultProblem.PRIVATE_KEY, problem(body.replaceFirst("]xpub", "]xprv")))
    }

    @Test
    fun unknownOrIncompleteIsRefused() {
        val key = body.substringAfter("(2,").substringBefore(",[")
        val origin = key.substringBefore("]") + "]"
        val last = "/<0;1>/*"
        for (text in listOf(
            // The number of signatures.
            body.replace("(2,", "(0,"), body.replace("(2,", "(4,"), body.replace("(2,", "(02,"), body.replace("(2,", "(a,"),
            body.replace("(2,", "("), body.replace("(2,", "(-1,"), body.replace("(2,", "(222,"),
            // Something is missing.
            body.replace(origin, ""), body.replaceFirst("/48h/0h/0h/2h", ""), body.replaceFirst(last, ""), body.dropLast(1), body.dropLast(2),
            body.replaceFirst("73c5da0a", "73c5da"), body.replaceFirst("73c5da0a", "00000000"), body.replace(",[3442193e", ",,[3442193e"),
            // Only receive addresses, or another place for the change.
            body.replace(last, "/0/*"), body.replace(last, "/<1;0>/*"), body.replace(last, "/<0;2>/*"), body.replace(last, "/*"),
            body.replace(last, "/<0;1>/*h"), body.replace(last, "/<0;1>/5"), body.replaceFirst(last, "/**"),
            // The path does not fit the key.
            body.replaceFirst("/48h/0h/0h/2h", "/48h/0h/0h/1h"), body.replaceFirst("/48h/0h/0h/2h", "/48h/0h/0h"),
            body.replaceFirst("/48h/0h/0h/2h", "/48h/1h/0h/2h"), body.replaceFirst("/48h/0h/0h/2h", "/48h/0h/0h/2"),
            body.replaceFirst("/48h/0h/0h/2h", "/48H/0h/0h/2h"), body.replaceFirst("/48h/0h/0h/2h", "/48h/0h/0h/9999999999h"),
            // Other rules.
            "wsh(and_v(v:${body.drop(4).dropLast(1)},older(1000)))", "wsh(or_d(${body.drop(4).dropLast(1)},pk($key)))", "sh(wpkh($key))", "wsh(pk($key))",
            "wsh($body)", "sh(sh(${body.drop(4)})", body.replace("sortedmulti", "thresh"), body.replace("sortedmulti", "sortedmulti_a"), "$body)", "$body,",
            body.replaceFirst("xpub", "zpub"), body.replaceFirst("xpub", "Zpub"),
        )) assertEquals(text, VaultProblem.NOT_SUPPORTED, problem(text))
        // Also with another fingerprint.
        for (text in listOf(body.replace("(2,", "(2,$key,"), body.replace("(2,", "(2,${key.replace("73c5da0a", "11111111")},"))) {
            assertEquals(VaultProblem.REPEATED_KEY, problem(text))
        }
        // BIP383: too many keys for this script.
        val many = vaults.first { vault(it[0]).keys.size == 20 }[0].substringBefore("#")
        assertEquals(VaultProblem.NOT_SUPPORTED, problem("sh(" + many.removePrefix("wsh(").replace("(17,", "(2,")))
        assertEquals(20, vault("sh($many)").keys.size)
    }

    @Test
    fun nothingEndsUpInALog() {
        val vault = vault(body)
        assertEquals("Vault [VaultKey, VaultKey, VaultKey] AddressKeys", "$vault ${vault.keys} ${VaultKeys(vault)}")
        assertFalse("${Vault.parse(body)}".contains("xpub"))
    }
}
