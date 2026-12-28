// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.about

import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.settings.isBetaVersion
import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutTest {
    private val sources = File("src/main/java").walk().filter { it.isFile }.toList()

    @Test
    fun reportHasOnlyFourFacts() {
        val info = ReportInfo("0.1.0-beta.1", "16", "Google Pixel 8", AppletVersion(0, 12, 0, 5))
        assertEquals("Miftah21: 0.1.0-beta.1\nAndroid: 16\nPhone: Google Pixel 8\nCard version: 0.12-0.5", info.text)
        assertEquals("Miftah21: 0.1.0-beta.1\nAndroid: 16\nPhone: Google Pixel 8", info.copy(applet = null).text)
    }

    @Test
    fun phoneNameSaysTheMakerOnce() {
        assertEquals("Google Pixel 8", phoneName("Google", "Pixel 8"))
        assertEquals("Samsung SM-S911B", phoneName("samsung", "SM-S911B"))
        assertEquals("Nothing A065", phoneName("Nothing", "Nothing A065"))
    }

    /** Nothing but the report info can reach the clipboard, and it is read only for "Paste address". */
    @Test
    fun clipboardIsUsedInTwoPlacesOnly() {
        val users = sources.filter { Regex("[cC]lipboard|ClipData|ClipEntry").containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(setOf("AboutScreen.kt", "ReportInfo.kt", "Paste.kt"), users.toSet())
        val screen = sources.single { it.name == "AboutScreen.kt" }.readText()
        assertEquals(1, Regex("setPrimaryClip").findAll(screen).count())
        assertTrue("fun copy(context: Context, info: ReportInfo)" in screen)
        assertFalse(Regex("getPrimaryClip|primaryClip\\b").containsMatchIn(screen))
        assertFalse("setPrimaryClip" in sources.single { it.name == "Paste.kt" }.readText())
        val readers = sources.filter { "copiedAddress(" in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("Paste.kt", "AddressScreens.kt"), readers)
        val paste = sources.single { it.name == "AddressScreens.kt" }.readText()
        assertTrue("{ actions.onPaste(copiedAddress(context)) }" in paste)
        assertEquals(1, Regex("copiedAddress\\(").findAll(paste).count())
    }

    @Test
    fun everyLicenseTextIsThere() {
        for (file in OtherWork.entries.map { it.file } + OWN_LICENSE_FILE + OWN_NOTICE_FILE) assertTrue(file, File("../licenses/$file").length() > 1_000)
        val all = File("../licenses").walk().filter { it.isFile }.map { it.relativeTo(File("../licenses")).path }.toSet()
        assertEquals("a license that no screen shows", all, (OtherWork.entries.map { it.file } + OWN_LICENSE_FILE + OWN_NOTICE_FILE).toSet())
    }

    /** The app shows the same license as the repository. */
    @Test
    fun licenseOfMiftahIsTheSameEverywhere() {
        assertEquals(File("../LICENSE").readText(), File("../licenses/$OWN_LICENSE_FILE").readText())
        fun words(file: String) = File(file).readText().split(Regex("\\s+")).joinToString(" ").trim()
        assertTrue(words("../NOTICE").startsWith(words("../licenses/$OWN_NOTICE_FILE")))
        assertEquals("GNU GPL, version 3", OWN_LICENSE)
    }

    /** The official text from gnu.org, not one letter changed. */
    @Test
    fun gplIsComplete() {
        val hash = MessageDigest.getInstance("SHA-256").digest(File("../LICENSE").readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986", hash)
    }

    /** Only other people's work is under the Apache license. */
    @Test
    fun ownFilesDoNotNameTheOldLicense() {
        for (file in listOf("README.md", "CONTRIBUTING.md", "docs/RELEASE-NOTES-0.1.0-beta.1.md")) {
            val text = File("../$file").readText()
            assertTrue(file, "Apache" !in text && "GPL-3.0-only" in text)
        }
    }

    /** The address may still change, so it is only here and in the README. */
    @Test
    fun addressIsInTwoPlacesOnly() {
        val address = "github.com/" + "selfcustody21"
        val texts = File("..").walk().onEnter { it.name !in setOf("build", ".git", ".gradle", ".kotlin", "third_party", ".idea") }
            .filter { it.isFile && it.extension in setOf("md", "yml", "xml", "kt", "kts", "sh", "") && it.length() < 1_000_000 }
        val users = texts.filter { address in it.readText() }.map { it.name }.toList()
        assertEquals(setOf("strings.xml", "README.md"), users.toSet())
        assertEquals(2, users.size)
    }

    @Test
    fun onlyBetaVersionsAreCalledBeta() {
        assertTrue("0.1.0-beta.1".isBetaVersion)
        for (version in listOf("0.1.0", "1.0.0-rc.1", "1.0.0")) assertFalse(version, version.isBetaVersion)
    }
}
