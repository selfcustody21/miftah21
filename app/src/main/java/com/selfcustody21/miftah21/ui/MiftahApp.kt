// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.camera.CameraState
import com.selfcustody21.miftah21.card.CertificateCheck
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.DeleteAllVaults
import com.selfcustody21.miftah21.flow.ExportField
import com.selfcustody21.miftah21.flow.PinTask
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.Unusual
import com.selfcustody21.miftah21.flow.VaultsFailed
import com.selfcustody21.miftah21.flow.WaitsForCard
import com.selfcustody21.miftah21.nfc.NfcCardReader
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.settings.AccessWarning
import com.selfcustody21.miftah21.settings.Appearance
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahSizes
import kotlinx.coroutines.delay

/** Shows the screen for the current step. */
@Composable
fun MiftahApp(
    flow: CardFlow,
    nfc: NfcState,
    version: String,
    appearance: Appearance,
    onAppearance: (Appearance) -> Unit,
    onNfcSettings: () -> Unit,
    camera: CameraState,
    scan: ScanActions,
    isCodeUnclear: Boolean = false,
    onWaiting: () -> Unit = {},
    mustLift: Boolean = false,
    isCovered: Boolean = false,
    readers: ScreenReaders = remember { ScreenReaders() },
    access: AccessWarning? = null,
    onAccessSettings: () -> Unit = {},
) = CompositionLocalProvider(LocalMustLift provides mustLift, LocalMayRead provides readers.mayRead) {
    BuzzWhenDone(flow.tapsFinished)
    WithMessage({ if (isCovered) CoveredMessage() else CardNotNeededMessage(flow.cardsNotNeeded) }) {
        // Before every other page, but never in the middle of a command to the card. The step behind it stays.
        if (access?.isNeeded == true && flow.work == null) {
            val shown = access.apps
            return@WithMessage AccessWarningScreen(shown, onAccessSettings) { access.accept(shown) }
        }
        if (readers.isAsking) return@WithMessage ScreenReaderScreen(readers::answer)
        WithScreenReaderButton(readers.isOffered && flow.work == null && flow.hasSecretOnPage, readers::ask) {
            CurrentScreen(flow, nfc, version, appearance, onAppearance, onNfcSettings, camera, scan, isCodeUnclear, onWaiting)
        }
    }
}

