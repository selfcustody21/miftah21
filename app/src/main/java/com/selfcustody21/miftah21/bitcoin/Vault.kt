// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** How the script of a vault is packed. It decides what the addresses look like. */
enum class VaultScript(val kind: AddressKind, val maxKeys: Int) {
    /** wsh(...): addresses start with bc1q. */
    NATIVE_SEGWIT(AddressKind.SEGWIT_SCRIPT, 20),

    /** sh(wsh(...)): addresses start with 3. */
    NESTED_SEGWIT(AddressKind.SCRIPT, 20),

    /** sh(...): addresses start with 3. BIP383: the script has room for only 15 keys. */
    LEGACY(AddressKind.SCRIPT, 15),
}

/** One key of a vault, as the wallet app says. Only the card can prove its own key. */
class VaultKey internal constructor(val fingerprint: String, val path: KeyPath, val xpub: String, internal val node: PublicNode) {
    /** The key itself, also when it has another fingerprint, or when a wallet app left out what is above it. */
    fun hasSameKey(other: VaultKey) = xpub == other.xpub || Xpub.isSameKey(xpub, other.xpub)

    fun isAt(other: VaultKey) = fingerprint == other.fingerprint && path == other.path

    /** Never the key itself, so it cannot end up in a log by mistake. */
    override fun toString() = "VaultKey"
}

/** Why a vault cannot be used. */
enum class VaultProblem {
    NOT_A_VAULT,

    /** An encoded or animated QR code of a kind that Miftah21 cannot read. */
    ANIMATED,

    /** Parts of an animated QR code are damaged. */
    DAMAGED,

    /** Parts of different animated QR codes. */
    MIXED,
    TOO_LARGE,
    WRONG_CHECKSUM,
    TESTNET,
    TAPROOT,

    /** It holds a seed or a key that can spend. It must never be shown to a camera. */
    PRIVATE_KEY,

    /** A transaction. Some apps give it the same kind of QR code. */
    PAYMENT,

    /** A setup text where a field is missing, or is there twice. */
    FIELDS,

    /** A setup text that says that the keys are not sorted. */
    NOT_SORTED,

    /** A setup text with an unknown kind of address. */
    FORMAT,

    /** A setup text with more or fewer keys than it says. */
    KEY_COUNT,
    REPEATED_KEY,

    /** A setup text where a key says that it is for another kind of address, such as a Ypub in a Native SegWit vault. */
    KEY_TYPE,

    /** A card can never sign for a key at such a path: see [Vault.fitsCard]. */
    LONG_PATH,

    /** Unknown, or something is missing. Miftah21 never guesses the rest. */
    NOT_SUPPORTED,
}

sealed interface VaultResult {
    /** [name]: what the wallet app calls it. It can say anything, so it is only a suggestion. */
    data class Valid(val vault: Vault, val name: String? = null) : VaultResult
    data class Invalid(val problem: VaultProblem) : VaultResult
}

/**
 * A multisig vault: [threshold] of [keys] must sign. It is read from an output descriptor (BIP380 and BIP383),
 * or from a [MultisigSetup], which becomes a descriptor first.
 * [isSorted]: "sortedmulti", where the order of the keys does not matter. [hasChecksum]: there was one, and it is right.
 */
