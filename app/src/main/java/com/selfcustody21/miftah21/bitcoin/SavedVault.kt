// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** A vault that the user keeps on this phone, with their own name for it. */
data class SavedVault(val name: String, val vault: Vault) {
    fun hasName(other: String) = NameRules.isSame(name, other)

    companion object {
        const val MAX_NAME = 30

        /** What people count as one character. Emoji can still count as more. */
        fun lengthOf(text: String) = text.codePointCount(0, text.length)

        /** What the file may hold. New names go through the stricter [NameRules.clean] first. */
        fun isName(text: String) = lengthOf(text) in 1..MAX_NAME && text.isNotBlank() && text == NameRules.visibleBefore(text)
    }
}

/** How a vault [now] is different from the one in [saved], although they look related. */
data class VaultDifference(val saved: SavedVault, val now: Vault, val isSameName: Boolean) {
    /** The keys where only the key itself is different. This is what an attacker would do. */
    val swapped: List<VaultKey> = now.keys.filter { key -> saved.vault.keys.any { it.isAt(key) && !it.hasSameKey(key) } }
    val onlySaved: List<VaultKey> = saved.vault.keys.filter { key -> now.keys.none { it.isAt(key) } }
    val onlyNow: List<VaultKey> = now.keys.filter { key -> saved.vault.keys.none { it.isAt(key) } }
    val hasOtherNumbers = saved.vault.threshold != now.threshold || saved.vault.keys.size != now.keys.size
    val hasOtherScript = saved.vault.script != now.script
    val hasOtherSorting = saved.vault.isSorted != now.isSorted

    /** Only the rule or the type is different. It may be a second vault of the same signers. */
    val hasSameKeys = swapped.isEmpty() && onlySaved.isEmpty() && onlyNow.isEmpty()

    /** Nothing else is different, but the order counts in a vault that is not sorted. */
    val hasOnlyOtherOrder = hasSameKeys && !hasOtherNumbers && !hasOtherScript && !hasOtherSorting

    companion object {
        /**
         * Compares with every saved vault that has the same [name], or at least one key in common. A key with the same
         * fingerprint and path counts too. The very same vault is not in the list.
         */
        fun find(vault: Vault, name: String?, all: List<SavedVault>): List<VaultDifference> = all.mapNotNull { saved ->
            val isSameName = name != null && saved.hasName(name)
            val isRelated = saved.vault.keys.any { key -> vault.keys.any { it.hasSameKey(key) || it.isAt(key) } }
            if (saved.vault.isSame(vault) || !(isSameName || isRelated)) null else VaultDifference(saved, vault, isSameName)
        }

        /**
         * The other saved vaults with the [fingerprint] of the card, where it has another path. That is normal for a second
         * vault, so it is only worth a note.
         */
        fun findSecond(vault: Vault, fingerprint: String?, differences: List<VaultDifference>, all: List<SavedVault>) =
            if (!vault.hasFingerprint(fingerprint)) emptyList() else all.filter { saved ->
                saved.vault.hasFingerprint(fingerprint) && !saved.vault.isSame(vault) && differences.none { it.saved === saved }
            }
    }
}
