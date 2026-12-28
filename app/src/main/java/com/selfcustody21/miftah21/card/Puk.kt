// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.security.SecureRandom

/** The unblock code. Miftah21 makes it, because people choose codes that are easy to guess. */
object Puk {
    const val LENGTH = 12

    /** No characters that look alike on paper: no 0 and O, 1, I and L, 2 and Z, 5 and S, 8 and B, or U and V. */
    const val CHARACTERS = "ACDEFGHJKMNPQRTVWXY34679"

    /** Gives [LENGTH] random characters, one by one, so no full PUK text is made. */
    fun make(random: SecureRandom = SecureRandom(), onCharacter: (Char) -> Unit) =
        repeat(LENGTH) { onCharacter(CHARACTERS[random.nextInt(CHARACTERS.length)]) }
}
