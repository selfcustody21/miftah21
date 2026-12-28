// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** What an address pays to. */
enum class AddressKind {
    /** Starts with 1. */
    LEGACY,

    /** Starts with 3. It can be Nested SegWit or a vault: the address does not say which. */
    SCRIPT,

    /** Starts with bc1q, for one key. */
    SEGWIT_KEY,

    /** Starts with bc1q and is longer, for a script such as a vault. */
    SEGWIT_SCRIPT,

    /** Starts with bc1p. Miftah21 can only pay to it. */
    TAPROOT,
}

/** Why an address cannot be checked. */
enum class AddressProblem {
    NOT_VALID,

    /** Valid, but for a network with play money. */
    TESTNET,
    TAPROOT,

    /** Valid, but of a type that no wallet uses yet. */
    NEWER_TYPE,

    /** No single wallet has this type. */
    ONLY_VAULTS,

    /** The scanned vault has another type of address. */
    OTHER_VAULT_TYPE,

    /** "Paste" was pressed, but nothing was copied before. */
    NOTHING_COPIED,
}

sealed interface AddressResult {
    data class Valid(val address: BitcoinAddress) : AddressResult
    data class Invalid(val problem: AddressProblem) : AddressResult
}

/**
 * A valid address of the real Bitcoin network. [text] is always written in the same way, so two addresses are the
 * same only when the whole texts are the same. [hasOtherWays]: it came from a link that also offers another way to
 * pay, which Miftah21 does not check.
 */
data class BitcoinAddress(val text: String, val kind: AddressKind, val hasOtherWays: Boolean = false) {
    companion object {
        private const val LINK = "bitcoin:"

        /** Values of a link (BIP21) that say nothing about where the money goes. */
        private val HARMLESS = setOf("amount", "label", "message")

        /** Reads an address, or a "bitcoin:" link with an address. */
        fun parse(text: String): AddressResult {
            val clean = text.trim()
            if (!clean.startsWith(LINK, ignoreCase = true)) return read(clean)
            val parts = clean.drop(LINK.length).split("?", limit = 2)
            val names = parts.getOrElse(1) { "" }.split("&").filter { it.isNotEmpty() }.map { it.substringBefore("=").lowercase() }
            val result = read(parts[0])
            return if (result is AddressResult.Valid && names.any { it !in HARMLESS }) {
                AddressResult.Valid(result.address.copy(hasOtherWays = true))
            } else {
                result
            }
        }

        private fun read(text: String): AddressResult {
            SegwitAddress.decode(text)?.let { segwit ->
                return when {
                    segwit.network == "tb" || segwit.network == "bcrt" -> AddressResult.Invalid(AddressProblem.TESTNET)
                    segwit.network != "bc" -> AddressResult.Invalid(AddressProblem.NOT_VALID)
                    segwit.version == 1 && segwit.program.size == 32 -> AddressResult.Invalid(AddressProblem.TAPROOT)
                    segwit.version > 0 -> AddressResult.Invalid(AddressProblem.NEWER_TYPE)
                    else -> AddressResult.Valid(ofSegwit(segwit.program))
                }
            }
            val data = Base58.decode(text)?.takeIf { it.size == 21 } ?: return AddressResult.Invalid(AddressProblem.NOT_VALID)
            return when (data[0].toInt() and 0xFF) {
                0x00 -> AddressResult.Valid(BitcoinAddress(text, AddressKind.LEGACY))
                0x05 -> AddressResult.Valid(BitcoinAddress(text, AddressKind.SCRIPT))
                0x6F, 0xC4 -> AddressResult.Invalid(AddressProblem.TESTNET)
                else -> AddressResult.Invalid(AddressProblem.NOT_VALID)
            }
        }

        /** [program] is the hash of one key (20 bytes) or of a script (32 bytes). */
        fun ofSegwit(program: ByteArray) = BitcoinAddress(
            SegwitAddress.encode(program), if (program.size == 20) AddressKind.SEGWIT_KEY else AddressKind.SEGWIT_SCRIPT,
        )

        /** The address that pays to this script of a payment. Null when no address can show it. */
        fun ofOutput(script: ByteArray): BitcoinAddress? = when (val target = OutputScript.read(script)) {
            is OutputTarget.KeyHash -> BitcoinAddress(Base58.encode(byteArrayOf(0) + target.hash), AddressKind.LEGACY)
            is OutputTarget.ScriptHash -> BitcoinAddress(Base58.encode(byteArrayOf(5) + target.hash), AddressKind.SCRIPT)
            is OutputTarget.Segwit -> ofSegwit(target.program)
            is OutputTarget.Taproot -> BitcoinAddress(SegwitAddress.encode(target.key, version = 1), AddressKind.TAPROOT)
            OutputTarget.Data, null -> null
        }
    }
}
