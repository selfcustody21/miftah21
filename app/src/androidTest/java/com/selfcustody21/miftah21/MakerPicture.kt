// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.PinResult
import com.selfcustody21.miftah21.card.ReadResult
import com.selfcustody21.miftah21.card.SatochipReader
import com.selfcustody21.miftah21.card.TestCertificates
import com.selfcustody21.miftah21.card.TestMakers
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.preview.PreviewActivity
import java.io.File

/**
 * A picture of a card from the test maker "SelfCustody21". The fake card goes through the real reader and the real
 * certificate check on Android. The test maker is only in this test, not in the app.
 */
class MakerPicture(private val test: Instrumentation, private val say: (String) -> Unit) {
    fun take(appearance: String) {
        val reader = SatochipReader(TestMakers.all)
        val card = FakeCard(FakeCard.V16, certificate = TestCertificates::fromSelfCustody21, label = "Sample card".toByteArray())
        val identity = (reader.read(card.newTap()) as ReadResult.Card).identity
        val overview = (reader.enterPin(card.newTap(), identity, "1234".toByteArray()) as PinResult.Accepted).overview
        check(overview.maker == "SelfCustody21") { "maker: ${overview.maker}" }
        // The real app does not know this maker.
        val real = SatochipReader().read(card.newTap()) as ReadResult.Card
        check(real.overview.maker == null) { "The app knows the test maker" }

        PreviewActivity.step = Step.Overview(overview, identity)
        val intent = Intent(test.targetContext, PreviewActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("appearance", appearance)
        test.startActivitySync(intent)
        Thread.sleep(2_000)
        val file = File(test.targetContext.filesDir, "maker_$appearance.png")
        file.outputStream().use { test.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        PreviewActivity.step = null
        say("ok  picture $appearance")
    }
}
