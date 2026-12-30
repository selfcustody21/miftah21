// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.sparrowwallet.hummingbird.UR
import com.sparrowwallet.hummingbird.registry.CryptoCoinInfo
import com.sparrowwallet.hummingbird.registry.CryptoHDKey
import com.sparrowwallet.hummingbird.registry.CryptoOutput
import com.sparrowwallet.hummingbird.registry.ScriptExpression
import com.sparrowwallet.hummingbird.registry.pathcomponent.IndexPathComponent

/** What one more QR code brought. */
sealed interface VaultScan {
    /** The code has more parts. [read] of [total] are known. */
    data class Parts(val read: Int, val total: Int, val again: Int = 0) : VaultScan
    data class Finished(val result: VaultResult) : VaultScan
}

/**
 * Reads a vault from one QR code or from the parts of an animated one, of every [QrType]. What comes out becomes a descriptor, and [Vault.parse] checks it like any other.
 */
class AnimatedVault {
    private val parts = QrParts(setOf(OUTPUT, BYTES), setOf('U'), MAX_LENGTH, MAX_PARTS)

    /** Null when [text] is damaged and nothing was read before. */
    fun add(text: String): VaultScan? = when (val scan = parts.add(text)) {
        is QrScan.Parts -> VaultScan.Parts(scan.read, scan.total, scan.again)
        is QrScan.Text -> text(scan)
        // BBQr has no checksum of its own.
        is QrScan.Data -> VaultScan.Finished(if (scan.type == QrType.BBQR) content(scan.data, false) else vault(scan.name, scan.data))
        is QrScan.Failed -> VaultScan.Finished(VaultResult.Invalid(problem(scan.problem)))
        null -> null
    }

    /** Any other text is ignored while the parts of a vault are read. */
    private fun text(scan: QrScan.Text): VaultScan {
        val result = Vault.parse(scan.text)
        if (scan.type == QrType.TEXT && result == VaultResult.Invalid(VaultProblem.NOT_A_VAULT)) {
            (parts.ignore() as? QrScan.Parts)?.let { return VaultScan.Parts(it.read, it.total, it.again) }
        }
        return VaultScan.Finished(result)
    }

