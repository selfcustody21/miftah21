// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.bitcoin.PublishedKeys.hex
import com.selfcustody21.miftah21.card.TestSeed
import com.sparrowwallet.hummingbird.UR
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueWalletTest {
    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val cleo = TestSeed(ByteArray(32) { 5 })
    private val friend = hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val paths = listOf("m/48'/0'/0'/2'", "m/48'/0'/3'/2'", "m/48'/0'/7'/2'")

    private fun vault(text: String) = (Vault.parse(text) as VaultResult.Valid).vault
    private fun problem(text: String) = (Vault.parse(text) as? VaultResult.Invalid)?.problem

    private fun vault(cover: String, vararg keys: Pair<TestSeed, String>) =
        vault(cover.replace("KEYS", keys.joinToString(",") { (seed, path) -> "${seed.account(path)}/<0;1>/*" }))

    private val native = vault("wsh(sortedmulti(2,KEYS))", anna to paths[0], ben to paths[0], cleo to paths[0])
    private val nested = vault("sh(wsh(sortedmulti(2,KEYS)))", ben to "m/48'/0'/0'/1'", anna to "m/48'/0'/0'/1'", cleo to "m/48'/0'/0'/1'")
    private val legacy = vault("sh(sortedmulti(2,KEYS))", anna to "m/45'", cleo to "m/45'", ben to "m/45'")
    private val different = vault("wsh(sortedmulti(2,KEYS))", anna to paths[0], ben to paths[1], cleo to paths[2])
    private val text = BlueWalletCodes.text(native)

    private fun scanned(codes: Iterable<String>): VaultResult {
        val scan = AnimatedVault()
        return codes.firstNotNullOf { scan.add(it) as? VaultScan.Finished }.result
    }

    private fun scannedPayment(codes: List<String>): PsbtResult {
        val scan = AnimatedPsbt()
        return codes.firstNotNullOf { scan.add(it) as? PsbtScan.Finished }.result
    }

    /** One saved vault, whatever app shows it, and the same addresses. */
    @Test
    fun theSameSavedVaultFromEveryApp() {
        for (vault in listOf(native, nested, legacy, different)) {
            val saved = listOf(SavedVault("Family", vault))
            val codes = listOf(
                SparrowCodes.parts(SparrowCodes.output(vault).toUR(), 250).take(2_000).asIterable(),
                NunchukCodes.parts(NunchukCodes.output(vault)), NunchukCodes.parts(NunchukCodes.legacy(vault)),
                BlueWalletCodes.setup(vault),
            ).map { scanned(it) as VaultResult.Valid }
            for (one in codes) for (other in codes) assertTrue(one.vault.isSame(other.vault))
            for (one in codes) {
                assertTrue(one.vault.isSame(vault) && one.vault.hasChecksum)
                assertEquals(emptyList<VaultDifference>(), VaultDifference.find(one.vault, one.name, saved))
                for (place in listOf(AddressPlace(false, 0), AddressPlace(true, 9))) {
                    assertEquals(VaultKeys(vault).addressAt(place)!!.text, VaultKeys(one.vault).addressAt(place)!!.text)
                }
            }
            assertEquals("Multisig Vault", codes.last().name)
        }
    }

    /** With and without the shared path, and with every type of key that fits. */
    @Test
    fun everyWayToWriteIt() {
        for (vault in listOf(native, nested, legacy, different)) for (isTyped in listOf(true, false)) {
            for (shared in listOf(null, vault.keys[0].path, vault.keys[2].path)) {
                val text = BlueWalletCodes.text(vault, isTyped, shared)
                assertTrue(text, vault(text).isSame(vault))
                assertTrue(vault(text.replace("\n", "\r\n")).isSame(vault))
            }
        }
        // Both orders, and types that are mixed.
        val one = BlueWalletCodes.text(nested)
        assertTrue(vault(one.replace("P2SH-P2WSH", "P2WSH-P2SH")).isSame(nested))
        val key = nested.keys[1].xpub
        assertTrue(vault(one.replace(BlueWalletCodes.typed(key, KeyType.NESTED_SEGWIT_VAULT.version), key)).isSame(nested))
    }

    @Test
    fun theCommentIsForTheNextKeyOnly() {
        val text = BlueWalletCodes.text(different, shared = different.keys[0].path)
        assertEquals(paths, vault(text).keys.map { it.path.toString() })
        // Without its own comment, the third key gets the shared path and not the one of the second key.
        val same = BlueWalletCodes.text(vault("wsh(sortedmulti(2,KEYS))", anna to paths[0], ben to paths[1], cleo to paths[0]))
        assertFalse("Derivation" in same)
        val sharedAgain = BlueWalletCodes.text(
            vault("wsh(sortedmulti(2,KEYS))", anna to paths[0], ben to paths[1], cleo to paths[0]), shared = different.keys[0].path,
        )
        assertEquals(listOf(paths[0], paths[1], paths[0]), vault(sharedAgain).keys.map { it.path.toString() })
        // It also wins when it is wrong: the key itself says how deep it is.
        assertEquals(VaultProblem.NOT_SUPPORTED, problem(text.replace("# derivation: ${paths[1]}", "# derivation: m/48'/0'/3'/1'")))
        assertEquals(VaultProblem.NOT_SUPPORTED, problem(text.replace("# derivation: ${paths[1]}", "# derivation: unknown")))
        // Other comments change nothing.
        for (comment in listOf("# path: m/1'", "# derivation", "# my derivation: m/1'", "#")) {
            assertTrue(vault(text.replace("# derivation: ${paths[2]}\n", "# derivation: ${paths[2]}\n$comment\n")).isSame(different))
        }
        // Missing for one key, twice for one key, or for no key.
        val all = BlueWalletCodes.text(different)
        assertFalse("Derivation" in all)
        for (bad in listOf(
            all.replace("# derivation: ${paths[1]}\n", ""), all.replace("# derivation: ${paths[1]}\n", "# derivation: ${paths[1]}\n".repeat(2)),
            "$all# derivation: ${paths[0]}\n",
        )) assertEquals(bad, VaultProblem.FIELDS, problem(bad))
    }

    /** The comment belongs to the next line. Anything between them, or a second path for the same key, is not clear. */
    @Test
    fun theCommentStandsDirectlyBeforeItsKey() {
        val all = BlueWalletCodes.text(different)
        val comment = "# derivation: ${different.keys[0].path}\n"
        assertTrue(comment in all && vault(all).isSame(different))
        val policy = all.lines().single { it.startsWith("Policy") } + "\n"
        val lines = different.keys.map { "${it.fingerprint.uppercase()}: ${it.xpub}\n" }
        val head = "Name: A\nPolicy: 2 of 3\nFormat: P2WSH\n"
        fun each(comment: (Int) -> String) =
            head + different.keys.indices.joinToString("") { "Derivation: ${different.keys[it].path}\n${comment(it)}${lines[it]}" }
        assertTrue("A path for each key", vault(each { "" }).isSame(different))
        for (bad in listOf(
            // A field between them.
            all.replace(policy, "").replace(comment, comment + policy),
            all.replace(comment, "${comment}Derivation: m/48'/0'/0'/2'\n"),
            all.replace(comment, "${comment}Sorted: true\n"),
            // Both kinds of paths for one key, also when they are the same.
            each { "# derivation: ${different.keys[it].path}\n" }, each { if (it == 1) "# derivation: ${different.keys[it].path}\n" else "" },
            head + different.keys.indices.joinToString("") { "# derivation: ${different.keys[it].path}\nDerivation: ${different.keys[it].path}\n${lines[it]}" },
        )) assertEquals(bad, VaultProblem.FIELDS, problem(bad))
    }

    /** The file of a Coldcard, with its comments, empty lines and one path for all keys, or one before each key. */
    @Test
    fun coldcardFiles() {
        val key = { vault: Vault, at: Int -> "${vault.keys[at].fingerprint.uppercase()}: ${vault.keys[at].xpub}\n" }
        val start = "# Coldcard Multisig setup file (exported from 0F056943)\n#\nName: CC-2-of-3\nPolicy: 2 of 3\nFormat: P2WSH\n"
        val shared = "$start\nDerivation: ${native.keys[0].path}\n\n" + native.keys.indices.joinToString("\n") { key(native, it) }
        assertTrue(vault(shared).isSame(native))
        val each = start + different.keys.indices.joinToString("") { "\nDerivation: ${different.keys[it].path}\n\n${key(different, it)}" }
        assertTrue(vault(each).isSame(different))
    }

    /** A key for another kind of address, also those of single wallets, and damaged ones. */
    @Test
    fun keyTypes() {
        fun with(vault: Vault, version: Int) =
            BlueWalletCodes.text(vault, isTyped = false).replace(vault.keys[1].xpub, BlueWalletCodes.typed(vault.keys[1].xpub, version))
        val (zpub, ypub) = KeyType.entries.map { it.version }
        assertTrue(": Zpub" in with(native, zpub) && ": Ypub" in with(nested, ypub))
        for ((vault, version) in listOf(
            native to ypub, nested to zpub, legacy to ypub, legacy to zpub, native to 0x04B24746, nested to 0x049D7CB2, native to 0x049D7CB2,
        )) assertEquals(VaultProblem.KEY_TYPE, problem(with(vault, version)))
        for (testnet in listOf(0x043587CF, 0x02575483, 0x024289EF)) assertEquals(VaultProblem.TESTNET, problem(with(native, testnet)))
        val key = BlueWalletCodes.typed(native.keys[1].xpub, zpub)
        for (at in listOf(5, 40, 80, 110)) {
            val damaged = text.replace(key, key.replaceRange(at, at + 1, if (key[at] == 'A') "B" else "A"))
            assertEquals(VaultProblem.NOT_SUPPORTED, problem(damaged))
        }
    }

    /** The backup of the whole wallet looks almost the same. "words" stands for a seed phrase. */
    @Test
    fun theFullBackupIsASecret() {
        val key = BlueWalletCodes.typed(native.keys[0].xpub, KeyType.NATIVE_SEGWIT_VAULT.version)
        val line = "${native.keys[0].fingerprint.uppercase()}: $key"
        val backup = text.replace(line, "seed: words\n# warning! sensitive information, do not disclose ^^^")
        for (secret in listOf(
            backup, backup.uppercase(), backup.replace("\n", "\r"), "$text\nseed: words - more", "$text\n# seed: words", "Seed : words", "$text\n\tseed:words",
            text.replace(line, line.replace("Zpub", "Zprv")), text.replace(line, line.replace("Zpub", "xprv")),
        )) {
            assertEquals(secret, VaultProblem.PRIVATE_KEY, problem(secret))
            val code = BlueWalletCodes.parts(UR.fromBytes(secret.toByteArray()))
            assertEquals(VaultResult.Invalid(VaultProblem.PRIVATE_KEY), scanned(code))
            // Also when the app expects a payment.
            for (codes in listOf(code, listOf(secret))) assertEquals(PsbtResult.Invalid(PaymentProblem.SECRET), scannedPayment(codes))
        }
        assertEquals(PsbtResult.Invalid(PaymentProblem.NOT_A_PAYMENT), scannedPayment(BlueWalletCodes.setup(native)))
        assertTrue(vault(text.replace("Multisig Vault", "My seed: none")).isSame(native))
    }

    private fun single(type: WalletType): SigningWallet {
        val path = type.path(0)
        return SigningWallet.of(type, WalletKey.of(anna.fingerprint, path, anna.account(path.toString()).substringAfter("]"))!!)!!
    }

    /** Single wallets give only the short form, except for Legacy. Vaults always give both. */
    private fun maker(wallet: SigningWallet, inputs: Int) = PaymentMaker(wallet).apply {
        repeat(inputs) { at -> input(at * 3, 50_000L + at, isChange = at == 1) { if (wallet.vault != null) hasPreviousPayment = true.also { hasPreviousOutput = true } } }
        pay(friend, 30_000)
        change(4, inputs * 50_000L - 31_000)
    }

    @Test
    fun paymentsAndTheWayBack() {
        val singles = listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_NESTED_SEGWIT, WalletType.SINGLE_LEGACY).map(::single)
        for (wallet in singles + listOf(native, nested, legacy, different).map(SigningWallet::of)) for (inputs in listOf(1, 2, 5)) {
            val bytes = maker(wallet, inputs).bytes()
            val psbt = (scannedPayment(BlueWalletCodes.payment(bytes)) as PsbtResult.Valid).psbt
            assertArrayEquals(bytes, psbt.bytes)
            val claim = WalletClaim.of(psbt, anna.fingerprint)
            assertEquals(wallet.vault != null, claim == WalletClaim.Multisig)
            val payment = (PaymentCheck.check(psbt, wallet, anna.fingerprint) as PaymentResult.Valid).payment
            assertEquals(1_000L + (0 until inputs).sum(), payment.fee)
            assertEquals(30_000L, payment.leaving)
            // The small gray line is only for single SegWit wallets with several inputs.
            assertEquals(wallet.vault == null && inputs > 1 && wallet != singles[2], payment.hasUnprovenAmounts)

            val approval = (Approval.of(payment, anna.fingerprint) as ApprovalResult.Valid).approval
            val signed = approval.finish(approval.toSign.map { anna.sign(it.path.steps, it.hash) })!!
            assertEquals(wallet.vault == null, signed.isComplete)
            for (size in QrSize.entries) {
                val back = Psbt.parse(BlueWalletCodes.read(signed.parts(size))!!) as PsbtResult.Valid
                assertArrayEquals(signed.payment.psbt.bytes, back.psbt.bytes)
                // BlueWallet puts the two together, so it must be the same transaction with one more signature for each input.
                assertArrayEquals(psbt.transaction.bytes, back.psbt.transaction.bytes)
                assertTrue(back.psbt.inputs.all { it.allOf(InputField.SIGNATURE).size == 1 })
            }
            // The other signer gets it from BlueWallet, with the first signature.
            if (wallet.vault != null) {
                val second = (scannedPayment(BlueWalletCodes.payment(signed.payment.psbt.bytes)) as PsbtResult.Valid).psbt
                val next = (PaymentCheck.check(second, wallet, ben.fingerprint) as PaymentResult.Valid).payment
                val last = (Approval.of(next, ben.fingerprint) as ApprovalResult.Valid).approval
                assertTrue(last.finish(last.toSign.map { ben.sign(it.path.steps, it.hash) })!!.isComplete)
            }
        }
    }

    /** BlueWallet writes zeros when a wallet was added without its fingerprint. */
    @Test
    fun noFingerprint() {
        fun without(psbt: ByteArray, fingerprint: String): Psbt {
            val from = hex(fingerprint).toList()
            val data = psbt.copyOf()
            for (at in 0..data.size - 4) if (data.asList().subList(at, at + 4) == from) data.fill(0, at, at + 4)
            return (Psbt.parse(data) as PsbtResult.Valid).psbt
        }
        for (wallet in listOf(single(WalletType.SINGLE_NATIVE_SEGWIT), single(WalletType.SINGLE_LEGACY), SigningWallet.of(native))) {
            for (inputs in listOf(1, 3)) {
                val bytes = maker(wallet, inputs).bytes()
                // For a vault also when only another signer is unknown.
                for (seed in if (wallet.vault == null) listOf(anna) else listOf(anna, ben)) {
                    val psbt = without(bytes, seed.fingerprint)
                    assertEquals(WalletClaim.Problem(PaymentProblem.NO_FINGERPRINT), WalletClaim.of(psbt, anna.fingerprint))
                    val result = PaymentCheck.check(psbt, wallet, anna.fingerprint)
                    assertEquals(PaymentProblem.NO_FINGERPRINT, (result as PaymentResult.Invalid).problem)
                }
            }
        }
        assertNull(Vault.parse(text.replace(native.keys[1].fingerprint.uppercase(), "00000000")) as? VaultResult.Valid)
    }
}
