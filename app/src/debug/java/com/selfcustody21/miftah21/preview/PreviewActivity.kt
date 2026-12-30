// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.camera.CameraState
import com.selfcustody21.miftah21.camera.QrCamera
import com.selfcustody21.miftah21.camera.QrKind
import com.selfcustody21.miftah21.card.TapStep
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.ExportField
import com.selfcustody21.miftah21.flow.PukMaker
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.Work
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultStore
import com.selfcustody21.miftah21.settings.AccessWarning
import com.selfcustody21.miftah21.settings.Appearance
import com.selfcustody21.miftah21.settings.KnownApps
import com.selfcustody21.miftah21.settings.isNight
import com.selfcustody21.miftah21.ui.BetaNoticeScreen
import com.selfcustody21.miftah21.ui.ConfirmedBadge
import com.selfcustody21.miftah21.ui.LocalOpenDetails
import com.selfcustody21.miftah21.ui.MiftahApp
import com.selfcustody21.miftah21.ui.Notice
import com.selfcustody21.miftah21.ui.ScanActions
import com.selfcustody21.miftah21.ui.ScreenReaders
import com.selfcustody21.miftah21.ui.WorkScreen
import com.selfcustody21.miftah21.ui.isNamePage
import com.selfcustody21.miftah21.ui.theme.MiftahTheme
import com.selfcustody21.miftah21.ui.theme.colorWindow
import kotlinx.coroutines.delay

/**
 * Shows one screen with made-up data and allows screenshots. Debug builds only.
 * Extras: "screen" (broken, work, work_pin, work_export, work_remove, work_reset, work_set_up, work_import, or a name from SampleSteps),
 * "reader" (true: as on an old phone with an accessibility app, "allow": and the user allowed it), "rtl" (true or false) and "appearance" (FOLLOW_PHONE, LIGHT or DARK).
 */
