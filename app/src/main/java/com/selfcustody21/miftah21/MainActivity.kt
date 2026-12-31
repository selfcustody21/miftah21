// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.Manifest
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import com.selfcustody21.miftah21.bitcoin.SignedInputs
import com.selfcustody21.miftah21.camera.CameraState
import com.selfcustody21.miftah21.camera.QrCamera
import com.selfcustody21.miftah21.card.CardLibraryLogging
import com.selfcustody21.miftah21.card.CheckedCards
import com.selfcustody21.miftah21.card.SatochipReader
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.ScanStep
import com.selfcustody21.miftah21.nfc.AndroidNfcPhone
import com.selfcustody21.miftah21.nfc.NfcCardReader
import com.selfcustody21.miftah21.nfc.NfcPhone
import com.selfcustody21.miftah21.nfc.NfcState
import com.selfcustody21.miftah21.saved.AndroidVaultCipher
import com.selfcustody21.miftah21.saved.VaultFile
import com.selfcustody21.miftah21.settings.AccessWarning
import com.selfcustody21.miftah21.settings.Appearance
import com.selfcustody21.miftah21.settings.AppearanceSetting
import com.selfcustody21.miftah21.settings.AppsWithAccess
import com.selfcustody21.miftah21.settings.BetaNotice
import com.selfcustody21.miftah21.settings.SavedKnownApps
import com.selfcustody21.miftah21.settings.isBetaVersion
import com.selfcustody21.miftah21.settings.isNight
import com.selfcustody21.miftah21.ui.BetaNoticeScreen
import com.selfcustody21.miftah21.ui.CoveredMessage
import com.selfcustody21.miftah21.ui.MiftahApp
import com.selfcustody21.miftah21.ui.ScanActions
import com.selfcustody21.miftah21.ui.ScreenReaders
import com.selfcustody21.miftah21.ui.TouchGuard
import com.selfcustody21.miftah21.ui.WithMessage
import com.selfcustody21.miftah21.ui.isNamePage
import com.selfcustody21.miftah21.ui.theme.MiftahTheme
import com.selfcustody21.miftah21.ui.theme.colorWindow
import java.io.File

