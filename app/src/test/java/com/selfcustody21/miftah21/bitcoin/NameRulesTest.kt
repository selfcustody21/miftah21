// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The seed and the keys are official examples of BIP32, BIP38 and BIP39, and the example in the Bitcoin wiki. */
class NameRulesTest {
    private val seed = "legal winner thank year wave sausage worth useful legal winner thank yellow"
    private val extended = "xprv9s21ZrQH143K3QTDL4LXw2F7HEK3wJUD2nW2nRk4stbPy6cq3jPPqjiChkVvvNKmPGJxWUtg6LnF5kejMRNNU3TGtRBeJgk33yuGBxrMPHi"

    @Test
    fun secretsAreFound() {
        val secrets = listOf(
            seed, seed.uppercase(), seed.replace(" ", ", "), seed.replace(" ", "\n"), "Savings: $seed",
            seed.split(" ").mapIndexed { at, word -> "${at + 1}. $word" }.joinToString(" "),
            seed.split(" ").take(6).joinToString(" "),
            extended, "my key $extended", extended.replaceFirst("x", "z"),
            "5HueCGU8rMjxEXxiPuD5BDku4MkFqeZyd4dZ1jvhTVqvbTLvyTJ",
            "KwdMAjGmerYanjeui5SHS7JkmpZvVipYvB2LJGU1ZxJwYvP98617",
            "6PRVWUbkzzsbcVac2qwfssoUJAN1Xhrg6bNk8J7Nzm5H7kxEbn2Nh2ZoGg",
            "0C28FCA386C7A227600B2FE50B7CAE11EC86D3BF1FBE471BE89827E19D72AA1D",
            "0".repeat(48),
        )
        for (secret in secrets) {
            assertTrue(secret, NameRules.looksSecret(secret))
            assertNull(NameRules.suggestion(secret))
        }
    }

    @Test
    fun normalNamesAreFine() {
        val names = listOf(
            "", "Family", "Family gift card", "My home office", "Card 3 of 5", "2026-12-26", "xpub", "Caf\u00e9",
            "\u062e\u0632\u0646\u0629 \u0627\u0644\u0639\u0627\u0626\u0644\u0629", "\u91d1\u5eab 1", "\ud83d\udd11 Keys", "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu",
        )
        for (name in names) assertFalse(name, NameRules.looksSecret(name))
    }

    @Test
    fun oneVisibleLine() {
        assertEquals("a b c d", NameRules.clean(" a\nb\tc\u2028d "))
        assertEquals("Family", NameRules.clean("Fam\u200dily\u202e\u200f"))
        // The same letter, written in two ways.
        assertEquals(NameRules.clean("Caf\u00e9"), NameRules.clean("Cafe\u0301"))
    }

    @Test
    fun namesOfVaults() {
        assertTrue(SavedVault.isName("\u062e".repeat(30)) && SavedVault.isName("\ud83d\udd11".repeat(30)))
        for (name in listOf("", "  ", "x".repeat(31), "\u062e".repeat(31), "a\nb", "a\u200db")) assertFalse(SavedVault.isName(name))
        assertNull(NameRules.suggestion("cut \ufffd"))
        assertEquals("x".repeat(40), NameRules.suggestion("x".repeat(40)))
    }
}
