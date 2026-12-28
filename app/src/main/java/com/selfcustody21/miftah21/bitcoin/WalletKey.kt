// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/**
 * One exported key, always with its fingerprint and path.
 * It cannot spend, but it shows a wallet's whole balance and history.
 */
class WalletKey private constructor(val fingerprint: String, val path: KeyPath, private var xpub: String?) {
    /**
     * The text for wallet apps: [fingerprint/84'/0'/0']xpub...
     * The fingerprint is in small letters, because some apps refuse capitals.
     * Null after [clear].
     */
    val text: String?
        get() = xpub?.let { "[$fingerprint/${path.withoutRoot}]$it" }

    /** To calculate the addresses below this key. Null after [clear]. */
    val node: PublicNode?
        get() = xpub?.let(Xpub::node)

    /** The very same key, with the same fingerprint and path. */
    fun isSame(key: VaultKey) = isSame(key.fingerprint, key.path, key.xpub)

    internal fun isSame(otherFingerprint: String, otherPath: KeyPath, otherXpub: String): Boolean =
        fingerprint == otherFingerprint && path == otherPath && xpub?.let { Xpub.isSameKey(it, otherXpub) } == true

    /** Forgets the key. Java text cannot be overwritten, so this is the most an app can do. */
    fun clear() {
        xpub = null
    }

    /** Never the key itself, so it cannot end up in a log by mistake. */
    override fun toString() = "WalletKey"

    companion object {
        /** Null when anything about the key is not exactly as it must be. */
        fun of(fingerprint: String, path: KeyPath, xpub: String): WalletKey? {
            val small = fingerprint.lowercase()
            return if (Regex("[0-9a-f]{8}").matches(small) && Xpub.isMainnetXpub(xpub, path)) {
                WalletKey(small, path, xpub)
            } else {
                null
            }
        }
    }
}

/** Extended public keys of a vault that also say what kind of addresses they are for (SLIP132). Only the first 4 bytes differ. */
enum class KeyType(internal val start: String, internal val version: Int) {
    NATIVE_SEGWIT_VAULT("Zpub", 0x02AA7ED3), NESTED_SEGWIT_VAULT("Ypub", 0x0295B43F)
}

/** Checks an extended public key (BIP32) before anyone trusts it. */
object Xpub {
    /** The BIP32 version of a mainnet "xpub". A ypub or zpub has another number. */
    const val MAINNET = 0x0488B21E

    /** An xpub always has 111 characters. */
    private const val LENGTH = 111

    fun isMainnetXpub(text: String, path: KeyPath): Boolean {
        val data = decode(text) ?: return false
        val last = path.steps.last()
        val child = number(data, 9)
        val expectedChild = if (last.hardened) last.number or Int.MIN_VALUE else last.number
        return text.startsWith("xpub") && number(data, 0) == MAINNET &&
            data[4].toInt() == path.steps.size && child == expectedChild && data[45].toInt() in 2..3
    }

    /**
     * The text of a key that a card gave: [key] has 65 bytes. [above] is the fingerprint of the key above it, or null when
     * it was not read.
     */
    internal fun of(path: KeyPath, above: String?, chainCode: ByteArray, key: ByteArray): String {
        val last = path.steps.last()
        val child = if (last.hardened) last.number or Int.MIN_VALUE else last.number
        return Base58.encode(
            bytes(MAINNET) + path.steps.size.toByte() + bytes(above?.toLong(16)?.toInt() ?: 0) + bytes(child) + chainCode +
                byteArrayOf(if (key[64].toInt() and 1 == 0) 2 else 3) + key.copyOfRange(1, 33),
        )
    }

    /** All but the 4 bytes that name the key above: they decide nothing, and some wallet apps leave them empty. */
    internal fun isSameKey(one: String, other: String): Boolean {
        val (first, second) = listOf(one, other).map { text -> decode(text)?.toList() ?: return false }
        return first.take(5) == second.take(5) && first.drop(9) == second.drop(9)
    }

    private fun bytes(number: Int) = ByteArray(4) { (number shr (24 - 8 * it)).toByte() }

    /** The key inside, to calculate addresses. Null when it is not a real key. */
    fun node(text: String): PublicNode? =
        decode(text)?.let { PublicNode.of(it.copyOfRange(13, 45), it.copyOfRange(45, 78)) }

    /** The same key as a normal xpub. Null when [text] is damaged or of another type. */
    fun ofType(text: String, type: KeyType): String? = decode(text)?.takeIf { number(it, 0) == type.version }?.let { data ->
        Base58.encode(bytes(MAINNET) + data.drop(4))
    }

    private fun decode(text: String): ByteArray? =
        if (text.length == LENGTH) Base58.decode(text)?.takeIf { it.size == 78 } else null

    private fun number(data: ByteArray, at: Int) =
        (0 until 4).fold(0) { sum, i -> (sum shl 8) or (data[at + i].toInt() and 0xFF) }
}
