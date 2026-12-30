// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Instrumentation
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.preview.NfcTestActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** The warning about apps with accessibility access, with the real lists of Android and a real service: [QuietService]. */
class AccessOnEmulator(private val test: Instrumentation, private val say: (String) -> Unit) {
    private val context = test.targetContext
    private val other = test.context.packageName
    private val service = "$other/${QuietService::class.java.name}"

    /** Without this flag, Android turns every service off during a test. */
    private val ui = test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private val phone = FakePhone()
    private val title = context.getString(R.string.access_title)
    private val intent = Intent(context, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    private lateinit var activity: MainActivity
    private val flow: CardFlow get() = activity.flow

    fun run() {
        turnOff()
        forget()
        NfcTestActivity.phone = phone
        try {
            activity = test.startActivitySync(intent) as MainActivity
            waitFor("the first page") { phone.isLooking }
            expect("no service, no warning", !isShown(title))
            whileAPinIsTyped()
            whileACardWorks()
            fromTheBackground()
        } finally {
            turnOff()
            forget()
        }
    }

    private fun whileAPinIsTyped() {
        phone.hold(FakeCard(FakeCard.V12_5).newTap())
        press(flow::openPin)
        press { "5678".forEach(flow.pin::add) }
        val from = System.nanoTime()
        turnOn()
        waitFor("the warning") { isShown(title) }
        say("ok  the warning comes ${(System.nanoTime() - from) / 1_000_000} ms after the access was given")
        expect("it has the name and the package", isShown("Miftah21 test") && isShown(other) && isShown(context.getString(R.string.access_info)))
        expect("the PIN page is not behind it", !isShown(context.getString(R.string.enter_pin)))
        phone.hold(FakeCard(FakeCard.V12_5).newTap())
        expect("no card is used behind it", flow.step is Step.EnterPin && flow.work == null)
        click(context.getString(R.string.access_continue))
        waitFor("the PIN page") { isShown(context.getString(R.string.enter_pin)) }
        expect("the PIN page is back, and nothing is lost", !isShown(title) && flow.step is Step.EnterPin && flow.pin.length == 4)

        turnOff()
        Thread.sleep(500)
        turnOn()
        Thread.sleep(3_500)
        expect("a known app is not shown again", !isShown(title))
        turnOff()
        test.runOnMainSync { forget() }
        restart()
    }

    /** The card stops in the middle of the tap until the service is on. */
    private fun whileACardWorks() {
        val inTheMiddle = CountDownLatch(1)
        val goOn = CountDownLatch(1)
        val card = FakeCard(FakeCard.V12_5).newTap()
        var commands = 0
        val slow = object : CardTransport by card {
            override fun transceive(command: ByteArray): ByteArray {
                if (++commands == 3) {
                    inTheMiddle.countDown()
                    goOn.await(15, TimeUnit.SECONDS)
                }
                return card.transceive(command)
            }
        }
        waitFor("looking for a card") { phone.isLooking }
        val tap = thread { phone.hold(slow) }
        check(inTheMiddle.await(10, TimeUnit.SECONDS)) { "the card got no command" }
        turnOn()
        waitFor("the check") { activity.access.isNeeded }
        Thread.sleep(700)
        expect("the card goes on without the page", !isShown(title) && flow.work != null)
        goOn.countDown()
        tap.join(10_000)
        waitFor("the warning after the tap") { isShown(title) }
        expect("the tap was finished", flow.step is Step.Overview && flow.work == null && commands > 3)
        click(context.getString(R.string.access_continue))
        waitFor("the page to go away") { !isShown(title) }
        expect("the result of the tap is there", !isShown(title) && flow.step is Step.Overview)
        turnOff()
        test.runOnMainSync { forget() }
        restart()
    }

    private fun fromTheBackground() {
        shell("input keyevent 3")
        Thread.sleep(1_000)
        turnOn()
        Thread.sleep(1_000)
        bringBack()
        waitFor("the warning after coming back") { isShown(title) }
        say("ok  the warning is there when the app comes back")
        click(context.getString(R.string.access_settings))
        waitFor("Android's settings") { ui.rootInActiveWindow?.packageName?.let { it != context.packageName } == true }
        say("ok  the button opens the settings")
        turnOff()
        shell("input keyevent 4")
        waitFor("the app") { ui.rootInActiveWindow?.packageName == context.packageName }
        expect("no warning after the access was turned off", !isShown(title))
    }

    /** The answer is read only when the app starts. */
    private fun restart() {
        test.runOnMainSync(activity::finish)
        Thread.sleep(700)
        activity = test.startActivitySync(intent) as MainActivity
        expect("a new start without the access", !isShown(title))
    }

    private fun bringBack() {
        context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        Thread.sleep(1_000)
    }

    private fun forget() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().remove("known_accessibility_apps").commit()
    }

    private fun turnOn() {
        shell("settings put secure enabled_accessibility_services $service")
        shell("settings put secure accessibility_enabled 1")
    }

    private fun turnOff() {
        shell("settings delete secure enabled_accessibility_services")
        shell("settings put secure accessibility_enabled 0")
    }

    private fun find(text: String): AccessibilityNodeInfo? {
        fun look(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null -> null
            node.text?.toString() == text -> node
            else -> (0 until node.childCount).firstNotNullOfOrNull { look(node.getChild(it)) }
        }
        return look(ui.rootInActiveWindow?.takeIf { it.packageName == context.packageName })
    }

    private fun isShown(text: String) = find(text) != null

    private fun click(text: String) {
        waitFor("the button $text") { isShown(text) }
        generateSequence(find(text)) { it.parent }.first { it.isClickable }.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Thread.sleep(700)
        test.waitForIdleSync()
    }

    private fun press(button: () -> Unit) {
        test.runOnMainSync(button)
        test.waitForIdleSync()
    }

    private fun expect(what: String, isTrue: Boolean) {
        check(isTrue) { "$what: ${flow.step::class.simpleName}, ${flow.work}, ${activity.access.apps}" }
        say("ok  $what")
    }

    private fun waitFor(what: String, isTrue: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!isTrue()) {
            check(System.nanoTime() < end) { "waited too long for $what: ${flow.step::class.simpleName}, ${activity.access.apps}" }
            Thread.sleep(50)
        }
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { String(it.readBytes()) }
}