@Composable
private fun CurrentScreen(
    flow: CardFlow,
    nfc: NfcState,
    version: String,
    appearance: Appearance,
    onAppearance: (Appearance) -> Unit,
    onNfcSettings: () -> Unit,
    camera: CameraState,
    scan: ScanActions,
    isCodeUnclear: Boolean,
    onWaiting: () -> Unit,
) {
    val step = flow.step
    val work = flow.work
    BackHandler(enabled = work != null || step !is Step.FirstTap, onBack = flow::back)
    if (work == null && step is WaitsForCard) KeepListening(step, onWaiting)
    if (work != null) {
        val signing = ((step as? Step.PinTap)?.task as? PinTask.Sign)?.review
        WorkScreen(work, flow.inputsSigned, signing?.approval?.toSign?.size ?: 0, flow.tapStep)
        return
    }
    when (step) {
        is Step.FirstTap -> OpeningScreen(
            step.problem, step.pinCheckStopped, step.notKnown, step.countStopped, nfc, onNfcSettings, flow::openSettings,
        )
        is Step.Settings -> SettingsScreen(version, appearance, onAppearance, flow::back, flow::openSavedVaults, flow::openAbout)
        is Step.About -> AboutScreen(version, flow.lastVersion, { flow.openLicense(null) }, flow::openLicenses, flow::back)
        is Step.Licenses -> LicensesScreen(flow::openLicense, flow::back)
        is Step.LicenseText -> LicenseTextScreen(step.work, flow::back)
        is Step.Overview -> OverviewScreen(step.card, flow::back, flow::openPin, flow::checkMakerAgain, flow::open, flow::explainRed)
        is Step.ExplainRed -> ExplainRedScreen(flow::back)
        is Step.EnterPin ->
            PinScreen(
                flow.pin, step.card.pinTriesLeft, step.problem, flow::back, flow::submitPin,
                if (step.task is PinTask.Sign) R.string.sign_pin else R.string.enter_pin,
                stringResource(R.string.pin_maker_after).takeIf { step.card.showsMakerAfterPin },
            )
        is Step.ConfirmLastTry -> LastTryScreen(flow::back, flow::confirmLastTry)
        is Step.PinTap -> PinTapScreen(step.task, step.problem, step.isPinRight, nfc, flow::back, onNfcSettings)
        is Step.CheckAgain -> CheckAgainScreen(step.reason, step.problem, nfc, flow::back, onNfcSettings)
        is Step.ChooseExport ->
            ChooseExportScreen(step.card, step.choice, flow::choose, flow::edit, flow::back, flow::continueExport)
        is Step.EditExport -> EditExportScreen(step.card, step.field, flow.entry, flow::back, flow::saveEntry)
        is Step.ShowExport ->
            ShowExportScreen(step.choice, flow.exported, flow.isKeyShown, flow::toggleKeyShown, flow::back)
        is AddressStep.Start ->
            StartAddressScreen(
                step, flow.hasSavedVaults,
                AddressActions(flow::scanAddress, flow::typeAddress, flow::pasteAddress, flow::checkAddress, flow::chooseWallet),
                flow::editAccount, flow::useSavedVault, flow::compareVault, flow::scanVault, flow::toggleKeysCompared, flow::back,
            )
        is AddressStep.InVault -> InVaultScreen(step, flow::proveVault, flow::checkAnotherAddress, flow::back)
        is AddressStep.Nowhere ->
            NowhereScreen(
                step, flow.areVaultsLocked, flow::scanVault, flow::useSavedVault, flow::searchFurther,
                flow::editAccount, flow::checkAnotherAddress, flow::chooseWallet, flow::back,
            )
        is AddressStep.ChooseVault ->
            ChooseVaultScreen(step, flow.savedVaults.orEmpty(), flow::chooseVault, flow::scanVault, flow::back)
        is AddressStep.AskSave -> AskSaveScreen(step.wallet, flow::toggleKeysCompared, flow::nameVault, flow::back)
        is AddressStep.NameVault -> VaultNameScreen(flow.vaultName, isTaken = false, flow::back, flow::continueVaultName)
        is AddressStep.SaveConflict -> SaveConflictScreen(step, flow::continueVaultName, flow::back)
        is SavedStep.All ->
            SavedVaultsScreen(flow.savedVaults.orEmpty(), flow.canSaveVaults, flow::openSavedVault, flow::back)
        is SavedStep.One -> SavedVaultScreen(step.saved, flow::renameVault, flow::deleteVault, flow::back)
        is SavedStep.Rename -> VaultNameScreen(flow.vaultName, step.isTaken, flow::back, flow::continueVaultName)
        is SavedStep.Delete -> DeleteVaultScreen(step, flow::confirmDeleteVault, flow::back)
        is VaultsFailed -> VaultsFailedScreen(step.problem, flow.hasSavedVaults, flow.areVaultsLocked, flow::deleteVault, flow::back)
        is DeleteAllVaults -> DeleteAllVaultsScreen(flow::confirmDeleteVault, flow::back)
        is AddressStep.ScanVault -> ScanScreen(
            VaultScan, step.problem?.let { ScanProblem(it.message(), it.isDanger) }, camera, scan, flow::back, flow::scanVault,
            parts = step.parts, isUnclear = isCodeUnclear,
        )
        is AddressStep.NotInVault -> NotInVaultScreen(step, flow::scanVault, flow::back)
        is AddressStep.EditAccount ->
            EditExportScreen(step.card, ExportField.ACCOUNT, flow.entry, flow::back, flow::saveEntry)
        is AddressStep.Scan -> ScanScreen(
            AddressScan, step.problem?.let { ScanProblem(it.message(), it.isDanger) }, camera, scan,
            flow::back, flow::scanAddress, flow::typeAddress,
        )
        is AddressStep.Type -> TypeAddressScreen(flow.typedAddress, step.problem, flow::back, flow::continueAddress)
        is AddressStep.Look, is AddressStep.Search -> SearchAddressScreen(flow::back)
        is AddressStep.Done ->
            AddressDoneScreen(
                step, flow.canSaveVaults, flow::saveVault, flow::toggleKeysCompared,
                flow::searchFurther, flow::editAccount, flow::checkAnotherAddress, flow::back,
            )
        is SignStep.Scan -> ScanScreen(
            PaymentScan,
            step.problem?.let {
                ScanProblem(it.message(step.isVault), it.isDanger, R.string.sign_other_vault.takeIf { step.mayBeOtherVault })
            },
            camera, scan,
            flow::back, flow::scanPayment, parts = step.parts, isUnclear = isCodeUnclear,
        )
        is SignStep.Refused -> SignRefusedScreen(step.reason, flow::back)
        is SignStep.AskVault ->
            AskVaultScreen(
                step, flow.areVaultsLocked, flow.mustCompareFirst,
                flow::useSavedVault, flow::scanVault, flow::continueWithoutVault, flow::back,
            )
        is SignStep.ScanVault -> ScanScreen(
            VaultScan, step.problem?.let { ScanProblem(it.message(), it.isDanger) }, camera, scan, flow::back, flow::scanVault,
            parts = step.parts, isUnclear = isCodeUnclear,
        )
        is SignStep.ShowVault ->
            SignVaultScreen(step, flow::toggleKeysCompared, flow::continueSigning, flow::compareVault, flow::scanVault, flow::back)
        is SignStep.ChooseVault -> SignChooseVaultScreen(step.fitting, flow::chooseVault, flow::scanVault, flow::back)
        is SignStep.ReadKey -> ReadKeyScreen(flow::continueSigning, flow::back)
        is SignStep.Working -> SignBusyScreen(flow::back)
        is SignStep.Summary ->
            SignSummaryScreen(step, flow::toggleFee, flow::toggleUnproven, flow::continueSigning, flow::stopSigning, flow::explainPayment, flow::back)
        is SignStep.Different -> SignDifferentScreen(flow::back)
        is SignStep.Done ->
            if (step.isChoosing) QrTypeScreen(step, flow::chooseQrType, flow::back)
            else SignedScreen(
                step, flow.canSaveVaults, flow::changeQrSize, flow::otherQrType, flow::saveVault, flow::continueSigning,
                flow::explainPayment, flow::back,
            )
        is SignStep.Explain -> when (step.what) {
            Unusual.AMOUNTS -> ExplainAmountsScreen(flow::back)
            Unusual.ADDRESS -> ExplainAddressScreen(step.from, flow::back)
        }
        is SignStep.Leave -> LeaveSignedScreen(flow::stopSigning, flow::continueSigning, flow::back)
        is Step.ConfirmRemove ->
            ConfirmRemoveScreen(step.card, step.hasBackup, flow::toggleBackup, flow::back, flow::continueRemove)
        is Step.CheckRemoved -> CheckRemovedScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.RemoveResult -> RemoveResultScreen(step, flow::back)
        is Step.RemoveNotSure -> RemoveNotSureScreen(step.now, flow::back, flow::checkAnotherCard)
        is Step.ConfirmReset -> ConfirmResetScreen(
            step, flow::toggleBackup, flow::haveNoPuk, flow::toggleRisk, flow::back, flow::continueReset,
        )
        is Step.TypeReset ->
            TypeResetScreen(flow.resetWord, flow::typeReset, flow::deleteResetLetter, flow::back, flow::submitReset)
        is Step.ResetTap -> ResetTapScreen(step, nfc, flow::back, onNfcSettings)
        is Step.CheckReset -> CheckResetScreen(step, nfc, flow::back, onNfcSettings)
        is Step.ResetResult -> ResetResultScreen(step, flow::back)
        is Step.ResetNotSure -> ResetNotSureScreen(step.now, flow::back, flow::checkAnotherCard)
        is Step.AskMaker -> AskMakerScreen(step.card.certificate == CertificateCheck.UnknownMaker, flow::knowMaker, flow::back)
        is Step.ChooseWordCount -> ChooseWordCountScreen(step.card, flow::back, flow::chooseWordCount, flow::scanSeed)
        is Step.ScanSeed -> ScanScreen(
            SeedScan, ScanProblem(R.string.scan_other, isDanger = false).takeIf { step.isOther }, camera, scan,
            flow::back, flow::scanSeed, onType = flow::back,
        )
        is Step.TypeWord -> TypeWordScreen(step.place, step.count, flow.words, flow::back, flow::chooseWord)
        is Step.CheckWords ->
            CheckWordsScreen(step.count, step.isWrong, flow.words, flow::back, flow::fixWord, flow::continueWords)
        is Step.TypePassphrase -> TypePassphraseScreen(
            flow.passphrase, step.isRepeat, step.isDifferent, flow::back, flow::continuePassphrase, flow::noPassphrase,
        )
        is Step.ConfirmFingerprint -> ConfirmFingerprintScreen(step, flow::back, flow::continueImport)
        is Step.CheckImport -> CheckImportScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.NotImported -> NotImportedScreen(step.card, flow::back, flow::continueImport)
        is Step.ImportNotSure -> ImportNotSureScreen(step.now, flow::back, flow::checkAnotherCard)
        is Step.ImportResult -> ImportResultScreen(step, flow::back, flow::continueImport)
        is Step.ChoosePin -> ChoosePinScreen(flow.pin, step.isDifferent, flow::back, flow::continueSetUp)
        is Step.RepeatPin -> RepeatPinScreen(flow.pin, flow::back, flow::continueSetUp)
        is Step.ShowPuk -> ShowPukScreen(flow.puk, flow::back, flow::continueSetUp)
        is Step.RepeatPuk -> RepeatPukScreen(flow.typedPuk, step.isWrong, flow::back, flow::continueSetUp)
        is Step.NameNewCard -> NameNewCardScreen(flow.name, flow::back, flow::continueSetUp, flow::skipName)
        is Step.SetUpTap -> SetUpTapScreen(step.name.isNotEmpty(), step.problem, nfc, flow::back, onNfcSettings)
        is Step.CheckSetUp -> CheckSetUpScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.SetUpStillNew -> SetUpStillNewScreen(flow::back, flow::continueSetUp)
        is Step.ExplainUnblock -> ExplainUnblockScreen(step.card, flow::back, flow::continueUnblock)
        is Step.TypePuk ->
            TypePukScreen(
                flow.typedPuk, step.card.pukTriesLeft, step.isWrong, flow::back, flow::continueUnblock, flow::choosePukMaker,
            )
        is Step.ConfirmLastPuk -> LastPukScreen(step.card, flow::back, flow::continueUnblock)
        is Step.UnblockTap -> UnblockTapScreen(step.card, step.problem, nfc, flow::back, onNfcSettings)
        is Step.CheckUnblock -> CheckUnblockScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.UnblockDone -> UnblockDoneScreen(step, flow::back, flow::continueUnblock)
        is Step.TypeName -> NameScreen(flow.name, flow::back, flow::continueName)
        is Step.NameResult -> NameResultScreen(step, flow::back)
        is Step.TypeOldPin ->
            OldPinScreen(flow.pin, step.card.pinTriesLeft, step.problem, flow::back, flow::continueChange)
        is Step.TypeNewPin -> NewPinScreen(flow.pin, step.problem, flow::back, flow::continueChange)
        is Step.RepeatNewPin -> RepeatPinScreen(flow.pin, flow::back, flow::continueChange)
        is Step.ConfirmLastChange -> LastTryScreen(flow::back, flow::continueChange)
        is Step.ChangeTap -> ChangeTapScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.CheckChange -> CheckChangeScreen(step.problem, nfc, flow::back, onNfcSettings)
        is Step.ChangeNotSure -> ChangeNotSureScreen(step, flow::back, flow::continueChange)
        is Step.ChangeDone -> ChangeDoneScreen(step, flow::back, flow::continueChange)
        is Step.SetUpDone -> SetUpDoneScreen(step, flow::back, flow::continueSetUp)
    }
}

