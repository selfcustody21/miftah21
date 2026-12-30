// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/**
 * The setup text that many signing devices and wallet apps use for a multisig vault:
 *
 *     Name: Family
 *     Policy: 2 of 3
 *     Format: P2WSH
 *     Derivation: m/48'/0'/0'/2'
 *     73C5DA0A: xpub...
 *
 * There is one "Derivation" before the first key for all keys, or one before each key. BlueWallet writes a path that is
 * different in a comment instead, "# derivation: m/...". It is only for the key directly after it, and it wins
 * over the shared one. It cannot stand together with a "Derivation" for each key.
 * The keys are always sorted. Some programs fill in what is missing. Miftah21 never does.
 */
internal object MultisigSetup {
    /** 20 keys need about 4 KB. */
    const val MAX_LENGTH = 16 * 1024

    private val FIELD = Regex("(?i)(name|policy|format|derivation|sorted)[ \\t]*:(.*)")
    private val KEY = Regex("([0-9a-fA-F]{8})[ \\t]*:(.*)")
    private val POLICY = Regex("(?i)([1-9][0-9]?)(?: +of +| */ *)([1-9][0-9]?)")
    private val PATH_COMMENT = Regex("(?i)#+[ \\t]*derivation[ \\t]*:(.*)")

    /** A backup of a whole wallet looks almost the same, but has lines with seed words. */
    private val SEED = Regex("(?i)[# \\t]*seed[ \\t]*:.*")
    private val TESTNET = Regex("[tuvUV]pub.*")
    private val PLAIN_KEY = Regex("xpub[1-9A-HJ-NP-Za-km-z]{107}")
    private val TYPED_KEY = Regex("[yzYZ]pub[1-9A-HJ-NP-Za-km-z]{107}")

    /** [keys]: the only other type of key that fits. An xpub says nothing about addresses, so it always fits. */
    private class Script(val start: String, val end: String, val keys: KeyType?)

    private val NESTED = Script("sh(wsh(", "))", KeyType.NESTED_SEGWIT_VAULT)
    private val SCRIPTS = mapOf(
        "p2wsh" to Script("wsh(", ")", KeyType.NATIVE_SEGWIT_VAULT),
        "p2wsh-p2sh" to NESTED,
        "p2sh-p2wsh" to NESTED,
        "p2sh" to Script("sh(", ")", null),
    )

    /** The parts, before they are put together. Or what is wrong. */
    sealed interface Result {
        data class Descriptor(val text: String, val name: String?) : Result
        data class Wrong(val problem: VaultProblem) : Result
    }

    private class Wrong(val problem: VaultProblem) : Exception()

    private fun allLines(text: String) = text.removePrefix("\uFEFF").split("\r\n", "\n", "\r").map { it.trim() }

    private fun lines(text: String) =
        allLines(text).filter { it.isNotEmpty() && (!it.startsWith("#") || PATH_COMMENT.matches(it)) }

    /** Also in a comment, and also when nothing else in [text] is right. */
    fun hasSeed(text: String) = allLines(text).any(SEED::matches)

    /** Decided by what is inside. One line that no other kind of QR code has is enough, so a part that is missing is seen. */
    fun isOne(text: String) = lines(text).any { line ->
        val field = FIELD.matchEntire(line)?.groupValues?.get(1)?.lowercase()
        (field != null && field != "name") || KEY.matchEntire(line)?.groupValues?.get(2)?.trim()?.drop(1)?.startsWith("pub") == true
    }

    fun read(text: String): Result = try {
        descriptor(lines(text))
    } catch (wrong: Wrong) {
        Result.Wrong(wrong.problem)
    }

    private fun descriptor(lines: List<String>): Result {
        val fields = mutableMapOf<String, String>()
        val keys = mutableListOf<String>()
        val paths = mutableListOf<String>()
        // How many keys were read before each path.
        val places = mutableListOf<Int>()
        // From the comment before each key.
        val ownPaths = mutableListOf<String?>()
        var ownPath: String? = null
        for (line in lines) {
            val comment = PATH_COMMENT.matchEntire(line)
            if (comment != null) {
                if (ownPath != null) throw Wrong(VaultProblem.FIELDS)
                ownPath = comment.groupValues[1].trim()
                continue
            }
            val field = FIELD.matchEntire(line)
            if (field != null) {
                // The comment is for the key directly after it.
                if (ownPath != null) throw Wrong(VaultProblem.FIELDS)
                val (name, value) = field.destructured
                if (name.equals("derivation", ignoreCase = true)) {
                    paths += value.trim()
                    places += keys.size
                } else if (fields.put(name.lowercase(), value.trim()) != null) {
                    throw Wrong(VaultProblem.FIELDS)
                }
            } else {
                keys += KEY.matchEntire(line)?.value ?: throw Wrong(VaultProblem.NOT_SUPPORTED)
                ownPaths += ownPath
                ownPath = null
            }
        }
        when (fields["sorted"]?.lowercase()) {
            null, "true" -> Unit
            "false" -> throw Wrong(VaultProblem.NOT_SORTED)
            else -> throw Wrong(VaultProblem.NOT_SUPPORTED)
        }
        val format = fields["format"]?.lowercase() ?: throw Wrong(VaultProblem.FIELDS)
        if (format == "p2tr") throw Wrong(VaultProblem.TAPROOT)
        val policy = fields["policy"] ?: throw Wrong(VaultProblem.FIELDS)
        val hasPaths = paths.isNotEmpty() || null !in ownPaths
        if ("name" !in fields || !hasPaths || keys.isEmpty() || ownPath != null) throw Wrong(VaultProblem.FIELDS)
        val script = SCRIPTS[format] ?: throw Wrong(VaultProblem.FORMAT)
        val (needed, all) = (POLICY.matchEntire(policy) ?: throw Wrong(VaultProblem.NOT_SUPPORTED)).destructured
        if (all.toInt() != keys.size || needed.toInt() > keys.size) throw Wrong(VaultProblem.KEY_COUNT)
        val isShared = places == listOf(0)
        if (paths.isNotEmpty() && !isShared && places != keys.indices.toList()) throw Wrong(VaultProblem.FIELDS)
        // Two paths for one key: nobody knows which one is meant.
        if (paths.isNotEmpty() && !isShared && ownPaths.any { it != null }) throw Wrong(VaultProblem.FIELDS)
        val texts = keys.mapIndexed { at, key -> key(key, ownPaths[at] ?: paths[if (isShared) 0 else at], script) }
        val name = NameRules.suggestion(fields.getValue("name"))
        return Result.Descriptor("${script.start}sortedmulti($needed,${texts.joinToString(",")})${script.end}", name)
    }

    private fun key(line: String, path: String, script: Script): String {
        val fingerprint = line.take(8)
        val key = line.substringAfter(":").trim()
        if (TESTNET.matches(key)) throw Wrong(VaultProblem.TESTNET)
        val xpub = if (TYPED_KEY.matches(key)) {
            if (script.keys == null || !key.startsWith(script.keys.start)) throw Wrong(VaultProblem.KEY_TYPE)
            Xpub.ofType(key, script.keys) ?: throw Wrong(VaultProblem.NOT_SUPPORTED)
        } else {
            key
        }
        val steps = path.replace('h', '\'').replace('H', '\'')
        if (!PLAIN_KEY.matches(xpub) || !steps.startsWith("m/")) throw Wrong(VaultProblem.NOT_SUPPORTED)
        return "[$fingerprint/${steps.removePrefix("m/")}]$xpub/<0;1>/*"
    }
}
