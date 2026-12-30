// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.TapWays
import com.selfcustody21.miftah21.nfc.FakePhone
import com.selfcustody21.miftah21.nfc.NfcCardReader
import com.selfcustody21.miftah21.preview.NfcTestActivity
import com.selfcustody21.miftah21.ui.TAP_HELP_MS

/**
 * The real app in an emulator: real screens, real camera, real camera question. Only the NFC chip and the card are
 * made up. It goes to every tap screen from the opening screen and proves that a card is found there.
 *
 * The emulator's camera must show a published SeedQR. Before the test, Miftah21 must not have the camera permission.
 */
class TapScreensOnEmulator : Instrumentation() {
    private val phone = FakePhone()
    private val problems = mutableListOf<String>()
    private lateinit var flow: CardFlow
    private var questions = 0

    /** Empty: the tap screens. Else a part of [SavedVaultsOnEmulator]. */
    private var vaultPart = ""

    /** Only [NamesOnEmulator]. */
    private var isNames = false

    /** Only [CoveredOnEmulator]. */
    private var isCovered = false

    /** Only [SecretsOnEmulator]. */
    private var isSecrets = false
    private var isSecretsReal = false

    /** Only [AccessOnEmulator]. */
    private var isAccess = false

    /** Only [SignedPageOnEmulator]. */
    private var isPages = false

    /** LIGHT or DARK: only a [MakerPicture]. */
    private var picture = ""

    override fun onCreate(arguments: Bundle?) {
        vaultPart = arguments?.getString("vaults").orEmpty()
        isNames = arguments?.getString("names") != null
        isCovered = arguments?.getString("covered") != null
        isSecrets = arguments?.getString("secrets") != null
        isSecretsReal = arguments?.getString("secrets") == "real"
        isAccess = arguments?.getString("access") != null
        isPages = arguments?.getString("pages") != null
        picture = arguments?.getString("maker").orEmpty()
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        super.onStart()
        try {
            when {
                picture.isNotEmpty() -> MakerPicture(this, ::say).take(picture)
                isCovered -> CoveredOnEmulator(this, ::say).run()
                isSecrets -> SecretsOnEmulator(this, onlyReal = isSecretsReal, ::say).run()
                isAccess -> AccessOnEmulator(this, ::say).run()
                isPages -> SignedPageOnEmulator(this, ::say).run()
                isNames -> NamesOnEmulator(this, ::say).run()
                vaultPart.isNotEmpty() -> SavedVaultsOnEmulator(this, ::say).run(vaultPart)
                else -> run()
            }
        } catch (e: Throwable) {
            problems += "$e"
            Log.e(TAG, "stopped", e)
        }
        say(if (problems.isEmpty()) "ALL OK" else "PROBLEMS ${problems.size}: $problems")
        finish(if (problems.isEmpty()) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle())
    }

    private fun run() {
        // The made-up NFC chip follows the real camera.
        targetContext.getSystemService(CameraManager::class.java).registerAvailabilityCallback(
            object : CameraManager.AvailabilityCallback() {
                override fun onCameraUnavailable(id: String) = phone.camera(isOpen = true)
                override fun onCameraAvailable(id: String) = phone.camera(isOpen = false)
            },
            Handler(Looper.getMainLooper()),
        )
        Thread.sleep(500)
        NfcTestActivity.phone = phone
        val intent = Intent(targetContext, NfcTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        flow = (startActivitySync(intent) as MainActivity).flow
        val ways = TapWays(flow, press = ::press, tap = { if (!tap(it)) error("not found at ${flow.step}") }, scan = ::scan)
        // With the camera first: the very first scan also shows Android's question.
        for ((name, way) in ways.withCamera + (ways.all - ways.withCamera.keys)) {
            press(flow::leave)
            val card = way()
            check(name, card)
        }
        if (questions != 1) problems += "Android's camera question was seen $questions times"
        for (happens in listOf("camera", "switch", "wait")) {
            press(flow::leave)
            val card = ways.all.getValue("Import seed, typed, with a passphrase")()
            when (happens) {
                "camera" -> {
                    phone.camera(isOpen = true)
                    Thread.sleep(500)
                    phone.camera(isOpen = false)
                }
                "switch" -> {
                    press { phone.switchNfc(on = false) }
                    if (!isShown(R.string.nfc_off)) problems += "NFC off is not shown"
                    press { phone.switchNfc(on = true) }
                }
                "wait" -> {
                    if (isShown(R.string.tap_help, 300)) problems += "Help came too early"
                    Thread.sleep(TAP_HELP_MS)
                    if (!isShown(R.string.tap_help)) problems += "No help after a long wait"
                    phone.camera(isOpen = false)
                    Thread.sleep(TAP_HELP_MS)
                }
            }
            check("Import seed after: $happens", card)
        }
        checkNotNeeded()
    }

    /** A card on a screen that does not use it. */
    private fun checkNotNeeded() {
        press(flow::leave)
        tap(FakeCard(FakeCard.V12_5))
        Thread.sleep(3_500)
        val before = flow.cardsNotNeeded
        phone.hold(FakeCard(FakeCard.V12_5))
        if (flow.cardsNotNeeded != before + 1) problems += "A card that is not needed was not explained"
        say("ok  a card on a screen that does not use it")
    }

    private fun check(name: String, card: FakeCard) {
        val step = flow.step::class.simpleName
        val isFound = tap(card)
        say("${if (isFound) "ok" else "NOT FOUND"}  $name  ($step)")
        if (!isFound) problems += name
    }

    private fun press(button: () -> Unit) {
        runOnMainSync(button)
        waitForIdleSync()
    }

    /** False if the phone does not look for cards in five seconds, or if the app does not use the card. */
    private fun tap(card: FakeCard): Boolean {
        if (!waitFor(5_000) { phone.isLooking }) return false
        // After a broken tap, a card that comes back at once is still the same tap.
        Thread.sleep(NfcCardReader.LIFT_MS + 100)
        val before = flow.tapsFinished
        // Not on the main thread, like on a phone.
        phone.hold(card.newTap())
        waitForIdleSync()
        return flow.tapsFinished == before + 1
    }

    private fun scan() {
        val allow = waitFor(3_000) { flow.step !is Step.ScanSeed || find("While using the app") != null }
        find("While using the app")?.takeIf { allow }?.let {
            questions++
            it.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        if (!waitFor(20_000) { flow.step is Step.CheckWords }) error("The camera found no seed at ${flow.step}")
    }

    private fun isShown(text: Int, timeout: Long = 3_000) =
        waitFor(timeout) { find(targetContext.getString(text).take(20)) != null }

    /** Goes through the whole screen, because Compose does not answer Android's own text search. */
    private fun find(text: String): AccessibilityNodeInfo? {
        fun look(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? = when {
            node == null -> null
            node.text?.contains(text) == true -> node
            else -> (0 until node.childCount).firstNotNullOfOrNull { look(node.getChild(it)) }
        }
        return look(uiAutomation.rootInActiveWindow)
    }

    private fun waitFor(timeout: Long, isTrue: () -> Boolean): Boolean {
        val end = System.nanoTime() + timeout * 1_000_000
        while (!isTrue()) {
            if (System.nanoTime() > end) return false
            Thread.sleep(50)
        }
        return true
    }

    private fun say(text: String) {
        Log.i(TAG, text)
        sendStatus(0, Bundle().apply { putString(REPORT_KEY_STREAMRESULT, "$text\n") })
    }

    private companion object {
        const val TAG = "MiftahTaps"
    }
}
