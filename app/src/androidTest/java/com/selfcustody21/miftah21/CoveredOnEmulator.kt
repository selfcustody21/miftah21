// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.preview.NfcTestActivity
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.saved.AndroidVaultCipher
import com.selfcustody21.miftah21.saved.VaultFile
import java.io.File

/**
 * Real touches while something covers a part of the page. The volume bar of the phone does that on every Android version,
 * so no other app is needed. Up to Android 11 the touch must be ignored. It sets and removes a screen lock.
 */
class CoveredOnEmulator(private val test: Instrumentation, private val say: (String) -> Unit) {
    private val context = test.targetContext
    private val phone = FakePhone()
    private val flow: CardFlow
    private val isGuarded = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    private val covered = context.getString(R.string.screen_covered)

    init {
        // What a stopped run left behind.
        VaultFile(File(context.noBackupFilesDir, "vaults"), AndroidVaultCipher(context)).deleteAll()
        NfcTestActivity.phone = phone
        val intent = Intent(context, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        flow = (test.startActivitySync(intent) as MainActivity).flow
    }

    fun run() {
        strictPage()
        pinPage()
        message()
        shell("locksettings set-pin ${SavedVaultsOnEmulator.LOCK}")
        try {
            namePageAndUnlock()
        } finally {
            shell("locksettings clear --old ${SavedVaultsOnEmulator.LOCK}")
        }
    }

    /** The button is in the middle of the page: on Android 8 the volume bar is at the top, over the buttons there. */
    private fun strictPage() {
        press(flow::leave)
        press(flow::openSettings)
        val button = middle(context.getString(R.string.about_title))
        cover()
        touch(button)
        if (!isGuarded) return expect("a touch next to the volume bar works", flow.step is Step.About)
        expect("a touch next to the volume bar is ignored", flow.step is Step.Settings)
        expect("the page says why", isShown(covered))
        uncover()
        expect("the text waits for the next touch", isShown(covered))
        touch(button)
        expect("the next touch works at once", flow.step is Step.About)
        expect("the text is gone", !isShown(covered))
        cover()
        touch(button)
        expect("ignored again", flow.step is Step.About && isShown(covered))
        shell("input keyevent 4")
        Thread.sleep(500)
        expect("Back works while the page is covered", flow.step is Step.Settings)
        uncover()
    }

    private fun pinPage() {
        val card = FakeCard(FakeCard.V12_5)
        press(flow::leave)
        tap(card)
        press(flow::openPin)
        val keys = middle(context.getString(if (Build.VERSION.SDK_INT < 34) R.string.key_hidden_ask else R.string.key_hidden_info))
        cover()
        touch(keys)
        expect("no key of the PIN while covered", flow.pin.length == if (isGuarded) 0 else 1)
        uncover()
        val before = flow.pin.length
        touch(keys)
        expect("the PIN can be typed again", flow.pin.length == before + 1)
    }

    private fun message() {
        press(flow::leave)
        press(flow::openSettings)
        // After a finished tap, the same card on the phone is not told again for a moment.
        Thread.sleep(3_500)
        val before = flow.cardsNotNeeded
        phone.hold(FakeCard(FakeCard.V12_5))
        expect("the card is not used here", flow.cardsNotNeeded == before + 1)
        Thread.sleep(700)
        expect("the message about the card", isShown(context.getString(R.string.card_not_needed)))
        touch(middle(context.getString(R.string.about_title)))
        expect("a touch works while the message is shown", flow.step is Step.About)
        waitFor("the message to go away") { !isShown(context.getString(R.string.card_not_needed)) }
        say("ok  the message goes away")
    }

    private fun namePageAndUnlock() {
        val card = FakeCard(FakeCard.V12_5)
        press(flow::leave)
        tap(card)
        press(flow::openPin)
        sendPin(card)
        press { flow.open(CardAction.VERIFY_ADDRESS) }
        press(flow::chooseWallet)
        press(flow::scanVault)
        press { flow.onScanned(QrFound.OfVault(Vault.parse(SampleSteps.savedVaults[0].vault.descriptor))) }
        press(flow::scanAddress)
        press { flow.onScanned(QrFound.Address(BitcoinAddress.parse(SavedVaultsOnEmulator.ADDRESS))) }
        sendPin(card)
        waitFor("the address") { flow.step is AddressStep.Done }
        press(flow::saveVault)
        press(flow::toggleKeysCompared)
        press(flow::nameVault)
        press { flow.vaultName.type("Family") }
        // With the phone's keyboard open: the drop at the cursor, and then the copy and paste bar.
        waitFor("the field") { find("Family") != null }
        Thread.sleep(1_500)
        val field = middle("Family")
        touch(field)
        shell("input swipe ${field.first} ${field.second} ${field.first} ${field.second} 1000")
        Thread.sleep(1_000)
        touch(middle(context.getString(R.string.saved_name_save)))
        // The first touch may only close the bar.
        if (!flow.isAskingUnlock) touch(middle(context.getString(R.string.saved_name_save)))
        expect("a name can be saved with the copy and paste bar open", flow.isAskingUnlock)
        unlock()
        expect("saved after the unlock", (flow.step as? AddressStep.Done)?.canSave == false)
        touch(middle(context.getString(R.string.address_another)))
        expect("the first touch after the unlock works", flow.step is AddressStep.Start && !isShown(covered))
        press(flow::leave)
        press(flow::openSettings)
        touch(middle(context.getString(R.string.saved_title)))
        expect("a touch opens the question", flow.isAskingUnlock)
        unlock()
        expect("the list after the unlock", flow.step is SavedStep.All)
        touch(middle("Family"))
        expect("a touch in the list works", flow.step is SavedStep.One && !isShown(covered))
        press(flow::deleteVault)
        press(flow::confirmDeleteVault)
        if (flow.isAskingUnlock) unlock()
    }

    private fun unlock() {
        waitFor("Android's question") { shell("dumpsys window").contains(Regex("mCurrentFocus=.*com.android.settings|mCurrentFocus=.*Biometric")) }
        Thread.sleep(2_000)
        shell("input text ${SavedVaultsOnEmulator.LOCK}")
        shell("input keyevent 66")
        waitFor("the answer") { flow.work == null }
        waitFor("Miftah21 again") { shell("dumpsys window").contains(Regex("mCurrentFocus=.*NfcTestActivity")) }
        Thread.sleep(500)
    }

    private fun cover() {
        shell("input keyevent 24")
        Thread.sleep(700)
    }

    private fun uncover() = Thread.sleep(4_500)

    private fun touch(at: Pair<Int, Int>) {
        shell("input tap ${at.first} ${at.second}")
        Thread.sleep(500)
        test.waitForIdleSync()
    }

    private fun middle(text: String): Pair<Int, Int> {
        val area = Rect()
        waitFor(text) { find(text) != null }
        // It may still move, for example when the keyboard opens.
        Thread.sleep(300)
        find(text)!!.getBoundsInScreen(area)
        return area.centerX() to area.centerY()
    }

    private fun isShown(text: String) = find(text) != null

    private fun find(text: String): AccessibilityNodeInfo? {
        fun look(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null -> null
            node.text?.contains(text) == true || node.contentDescription?.contains(text) == true -> node
            else -> (0 until node.childCount).firstNotNullOfOrNull { look(node.getChild(it)) }
        }
        return test.uiAutomation.windows.filter { it.root?.packageName == context.packageName }.firstNotNullOfOrNull { look(it.root) }
            ?: look(test.uiAutomation.rootInActiveWindow)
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
        val before = flow.tapsFinished
        phone.hold(card.newTap())
        test.waitForIdleSync()
        check(flow.tapsFinished == before + 1) { "card not used at ${flow.step}" }
    }

    private fun press(button: () -> Unit) {
        test.runOnMainSync(button)
        test.waitForIdleSync()
        Thread.sleep(100)
    }

    private fun expect(what: String, isTrue: Boolean) {
        check(isTrue) { "$what: ${flow.step}" }
        say("ok  $what")
    }

    private fun waitFor(what: String, isTrue: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (!isTrue()) {
            check(System.nanoTime() < end) { "waited too long for $what at ${flow.step}" }
            Thread.sleep(100)
        }
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }
}
