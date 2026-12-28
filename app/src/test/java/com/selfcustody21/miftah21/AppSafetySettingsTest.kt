// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element

/** Guards the settings that keep card data on the phone. */
class AppSafetySettingsTest {
    private val androidNs = "http://schemas.android.com/apk/res/android"

    private fun parse(path: String): Element =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(path)).documentElement

    @Test
    fun backupIsDisabled() {
        val app = parse("src/main/AndroidManifest.xml").getElementsByTagName("application").item(0) as Element
        assertEquals("false", app.getAttributeNS(androidNs, "allowBackup"))
        assertEquals("false", app.getAttributeNS(androidNs, "fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", app.getAttributeNS(androidNs, "dataExtractionRules"))
    }

    /** The app ID can never change after the first release: Android would see another app. */
    @Test
    fun appIdIsRight() {
        val build = File("build.gradle.kts").readText()
        val id = "com.selfcustody21.miftah21"
        assertEquals(id, Regex("applicationId = \"(.*)\"").findAll(build).single().groupValues[1])
        assertEquals(id, Regex("namespace = \"(.*)\"").findAll(build).single().groupValues[1])
        assertEquals("nothing may add to the app ID", 0, Regex("applicationIdSuffix").findAll(build).count())
        assertEquals(id, AppSafetySettingsTest::class.java.packageName)
    }

    /** Without this, on Android 8 to 10 another app could put its own screen on top inside Miftah21's window. */
    @Test
    fun noOtherAppCanJoinTheScreensOfMiftah() {
        val activity = parse("src/main/AndroidManifest.xml").getElementsByTagName("activity").item(0) as Element
        assertEquals(".MainActivity", activity.getAttributeNS(androidNs, "name"))
        assertEquals(true, activity.hasAttributeNS(androidNs, "taskAffinity"))
        assertEquals("", activity.getAttributeNS(androidNs, "taskAffinity"))
        assertEquals("", activity.getAttributeNS(androidNs, "allowTaskReparenting"))
    }

    @Test
    fun onlyNfcCameraAndHidingOtherWindows() {
        val manifest = parse("src/main/AndroidManifest.xml")
        val found = (0 until manifest.childNodes.length).mapNotNull { manifest.childNodes.item(it) as? Element }
            .filter { "permission" in it.tagName }.map { it.getAttributeNS(androidNs, "name") }
        assertEquals(listOf("NFC", "CAMERA", "HIDE_OVERLAY_WINDOWS").map { "android.permission.$it" }, found)
    }

    @Test
    fun nothingIsCopiedToCloudOrNewPhone() {
        val everyDomain = setOf(
            "root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref",
        )
        val rules = parse("src/main/res/xml/data_extraction_rules.xml")
        for (section in listOf("cloud-backup", "device-transfer")) {
            val element = rules.getElementsByTagName(section).item(0) as Element
            val excluded = element.getElementsByTagName("exclude")
            val domains = (0 until excluded.length).map { (excluded.item(it) as Element).getAttribute("domain") }
            assertEquals(section, everyDomain, domains.toSet())
            assertEquals(section, 0, element.getElementsByTagName("include").length)
        }
    }
}
