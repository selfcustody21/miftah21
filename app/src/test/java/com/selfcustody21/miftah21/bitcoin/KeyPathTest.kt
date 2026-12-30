// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.bitcoin

import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.flow.ExportEntry
import com.selfcustody21.miftah21.flow.ExportField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyPathTest {
    private fun problem(text: String) = (KeyPath.parse(text) as? PathResult.Invalid)?.problem

    @Test
    fun standardPaths() {
        val expected = mapOf(
            WalletType.SINGLE_NATIVE_SEGWIT to "m/84'/0'/7'",
            WalletType.SINGLE_NESTED_SEGWIT to "m/49'/0'/7'",
            WalletType.SINGLE_LEGACY to "m/44'/0'/7'",
            WalletType.SINGLE_TAPROOT to "m/86'/0'/7'",
            WalletType.MULTISIG_NATIVE_SEGWIT to "m/48'/0'/7'/2'",
            WalletType.MULTISIG_NESTED_SEGWIT to "m/48'/0'/7'/1'",
        )
        assertEquals(expected, WalletType.entries.associateWith { it.path(7).toString() })
        assertEquals("m/84'/0'/0'", ExportChoice().path.toString())
        assertEquals(listOf(WalletType.SINGLE_TAPROOT), WalletType.entries.filter { it.isTaproot })
    }

    @Test
    fun goodCustomPaths() {
        for (text in listOf("m/84'/0'/0'", "m/0", "m/45'", "m/48'/0'/2147483647'/2'", "m" + "/2147483647'".repeat(10))) {
            assertEquals(text, (KeyPath.parse(text) as PathResult.Valid).path.toString())
        }
    }

    @Test
    fun badCustomPaths() {
        for (text in listOf("", "m", "m/", "84'", "/84'", "m//0", "m/84''", "m/'", "m/84'/", "m/084'", "m/84h", "m/84H", "m/-1", "m/ 1", "m/1\n", "M/1", "m/٨٤")) {
            assertEquals(text, PathProblem.NOT_COMPLETE, problem(text))
        }
        assertEquals(PathProblem.TOO_LONG, problem("m" + "/0".repeat(11)))
        assertEquals(PathProblem.NUMBER_TOO_BIG, problem("m/2147483648"))
        assertEquals(PathProblem.NUMBER_TOO_BIG, problem("m/84'/0'/9999999999'"))
    }

    /** Every address needs two more steps, and the card allows 10. */
    @Test
    fun anExportHasRoomForAddresses() {
        fun entry(path: String) = ExportEntry().also { entry ->
            entry.start(ExportField.PATH, ExportChoice(customPath = KeyPath(listOf(PathStep(0, false)))))
            entry.deleteAll()
            path.forEach(entry::add)
        }
        for (steps in 1..10) {
            val path = List(steps) { "$it'" }.joinToString("/")
            val entry = entry(path)
            assertEquals("m/$path", entry.text)
            assertEquals("$steps", if (steps > 8) PathProblem.TOO_LONG else null, entry.problem)
            assertEquals("$steps", if (steps > 8) null else "m/$path", entry.result(ExportChoice())?.path?.toString())
        }
        assertNull("The longest one that is allowed can be typed", entry(List(8) { "2147483647'" }.joinToString("/")).problem)
    }

    /** Miftah21 finds single wallets only at the standard paths. */
    @Test
    fun aCustomPathOfASingleWalletIsNotFoundAgain() {
        fun isUnknown(path: String) = ExportChoice(customPath = (KeyPath.parse(path) as PathResult.Valid).path).isUnknownSingle
        for (path in listOf("m/84'/0'/0'", "m/49'/0'/7'", "m/44'/0'/2147483647'")) assertFalse(path, isUnknown(path))
        for (path in listOf("m/84'/0'/0", "m/84'/0'", "m/84'/0'/0'/0", "m/45'", "m/0", "m/48'/0'/0'/2'")) assertTrue(path, isUnknown(path))
        for (type in WalletType.entries) assertFalse(ExportChoice(type, 5).isUnknownSingle)
    }

    @Test
    fun taprootIsBlockedInCustomPaths() {
        for (text in listOf("m/86'", "m/86'/0'/0'", "m/86'/0'/5'/0/1", "m/86/0/0", "m/86'/1'/0'", "m/48'/0'/0'/3'")) {
            assertEquals(text, PathProblem.TAPROOT, problem(text))
        }
        // However it is written, it never becomes a path that can be used.
        for (text in listOf("m/86h/0h/0h", "m/086'/0'/0'", "m/86''/0'")) {
            assertTrue(text, KeyPath.parse(text) is PathResult.Invalid)
        }
        assertFalse(WalletType.SINGLE_NATIVE_SEGWIT.path(86).isTaproot)
    }

    @Test
    fun onlyBitcoinPaths() {
        for (text in listOf("m/84'/1'/0'", "m/44'/60'/0'", "m/48'/1'/0'/2'", "m/49'/0/0'")) {
            assertEquals(text, PathProblem.OTHER_COIN, problem(text))
        }
    }

    @Test
    fun taprootTextDependsOnTheCard() {
        for (minor in listOf(4, 11, 12, 13)) {
            assertEquals(TaprootStatus.CARD_CANNOT_SIGN, taprootStatus(AppletVersion(0, minor, 0, 5)))
        }
        for (version in listOf(AppletVersion(0, 14, 0, 1), AppletVersion(0, 15, 0, 1), AppletVersion(0, 16, 0, 2), AppletVersion(1, 0, 0, 0))) {
            assertEquals(TaprootStatus.NOT_AVAILABLE_YET, taprootStatus(version))
        }
    }
}
