// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.saved

import com.selfcustody21.miftah21.bitcoin.SavedVault

/** Why saved vaults cannot be opened or saved. */
enum class StoreProblem {
    /** Without a screen lock, everybody who has the phone could open them. */
    NO_SCREEN_LOCK,

    /** The fingerprint or screen lock was not accepted for the key. */
    NOT_UNLOCKED,

    /** Android destroys the key when the screen lock is removed. */
    KEY_LOST,

    /** Something is different from what Miftah21 saved. */
    CHANGED,
    FAILED,
    ;

    /**
     * May the user delete everything? Without this, vaults that never open again would stop every vault payment. Not when it
     * can work the next time, and not when the vaults are open and only the saving failed.
     */
    fun mayDeleteAll(hasSaved: Boolean, areLocked: Boolean) = hasSaved && this != NOT_UNLOCKED && (this != FAILED || areLocked)
}

sealed interface StoreResult {
    data class Opened(val vaults: List<SavedVault>) : StoreResult {
        override fun toString() = "Opened"
    }

    data class Failed(val problem: StoreProblem) : StoreResult
}

/** The saved vaults: the only thing about a wallet that Miftah21 can keep. It never holds a PIN, PUK or seed. */
interface VaultStore {
    /** Needs no unlocking. It says only that there is something. */
    val hasSaved: Boolean
    val hasScreenLock: Boolean

    /** Works only just after the user unlocked with the fingerprint or screen lock. */
    fun open(): StoreResult

    /** Replaces everything that is saved. Works only just after the user unlocked. */
    fun write(vaults: List<SavedVault>): StoreResult

    /** Needs no unlocking, because it shows nothing. Afterwards also the key is gone. */
    fun deleteAll()
}
