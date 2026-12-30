// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Instrumentation
import android.app.KeyguardManager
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
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.VaultsFailed
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.preview.NfcTestActivity
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.saved.AndroidVaultCipher
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultFile
import java.io.File

/**
 * Saved vaults with Android's real key store, real screen lock and real question, only for an emulator: it changes the
 * screen lock. "save" and "after_update" are run before and after installing the app again. "all" is the rest.
 */
class SavedVaultsOnEmulator(private val test: Instrumentation, private val say: (String) -> Unit) {
    private val context = test.targetContext
    private val file = File(context.noBackupFilesDir, "vaults")
    private val store = VaultFile(file, AndroidVaultCipher(context))
    private val phone = FakePhone()
    private val flow: CardFlow

    init {
        NfcTestActivity.phone = phone
        val intent = Intent(context, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        flow = (test.startActivitySync(intent) as MainActivity).flow
    }

    fun run(part: String) {
        when (part) {
            "save" -> {
                shell("locksettings set-pin $LOCK")
                save()
            }
            "after_update" -> {
                openList(true)
                expect("open after the update", flow.savedVaults?.map { it.name } == listOf("Family"))
            }
            "finger" -> {
                // Somebody outside of this test touches the made-up fingerprint sensor.
                press(flow::leave)
                press(flow::openSettings)
                press(flow::openSavedVaults)
                waitFor("the fingerprint", 40_000) { flow.work == null }
                expect("opened with the fingerprint", flow.step is SavedStep.All && flow.savedVaults?.size == 1)
            }
            else -> all()
        }
    }

    private fun all() {
        press(store::deleteAll)
        shell("locksettings set-pin $LOCK")
        save()
        val good = file.readBytes()
        expect("nothing readable in the file", !String(good, Charsets.ISO_8859_1).contains(Regex("xpub|Family|multi")))

        openList(false)
        expect("going back opens nothing", flow.step is Step.Settings && flow.savedVaults == null)
        // The key alone, without any question, after the unlock is too old.
        Thread.sleep(11_000)
        expect("the key refuses without an unlock", store.open() == StoreResult.Failed(StoreProblem.NOT_UNLOCKED))
        openList(true)
        expect("opened again", flow.savedVaults?.single()?.name == "Family")

        for (place in listOf(0, 12, good.size / 2, good.size - 1)) {
            file.writeBytes(good.copyOf().also { it[place] = (it[place].toInt() xor 1).toByte() })
            openList(true)
            expect("changed byte $place is refused", problem == StoreProblem.CHANGED)
        }
        file.writeBytes(good.copyOf(good.size - 1))
        openList(true)
        expect("a shorter file is refused", problem == StoreProblem.CHANGED)
        file.writeBytes(good)

        val card = FakeCard(FakeCard.V12_5)
        openVerify(card)
        press(flow::useSavedVault)
        unlock(true)
        val wallet = (flow.step as? AddressStep.Start)?.wallet as? AddressWallet.Shared
        expect("the only vault of this card is chosen", wallet?.name == "Family" && wallet.isAutomatic)

        openList(true)
        press { flow.openSavedVault(checkNotNull(flow.savedVaults).single()) }
        press(flow::renameVault)
        press { flow.vaultName.type(flow.vaultName.text + "2") }
        press(flow::continueVaultName)
        unlock(true)
        expect("renamed", (flow.step as? SavedStep.One)?.saved?.name == "Family2")
        press(flow::deleteVault)
        press(flow::confirmDeleteVault)
        unlock(true)
        expect("deleted with its file", flow.savedVaults?.isEmpty() == true && !file.exists())

        save()
        shell("locksettings clear --old $LOCK")
        waitFor("no screen lock", 5_000) { !context.getSystemService(KeyguardManager::class.java).isDeviceSecure }
        press(flow::leave)
        press(flow::openSettings)
        press(flow::openSavedVaults)
        expect("not opened without a screen lock", problem == StoreProblem.NO_SCREEN_LOCK)
        shell("locksettings set-pin $LOCK")
        openList(true)
        expect("a new screen lock does not bring them back", problem == StoreProblem.KEY_LOST)
        press(flow::deleteVault)
        press(flow::confirmDeleteVault)
        expect("all deleted", !file.exists())
        save()
        openList(true)
        expect("saving works again", flow.savedVaults?.size == 1)
        press(store::deleteAll)
        shell("locksettings clear --old $LOCK")
    }

    private val problem get() = (flow.step as? VaultsFailed)?.problem

    private fun openVerify(card: FakeCard) {
        press(flow::leave)
        tap(card)
        press(flow::openPin)
        sendPin(card)
        press { flow.open(CardAction.VERIFY_ADDRESS) }
        press(flow::chooseWallet)
    }

    private fun save() {
        val card = FakeCard(FakeCard.V12_5)
        openVerify(card)
        press(flow::scanVault)
        press { flow.onScanned(QrFound.OfVault(Vault.parse(SampleSteps.savedVaults[0].vault.descriptor))) }
        press(flow::scanAddress)
        press { flow.onScanned(QrFound.Address(BitcoinAddress.parse(ADDRESS))) }
        sendPin(card)
        waitFor("the address", 10_000) { flow.step is AddressStep.Done }
        press(flow::saveVault)
        press(flow::toggleKeysCompared)
        press(flow::nameVault)
        press { flow.vaultName.type("Family") }
        press(flow::continueVaultName)
        unlock(true)
        val wallet = (flow.step as? AddressStep.Done)?.wallet as? AddressWallet.Shared
        expect("saved", wallet?.name == "Family" && file.exists())
    }

    private fun openList(isUnlocked: Boolean) {
        press(flow::leave)
        press(flow::openSettings)
        press(flow::openSavedVaults)
        unlock(isUnlocked)
    }

    /** Answers Android's own question, like a user. */
    private fun unlock(isRight: Boolean) {
        check(flow.isAskingUnlock) { "no question at ${flow.step}" }
        waitFor("Android's question", 10_000) { shell("dumpsys window").contains(Regex("mCurrentFocus=.*com.android.settings|mCurrentFocus=.*Biometric")) }
        Thread.sleep(2_000)
        if (isRight) {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) touchField()
            shell("input text $LOCK")
            shell("input keyevent 66")
            // Android's question sometimes loses what is typed too early. Then it is typed once more.
            val end = System.nanoTime() + 5_000_000_000
            while (flow.work != null && System.nanoTime() < end) Thread.sleep(100)
            if (flow.work != null) {
                repeat(LOCK.length) { shell("input keyevent 67") }
                shell("input text $LOCK")
                shell("input keyevent 66")
            }
        } else {
            shell("input keyevent 4")
            // On some phones the first one only closes the keyboard.
            Thread.sleep(1_500)
            if (flow.work != null) shell("input keyevent 4")
        }
        waitFor("the answer", 10_000) { flow.work == null }
        waitFor("Miftah21 again", 10_000) { shell("dumpsys window").contains(Regex("mCurrentFocus=.*NfcTestActivity")) }
    }

