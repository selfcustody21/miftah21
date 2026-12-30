// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.flow.CardFlow
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.ui.theme.MiftahColors
import com.selfcustody21.miftah21.ui.theme.MiftahSizes

/**
 * May screen readers read a secret that is on the page? From Android 14, Android gives [isSensitiveData] only to services that
 * say about themselves that they are a tool for people with disabilities. Android believes them, so any app can say it. This is
 * enough only while no other app than those of the phone has accessibility access. Otherwise, and always before Android 14,
 * secrets are hidden from all of them until the user allows it. The answer is only kept in memory, and forgotten when the app
 * is left. The mark stays on also after that.
 */
class ScreenReaders(private val hasMark: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    /** Any app with accessibility access is on. Android does not say if it is a screen reader. */
    var isAnyOn by mutableStateOf(false)

    /** An app that did not come with the phone has accessibility access. True until Android was asked. */
    var hasOtherApp by mutableStateOf(true)
    var isAsking by mutableStateOf(false)
        private set
    private var isAllowed by mutableStateOf(false)

    val mayRead get() = isAllowed || (hasMark && !hasOtherApp)
    val isOffered get() = !mayRead && (isAnyOn || (hasMark && hasOtherApp))

    fun ask() {
        isAsking = isOffered
    }

    fun answer(isYes: Boolean) {
        if (isAsking) isAllowed = isYes
        isAsking = false
    }

    fun forget() {
        isAsking = false
        isAllowed = false
    }
}

/** False until somebody says otherwise, so a forgotten place hides too much and not too little. */
val LocalMayRead = staticCompositionLocalOf { false }

/** For everything that shows a secret. While it may not be read, only [hidden] is told, or nothing at all. */
@Composable
internal fun Modifier.secret(hidden: String? = null): Modifier =
    if (LocalMayRead.current) semantics { isSensitiveData = true }
    else clearAndSetSemantics { if (hidden != null) contentDescription = hidden }

/** What a hidden keyboard says: how to use it with a screen reader. */
@Composable
internal fun keysHidden(@StringRes afterShow: Int, @StringRes afterAsking: Int) =
    stringResource(if (LocalMayRead.current) afterShow else afterAsking)

/** The page shows something that is hidden from screen readers now. The exported key is there only after the user asks for it. */
val CardFlow.hasSecretOnPage get() = step.hasSecret || (step is Step.ShowExport && isKeyShown)

/** The pages with a PIN, a PUK, a passphrase or seed words. */
val Step.hasSecret: Boolean
    get() = when (this) {
        is Step.EnterPin, is Step.ChoosePin, is Step.RepeatPin, is Step.TypeOldPin, is Step.TypeNewPin, is Step.RepeatNewPin,
        is Step.ShowPuk, is Step.RepeatPuk, is Step.TypePuk,
        is Step.TypeWord, is Step.CheckWords, is Step.TypePassphrase,
        -> true
        else -> false
    }

/** The button comes first on the page, so a screen reader finds it at once. Without accessibility apps nothing changes. */
@Composable
internal fun WithScreenReaderButton(isShown: Boolean, onAsk: () -> Unit, page: @Composable () -> Unit) {
    if (!isShown) return page()
    val top = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    Column(Modifier.fillMaxSize().background(MiftahColors.Page), horizontalAlignment = Alignment.CenterHorizontally) {
        PillButton(
            stringResource(R.string.screen_reader_use),
            onAsk,
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .widthIn(max = MiftahSizes.MaxContentWidth)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp),
            compact = true,
        )
        Box(Modifier.weight(1f).consumeWindowInsets(top)) { page() }
    }
}

@Composable
internal fun ScreenReaderScreen(onAnswer: (Boolean) -> Unit) {
    BackHandler { onAnswer(false) }
    Page {
        TopBar(stringResource(R.string.screen_reader_use), { onAnswer(false) })
        Notice(stringResource(R.string.screen_reader_warning), isError = true)
        PillButton(stringResource(R.string.screen_reader_hide), { onAnswer(false) }, Modifier.fillMaxWidth())
        PillButton(stringResource(R.string.screen_reader_allow), { onAnswer(true) }, Modifier.fillMaxWidth())
    }
}