class Vault private constructor(
    val script: VaultScript,
    val threshold: Int,
    val isSorted: Boolean,
    val keys: List<VaultKey>,
    val hasChecksum: Boolean,
) {
    /** Always written in the same way. [parse] gives the same vault back. */
    val descriptor: String
        get() {
            val list = keys.joinToString(",") { "[${it.fingerprint}/${it.path.withoutRoot}]${it.xpub}/<0;1>/*" }
            val (start, end) = SCRIPTS.first { it.third == script }
            val body = "$start${if (isSorted) "sortedmulti" else "multi"}($threshold,$list)$end"
            return if (hasChecksum) "$body#${DescriptorChecksum.of(body)}" else body
        }

    /** False when a path is too long for a card. A new vault like that is refused. An older version could still save one. */
    val fitsCard get() = keys.all { it.path.fitsCard }

    fun hasFingerprint(fingerprint: String?) = keys.any { it.fingerprint.equals(fingerprint, ignoreCase = true) }

    /** The same rules and exactly the same keys, so the same addresses. The order counts only when it is not sorted. */
    fun isSame(other: Vault): Boolean {
        fun VaultKey.isSame(key: VaultKey) = isAt(key) && hasSameKey(key)
        val hasSameRules = script == other.script && threshold == other.threshold && isSorted == other.isSorted
        if (!hasSameRules || keys.size != other.keys.size) return false
        // No key is in one vault twice.
        return if (isSorted) keys.all { key -> other.keys.any { it.isSame(key) } }
        else keys.zip(other.keys).all { (one, two) -> one.isSame(two) }
    }

    /** Never the keys, so they cannot end up in a log by mistake. */
    override fun toString() = "Vault"

    companion object {
        /** A larger text does not fit in one QR code. */
        private const val MAX_LENGTH = 3_000

        /** For [Vault.descriptor], which can be longer than what was scanned: 20 keys with the longest paths. */
        private const val MAX_DESCRIPTOR = 6_000

        /** How some wallet apps start the text: "addwallet NAME&descriptor". */
        private const val ADD_WALLET = "addwallet "

        private val ANIMATED = Regex("(?i)(ur:|B\\$|p[0-9]+of[0-9]+ ).*", RegexOption.DOT_MATCHES_ALL)
        private val PRIVATE = Regex("[a-zA-Z]prv[1-9A-HJ-NP-Za-km-z]{20}")
        private val TESTNET_KEY = Regex("\\][tuvUV]pub")
        private val SCRIPTS = listOf(
            Triple("sh(wsh(", "))", VaultScript.NESTED_SEGWIT),
            Triple("wsh(", ")", VaultScript.NATIVE_SEGWIT),
            Triple("sh(", ")", VaultScript.LEGACY),
        )
        private val MULTISIG = Regex("(sortedmulti|multi)\\(([1-9][0-9]?),([^()]*)\\)")
        private val KEY = Regex("\\[([0-9a-fA-F]{8})((?:/[0-9]{1,10}['h]?)+)\\](xpub[1-9A-HJ-NP-Za-km-z]{107})(.*)")

        /**
         * What may follow a key. All of them mean: receive addresses at /0/number, change addresses at /1/number.
         * Without anything, wallet apps use the same two.
         */
        private val CHAINS = setOf("", "/<0;1>/*", "/{0,1}/*", "/**")

        /** [hadChecksum]: the QR code around the text had its own checksum, and it was right. */
        fun parse(text: String, hadChecksum: Boolean = false): VaultResult {
            val result = scanned(text, hadChecksum)
            return if (result is VaultResult.Valid && !result.vault.fitsCard) VaultResult.Invalid(VaultProblem.LONG_PATH) else result
        }

        private fun scanned(text: String, hadChecksum: Boolean): VaultResult {
            if (MultisigSetup.hasSeed(text)) return VaultResult.Invalid(VaultProblem.PRIVATE_KEY)
            if (text.length <= MultisigSetup.MAX_LENGTH && MultisigSetup.isOne(text)) return setup(text, hadChecksum)
            return when (val result = read(text.trim())) {
                is Vault -> VaultResult.Valid(result, name(text.trim()))
                else -> VaultResult.Invalid(result as VaultProblem)
            }
        }

        /**
         * Reads what [Vault.descriptor] gave, with the same strict rules as a scanned one. Null when it is anything else. Only
         * a long path is allowed, so that a file of an older version still opens.
         */
        fun ofDescriptor(text: String): Vault? = read(text, MAX_DESCRIPTOR) as? Vault

        private fun setup(text: String, hadChecksum: Boolean): VaultResult {
            if (hasPrivateKey(text)) return VaultResult.Invalid(VaultProblem.PRIVATE_KEY)
            return when (val setup = MultisigSetup.read(text)) {
                is MultisigSetup.Result.Wrong -> VaultResult.Invalid(setup.problem)
                is MultisigSetup.Result.Descriptor -> {
                    val body = setup.text
                    when (val result = read(if (hadChecksum) "$body#${DescriptorChecksum.of(body)}" else body)) {
                        is Vault -> VaultResult.Valid(result, setup.name)
                        VaultProblem.NOT_A_VAULT -> VaultResult.Invalid(VaultProblem.TOO_LARGE)
                        else -> VaultResult.Invalid(result as VaultProblem)
                    }
                }
            }
        }

        fun hasPrivateKey(text: String) = PRIVATE.containsMatchIn(text)

        /** Seed words or a private key, in a text that should be public. */
        fun hasSecret(text: String) = hasPrivateKey(text) || MultisigSetup.hasSeed(text)

        private fun name(text: String) =
            if (text.startsWith(ADD_WALLET)) text.removePrefix(ADD_WALLET).substringBeforeLast("&").let(NameRules::suggestion) else null

        /** A [Vault], or the [VaultProblem]. */
        private fun read(text: String, maxLength: Int = MAX_LENGTH): Any {
            if (text.length > maxLength) return VaultProblem.NOT_A_VAULT
            if (ANIMATED.matches(text)) return VaultProblem.ANIMATED
            if (hasPrivateKey(text)) return VaultProblem.PRIVATE_KEY
            // A descriptor never has "&".
            val whole = if (text.startsWith(ADD_WALLET)) text.substringAfterLast("&", "") else text
            val parts = whole.split("#")
            val body = parts[0]
            if (body.startsWith("tr(")) return VaultProblem.TAPROOT
            val (start, end, script) = SCRIPTS.firstOrNull { body.startsWith(it.first) } ?: return VaultProblem.NOT_A_VAULT
            if (parts.size > 2 || (parts.size == 2 && DescriptorChecksum.of(body) != parts[1])) return VaultProblem.WRONG_CHECKSUM
            if (TESTNET_KEY.containsMatchIn(body)) return VaultProblem.TESTNET
            if (!body.endsWith(end)) return VaultProblem.NOT_SUPPORTED
            val match = MULTISIG.matchEntire(body.substring(start.length, body.length - end.length))
                ?: return VaultProblem.NOT_SUPPORTED
            val (kind, needed, list) = match.destructured
            val threshold = needed.toInt()
            // "{0,1}" has a comma too, but a new key always starts with "[".
            val texts = list.split(Regex(",(?=\\[)"))
            if (texts.size !in threshold..script.maxKeys) return VaultProblem.NOT_SUPPORTED
            val found = texts.map { KEY.matchEntire(it) ?: return VaultProblem.NOT_SUPPORTED }
            val chains = found.map { it.groupValues[4] }.toSet()
            if (chains.size != 1 || chains.single() !in CHAINS) return VaultProblem.NOT_SUPPORTED
            val keys = found.map {
                val (fingerprint, path, xpub) = it.destructured
                when (val key = key(fingerprint.lowercase(), path, xpub)) {
                    is VaultKey -> key
                    else -> return key
                }
            }
            // The same key twice would need fewer people than the vault says.
            if (keys.map { it.node.publicKey.toList() }.toSet().size != keys.size) return VaultProblem.REPEATED_KEY
            return Vault(script, threshold, isSorted = kind == "sortedmulti", keys, hasChecksum = parts.size == 2)
        }

        private fun key(fingerprint: String, pathText: String, xpub: String): Any {
            val path = when (val result = KeyPath.parse("m" + pathText.replace('h', '\''))) {
                is PathResult.Valid -> result.path
                is PathResult.Invalid ->
                    return if (result.problem == PathProblem.TAPROOT) VaultProblem.TAPROOT else VaultProblem.NOT_SUPPORTED
            }
            // Wallet apps write zeros when they do not know the fingerprint.
            if (fingerprint == "00000000" || !Xpub.isMainnetXpub(xpub, path)) return VaultProblem.NOT_SUPPORTED
            return VaultKey(fingerprint, path, xpub, Xpub.node(xpub) ?: return VaultProblem.NOT_SUPPORTED)
        }
    }
}

