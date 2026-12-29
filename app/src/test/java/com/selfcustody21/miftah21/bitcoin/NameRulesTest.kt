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

    /** None of them can be seen, and all of them are a part of a name only when somebody wants to deceive. */
    @Test
    fun hiddenCharactersAreRemoved() {
        val hidden = listOf(
            0x00AD, 0x034F, 0x061C, 0x115F, 0x1160, 0x17B4, 0x17B5, 0x180B, 0x180E, 0x180F, 0x200B, 0x200D, 0x202E, 0x2060, 0x2065,
            0x2800, 0x3164, 0xFE00, 0xFE0F, 0xFEFF, 0xFFA0, 0xFFF0, 0x1BCA0, 0x1D173, 0xE0001, 0xE0041, 0xE007F, 0xE0100, 0xE01EF,
        ).map { String(Character.toChars(it)) } + "\ud83d" + "\udd11"
        for (character in hidden) for (name in listOf("Family$character", "Fam${character}ily", "${character}Family")) {
            val what = character.map { "%04x".format(it.code) }.toString()
            assertEquals(what, "Family", NameRules.clean(name))
            assertEquals(what, "", NameRules.clean(character))
            assertTrue(what, NameRules.isSame("Family", name))
        }
    }

    @Test
    fun namesThatLookTheSame() {
        val same = listOf(
            "Family" to "FAMILY", "My  vault" to "my vault", "My\u00a0vault" to "My vault", "Family " to "Family",
            "Caf\u00e9" to "Cafe\u0301", "\u2764\ufe0f" to "\u2764", "\uff26amily" to "Family", "o\ufb03ce" to "office",
            "\ufefb" to "\u0644\u0627",
        )
        for ((one, other) in same) assertTrue("$one / $other", NameRules.isSame(one, other) && NameRules.isSame(other, one))
        val others = listOf("Family" to "Family 2", "Family" to "Fam ily", "\ud83d\udd11" to "\ud83d\udd12", "Cafe" to "Caf\u00e9")
        for ((one, other) in others) assertFalse("$one / $other", NameRules.isSame(one, other))
    }

    /** Any language, and emoji with everything that can be seen of them. */
    @Test
    fun normalNamesStayAsTheyAre() {
        val names = listOf(
            "Family", "Caf\u00e9", "\u062e\u0632\u0646\u0629 \u0627\u0644\u0639\u0627\u0626\u0644\u0629", "\u91d1\u5eab 1", "\uac00\uc871",
            "\u0928\u093f\u0927\u093f", "\u05db\u05e1\u05e4\u05ea", "\ud83d\udd11 Keys", "\u2764\ufe0f Family", "Vault 1\ufe0f\u20e3",
            "\ud83c\uddf8\ud83c\udde6", "\ud83d\udc4d\ud83c\udffd", "\u203c\ufe0f",
        )
        for (name in names) {
            assertEquals(name, NameRules.clean(name))
            assertTrue(name, SavedVault.isName(name))
        }
        // A family emoji is shown as its people. The same as before.
        assertEquals("\ud83d\udc68\ud83d\udc67", NameRules.clean("\ud83d\udc68\u200d\ud83d\udc67"))
    }
}
