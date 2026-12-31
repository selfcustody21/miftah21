// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextDirection
import com.selfcustody21.miftah21.ui.theme.DarkPalette
import com.selfcustody21.miftah21.ui.theme.LightPalette
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import com.selfcustody21.miftah21.ui.theme.MiftahTextStyles
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    private val modes = mapOf("light" to LightPalette, "dark" to DarkPalette)

    private fun assertContrast(least: Float, mode: String, pairs: Map<String, Pair<Color, Color>>) {
        for ((name, pair) in pairs) {
            val ratio = contrast(pair.first, pair.second)
            assertTrue("$mode: $name is only $ratio", ratio >= least)
        }
    }

    /** WCAG AA for normal text is 4.5 to 1. Every text and background pair used in the app is listed. */
    @Test
    fun textIsReadable() {
        for ((mode, c) in modes) assertContrast(
            4.5f, mode,
            mapOf(
                "ink on card" to (c.Ink to c.Card), "ink on page" to (c.Ink to c.Page),
                "body on card" to (c.Body to c.Card), "body on page" to (c.Body to c.Page),
                "text on orange" to (c.OnOrange to c.Orange), "body on notice" to (c.Body to c.OrangeSoft), "body on error notice" to (c.Body to c.DangerSoft),
                "muted on card" to (c.Muted to c.Card), "muted on page" to (c.Muted to c.Page),
                "section on page" to (c.OrangeText to c.Page), "danger on page" to (c.Danger to c.Page),
                "danger on card" to (c.Danger to c.Card), "badge" to (c.OnNavy to c.Navy),
                "key" to (c.Ink to c.SpecialKey), "note" to (c.Muted to c.SpecialKey), "danger badge" to (c.Card to c.Danger),
                "confirmed notice and badge" to (c.Green to c.GreenSoft), "confirmed on card" to (c.Green to c.Card),
            ),
        )
    }

    /** WCAG asks 3 to 1 for shapes that carry meaning. */
    @Test
    fun shapesAreVisible() {
        for ((mode, c) in modes) assertContrast(
            3f, mode,
            mapOf(
                "warning icon" to (c.Danger to c.DangerSoft),
                "selected choice" to (c.OrangeText to c.Card),
                "other choice" to (c.Muted to c.Card),
                "text box" to (c.FieldLine to c.Card), "text box on page" to (c.FieldLine to c.Page),
                "badge edge on card" to (c.BadgeBorder to c.Card),
                "confirmed badge edge on card" to (c.Green to c.Card),
            ),
        )
        val dark = DarkPalette
        assertContrast(3f, "dark", mapOf("orange on card" to (dark.Orange to dark.Card), "orange on page" to (dark.Orange to dark.Page)))
    }

    /** "Change checked" also has a check mark and words, but the green must be easy to read. */
    @Test
    fun theGreenLineIsEasyToRead() {
        for ((mode, c) in modes) assertContrast(7f, mode, mapOf("change line" to (c.Green to c.Card)))
    }

    /** Only buttons have an orange line. A text box gets its line from "textBox", in every file. */
    @Test
    fun noTextBoxLooksLikeAButton() {
        val files = File("src/main/java").walk().filter { it.extension == "kt" }.associate { it.name to it.readText() }
        for ((name, text) in files) assertFalse(name, "border(2.dp, MiftahColors.Orange" in text)
        val boxes = files.filterKeys { it != "Components.kt" }.values.sumOf { it.split(".textBox(").size - 1 }
        assertEquals(6, boxes)
        val box = files.getValue("Components.kt").substringAfter("fun Modifier.textBox(").substringBefore("\n}")
        assertFalse("Orange" in box)
    }

    /** Red must not be mistaken for the brand orange. Compares hue: red is 0, orange about 33 degrees. */
    @Test
    fun dangerIsNotOrange() {
        for ((mode, c) in modes) {
            val difference = hue(c.Orange) - hue(c.Danger)
            assertTrue("$mode: only $difference degrees", difference > 25)
        }
    }

    @Test
    fun confirmedIsReallyGreen() {
        for ((mode, c) in modes) for (color in listOf(c.Green, c.GreenSoft)) {
            assertTrue(mode, color.green > color.red && color.green > color.blue)
        }
    }

    private fun hue(color: Color): Float {
        val high = maxOf(color.red, color.green, color.blue)
        val low = minOf(color.red, color.green, color.blue)
        assertEquals("a red or orange color", color.red, high)
        return 60 * (color.green - color.blue) / (high - low)
    }

    @Test
    fun codesAreAlwaysLeftToRight() {
        assertEquals(TextDirection.Ltr, MiftahTextStyles(LightPalette).Code.textDirection)
    }

    @Test
    fun appTextFollowsItsOwnDirection() {
        with(MiftahTextStyles(LightPalette)) {
            for (style in listOf(Title, Heading, Item, Body, Small, Note, Section)) {
                assertEquals(TextDirection.Content, style.textDirection)
            }
        }
    }

    @Test
    fun startWindowMatchesPageColor() {
        for ((folder, palette) in listOf("values" to LightPalette, "values-night" to DarkPalette)) {
            val hex = "#%06X".format(palette.Page.toArgb() and 0xFFFFFF)
            val xml = File("src/main/res/$folder/colors.xml").readText()
            assertTrue(folder, xml.contains("<color name=\"window_background\">$hex</color>"))
        }
    }

    /** The logo and the icon are never recolored: one version of each, with the original black, dark gray and orange. */
    @Test
    fun onlyTheOriginalLogos() {
        val res = File("src/main/res")
        assertEquals(
            listOf("logo_miftah.xml"),
            res.walk().map { it.name }.filter { it.startsWith("logo_") }.sorted().toList(),
        )
        val logo = listOf("#303030", "#111111", "#111111", "#F8931A")
        val key = "#111111"
        assertEquals(logo + key, colorsOf(File(res, "drawable/logo_miftah.xml")))
        assertEquals(logo + key, colorsOf(File(res, "drawable/ic_launcher_foreground.xml")))
        assertEquals(List(4) { "#000000" }, colorsOf(File(res, "drawable/ic_launcher_monochrome.xml")))
    }

    /** The app icon, its themed version and the picture on the screens have the same shapes, on plain white. */
    @Test
    fun oneIconEverywhere() {
        fun shapes(name: String) =
            Regex("pathData=\"([^\"]+)\"").findAll(File("src/main/res/drawable/$name.xml").readText()).map { it.groupValues[1] }.toList()
        assertEquals(4, shapes("logo_miftah").size)
        assertEquals(shapes("logo_miftah"), shapes("ic_launcher_foreground"))
        assertEquals(shapes("logo_miftah"), shapes("ic_launcher_monochrome"))
        val background = File("src/main/res/values/colors.xml").readText()
        assertTrue(background.contains("<color name=\"ic_launcher_background\">#FFFFFF</color>"))
    }

    private fun colorsOf(file: File) = Regex("#[0-9A-F]{6}").findAll(file.readText()).map { it.value }.toList()

    /** The first page, the beta notice and the About page show the same picture, in the same way. */
    @Test
    fun aboutShowsTheSameIconAsTheFirstPage() {
        for (page in listOf("OpeningScreen", "BetaNoticeScreen", "AboutScreen")) {
            assertTrue(page, "        MiftahHeader()" in File("src/main/java/com/selfcustody21/miftah21/ui/$page.kt").readText())
        }
    }

    /** The icon stays well inside the white circle. */
    @Test
    fun logoNeverTouchesTheCircle() {
        // The farthest point of the Miftah21 icon is 450 of 1000 parts away from the middle of its picture.
        assertTrue(MiftahSizes.LogoCircle.value / 2 - MiftahSizes.IconOnCircle.value * 0.45f >= 12)
    }
}
