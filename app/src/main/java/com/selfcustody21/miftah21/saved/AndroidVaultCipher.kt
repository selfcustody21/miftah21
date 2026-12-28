// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.saved

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256 in GCM mode. The key is made by Android and never leaves its key store, which is in the phone's security
 * hardware when the phone has it. Android itself refuses the key unless the user unlocked a few seconds ago, and
 * destroys it when the screen lock is removed. So the app cannot get around it.
 */
class AndroidVaultCipher(context: Context) : VaultCipher {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val keys by lazy { KeyStore.getInstance(STORE).apply { load(null) } }

    override val hasScreenLock get() = keyguard.isDeviceSecure

    override fun encrypt(plain: ByteArray, isFirst: Boolean): ByteArray = attempt {
        val key = if (isFirst) newKey() else key()
        val cipher = Cipher.getInstance(MODE)
        // The key store chooses a new random start value each time.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(PURPOSE)
        cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(data: ByteArray): ByteArray = attempt {
        if (data.size < IV_SIZE + TAG_BITS / 8) throw StoreException(StoreProblem.CHANGED)
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, data, 0, IV_SIZE))
        cipher.updateAAD(PURPOSE)
        cipher.doFinal(data, IV_SIZE, data.size - IV_SIZE)
    }

    override fun forgetKey() {
        try {
            keys.deleteEntry(ALIAS)
        } catch (_: GeneralSecurityException) {
            // Without the file, the key opens nothing.
        }
    }

    private fun key() = keys.getKey(ALIAS, null) as? SecretKey ?: throw StoreException(StoreProblem.KEY_LOST)

    private fun newKey(): SecretKey {
        val rules = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val ways = KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG
            rules.setUserAuthenticationParameters(UNLOCKED_SECONDS, ways)
        } else {
            @Suppress("DEPRECATION")
            rules.setUserAuthenticationValidityDurationSeconds(UNLOCKED_SECONDS)
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(rules.build()) }.generateKey()
    }

    private fun <T> attempt(work: () -> T): T = try {
        work()
    } catch (_: UserNotAuthenticatedException) {
        throw StoreException(StoreProblem.NOT_UNLOCKED)
    } catch (_: KeyPermanentlyInvalidatedException) {
        throw StoreException(StoreProblem.KEY_LOST)
    } catch (_: UnrecoverableKeyException) {
        throw StoreException(StoreProblem.KEY_LOST)
    } catch (_: AEADBadTagException) {
        throw StoreException(StoreProblem.CHANGED)
    } catch (_: GeneralSecurityException) {
        throw StoreException(StoreProblem.FAILED)
    } catch (_: ProviderException) {
        throw StoreException(StoreProblem.FAILED)
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "saved vaults"
        const val MODE = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128

        /** Just enough to read or write once. */
        const val UNLOCKED_SECONDS = 10
        val PURPOSE = "Miftah saved vaults".toByteArray()
    }
}