    /** On Android 8.0 "Cancel" has the focus on this page, so Enter would press it. A user touches the field first. */
    private fun touchField() {
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null || node.className == "android.widget.EditText" -> node
            else -> (0 until node.childCount).firstNotNullOfOrNull { find(node.getChild(it)) }
        }
        val field = checkNotNull(find(test.uiAutomation.rootInActiveWindow)) { "no field" }
        val place = Rect().also(field::getBoundsInScreen)
        shell("input tap ${place.centerX()} ${place.centerY()}")
        Thread.sleep(500)
    }

    private fun sendPin(card: FakeCard) {
        press {
            "1234".forEach(flow.pin::add)
            flow.submitPin()
        }
        tap(card)
    }

    private fun tap(card: FakeCard) {
        waitFor("looking for a card", 8_000) { phone.isLooking }
        val before = flow.tapsFinished
        phone.hold(card.newTap())
        test.waitForIdleSync()
        check(flow.tapsFinished == before + 1) { "card not used at ${flow.step}" }
    }

    private fun press(button: () -> Unit) {
        test.runOnMainSync(button)
        test.waitForIdleSync()
    }

    private fun expect(what: String, isTrue: Boolean) {
        check(isTrue) { "$what: ${flow.step}" }
        say("ok  $what")
    }

    private fun waitFor(what: String, timeout: Long, isTrue: () -> Boolean) {
        val end = System.nanoTime() + timeout * 1_000_000
        while (!isTrue()) {
            check(System.nanoTime() < end) { "waited too long for $what at ${flow.step}" }
            Thread.sleep(100)
        }
    }

    private fun shell(command: String) =
        ParcelFileDescriptor.AutoCloseInputStream(test.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    companion object {
        /** Only for the emulator. */
        const val LOCK = "2468"

        /** The first address of the sample vault. */
        const val ADDRESS = "bc1q6enyvy9r794w6c8c6palsydmkkrksa68j4mprmlwjnnanl7zssasgxc569"
    }
}