/** The addresses of a [vault]. */
class VaultKeys(private val vault: Vault) : AddressKeys() {
    private val chains = List(2) { chain -> vault.keys.map { it.node.child(chain) } }

    override fun scriptAt(place: AddressPlace): OwnScript? {
        val keys = chains[if (place.isChange) 1 else 0].map { it?.child(place.number)?.publicKey ?: return null }
        val script = Multisig.script(vault.threshold, if (vault.isSorted) Multisig.sort(keys) else keys)
        val segwit = OutputScript.ofSegwit(Hashes.sha256(script))
        return when (vault.script) {
            VaultScript.NATIVE_SEGWIT -> OwnScript(segwit, keys, vault.threshold, witness = script)
            VaultScript.NESTED_SEGWIT ->
                OwnScript(OutputScript.ofScript(segwit), keys, vault.threshold, redeem = segwit, witness = script)
            VaultScript.LEGACY -> OwnScript(OutputScript.ofScript(script), keys, vault.threshold, redeem = script)
        }
    }
}

/** The script that asks for several signatures. */
internal object Multisig {
    private const val CHECK_MULTISIG = 0xAE.toByte()

    /** BIP67: sorted by their bytes, from the first to the last. */
    fun sort(keys: List<ByteArray>): List<ByteArray> = keys.sortedBy { key -> key.joinToString("") { "%02x".format(it) } }

