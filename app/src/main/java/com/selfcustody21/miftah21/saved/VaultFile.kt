// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.saved

import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.Vault
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class StoreException(val problem: StoreProblem) : Exception("$problem")

/** Encrypts, and notices every change. Both throw only [StoreException]. */
interface VaultCipher {
    val hasScreenLock: Boolean

    /** [isFirst]: nothing is saved yet, so a new key is made. */
    fun encrypt(plain: ByteArray, isFirst: Boolean): ByteArray
    fun decrypt(data: ByteArray): ByteArray
    fun forgetKey()
}

/**
 * All saved vaults in one encrypted file. One file, so nobody can remove or mix single vaults unseen. What it cannot
 * notice: somebody with full control of the phone puts back an older file that Miftah21 itself wrote.
 */
class VaultFile(private val file: File, private val cipher: VaultCipher) : VaultStore {
    private val next = File(file.path + ".new")

    override val hasSaved get() = file.exists()
    override val hasScreenLock get() = cipher.hasScreenLock

    override fun open(): StoreResult = attempt {
        if (hasSaved) read(file) else emptyList()
    }

    private fun read(file: File): List<SavedVault> {
        if (file.length() > MAX_SIZE) throw StoreException(StoreProblem.CHANGED)
        val plain = cipher.decrypt(file.readBytes())
        return try {
            read(String(plain, Charsets.UTF_8)) ?: throw StoreException(StoreProblem.CHANGED)
        } finally {
            plain.fill(0)
        }
    }

    override fun write(vaults: List<SavedVault>): StoreResult = attempt {
        if (vaults.isEmpty()) {
            deleteAll()
            return@attempt vaults
        }
        require(vaults.all { SavedVault.isName(it.name) })
        if (vaults.any { !canBeRead(it.vault) }) throw StoreException(StoreProblem.FAILED)
        val lines = listOf(FORMAT) + vaults.map { "${it.name}$BETWEEN${it.vault.descriptor}" }
        val plain = lines.joinToString("\n").toByteArray(Charsets.UTF_8)
        val data = try {
            cipher.encrypt(plain, isFirst = !hasSaved)
        } finally {
            plain.fill(0)
        }
        // The old file stays complete until the new one is, also when the battery is empty in between.
        FileOutputStream(next).use {
            it.write(data)
            it.fd.sync()
        }
        checkNew(vaults)
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        vaults
    }

    private fun canBeRead(vault: Vault) = Vault.ofDescriptor(vault.descriptor)?.isSame(vault) == true

    /** One vault that cannot be read would lock all others too, so the new file is read before it replaces the old one. */
    private fun checkNew(vaults: List<SavedVault>) {
        var isRight = false
        try {
            val written = read(next)
            isRight = written.size == vaults.size &&
                written.zip(vaults).all { (one, other) -> one.name == other.name && one.vault.isSame(other.vault) }
        } catch (failure: StoreException) {
            // "Changed" would be about the old file, and that one is fine.
            if (failure.problem != StoreProblem.CHANGED) throw failure
        } finally {
            if (!isRight) next.delete()
        }
        if (!isRight) throw StoreException(StoreProblem.FAILED)
    }

    override fun deleteAll() {
        file.delete()
        next.delete()
        cipher.forgetKey()
    }

    private fun attempt(work: () -> List<SavedVault>): StoreResult = try {
        if (hasScreenLock) StoreResult.Opened(work()) else StoreResult.Failed(StoreProblem.NO_SCREEN_LOCK)
    } catch (failure: StoreException) {
        StoreResult.Failed(failure.problem)
    } catch (_: IOException) {
        StoreResult.Failed(StoreProblem.FAILED)
    }

    /** Every vault goes through the same strict reader as a scanned one. */
    private fun read(text: String): List<SavedVault>? {
        val lines = text.split("\n")
        if (lines[0] != FORMAT) return null
        return lines.drop(1).map { line ->
            val name = line.substringBefore(BETWEEN)
            val vault = Vault.ofDescriptor(line.substringAfter(BETWEEN, ""))
            if (!SavedVault.isName(name) || vault == null) return null
            SavedVault(name, vault)
        }
    }

    private companion object {
        /** Later versions of Miftah21 must still read this one. */
        const val FORMAT = "Miftah saved vaults 1"
        const val BETWEEN = "\t"
        const val MAX_SIZE = 1_000_000L
    }
}
