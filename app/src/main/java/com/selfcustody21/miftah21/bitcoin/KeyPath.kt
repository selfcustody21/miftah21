// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

/** One step of a path, such as 84' or 0. */
data class PathStep(val number: Int, val hardened: Boolean) {
    init {
        require(number >= 0)
    }

    override fun toString() = if (hardened) "$number'" else "$number"
}

/** Where a key is in the wallet, such as m/84'/0'/0'. */
data class KeyPath(val steps: List<PathStep>) {
    init {
        require(steps.size in 1..MAX_STEPS)
    }

    /**
     * True for m/86'/... (BIP86), and for script type 3' under m/48'/..., which other wallets use for
     * Taproot vaults. Also true without the ' mark, so that nothing slips through.
     */
    val isTaproot: Boolean
        get() = steps[0].number == 86 || (steps[0].number == 48 && steps.getOrNull(3)?.number == 3)

    /** The known wallet types say which coin a path is for: 0' is Bitcoin. Miftah21 exports only that. */
    val isForAnotherCoin: Boolean
        get() = steps[0].number in PATHS_WITH_COIN && steps.size > 1 && steps[1] != PathStep(0, true)

    /** The card can still make the keys of the addresses below it. */
    val fitsCard: Boolean
        get() = steps.size <= MAX_ACCOUNT_STEPS

    /** Without the "m/" at the start. */
    val withoutRoot: String
        get() = steps.joinToString("/")

    override fun toString() = "m/$withoutRoot"

    companion object {
        /** A Satochip card accepts at most 10 steps. */
        const val MAX_STEPS = 10

        /** Every address needs two more steps, so a longer account can never be used for signing. */
        const val MAX_ACCOUNT_STEPS = MAX_STEPS - 2
        private val PATHS_WITH_COIN = setOf(44, 48, 49, 84, 86)
        private val FORMAT = Regex("m(/(0|[1-9][0-9]{0,9})'?)+")

        fun parse(text: String): PathResult {
            if (!FORMAT.matches(text)) return PathResult.Invalid(PathProblem.NOT_COMPLETE)
            val parts = text.split("/").drop(1)
            if (parts.size > MAX_STEPS) return PathResult.Invalid(PathProblem.TOO_LONG)
            val steps = parts.map {
                val number = it.removeSuffix("'").toIntOrNull()
                    ?: return PathResult.Invalid(PathProblem.NUMBER_TOO_BIG)
                PathStep(number, hardened = it.endsWith("'"))
            }
            val path = KeyPath(steps)
            return when {
                path.isTaproot -> PathResult.Invalid(PathProblem.TAPROOT)
                path.isForAnotherCoin -> PathResult.Invalid(PathProblem.OTHER_COIN)
                else -> PathResult.Valid(path)
            }
        }
    }
}

sealed interface PathResult {
    data class Valid(val path: KeyPath) : PathResult
    data class Invalid(val problem: PathProblem) : PathResult
}

enum class PathProblem {
    NOT_COMPLETE,
    TOO_LONG,

    /** The largest number is 2147483647. */
    NUMBER_TOO_BIG,
    TAPROOT,
    OTHER_COIN,
}
