// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** Where an address is in a wallet: 0/5 is receive address 5, and 1/5 is change address 5. */
data class AddressPlace(val isChange: Boolean, val number: Int) {
    override fun toString() = "${if (isChange) 1 else 0}/$number"
}

/** Everything needed to calculate the addresses of one wallet. Nothing here can spend. */
abstract class AddressKeys {
    /** The scripts at this place, or null for the rare numbers without a key. */
    abstract fun scriptAt(place: AddressPlace): OwnScript?

    fun addressAt(place: AddressPlace): BitcoinAddress? = scriptAt(place)?.let { BitcoinAddress.ofOutput(it.output) }

    /**
     * Looks for exactly this address, first at the receive and change address with the lowest number.
     * It stops early, with null, when [isWanted] says that nobody waits for it any more.
     */
    fun find(address: BitcoinAddress, numbers: IntRange, isWanted: () -> Boolean = { true }): AddressPlace? {
        for (number in numbers) {
            for (isChange in listOf(false, true)) {
                if (!isWanted()) return null
                val place = AddressPlace(isChange, number)
                if (addressAt(place)?.text == address.text) return place
            }
        }
        return null
    }

    /** Never the keys, so they cannot end up in a log by mistake. */
    override fun toString() = "AddressKeys"
}

/** A wallet with one key, such as m/84'/0'/0'. */
class SingleKeys(private val type: WalletType, account: PublicNode) : AddressKeys() {
    init {
        require(!type.isMultisig && !type.isTaproot)
    }

    private val chains = listOf(account.child(0), account.child(1))

    override fun scriptAt(place: AddressPlace): OwnScript? {
        val key = chains[if (place.isChange) 1 else 0]?.child(place.number)?.publicKey ?: return null
        val hash = Hashes.hash160(key)
        return when (type) {
            WalletType.SINGLE_LEGACY -> OwnScript(OutputScript.ofKeyHash(hash), listOf(key))
            // BIP49: the script is version 0 with the hash of the key.
            WalletType.SINGLE_NESTED_SEGWIT -> OutputScript.ofSegwit(hash).let {
                OwnScript(OutputScript.ofScript(it), listOf(key), redeem = it)
            }
            else -> OwnScript(OutputScript.ofSegwit(hash), listOf(key))
        }
    }

    companion object {
        /** The wallet type that can have such an address. Null: only a vault can. */
        fun typeFor(kind: AddressKind): WalletType? = when (kind) {
            AddressKind.LEGACY -> WalletType.SINGLE_LEGACY
            AddressKind.SCRIPT -> WalletType.SINGLE_NESTED_SEGWIT
            AddressKind.SEGWIT_KEY -> WalletType.SINGLE_NATIVE_SEGWIT
            AddressKind.SEGWIT_SCRIPT, AddressKind.TAPROOT -> null
        }
    }
}