/** On every tap screen. See [NfcCardReader]: Android can stop looking for cards without telling the app. */
@Composable
private fun KeepListening(step: Step, onWaiting: () -> Unit) {
    LaunchedEffect(step) {
        onWaiting()
        NfcCardReader.WAITS_MS.forEach {
            delay(it)
            onWaiting()
        }
        while (true) {
            delay(NfcCardReader.WAITS_MS.last())
            onWaiting()
        }
    }
}

/**
 * A page with a short message over it. It is a part of the page and not a window of its own, because old phones ignore
 * touches while a window covers the page. Touches go through it.
 */
@Composable
fun WithMessage(message: @Composable BoxScope.() -> Unit, page: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
    page()
    message()
}

@Composable
private fun Modifier.message() = windowInsetsPadding(WindowInsets.safeDrawing)
    .widthIn(max = MiftahSizes.MaxContentWidth)
    .padding(horizontal = 20.dp, vertical = 12.dp)
    .shadow(MiftahSizes.CardShadow, MiftahShapes.Notice)

/** Goes away with the next touch that nothing covers. */
@Composable
fun BoxScope.CoveredMessage() =
    Box(Modifier.align(Alignment.TopCenter).message()) {
        Notice(stringResource(R.string.screen_covered))
    }

/** A card on a screen that does not use it: says for a few seconds why nothing happens. */
@Composable
private fun BoxScope.CardNotNeededMessage(times: Int) {
    var told by remember { mutableIntStateOf(times) }
    LaunchedEffect(times) {
        if (times != told) delay(MESSAGE_MS)
        told = times
    }
    if (times == told) return
    Box(Modifier.align(Alignment.BottomCenter).message()) {
        Info(stringResource(R.string.card_not_needed))
    }
}

/** As long as Android's own long messages. */
private const val MESSAGE_MS = 3_500L

/**
 * A short vibration tells the user that the card can be taken away. It counts finished taps, so it also
 * comes when a tap is so fast that the "working" screen is never drawn. Needs no permission.
 */
@Composable
private fun BuzzWhenDone(tapsFinished: Int) {
    val view = LocalView.current
    val atStart = remember { tapsFinished }
    LaunchedEffect(tapsFinished) {
        if (tapsFinished != atStart) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }
}