    fun script(threshold: Int, keys: List<ByteArray>): ByteArray =
        keys.fold(number(threshold)) { script, key -> script + key.size.toByte() + key } + number(keys.size) + CHECK_MULTISIG

    class Parsed(val threshold: Int, val keys: List<ByteArray>)

    /** Null for every other script. What is read makes exactly the same bytes again. */
    fun read(script: ByteArray): Parsed? {
        fun small(at: Int) = script.getOrNull(at)?.let { it - 0x50 }?.takeIf { it in 1..16 }
        val threshold = small(0) ?: return null
        val count = small(script.size - 2) ?: return null
        if (script.size != 3 + count * 34) return null
        val keys = List(count) { script.copyOfRange(2 + it * 34, 1 + (it + 1) * 34) }
        val isRight = threshold <= count && keys.all { it[0] == 2.toByte() || it[0] == 3.toByte() } &&
            keys.distinctBy { it.toList() }.size == count && script(threshold, keys).contentEquals(script)
        return if (isRight) Parsed(threshold, keys) else null
    }

    /** 1 to 16 have their own code. Larger ones are written as one byte of data. */
    private fun number(value: Int) = if (value <= 16) byteArrayOf((0x50 + value).toByte()) else byteArrayOf(1, value.toByte())
}

/** The eight characters after "#" in a descriptor (BIP380). They find typing and copying mistakes, not attackers. */
internal object DescriptorChecksum {
    private const val INPUT =
        "0123456789()[],'/*abcdefgh@:$%{}" + "IJKLMNOPQRSTUVWXYZ&+-.;<=>?!^_|~" + "ijklmnopqrstuvwxyzABCDEFGH`#\"\\ "
    private const val OUTPUT = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private val GENERATOR = longArrayOf(0xf5dee51989, 0xa9fdca3312, 0x1bab10e32d, 0x3706b1677a, 0x644d626ffd)

    /** Null when [text] has a character that a descriptor cannot have. */
    fun of(text: String): String? {
        var sum = 1L
        var groups = 0
        var count = 0
        for (character in text) {
            val at = INPUT.indexOf(character)
            if (at < 0) return null
            sum = next(sum, at and 31)
            groups = groups * 3 + (at shr 5)
            if (++count == 3) {
                sum = next(sum, groups)
                groups = 0
                count = 0
            }
        }
        if (count > 0) sum = next(sum, groups)
        repeat(8) { sum = next(sum, 0) }
        sum = sum xor 1
        return String(CharArray(8) { OUTPUT[((sum shr (5 * (7 - it))) and 31).toInt()] })
    }

    private fun next(sum: Long, value: Int): Long {
        val top = (sum shr 35).toInt()
        val shifted = ((sum and 0x7ffffffff) shl 5) xor value.toLong()
        return GENERATOR.foldIndexed(shifted) { i, all, part -> if ((top shr i) and 1 == 1) all xor part else all }
    }
}
