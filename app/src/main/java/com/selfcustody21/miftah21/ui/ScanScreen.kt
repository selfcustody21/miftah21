// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.camera.CameraState
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahShapes
import com.selfcustody21.miftah21.ui.theme.MiftahText

/** What the scan screen needs from the activity. The camera itself is never touched by screen code. */
class ScanActions(
    /** [isButton]: the user pressed the button, so the phone's settings may be opened. */
    val allow: (isButton: Boolean) -> Unit = {},
    val retry: () -> Unit = {},
    val onView: (TextureView) -> Unit = {},
    val onSize: (TextureView) -> Unit = {},
    val onGone: () -> Unit = {},
)

/** Why a QR code cannot be used. */
/** [advice]: what the user can do, below the box. */
class ScanProblem(@StringRes val text: Int, val isDanger: Boolean, @StringRes val advice: Int? = null)

/** Words for one kind of QR code on the [ScanScreen]. */
class ScanTexts(
    @StringRes val title: Int,
    @StringRes val info: Int,
    @StringRes val notAllowed: Int,
    @StringRes val missing: Int,
    /** The button for people who cannot scan. Null: scanning is the only way. */
    @StringRes val type: Int?,
)

val SeedScan = ScanTexts(
    R.string.scan_title, R.string.scan_info, R.string.scan_not_allowed, R.string.scan_missing, R.string.scan_type,
)
val AddressScan = ScanTexts(
    R.string.address_scan, R.string.address_scan_info, R.string.address_scan_not_allowed, R.string.address_scan_missing,
    R.string.address_type,
)
val VaultScan = ScanTexts(
    R.string.vault_scan, R.string.vault_scan_info, R.string.vault_scan_not_allowed, R.string.vault_scan_missing, type = null,
)

/**
 * [problem]: a QR code was found, but it cannot be used. The camera is closed until the user wants to scan again.
 * [parts]: how much of an animated QR code is read. [isUnclear]: a QR code is there, but the camera cannot read it.
 */
@Composable
fun ScanScreen(
    texts: ScanTexts,
    problem: ScanProblem?,
    camera: CameraState,
    actions: ScanActions,
    onBack: () -> Unit,
    onScanAgain: () -> Unit,
    onType: () -> Unit = {},
    parts: QrFound.Parts? = null,
    isUnclear: Boolean = false,
) {
    // Android's own question comes only now, not when the app starts.
    LaunchedEffect(Unit) { if (camera == CameraState.NOT_ALLOWED) actions.allow(false) }
    Page {
        TopBar(stringResource(texts.title), onBack)
        when {
            problem != null -> {
                Refusal(stringResource(problem.text), problem.isDanger)
                problem.advice?.let { Text(stringResource(it), style = MiftahText.Item) }
                PillButton(stringResource(R.string.scan_again), onScanAgain, Modifier.fillMaxWidth())
            }
            camera == CameraState.READY -> {
                if (parts == null) Text(stringResource(texts.info), style = MiftahText.Body) else ReadParts(parts)
                CameraView(actions)
                if (isUnclear) {
                    Text(
                        stringResource(R.string.scan_unclear), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MiftahText.Item,
                    )
                }
                Text(stringResource(R.string.scan_private), style = MiftahText.Small)
            }
            camera == CameraState.NOT_ALLOWED -> {
                Refusal(stringResource(texts.notAllowed), isDanger = false)
                PillButton(stringResource(R.string.scan_allow), { actions.allow(true) }, Modifier.fillMaxWidth())
            }
            camera == CameraState.MISSING -> Refusal(stringResource(texts.missing), isDanger = false)
            else -> {
                Refusal(stringResource(R.string.scan_broken), isDanger = false)
                PillButton(stringResource(R.string.action_try_again), actions.retry, Modifier.fillMaxWidth())
            }
        }
        if (texts.type != null && (problem != null || camera != CameraState.READY)) {
            PillButton(stringResource(texts.type), onType, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReadParts(parts: QrFound.Parts) {
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val isAgain = parts.again > 0
        val text = if (isAgain) R.string.scan_parts_again else R.string.vault_parts
        val done = if (isAgain) parts.again else parts.read
        Text(stringResource(text, done, parts.total), style = MiftahText.Item)
        LinearProgressIndicator(
            progress = { done.toFloat() / parts.total },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = MiftahColors.Orange,
            trackColor = MiftahColors.OrangeSoft,
        )
        Text(stringResource(R.string.vault_parts_info), style = MiftahText.Body)
    }
}

@Composable
private fun CameraView(actions: ScanActions) {
    val name = stringResource(R.string.scan_picture)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(MiftahShapes.Notice)
            .background(MiftahColors.Card)
            .semantics { contentDescription = name },
    ) {
        AndroidView(
            factory = { context ->
                TextureView(context).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) =
                            actions.onView(this@apply)

                        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) =
                            actions.onSize(this@apply)

                        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                            actions.onGone()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