    companion object {
        /** 20 keys need about 4 KB. */
        const val MAX_LENGTH = 16 * 1024
        const val MAX_PARTS = 512

        private const val OUTPUT = "crypto-output"
        private const val BYTES = "bytes"

        private val COVERS = mapOf(
            listOf(ScriptExpression.WITNESS_SCRIPT_HASH) to "wsh(",
            listOf(ScriptExpression.SCRIPT_HASH, ScriptExpression.WITNESS_SCRIPT_HASH) to "sh(wsh(",
            listOf(ScriptExpression.SCRIPT_HASH) to "sh(",
        )

        private fun problem(problem: PartProblem) = when (problem) {
            PartProblem.OTHER_KIND -> VaultProblem.ANIMATED
            PartProblem.SECRET -> VaultProblem.PRIVATE_KEY
            PartProblem.DAMAGED -> VaultProblem.DAMAGED
            PartProblem.MIXED -> VaultProblem.MIXED
            PartProblem.TOO_LARGE -> VaultProblem.TOO_LARGE
            PartProblem.FINISHED, PartProblem.PAYMENT -> VaultProblem.PAYMENT
        }

        private fun vault(type: String, data: ByteArray): VaultResult = orNotSupported {
            if (type == BYTES) {
                content(UR(type, data).toBytes(), hadChecksum = true)
            } else {
                vault(UR(type, data).decodeFromRegistry() as CryptoOutput)
            }
        }

        /** The library can also stumble over a value that it took before, so every exception means the same. */
        internal fun orNotSupported(read: () -> VaultResult): VaultResult = try {
            read()
        } catch (_: UR.URException) {
            VaultResult.Invalid(VaultProblem.NOT_SUPPORTED)
        } catch (_: RuntimeException) {
            VaultResult.Invalid(VaultProblem.NOT_SUPPORTED)
        }

        /** Anything can be inside: a descriptor, a setup text, a transaction, or a file for another device. */
        private fun content(data: ByteArray, hadChecksum: Boolean): VaultResult {
            val result = if (Psbt.isOne(data)) VaultResult.Invalid(VaultProblem.PAYMENT)
            else Vault.parse(String(data, Charsets.UTF_8), hadChecksum)
            return if (result == VaultResult.Invalid(VaultProblem.NOT_A_VAULT)) VaultResult.Invalid(VaultProblem.ANIMATED) else result
        }

        private fun vault(output: CryptoOutput): VaultResult {
            val scripts = output.scriptExpressions
            if (ScriptExpression.TAPROOT in scripts) return VaultResult.Invalid(VaultProblem.TAPROOT)
            val all = output.multiKey?.hdKeys.orEmpty() + listOfNotNull(output.hdKey)
            if (all.any(::isPrivate) || output.ecKey?.isPrivateKey == true || output.multiKey?.ecKeys.orEmpty().any { it.isPrivateKey }) {
                return VaultResult.Invalid(VaultProblem.PRIVATE_KEY)
            }
            val keys = output.multiKey ?: return VaultResult.Invalid(VaultProblem.NOT_A_VAULT)
            val cover = COVERS[scripts.dropLast(1)]
            if (cover == null || keys.ecKeys.isNotEmpty()) return VaultResult.Invalid(VaultProblem.NOT_SUPPORTED)
            if (keys.hdKeys.any { it.useInfo?.network == CryptoCoinInfo.Network.TESTNET }) return VaultResult.Invalid(VaultProblem.TESTNET)
            val texts = keys.hdKeys.map { text(it) ?: return VaultResult.Invalid(VaultProblem.NOT_SUPPORTED) }
            val kind = if (scripts.last() == ScriptExpression.SORTED_MULTISIG) "sortedmulti" else "multi"
            val body = "$cover$kind(${keys.threshold},${texts.joinToString(",")})" + ")".repeat(cover.count { it == '(' })
            // The code had its own checksum, and it was right. So the text gets one too.
            return Vault.parse("$body#${DescriptorChecksum.of(body)}")
        }

        /** Also when the code forgets to say it: a private key starts with zero, a public one with two or three. */
        private fun isPrivate(key: CryptoHDKey) = key.isPrivateKey || key.key.size == 32 || key.key.firstOrNull() == 0.toByte()

        /** "[fingerprint/path]xpub", or null when something is missing. Miftah21 never guesses it. */
        private fun text(key: CryptoHDKey): String? {
            val origin = key.origin ?: return null
            val fingerprint = origin.sourceFingerprint ?: return null
            val parent = key.parentFingerprint ?: return null
            val chainCode = key.chainCode ?: return null
            val steps = origin.components.map { it as? IndexPathComponent ?: return null }
            val coin = key.useInfo
            if (coin != null && (coin.type != CryptoCoinInfo.Type.BITCOIN || coin.network != CryptoCoinInfo.Network.MAINNET)) return null
            if (steps.isEmpty() || steps.size > 255 || (origin.depth ?: steps.size) != steps.size) return null
            if (chainCode.size != 32 || key.key.size != 33) return null
            val last = steps.last().run { if (isHardened) index or Int.MIN_VALUE else index }
            val xpub = number(Xpub.MAINNET) + steps.size.toByte() + parent + number(last) + chainCode + key.key
            val after = key.children?.path?.let { "/$it" }.orEmpty()
            val start = fingerprint.joinToString("") { "%02x".format(it) }
            return "[$start/${origin.path}]${Base58.encode(xpub)}$after"
        }

        private fun number(value: Int) = ByteArray(4) { (value shr (24 - 8 * it)).toByte() }
    }
}
