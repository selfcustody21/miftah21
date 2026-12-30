// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** The standard wallets, with their paths from BIP44, BIP48, BIP49, BIP84 and BIP86. Mainnet only. */
enum class WalletType(val isMultisig: Boolean, private val purpose: Int, private val script: Int? = null) {
    SINGLE_NATIVE_SEGWIT(isMultisig = false, purpose = 84),
    SINGLE_NESTED_SEGWIT(isMultisig = false, purpose = 49),
    SINGLE_LEGACY(isMultisig = false, purpose = 44),

    /** Ready and tested, but not offered yet: see [taprootStatus]. */
    SINGLE_TAPROOT(isMultisig = false, purpose = 86),
    MULTISIG_NATIVE_SEGWIT(isMultisig = true, purpose = 48, script = 2),
    MULTISIG_NESTED_SEGWIT(isMultisig = true, purpose = 48, script = 1),
    ;

    val isTaproot: Boolean
        get() = path(0).isTaproot

    fun path(account: Int) = KeyPath(listOfNotNull(purpose, 0, account, script).map { PathStep(it, hardened = true) })
}

/** What to export: a standard wallet, or a custom path. */
data class ExportChoice(
    val type: WalletType = WalletType.SINGLE_NATIVE_SEGWIT,
    val account: Int = 0,
    /** When set, [type] and [account] are not used. */
    val customPath: KeyPath? = null,
) {
    val path: KeyPath
        get() = customPath ?: type.path(account)

    /** Miftah21 finds single wallets only at the standard paths, for addresses and for payments. */
    val isUnknownSingle: Boolean
        get() = customPath != null && WalletType.entries.none { type ->
            !type.isTaproot && !type.isMultisig && customPath.steps.getOrNull(2)?.let { it.hardened && type.path(it.number) == customPath } == true
        }
}
