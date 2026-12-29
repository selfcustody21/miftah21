// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.saved

import com.selfcustody21.miftah21.bitcoin.Base58
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultDifference
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.card.TestSeed
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The same encryption as on a phone, but with a key in memory. The real key store is tested in the emulator. */
class FakeCipher : VaultCipher {
    override var hasScreenLock = true
    var isUnlocked = true
    var key: SecretKey? = null

    private fun cipher(mode: Int, iv: ByteArray? = null) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        if (!isUnlocked) throw StoreException(StoreProblem.NOT_UNLOCKED)
        val secret = key ?: throw StoreException(StoreProblem.KEY_LOST)
        if (iv == null) init(mode, secret) else init(mode, secret, GCMParameterSpec(128, iv))
    }

    override fun encrypt(plain: ByteArray, isFirst: Boolean): ByteArray {
        if (isFirst) key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return cipher(Cipher.ENCRYPT_MODE).let { it.iv + it.doFinal(plain) }
    }

    override fun decrypt(data: ByteArray): ByteArray = try {
        require(data.size >= 28)
        cipher(Cipher.DECRYPT_MODE, data.copyOf(12)).doFinal(data, 12, data.size - 12)
    } catch (_: GeneralSecurityException) {
        throw StoreException(StoreProblem.CHANGED)
    } catch (_: IllegalArgumentException) {
        throw StoreException(StoreProblem.CHANGED)
    }

    override fun forgetKey() {
        key = null
    }
}

class VaultFileTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "vaults") }
    private val cipher = FakeCipher()
    private val store by lazy { VaultFile(file, cipher) }
    private val texts = javaClass.getResource("/address/vaults.txt")!!.readText().trim().lines()
        .filter { !it.startsWith("#") }.map { it.substringBefore("|") }

    /** Six addresses of each vault, from a separate program. */
    private val addresses = javaClass.getResource("/address/vaults.txt")!!.readText().trim().lines()
        .filter { !it.startsWith("#") }.map { it.substringAfter("|") }

    private fun vault(text: String) = (Vault.parse(text) as VaultResult.Valid).vault
    private val all get() = texts.mapIndexed { index, text -> SavedVault("Vault $index", vault(text)) }

    private fun assertProblem(problem: StoreProblem) = assertEquals(StoreResult.Failed(problem), store.open())

    @Test
    fun everyVaultIsWrittenAndReadExactly() {
        for (text in texts + texts.map { it.substringBefore("#") }) {
            val vault = vault(text)
            val again = vault(vault.descriptor)
            assertTrue(vault.isSame(again))
            assertEquals(vault.keys.map { it.xpub }, again.keys.map { it.xpub })
            assertEquals(vault.hasChecksum, again.hasChecksum)
            assertEquals(vault.descriptor, again.descriptor)
        }
        store.write(all)
        val opened = store.open() as StoreResult.Opened
        assertEquals(all.map { it.name to it.vault.descriptor }, opened.vaults.map { it.name to it.vault.descriptor })
        assertFalse("$opened".contains("xpub"))
    }

    @Test
    fun theFileShowsNothing() {
        store.write(all)
        val text = String(file.readBytes(), Charsets.ISO_8859_1)
        for (part in listOf("Vault", "xpub", "multi", "73c5da0a", "Miftah")) assertFalse(part, text.contains(part))
        assertEquals(listOf("vaults"), folder.root.list()!!.toList())
        // A new start value each time.
        val before = file.readBytes()
        store.write(all)
        assertFalse(before.contentEquals(file.readBytes()))
    }

    @Test
    fun everyChangeIsRefused() {
        store.write(all.take(1))
        val good = file.readBytes()
        for (place in good.indices) {
            file.writeBytes(good.copyOf().also { it[place] = (it[place].toInt() xor 1).toByte() })
            assertProblem(StoreProblem.CHANGED)
        }
        for (size in listOf(0, 1, 12, 27, 28, good.size - 1)) {
            file.writeBytes(good.copyOf(size))
            assertProblem(StoreProblem.CHANGED)
        }
        file.writeBytes(good + 0)
        assertProblem(StoreProblem.CHANGED)
        file.writeBytes(ByteArray(2_000_000))
        assertProblem(StoreProblem.CHANGED)
        // Right key, but not what Miftah21 writes.
        for (text in listOf("", "Miftah saved vaults 2", "Miftah saved vaults 1\nname", "Miftah saved vaults 1\n\t${texts[0]}")) {
            file.writeBytes(cipher.encrypt(text.toByteArray(), isFirst = false))
            assertProblem(StoreProblem.CHANGED)
        }
        file.writeBytes(good)
        assertTrue(store.open() is StoreResult.Opened)
    }

    @Test
    fun lockedOrWithoutKey() {
        assertEquals(StoreResult.Opened(emptyList()), store.open())
        store.write(all)
        val good = file.readBytes()
        cipher.isUnlocked = false
        assertProblem(StoreProblem.NOT_UNLOCKED)
        assertEquals(StoreResult.Failed(StoreProblem.NOT_UNLOCKED), store.write(all.take(1)))
        assertTrue(good.contentEquals(file.readBytes()))
        cipher.isUnlocked = true
        cipher.hasScreenLock = false
        assertProblem(StoreProblem.NO_SCREEN_LOCK)
        assertEquals(StoreResult.Failed(StoreProblem.NO_SCREEN_LOCK), store.write(all))
        cipher.hasScreenLock = true
        cipher.key = null
        assertProblem(StoreProblem.KEY_LOST)
        // Never a new key and an empty list over the old file.
        assertEquals(StoreResult.Failed(StoreProblem.KEY_LOST), store.write(all))
        assertTrue(good.contentEquals(file.readBytes()))
        store.deleteAll()
        assertFalse(store.hasSaved)
    }

    @Test
    fun deletingTheLastOneDeletesFileAndKey() {
        store.write(all)
        store.write(all.take(1))
        assertEquals(1, (store.open() as StoreResult.Opened).vaults.size)
        store.write(emptyList())
        assertFalse(store.hasSaved)
        assertEquals(null, cipher.key)
        assertEquals(0, folder.root.list()!!.size)
    }

    @Test
    fun sameOnlyWithTheSameAddresses() {
        // 0 and 1 are sorted, and only written in another order. 2 and 3 are not sorted.
        assertTrue(vault(texts[0]).isSame(vault(texts[1])))
        assertFalse(vault(texts[2]).isSame(vault(texts[3])))
        for (a in texts.indices) for (b in texts.indices) {
            assertEquals("$a $b", addresses[a] == addresses[b], vault(texts[a]).isSame(vault(texts[b])))
        }
    }

    @Test
    fun differencesAreNamed() {
        val saved = SavedVault("Family", vault(texts[0]))
        fun find(text: String, name: String? = null) = VaultDifference.find(vault(text), name, listOf(saved))
        assertEquals(0, find(texts[0], "Family").size)
        assertEquals(0, find(texts[1]).size)
        val body = texts[0].substringBefore("#")
        val signatures = find(body.replace("(2,", "(1,")).single()
        assertTrue(signatures.hasOtherNumbers && !signatures.isSameName && !signatures.hasOnlyOtherOrder)
        assertTrue(find(texts[2]).single().hasOtherSorting)
        // Only the key is different.
        val own = saved.vault.keys[0].xpub
        val other = vault(texts[4]).keys.first { key -> saved.vault.keys.none { it.xpub == key.xpub } }
        val swapped = find(body.replace(own, other.xpub)).single()
        assertEquals(listOf(other.xpub), swapped.swapped.map { it.xpub })
        assertFalse(swapped.hasOtherNumbers)
        // Another fingerprint for the same key.
        val renamed = find(body.replace("73c5da0a", "73c5da0b")).single()
        assertEquals(listOf("73c5da0b"), renamed.onlyNow.map { it.fingerprint })
        assertEquals(listOf("73c5da0a"), renamed.onlySaved.map { it.fingerprint })
        // The order counts when it is not sorted.
        val unsorted = VaultDifference.find(vault(texts[3]), null, listOf(SavedVault("x", vault(texts[2])))).single()
        assertTrue(unsorted.hasOnlyOtherOrder)
        // The same name is enough, also with other capital letters.
        val legacy = texts[12]
        assertEquals(0, find(legacy).size)
        assertTrue(find(legacy, "FAMILY").single().isSameName)
    }

    /** Some wallet apps leave the fingerprint of the key above empty. It decides nothing. */
    private fun withoutParents(text: String): String {
        val body = text.substringBefore("#")
        return vault(text).keys.fold(body) { now, key ->
            now.replace(key.xpub, Base58.encode(Base58.decode(key.xpub)!!.also { it.fill(0, 5, 9) }))
        }
    }

    @Test
    fun emptyParentFingerprintsAreNoDifference() {
        for (text in texts) {
            val other = vault(withoutParents(text))
            assertFalse(other.keys.map { it.xpub } == vault(text).keys.map { it.xpub })
            assertTrue(vault(text).isSame(other) && other.isSame(vault(text)))
            assertEquals(0, VaultDifference.find(other, "Family", listOf(SavedVault("Family", vault(text)))).size)
        }
        // With a real difference too: only that one is named.
        val saved = listOf(SavedVault("Family", vault(texts[0])))
        val rule = VaultDifference.find(vault(withoutParents(texts[0]).replace("(2,", "(1,")), null, saved).single()
        assertTrue(rule.hasOtherNumbers && rule.hasSameKeys)
        // The same key with another fingerprint is still related.
        val renamed = withoutParents(texts[0]).replace(Regex("\\[[0-9a-f]{8}")) { "[0" + it.value.drop(2) }
        assertEquals(1, VaultDifference.find(vault(renamed), null, saved).size)
        // Not sorted: the order still counts.
        assertTrue(vault(texts[2]).isSame(vault(withoutParents(texts[2]))))
        assertFalse(vault(texts[2]).isSame(vault(withoutParents(texts[3]))))
    }

    /** 20 keys with long paths, as short as a wallet app can write them. Saved, every key gets its whole ending. */
    private fun longVault(steps: Int) = (1..20).joinToString(",") { number ->
        val path = "m" + (1..steps).joinToString("") { "/${2_147_483_000 + number}'" }
        TestSeed(ByteArray(16) { number.toByte() }).account(path)
    }.let { "wsh(sortedmulti(2,$it))" }

    /** It fits in a scan, and it is longer after that. It must not lock the vaults that are saved already. */
    @Test
    fun aLongVaultIsSavedAndReadAgain() {
        val text = longVault(steps = 2)
        val long = vault(text)
        assertTrue("${text.length} ${long.descriptor.length}", text.length <= 3_000 && long.descriptor.length > 3_000)
        store.write(all.take(1))
        assertTrue(store.write(all.take(1) + SavedVault("Long", long)) is StoreResult.Opened)
        val opened = store.open() as StoreResult.Opened
        assertEquals(listOf(all[0].vault.descriptor, long.descriptor), opened.vaults.map { it.vault.descriptor })
    }

    /** Whatever goes wrong: the old file is replaced only by one that can really be read. */
    @Test
    fun aFileThatCannotBeReadBackReplacesNothing() {
        store.write(all.take(1))
        val good = file.readBytes()
        val damaging = object : VaultCipher by cipher {
            override fun encrypt(plain: ByteArray, isFirst: Boolean) =
                cipher.encrypt(plain, isFirst).also { it[20] = (it[20] + 1).toByte() }
        }
        assertEquals(StoreResult.Failed(StoreProblem.FAILED), VaultFile(file, damaging).write(all))
        assertTrue(good.contentEquals(file.readBytes()))
        assertEquals(listOf("vaults"), folder.root.list()!!.toList())
        // More than Miftah21 reads.
        val many = List(1_500) { SavedVault("Vault $it", vault(texts[5])) }
        assertTrue(many.sumOf { it.vault.descriptor.length } > 1_000_000)
        assertEquals(StoreResult.Failed(StoreProblem.FAILED), store.write(many))
        assertEquals(1, (store.open() as StoreResult.Opened).vaults.size)
    }

    /** An older version allowed more characters and saw less names as the same. Its files must open for ever. */
    @Test
    fun namesFromAnOlderVersionStillOpen() {
        val names = listOf("Family", "Family\u3164", "\u2764\ufe0f", "\u2764", "Fam\ud83c\udff4\udb40\udc67ily", "Caf\u00e9", "\ud83d\udd11 Keys")
        cipher.encrypt(ByteArray(1), isFirst = true)
        val lines = listOf("Miftah saved vaults 1") + names.mapIndexed { at, name -> "$name\t${texts[at]}" }
        file.writeBytes(cipher.encrypt(lines.joinToString("\n").toByteArray(), isFirst = false))
        val opened = (store.open() as StoreResult.Opened).vaults
        assertEquals(names, opened.map { it.name })
        // Also written again, together with a new one.
        assertTrue(store.write(opened + SavedVault("New", vault(texts[8]))) is StoreResult.Opened)
        assertEquals(names + "New", (store.open() as StoreResult.Opened).vaults.map { it.name })
    }
}
