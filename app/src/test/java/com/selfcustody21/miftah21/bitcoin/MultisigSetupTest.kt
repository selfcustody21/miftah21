// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.preview.SamplePayment
import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.UREncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultisigSetupTest {
    /** Each line: a vault, then its addresses from a separate program at 0/0, 0/1, 1/0, 1/99, 0/99 and 0/100. */
    private val lines = javaClass.getResource("/address/vaults.txt")!!.readText().lines()
        .map { it.split("|") }.filter { it[0].startsWith("wsh(") || it[0].startsWith("sh(") }
    private val places = listOf(false to 0, false to 1, true to 0, true to 99, false to 99, false to 100)
    private val sorted = lines.filter { "sortedmulti" in it[0] }
    private val small = vault(sorted[0][0])
    private val text = NunchukCodes.text(small)
    private val keyLines = small.keys.map { "${it.fingerprint}: ${it.xpub}" }

    private fun vault(text: String) = (Vault.parse(text) as VaultResult.Valid).vault
    private fun problem(text: String) = (Vault.parse(text) as? VaultResult.Invalid)?.problem
    private fun scanned(parts: Iterable<String>): VaultResult {
        val scan = AnimatedVault()
        return parts.firstNotNullOf { scan.add(it) as? VaultScan.Finished }.result
    }

    private fun assertAddresses(expected: List<String>, vault: Vault) =
        assertEquals(expected, places.map { (isChange, number) -> VaultKeys(vault).addressAt(AddressPlace(isChange, number))!!.text })

    /** The same vault from Sparrow and from both kinds of Nunchuk: the same addresses, and the same saved vault. */
    @Test
    fun theSameVaultFromEveryApp() {
        assertTrue(sorted.size > 5)
        for (line in sorted) {
            val expected = vault(line[0])
            val saved = listOf(SavedVault("Other name", expected))
            val sparrow = SparrowCodes.parts(SparrowCodes.output(expected).toUR(), 250).take(2_000).asIterable()
            val ways = listOf(sparrow, NunchukCodes.parts(NunchukCodes.output(expected)), NunchukCodes.parts(NunchukCodes.legacy(expected)))
            for (way in ways) {
                val found = scanned(way) as VaultResult.Valid
                assertAddresses(line.drop(1), found.vault)
                assertTrue(found.vault.hasChecksum && found.vault.isSame(expected) && expected.isSame(found.vault))
                assertEquals(emptyList<VaultDifference>(), VaultDifference.find(found.vault, found.name, saved))
            }
            assertEquals("My wallet", (scanned(ways[2]) as VaultResult.Valid).name)
        }
    }

    /** As one QR code with only text. It has no checksum. */
    @Test
    fun plainText() {
        for (line in sorted) {
            val found = Vault.parse(NunchukCodes.text(vault(line[0]))) as VaultResult.Valid
            assertAddresses(line.drop(1), found.vault)
            assertFalse(found.vault.hasChecksum)
            // Saved and read back.
            assertTrue(vault(found.vault.descriptor).isSame(found.vault))
        }
    }

    @Test
    fun everyWayToWriteIt() {
        val shared = "Name: A\nPolicy: 2 of 3\nDerivation: m/48'/0'/0'/2'\nFormat: P2WSH\n${keyLines.joinToString("\n")}"
        val nested = vault(text.replace("P2WSH", "P2WSH-P2SH").replace("/2'", "/2'"))
        assertTrue(vault(text.replace("P2WSH", "p2sh-p2wsh")).isSame(nested))
        assertEquals(VaultScript.NESTED_SEGWIT, nested.script)
        for (way in listOf(
            text, shared, text.replace("\n", "\r\n"), text.replace("\n", "\r"), "\uFEFF$text", "\n\n  \n$text\n\n",
            text.uppercase().substringBefore("DERIVATION") + text.substringAfter("P2WSH\n"), text.replace("Name:", "name :"),
            text.replace("P2WSH", "p2wsh"), text.replace("2 of 3", "2/3"), text.replace("2 of 3", "2 OF 3"), text.replace("'", "h"),
            text.replace("'", "H"), text.replace(": ", ":"), text.replace(": ", ":\t "), "$text# Sorted: false\n", "Sorted: true\n$text",
            small.keys.fold(text) { all, key -> all.replace("${key.fingerprint}:", "${key.fingerprint.uppercase()}:") },
            // Another order of the lines and the keys.
            "${shared.lines().drop(1).joinToString("\n")}\nName: A",
            shared.lines().run { take(4) + drop(4).reversed() }.joinToString("\n"),
        )) assertTrue(way, vault(way).isSame(small))
    }

    /** A name is only a suggestion. A bad one is left out, and the vault stays the same. */
    @Test
    fun names() {
        fun name(name: String) = (Vault.parse(text.replace("My wallet", name)) as VaultResult.Valid).name
        assertEquals("\u062e\u0632\u0646\u0629", name("\u062e\u0632\u0646\u0629"))
        assertEquals("A: B # C", name("A: B # C"))
        for (bad in listOf("", "cut \ufffd", "legal winner thank year wave sausage")) assertNull(name(bad))
    }

    @Test
    fun missingOrRepeatedFields() {
        for (field in listOf("Name", "Policy", "Format")) {
            val line = text.lines().single { it.startsWith("$field:") }
            assertEquals(field, VaultProblem.FIELDS, problem(text.replace("$line\n", "")))
            assertEquals(field, VaultProblem.FIELDS, problem("$line\n$text"))
        }
        assertEquals(VaultProblem.FIELDS, problem("Sorted: true\nSorted: true\n$text"))
        val path = "Derivation: m/48'/0'/0'/2'\n"
        for (bad in listOf(
            // No path, a path twice, not for each key, or after the keys.
            text.replace(path, ""), text.replaceFirst(path, path + path), text.replaceFirst(path, ""),
            text.replaceFirst("${keyLines[1]}\n", "").replace(keyLines[0], "${keyLines[0]}\n${keyLines[1]}"),
            text.replace(path, "") + path, text + path, text.substringBefore("Derivation"),
        )) assertEquals(bad, VaultProblem.FIELDS, problem(bad))
    }

    @Test
    fun whatIsRefused() {
        val key = keyLines[1]
        val path = "Derivation: m/48'/0'/0'/2'\n"
        assertEquals(VaultProblem.NOT_SORTED, problem("${text}Sorted: false"))
        assertEquals(VaultProblem.NOT_SORTED, problem("sorted:FALSE\n$text"))
        for (policy in listOf("2 of 4", "2 of 2", "4 of 3", "1 of 1")) {
            assertEquals(policy, VaultProblem.KEY_COUNT, problem(text.replace("2 of 3", policy)))
        }
        assertEquals(VaultProblem.KEY_COUNT, problem(text.replace("$path$key\n", "")))
        assertEquals(VaultProblem.REPEATED_KEY, problem(text.replace(key, keyLines[0])))
        // Also when it says that it is from somebody else.
        assertEquals(VaultProblem.REPEATED_KEY, problem(text.replace(key, "11111111${keyLines[0].drop(8)}")))
        assertEquals(VaultProblem.PRIVATE_KEY, problem(text.replaceFirst(": xpub", ": xprv")))
        assertEquals(VaultProblem.PRIVATE_KEY, problem(text.replaceFirst(": xpub", ": tprv")))
        for (start in listOf("tpub", "upub", "Vpub")) assertEquals(VaultProblem.TESTNET, problem(text.replaceFirst(": xpub", ": $start")))
        for (format in listOf("P2WPKH", "P2SH-P2WPKH", "P2PKH", "", "segwit")) {
            assertEquals(format, VaultProblem.FORMAT, problem(text.replace("P2WSH", format)))
        }
        for (start in listOf("ypub", "zpub", "Ypub")) assertEquals(VaultProblem.KEY_TYPE, problem(text.replaceFirst(": xpub", ": $start")))
        assertEquals(VaultProblem.TAPROOT, problem(text.replace("P2WSH", "P2TR")))
        for (bad in listOf(
            text.replace("2 of 3", "two of three"), text.replace("2 of 3", "0 of 3"), text.replace("2 of 3", "2"), text.replace("2 of 3", ""),
            "Sorted: maybe\n$text", "Hello\n$text", "Threshold: 2\n$text", text.replaceFirst(": xpub", ": Zpub"),
            text.replaceFirst("/2'", "/1'"), text.replaceFirst("/0'/0'/2'", "/1'/0'/2'"), text.replaceFirst("m/48", "48"),
            text.replaceFirst("m/48'/0'/0'/2'", "m"), text.replaceFirst("m/48'/0'/0'/2'", "m/48'/0'/0'/2'/"),
            text.replaceFirst(small.keys[0].fingerprint, "00000000"), text.replaceFirst(key, "$key/<0;1>/*"), text.replaceFirst(key, key.dropLast(1)),
        )) assertEquals(bad, VaultProblem.NOT_SUPPORTED, problem(bad))
    }

    /** One changed character is refused, or it is on the screen, and the keys stay the same. */
    @Test
    fun oneChangedCharacter() {
        for (at in text.indices) {
            val changed = Vault.parse(text.replaceRange(at, at + 1, if (text[at] == '2') "3" else "2")) as? VaultResult.Valid ?: continue
            assertEquals("$at", small.keys.map { it.xpub }, changed.vault.keys.map { it.xpub })
        }
        // A text that ends too early is never a vault.
        for (length in 0 until text.trimEnd().length) assertNull("$length", Vault.parse(text.take(length)) as? VaultResult.Valid)
    }

    /** "ur:bytes" is only a cover. What is inside decides, for vaults and for payments. */
    @Test
    fun theContentDecides() {
        fun code(content: ByteArray) = UREncoder.encode(UR.fromBytes(content))
        val payment = SamplePayment.one.psbt.bytes
        assertEquals(VaultResult.Invalid(VaultProblem.PAYMENT), scanned(listOf(code(payment))))
        assertEquals(VaultResult.Invalid(VaultProblem.ANIMATED), scanned(listOf(code("hello".toByteArray()))))
        assertEquals(VaultResult.Invalid(VaultProblem.ANIMATED), scanned(listOf(code(ByteArray(40) { -1 }))))
        assertTrue((AnimatedPsbt().add(code(payment)) as PsbtScan.Finished).result is PsbtResult.Valid)
        for (vault in listOf(text, small.descriptor)) {
            assertEquals(PsbtScan.Finished(PsbtResult.Invalid(PaymentProblem.NOT_A_PAYMENT)), AnimatedPsbt().add(code(vault.toByteArray())))
        }
    }

    @Test
    fun veryLongTexts() {
        assertTrue(vault("#" + "x".repeat(8_000) + "\n$text").isSame(small))
        assertNull(Vault.parse("#" + "x".repeat(20_000) + "\n$text") as? VaultResult.Valid)
    }
}
