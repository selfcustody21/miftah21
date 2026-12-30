// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Activity
import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.preview.NfcTestActivity
import com.selfcustody21.miftah21.preview.PreviewActivity
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.ui.hasSecret
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Reads the pages and the events like any app with accessibility access. No secret may be found, unless the user
 * allowed it. From Android 14 this is so when another app has the access. The made-up pages are shown as on an old phone there.
 * [onlyReal]: without the made-up pages, which take several minutes.
 */
class SecretsOnEmulator(private val test: Instrumentation, private val onlyReal: Boolean, private val say: (String) -> Unit) {
    private val context = test.targetContext
    private val service = "${test.context.packageName}/${QuietService::class.java.name}"

    /** Without this flag, Android turns every service off during a test. */
    private val ui = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val events = ConcurrentLinkedQueue<String>()
    private val problems = mutableListOf<String>()
    private val isOld = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun run() {
        ui.setOnAccessibilityEventListener { event ->
            if (event.packageName == context.packageName) events += event.text.map { "$it" } + listOfNotNull(event.contentDescription).map { "$it" }
        }
        if (!onlyReal) samples()
        turnOff()
        try {
            realPages()
        } finally {
            turnOff()
        }
        check(problems.isEmpty()) { problems }
    }

    private fun samples() {
        for ((name, step) in SampleSteps.all.filter { (name, step) -> step.hasSecret || name.startsWith(SHOWN_KEY) }) {
            val hidden = show(name, if (isOld) null else "hide")
            if (hidden.isNotEmpty()) problems += "$name can be read: $hidden"
            val isHiddenNamed = lastPage.any { it == context.getString(R.string.export_hidden) }
            val allowed = show(name, "allow")
            // A hidden PIN stays hidden, and an empty box has no letters. The words and the new PUK are always there.
            val mustShow = step is Step.CheckWords || step is Step.ShowPuk || name.endsWith("_shown") || step is Step.TypeWord ||
                step is Step.ShowExport
            if (step is Step.ShowExport && !isHiddenNamed) problems += "$name does not say that the key is hidden"
            if (mustShow && allowed.isEmpty()) problems += "$name cannot be read, but the user allowed it"
            say("${if (hidden.isEmpty()) "ok" else "BAD"}  $name: ${hidden.size} secrets, after allowing ${allowed.size}")
        }
    }

    private var lastPage = emptyList<String>()