open class MainActivity : ComponentActivity() {
    // Kept in memory only. A PIN, PUK, seed or card is never saved. Only a vault, when the user asks for it.
    internal val flow by lazy {
        val file = File(noBackupFilesDir, "vaults")
        CardFlow(
            SatochipReader(checked = CheckedCards.ofThisApp),
            clock = SystemClock::elapsedRealtime,
            signedInputs = SignedInputs.ofThisApp,
            store = VaultFile(file, AndroidVaultCipher(applicationContext)), askUnlock = { runOnUiThread(::askUnlock) },
        )
    }
    private val unlockQuestion = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        flow.onUnlocked(it.resultCode == RESULT_OK)
    }
    private val nfc by lazy { NfcCardReader(nfcPhone()) }
    private var nfcState by mutableStateOf(NfcState.ON)
    private val camera by lazy {
        QrCamera(this, onFound = { flow.onScanned(it) }, onUnclear = { isCodeUnclear = it }, onProblem = { cameraState = CameraState.BROKEN })
    }
    private var cameraState by mutableStateOf(CameraState.NOT_ALLOWED)
    /** A tap failed, and the card still lies on the phone. */
    private var mustLift by mutableStateOf(false)
    private var isCodeUnclear by mutableStateOf(false)

    /** Not null only while the scan screen shows the camera. */
    private var cameraView: TextureView? = null
    private var maySettingsOpen = false
    private val cameraQuestion = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        readCameraState()
        // Android does not ask again after two times "no". Then only the phone's settings can allow it.
        if (!isAllowed && maySettingsOpen && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }
    private var appearance by mutableStateOf(Appearance.FOLLOW_PHONE)

    /** The first time, the beta notice comes before everything else. No card is read behind it. */
    private var isNoticeShown by mutableStateOf(false)

    /** Null from Android 12, where Android hides the windows of other apps. */
    private val touchGuard = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) TouchGuard() else null

    private val readers = ScreenReaders()
    private val accessibility by lazy { getSystemService(AccessibilityManager::class.java) }
    private val onAccessibility = AccessibilityManager.AccessibilityStateChangeListener { readers.isAnyOn = it }

    /** Apps with accessibility access, while this app can be seen. */
    private val appsWithAccess by lazy { AppsWithAccess(this) }
    internal val access by lazy { AccessWarning(SavedKnownApps(this)) }

    /** Only a test gives another one. */
    protected open fun nfcPhone(): NfcPhone = AndroidNfcPhone(this)

    /** Only a test skips it. */
    protected open fun mustShowNotice(version: String, notice: BetaNotice): Boolean = version.isBetaVersion && !notice.isRead

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CardLibraryLogging.turnOff()
        // No screenshots, screen recording or preview in the recent apps list.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        // From Android 12, Android hides the windows of other apps, except those with accessibility access.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(true)
        // On older phones: ignore touches where another app draws over this one. See also [dispatchTouchEvent].
        window.decorView.filterTouchesWhenObscured = true
        // Password managers have nothing to fill in or save here.
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        val setting = AppearanceSetting(this)
        appearance = setting.load()
        // Before the first picture, so nothing flashes.
        colorWindow(appearance.isDark(resources.configuration.isNight))
        nfcState = nfc.state
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        val notice = BetaNotice(this)
        isNoticeShown = mustShowNotice(version, notice)
        setContent {
            val isDark = appearance.isDark(LocalConfiguration.current.isNight)
            LaunchedEffect(isDark) { colorWindow(isDark) }
            MiftahTheme(isDark) {
                if (isNoticeShown) {
                    WithMessage({ if (touchGuard?.isCovered == true) CoveredMessage() }) {
                        BetaNoticeScreen {
                            notice.markRead()
                            isNoticeShown = false
                        }
                    }
                    return@MiftahTheme
                }
                MiftahApp(
                    flow,
                    nfcState,
                    version,
                    appearance,
                    onAppearance = {
                        appearance = it
                        setting.save(it)
                    },
                    onNfcSettings = { openSettings(Settings.ACTION_NFC_SETTINGS) },
                    camera = cameraState,
                    isCodeUnclear = isCodeUnclear,
                    scan = scanActions,
                    onWaiting = nfc::keepListening,
                    mustLift = mustLift,
                    isCovered = touchGuard?.isCovered == true,
                    readers = readers,
                    access = access,
                    onAccessSettings = { openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                )
            }
        }
    }

    private val scanActions = ScanActions(
        allow = { isButton ->
            // Not right after the user said "no" to the question itself.
            maySettingsOpen = isButton && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
            cameraQuestion.launch(Manifest.permission.CAMERA)
        },
        retry = ::readCameraState,
        onView = {
            cameraView = it
            openCamera()
        },
        onSize = { camera.fit(it) },
        onGone = {
            cameraView = null
            camera.stop()
        },
    )

    private fun readCameraState() {
        cameraState = when {
            camera.isMissing -> CameraState.MISSING
            camera.isAllowed -> CameraState.READY
            else -> CameraState.NOT_ALLOWED
        }
    }

    private fun openCamera() {
        val step = flow.step as? ScanStep
        val view = cameraView
        if (view != null && step != null && step.isScanning) {
            flow.onCameraOpened()
            camera.start(view, step.wanted)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val isNamePage = !isNoticeShown && !access.isNeeded && flow.work == null && flow.step.isNamePage
        return when (touchGuard?.check(event.actionMasked, event.flags, isNamePage)) {
            null, TouchGuard.Answer.USE -> super.dispatchTouchEvent(event)
            TouchGuard.Answer.IGNORE -> true
            TouchGuard.Answer.CANCEL -> {
                val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                super.dispatchTouchEvent(cancel)
                cancel.recycle()
                true
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appsWithAccess.start { apps, isSettled ->
            access.update(apps, isSettled)
            // At once, also when Android does not know yet what kind of app it is.
            readers.hasOtherApp = apps.any { !it.isFromPhone }
        }
    }

    override fun onResume() {
        super.onResume()
        appsWithAccess.look(isSettled = true)
        readers.isAnyOn = accessibility.isEnabled
        accessibility.addAccessibilityStateChangeListener(onAccessibility)
        readCameraState()
        openCamera()
        nfc.start(onState = { nfcState = it }, onMustLift = { mustLift = it }) {
            // No card is read behind a page that asks something first.
            !isNoticeShown && !access.isNeeded && flow.onCard(it)
        }
    }

    override fun onPause() {
        accessibility.removeAccessibilityStateChangeListener(onAccessibility)
        camera.stop()
        nfc.stop()
        super.onPause()
    }

    override fun onStop() {
        appsWithAccess.stop()
        flow.onHidden()
        readers.forget()
        // The screen is not drawn again in the background, so the last camera picture is thrown away here.
        cameraView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        super.onStop()
    }

    /** Android's own screen: fingerprint, or the PIN, pattern or password of the phone. Needs no permission. */
    private fun askUnlock() {
        @Suppress("DEPRECATION")
        val question = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent(getString(R.string.saved_title), getString(R.string.work_saved_info))
        try {
            if (question == null) flow.onUnlocked(false) else unlockQuestion.launch(question)
        } catch (_: ActivityNotFoundException) {
            flow.onUnlocked(false)
        }
    }

    private fun openSettings(page: String) {
        try {
            startActivity(Intent(page))
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