class PreviewActivity : ComponentActivity() {
    companion object {
        /** What a test wants to show instead. */
        var step: Step? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearance = Appearance.fromSaved(intent.getStringExtra("appearance"))
        val isDark = appearance.isDark(resources.configuration.isNight)
        colorWindow(isDark)
        val screen = intent.getStringExtra("screen") ?: "opening"
        val direction = if (intent.getBooleanExtra("rtl", false)) LayoutDirection.Rtl else LayoutDirection.Ltr
        val step = PreviewActivity.step ?: SampleSteps.all[screen] ?: SampleSteps.all.getValue("opening")
        val isLocked = screen.endsWith("_locked_all")
        val vaults = if (screen.startsWith("saved_empty") || screen in SampleSteps.withoutSaved) emptyList() else SampleSteps.savedVaults
        val flow = CardFlow(
            start = step, startKey = SampleSteps.keyFor(step), startVaults = vaults.takeUnless { isLocked },
            store = SampleStore(hasScreenLock = !screen.endsWith("no_lock"), hasSaved = vaults.isNotEmpty()),
        )
        SampleSteps.vaultNames[screen]?.let(flow.vaultName::type)
        if (step is Step.EditExport) {
            flow.entry.start(step.field, step.choice)
            SampleSteps.entries[screen]?.let {
                flow.entry.deleteAll()
                it.forEach(flow.entry::add)
            }
        }
        if (screen.startsWith("key_visible")) flow.toggleKeyShown()
        if (screen == "reset_typed") CardFlow.RESET_WORD.forEach(flow::typeReset)
        if (step is Step.ShowPuk) "ACDEFGHJKMNP".forEach(flow.puk::add)
        if (step is Step.CheckWords) repeat(step.count) { check(flow.words.choose(it, if (it % 3 == 0) "mushroom" else "abandon")) }
        if (screen == "import_word_typed") "ab".forEach(flow.words::add)
        if (screen == "import_word_none") "abq".forEach(flow.words::add)
        if (screen == "import_pass_typed") "Made up text".forEach(flow.passphrase::add)
        if (screen == "import_pass_long_shown") {
            repeat(100) { flow.passphrase.add("Made up text "[it % 13]) }
            flow.passphrase.toggleShown()
        }
        if (step is AddressStep.EditAccount) flow.entry.start(ExportField.ACCOUNT, ExportChoice(account = step.wallet.account))
        if (step is AddressStep.Type) {
            flow.typedAddress.toggleShown()
            SampleSteps.typed[screen]?.forEach(flow.typedAddress::add)
        }
        SampleSteps.names[screen]?.let(flow.name::type)
        SampleSteps.pins[screen]?.forEach(flow.pin::add)
        if (screen.startsWith("unblock_puk_other")) flow.choosePukMaker(PukMaker.OTHER_APP)
        SampleSteps.puks[screen]?.forEach(flow.typedPuk::add)
        if (screen.endsWith("_hidden")) flow.typedPuk.toggleShown()
        if (screen.endsWith("_shown")) flow.pin.toggleShown()
        val reader = intent.getStringExtra("reader")
        val readers = if (reader == null && screen != "screen_reader") ScreenReaders() else ScreenReaders(hasMark = false)
        readers.hasOtherApp = false
        readers.isAnyOn = reader != null || screen == "screen_reader"
        if (reader == "allow" || screen == "screen_reader") readers.ask()
        if (reader == "allow") readers.answer(true)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction, LocalOpenDetails provides screen.endsWith("_more")) {
                MiftahTheme(isDark) {
                    when (screen) {
                        "broken" -> BrokenScreen()
                        "beta_notice" -> BetaNoticeScreen {}
                        "work" -> WorkScreen(Work.READING)
                        "work_export" -> WorkScreen(Work.EXPORTING)
                        "work_step" -> WorkScreen(Work.EXPORTING, step = TapStep.KEY)
                        "work_sign" -> WorkScreen(Work.SIGNING, 0, 5)
                        "work_sign_some" -> WorkScreen(Work.SIGNING, 2, 5)
                        "work_remove" -> WorkScreen(Work.REMOVING)
                        "work_reset" -> WorkScreen(Work.RESETTING)
                        "work_set_up" -> WorkScreen(Work.SETTING_UP)
                        "work_import" -> WorkScreen(Work.IMPORTING)
                        "work_change" -> WorkScreen(Work.CHANGING_PIN)
                        "work_name" -> WorkScreen(Work.NAMING)
                        "work_unblock" -> WorkScreen(Work.UNBLOCKING)
                        "work_saved" -> WorkScreen(Work.SAVED_VAULTS)
                        "work_pin" -> WorkScreen(Work.CHECKING_PIN)
                        else -> MiftahApp(
                            flow, if (screen == "nfc_off") NfcState.OFF else NfcState.ON, packageManager.getPackageInfo(packageName, 0).versionName.orEmpty(), appearance, {}, {},
                            SampleSteps.cameras[screen] ?: CameraState.READY,
                            when (screen) {
                                "scan_live" -> liveScan(flow, QrKind.SEED)
                                "scan_live_vault" -> liveScan(flow, QrKind.VAULT)
                                "scan_live_payment" -> liveScan(flow, QrKind.PAYMENT)
                                else -> ScanActions()
                            },
                            isCodeUnclear = screen == "sign_scan_unclear",
                            mustLift = screen == "tap_address_lift",
                            isCovered = screen.startsWith("covered"),
                            readers = readers,
                            access = SampleSteps.accessApps[screen]?.let { AccessWarning(NothingKnown).apply { update(it) } },
                        )
                    }
                }
                val view = LocalView.current
                LaunchedEffect(screen) {
                    delay(700)
                    LayoutAudit.run(view, step.isNamePage).forEach { Log.i("MiftahLayout", it) }
                }
            }
        }
    }
}

private object NothingKnown : KnownApps {
    override fun load() = emptySet<String>()
    override fun save(packages: Set<String>) = Unit
}

/** Saves nothing. */
private class SampleStore(override val hasScreenLock: Boolean, override val hasSaved: Boolean) : VaultStore {
    override fun open() = StoreResult.Failed(StoreProblem.FAILED)
    override fun write(vaults: List<SavedVault>) = StoreResult.Failed(StoreProblem.FAILED)
    override fun deleteAll() = Unit
}

/** The real camera, to test it in an emulator with a published example code. */
private fun ComponentActivity.liveScan(flow: CardFlow, wanted: QrKind): ScanActions {
    val camera = QrCamera(
        this,
        onFound = {
            Log.i("MiftahLayout", "RESULT: scan found ${it::class.simpleName}")
            flow.onScanned(it)
        },
        onProblem = { Log.i("MiftahLayout", "RESULT: camera problem") },
    )
    lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) camera.stop() })
    return ScanActions(onView = { camera.start(it, wanted) }, onSize = camera::fit, onGone = camera::stop)
}

/** Wrong on purpose: proves that LayoutAudit finds cut off, overlapping and split text, and green next to red. */
@Composable
private fun BrokenScreen() {
    Column(modifier = Modifier.padding(top = 60.dp)) {
        Text("Too wide for its box", softWrap = false, modifier = Modifier.width(60.dp))
        Text("Too tall for its box", modifier = Modifier.width(60.dp).height(20.dp))
        Text("Unbreakableword", modifier = Modifier.width(60.dp))
        Notice("Something is wrong", isError = true)
        ConfirmedBadge("All is good")
        Box {
            Text("Under")
            Text("Over")
        }
    }
}