    private fun show(name: String, reader: String?): List<String> {
        events.clear()
        val intent = Intent(context, PreviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("screen", name).putExtra("reader", reader)
        val activity: Activity = test.startActivitySync(intent)
        Thread.sleep(700)
        test.waitForIdleSync()
        // The text of the exported key is under its QR code. What is not on the screen is not told to anybody.
        if (name.startsWith(SHOWN_KEY)) scrollDown()
        val found = secrets()
        lastPage = page()
        test.runOnMainSync(activity::finish)
        test.waitForIdleSync()
        return found
    }

    /** Single characters are the keys, a PIN, a PUK or letters. The places of the words have one character too. */
    private fun secrets(): List<String> {
        val texts = page() + events
        val words = setOf("abandon", "mushroom", "ability", "able", "about", "above")
        val single = texts.filter { it.length == 1 && !it.single().isWhitespace() }
        val isWordPage = texts.any { it == context.getString(R.string.import_check_title) }
        val long = texts.filter { text -> words.any { it in text.lowercase() } || "]xpub" in text || text.startsWith("xpub") }
        return long + if (isWordPage) single.filter { it[0] !in '1'..'9' } else single
    }

    private fun realPages() {
        val phone = FakePhone()
        NfcTestActivity.phone = phone
        val intent = Intent(context, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val flow = (test.startActivitySync(intent) as MainActivity).flow
        fun openPin() {
            waitFor("looking for a card") { phone.isLooking }
            phone.hold(FakeCard(FakeCard.V12_5).newTap())
            press(flow::openPin)
            press(flow.pin::toggleShown)
            press { "5678".forEach(flow.pin::add) }
            Thread.sleep(500)
        }
        openPin()
        if (!isOld) {
            waitFor("the PIN, with no other app") { secrets().count { it in "5678" } >= 4 }
            expect("nothing is asked with no other app", page().none { it == context.getString(R.string.screen_reader_use) })
            shell("settings put secure enabled_accessibility_services $service")
            shell("settings put secure accessibility_enabled 1")
            waitFor("the warning") { page().any { it == context.getString(R.string.access_title) } }
            events.clear()
            click(R.string.access_continue)
            say("ok  another app has the access, and it says that it is a tool for people with disabilities")
        }
        expect("a shown PIN is not read", secrets().isEmpty())
        click(R.string.screen_reader_use)
        waitFor("the question with the warning") { page().any { it == context.getString(R.string.screen_reader_warning) } }
        say("ok  the question has the warning")
        click(R.string.screen_reader_hide)
        expect("still hidden", secrets().isEmpty() && flow.pin.length == 4)
        click(R.string.screen_reader_use)
        click(R.string.screen_reader_allow)
        waitFor("the PIN and its keys after allowing") { page().let { page -> listOf("5", "6", "7", "8", "a").all { it in page } } }
        say("ok  the PIN and its keys are read after allowing")
        waitFor("the button to go away") { page().none { it == context.getString(R.string.screen_reader_use) } }
        say("ok  the button is gone")
        shell("input keyevent 3")
        Thread.sleep(1_500)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        Thread.sleep(1_500)
        events.clear()
        openPin()
        expect("hidden again after the app was left", secrets().isEmpty())
        if (isOld) return
        turnOff()
        waitFor("the PIN after the access was turned off") { secrets().isNotEmpty() }
        say("ok  as before after the access was turned off")
    }

    private fun turnOff() {
        shell("settings delete secure enabled_accessibility_services")
        shell("settings put secure accessibility_enabled 0")
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().remove("known_accessibility_apps").commit()
    }

    private fun page(): List<String> {
        val found = mutableListOf<String>()
        fun look(node: AccessibilityNodeInfo?) {
            node ?: return
            node.text?.let { found += "$it" }
            node.contentDescription?.let { found += "$it" }
            for (i in 0 until node.childCount) look(node.getChild(i))
        }
        // Right after the access of an app changed, Android has no page for a moment.
        val end = System.nanoTime() + 5_000_000_000
        do {
            look(ui.rootInActiveWindow?.takeIf { it.packageName == context.packageName })
            if (found.isEmpty()) Thread.sleep(100)
        } while (found.isEmpty() && System.nanoTime() < end)
        check(found.isNotEmpty()) { "nothing can be read at all" }
        return found
    }

    private fun scrollDown() {
        fun look(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null || node.isScrollable -> node
            else -> (0 until node.childCount).firstNotNullOfOrNull { look(node.getChild(it)) }
        }
        repeat(MAX_SCROLLS) {
            if (look(ui.rootInActiveWindow)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) != true) return
            Thread.sleep(500)
            test.waitForIdleSync()
        }
    }

    private fun click(text: Int) {
        fun look(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null -> null
            node.text?.toString() == context.getString(text) -> generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
            else -> (0 until node.childCount).firstNotNullOfOrNull { look(node.getChild(it)) }
        }
        waitFor("the button ${context.getString(text)}") { look(ui.rootInActiveWindow) != null }
        look(ui.rootInActiveWindow)!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Thread.sleep(700)
        test.waitForIdleSync()
    }

    private fun press(button: () -> Unit) {
        test.runOnMainSync(button)
        test.waitForIdleSync()
    }

    private fun expect(what: String, isTrue: Boolean) {
        check(isTrue) { "$what: ${page()}" }
        say("ok  $what")
    }

    private fun waitFor(what: String, isTrue: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!isTrue()) {
            check(System.nanoTime() < end) { "waited too long for $what" }
            Thread.sleep(100)
        }
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { String(it.readBytes()) }

    private companion object {
        const val SHOWN_KEY = "key_visible"
        const val MAX_SCROLLS = 6
    }
}
