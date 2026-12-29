// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.preview.NfcTestActivity
import com.selfcustody21.miftah21.preview.SampleSteps
import java.io.File

/** The two name fields with the real keyboard of an emulator with Android 11 or newer. The vault name needs a screen lock. */
class NamesOnEmulator(private val test: Instrumentation, private val say: (String) -> Unit) {
    private val phone = FakePhone()
    private val vaults = File(test.targetContext.noBackupFilesDir, "vaults")
    private val activity: MainActivity
    private val flow: CardFlow

    init {
        NfcTestActivity.phone = phone
        val intent = Intent(test.targetContext, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activity = test.startActivitySync(intent) as MainActivity
        flow = activity.flow
    }

    fun run() {
        val before = autofillRequests()
        vaults.delete()
        // Without a name: to empty the field by code restarts the keyboard's connection, and letters typed then can be lost.
        val card = FakeCard(FakeCard.V12_5, label = ByteArray(0))
        open(card)
        press { flow.open(CardAction.CARD_NAME) }
        checkField("Continue")
        typeName("Two")
        check(flow.name.text == "Two") { "Miftah21 has another name than the field: ${flow.name.text}" }
        say("ok  the phone's keyboard types into the card name")
        shell("input keyevent 66")
        waitFor("the PIN screen") { flow.step is Step.EnterPin }
        waitFor("the phone's keyboard is gone") { keyboardTop() == null }
        say("ok  the PIN screen has only Miftah21's own keyboard")
        sendPin(card)
        waitFor("the saved name") { (flow.step as? Step.NameResult)?.card?.label == "Two" }
        say("ok  card name saved")

        press(flow::leave)
        setUpWithAName()

        press(flow::leave)
        open(card)
        press { flow.open(CardAction.VERIFY_ADDRESS) }
        press(flow::chooseWallet)
        press(flow::scanVault)
        press { flow.onScanned(QrFound.OfVault(Vault.parse("addwallet Family&${SampleSteps.savedVaults[0].vault.descriptor}"))) }
        press(flow::scanAddress)
        press { flow.onScanned(QrFound.Address(BitcoinAddress.parse(SavedVaultsOnEmulator.ADDRESS))) }
        sendPin(card)
        waitFor("the address") { flow.step is AddressStep.Done }
        // Without a screen lock, Miftah21 does not offer to save.
        press(flow::saveVault)
        if (flow.step is AddressStep.AskSave) {
            press(flow::toggleKeysCompared)
            press(flow::nameVault)
            check(flow.vaultName.text == "Family") { "the name in the QR code is not filled in" }
            checkField("Save")
            checkNotNull(field()) { "no field" }.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            waitFor("the question for the screen lock") { flow.work != null && !activity.hasWindowFocus() }
            typeScreenLock()
            waitFor("the saved vault") { ((flow.step as? AddressStep.Done)?.wallet as? AddressWallet.Shared)?.name == "Family" }
            say("ok  vault name, filled in from the QR code, and the Done key of the keyboard")
        } else {
            say("--  vault name: not without a screen lock")
        }
        press(flow::leave)
        vaults.delete()
        waitFor("no keyboard at the end") { keyboardTop() == null }
        val asked = autofillRequests() - before
        check(asked.isEmpty()) { "autofill was asked: $asked" }
        say("ok  autofill was never asked")
    }

    private fun setUpWithAName() {
        val card = FakeCard(FakeCard.V12_5, isSetUp = false, hasSeed = false, pinTries = 3, label = ByteArray(0), name = "new")
        tap(card)
        press {
            flow.open(CardAction.SET_UP)
            repeat(2) {
                "1234".forEach(flow.pin::add)
                flow.continueSetUp()
            }
            val puk = CharArray(flow.puk.length) { flow.puk[it] }
            flow.continueSetUp()
            puk.forEach(flow.typedPuk::add)
            flow.continueSetUp()
        }
        checkField("Skip")
        checkField("Continue")
        typeName("Three")
        shell("input keyevent 66")
        waitFor("the set up tap") { flow.step is Step.SetUpTap }
        waitFor("the phone's keyboard is gone") { keyboardTop() == null }
        tap(card)
        waitFor("the card with its name") { (flow.step as? Step.SetUpDone)?.card?.label == "Three" }
        say("ok  name typed during the set up, and saved in the same tap")
    }

    private fun checkField(button: String) {
        val top = waitForKeyboard()
        val nodes = nodes()
        val field = Rect().also(checkNotNull(field()) { "no field" }::getBoundsInScreen)
        val below = Rect().also { nodes.first { node -> node.text?.toString() == button }.getBoundsInScreen(it) }
        check(!field.isEmpty && !below.isEmpty && field.bottom <= below.top && below.bottom <= top) {
            "keyboard from $top covers: field $field, button $below"
        }
        val options = Regex("imeOptions=0x([0-9a-f]+)").findAll(shell("dumpsys input_method")).map { it.groupValues[1].toLong(16) }
        check(options.any { it and 0x1000000L != 0L }) { "the keyboard may learn" }
        say("ok  $button is above the keyboard, and the keyboard is asked not to learn")
    }

    /** Android keeps a history of them. */
    private fun autofillRequests() = shell("dumpsys autofill").lines().filter { " id=" in it && "NfcTestActivity" in it }.toSet()

    private fun nodes(): List<AccessibilityNodeInfo> =
        generateSequence(listOfNotNull(test.uiAutomation.rootInActiveWindow)) { all ->
            all.flatMap { node -> (0 until node.childCount).mapNotNull(node::getChild) }.ifEmpty { null }
        }.flatten().toList()

    /** Null for the short time in which Android has no active window. */
    private fun field() = nodes().also { if (it.isEmpty()) say("note  Android had no active window") }.singleOrNull { it.isEditable }

    /**
     * Types only once. Typing again could hide a problem, and slow text would then be in the field twice.
     */
    private fun typeName(text: String) {
        waitForKeyboard()
        shell("input text $text")
        waitFor({ "\"$text\" in the field, it has \"${field()?.text}\"" }) { field()?.text?.toString() == text }
    }

    /**
     * Waits until everything is ready and stays the same: the window, the field, the keyboard and its connection to
     * the field. On a busy emulator Android can show the keyboard, take it away and show it again. Gives its top.
     */
    private fun waitForKeyboard(): Int {
        var top: Int? = null
        var connection: String? = null
        var same = 0
        waitFor("the field and the keyboard to be ready", READY_SECONDS) {
            val before = top to connection
            top = keyboardTop()
            connection = keyboardConnection()
            if (before.first != null && top == null) say("note  Android took the keyboard away again")
            val isReady = activity.hasWindowFocus() && field()?.isFocused == true && top != null && connection != null
            same = if (isReady && before == top to connection) same + 1 else 0
            same >= 3
        }
        return checkNotNull(top)
    }

    /** Android's own question for the screen lock. */
    private fun typeScreenLock() {
        waitFor("the field for the screen lock to be ready", READY_SECONDS) {
            // Android gives the field the focus before its keyboard is there. What is typed then can be lost.
            !activity.hasWindowFocus() && lockField()?.isFocused == true && keyboardConnection() != null
        }
        shell("input text ${SavedVaultsOnEmulator.LOCK}")
        waitFor("the screen lock in its field") { lockField()?.text?.length == SavedVaultsOnEmulator.LOCK.length }
        shell("input keyevent 66")
    }

    private fun lockField() = nodes().firstOrNull { it.isPassword && it.packageName != activity.packageName }

    /** Null while the keyboard is not shown, or not connected to a field. */
    private fun keyboardConnection(): String? {
        val state = shell("dumpsys input_method")
        return if ("mInputShown=true" in state) Regex("mServedInputConnection=(?!null)\\S+").find(state)?.value else null
    }

    private fun keyboardTop(): Int? {
        var top: Int? = null
        test.runOnMainSync {
            val view = activity.window.decorView
            val insets = view.rootWindowInsets
            if (insets.isVisible(WindowInsets.Type.ime())) top = view.height - insets.getInsets(WindowInsets.Type.ime()).bottom
        }
        return top
    }

    private fun open(card: FakeCard) {
        tap(card)
        press(flow::openPin)
        sendPin(card)
    }

    private fun sendPin(card: FakeCard) {
        press {
            "1234".forEach(flow.pin::add)
            flow.submitPin()
        }
        tap(card)
    }

    private fun tap(card: FakeCard) {
        waitFor("looking for a card") { phone.isLooking }
        phone.hold(card.newTap())
        test.waitForIdleSync()
    }

    private fun press(button: () -> Unit) {
        test.runOnMainSync(button)
        test.waitForIdleSync()
    }

    private fun waitFor(what: String, seconds: Int = 8, isTrue: () -> Boolean) = waitFor({ what }, seconds, isTrue)

    private fun waitFor(what: () -> String, seconds: Int = 8, isTrue: () -> Boolean) {
        val end = System.nanoTime() + seconds * 1_000_000_000L
        while (!isTrue()) {
            check(System.nanoTime() < end) { "waited too long for ${what()} at ${flow.step}" }
            Thread.sleep(100)
        }
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    private companion object {
        /** An emulator that has just started is slow. */
        const val READY_SECONDS = 30
    }
}
