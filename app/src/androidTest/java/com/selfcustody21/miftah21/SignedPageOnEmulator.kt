// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.ApprovalResult
import com.selfcustody21.miftah21.bitcoin.OutputScript
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.flow.Review
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.preview.PreviewActivity
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.ui.Tone
import com.selfcustody21.miftah21.ui.ToneKey
import com.selfcustody21.miftah21.ui.theme.DarkPalette
import com.selfcustody21.miftah21.ui.theme.LightPalette

/**
 * The order of the payment pages as they are really drawn, and the QR code that must go on while "More details" opens
 * and closes. The window must be very high, so that everything is on the screen: "wm size 1080x6400".
 */
class SignedPageOnEmulator(private val test: Instrumentation, private val say: (String) -> Unit) {
    private lateinit var activity: Activity

    fun run() {
        pages()
        onlyAProvenChangeIsGreen()
        theCodeGoesOn()
    }

    private fun show(screen: String, step: SignStep? = null, appearance: String = "LIGHT") {
        PreviewActivity.step = step
        val intent = Intent(test.targetContext, PreviewActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK).putExtra("screen", screen).putExtra("appearance", appearance)
        activity = test.startActivitySync(intent)
        PreviewActivity.step = null
        Thread.sleep(700)
    }

    private fun close() {
        test.runOnMainSync { activity.finish() }
        test.waitForIdleSync()
    }

    private fun nodes(): List<SemanticsNode> {
        fun root(view: View): RootForTest? = view as? RootForTest
            ?: (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { root(group.getChildAt(it)) } }
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        var found = emptyList<SemanticsNode>()
        test.runOnMainSync { found = all(root(activity.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode) }
        return found
    }

    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("")

    /** From top to bottom. */
    private fun words() = nodes().filter { it.words() != null }.sortedBy { it.positionInRoot.y }.map { it.words()!! }

    private fun text(id: Int, vararg values: Any) = test.targetContext.getString(id, *values)

    /** Every one is there, each below the one before. */
    private fun order(screen: String, wanted: List<Any>, never: List<Int> = emptyList()) {
        show(screen)
        val all = words()
        var from = 0
        for (one in wanted) {
            val text = if (one is Int) text(one) else "$one"
            val at = all.drop(from).indexOfFirst { it.contains(text) }
            check(at >= 0) { "$screen: \"$text\" is not at its place in $all" }
            from += at + 1
        }
        for (one in never) check(all.none { it.contains(text(one).substringBefore("%")) }) { "$screen has: ${text(one)}" }
        close()
        say("ok  $screen")
    }

    private fun pages() {
        val end = listOf(R.string.details_more, "Next: scan", R.string.signed_qr)
        val buttons = listOf(R.string.signed_other_type, R.string.action_done)
        val wallet = R.string.change_single
        order("signed_vault", listOf(R.string.signed_done, "more signature needed", R.string.sign_sends, R.string.sign_to, R.string.sign_fee,
            text(R.string.change_saved_vault, "Family")) + end + buttons, listOf(R.string.sign_change))
        order("signed_new_vault", end + R.string.signed_other_type + R.string.save_button + R.string.action_done)
        order("signed_none", listOf(R.string.signed_done, R.string.signed_ready, R.string.sign_sends, R.string.sign_fee, R.string.change_none) +
            end + buttons, listOf(wallet))
        order("signed_fee", listOf(R.string.sign_fee, wallet, R.string.sign_fee_high) + end)
        order("signed_unknown", listOf("Address 2 of 2", R.string.sign_leaves, R.string.sign_fee, R.string.sign_not_proven) + end,
            listOf(wallet, R.string.change_vault, R.string.change_none))
        order("signed_many", listOf("Address 1 of", "Address 4 of", R.string.sign_leaves, R.string.sign_fee, R.string.sign_may_be_own,
            R.string.sign_far_away, R.string.sign_unproven) + end, listOf(wallet, R.string.change_none))
        order("signed_two", listOf("Address 1 of 2", "Address 2 of 2", R.string.sign_fee, wallet, "cannot be sent yet") + end,
            listOf(R.string.sign_change))
        order("signed_own", listOf(R.string.sign_nothing_leaves, R.string.sign_own, R.string.sign_fee, wallet) + end)
        // Under "More details": each change once, the fee and its rate.
        order("signed_two_more", listOf(R.string.details_less, R.string.details_change, "Output 2", "Output 4", R.string.sign_fee, "sat/vB",
            R.string.compared_title, "Next: scan", R.string.signed_qr))
        order("signed_none_more", listOf(R.string.details_less, R.string.sign_fee, "1.0 sat/vB", "Next: scan"))
        // Before signing: the fee has its own block, and the order is as before.
        order("sign_summary_two", listOf("Address 1 of 2", "Address 2 of 2", R.string.sign_compare, R.string.sign_fee, wallet,
            "cannot be sent yet", R.string.details_more, R.string.sign_yes_sign), listOf(R.string.sign_change))
        order("sign_summary_none", listOf(R.string.sign_sends, R.string.sign_fee, R.string.change_none, R.string.details_more), listOf(wallet))
        order("sign_summary_none_more", listOf(R.string.details_less, "≈ 1.0 sat/vB"))
        order("sign_summary_unknown", listOf(R.string.sign_not_proven, R.string.sign_fee, R.string.details_more), listOf(wallet, R.string.change_vault, R.string.change_none))
        order("sign_summary_own", listOf(R.string.sign_nothing_leaves, R.string.sign_fee, R.string.sign_own, wallet, R.string.details_more))
        order("sign_vault_locked_all", listOf(R.string.sign_vault_locked, R.string.saved_open, R.string.vault_scan), listOf(R.string.sign_vault_without))
        order(
            "sign_vault_compare",
            listOf(R.string.sign_vault_compare_first, R.string.saved_compare, R.string.vault_scan),
            listOf(R.string.sign_vault_info, R.string.sign_vault_without),
        )
        order("sign_vault", listOf(R.string.sign_vault_info, R.string.sign_vault_scan, R.string.sign_vault_without), listOf(R.string.saved_open))
        order("sign_other_rule", listOf(R.string.payment_changed_vault, R.string.sign_other_vault, R.string.scan_again))
        order("sign_problem_CHANGED_VAULT", listOf(R.string.payment_changed_vault, R.string.scan_again), listOf(R.string.sign_other_vault))
        order("sign_vault_other_rule", listOf(R.string.sign_vault_different, R.string.sign_other_vault))
        order("sign_vault_different", listOf(R.string.sign_vault_different), listOf(R.string.sign_other_vault))
        show("sign_summary_two_more")
        for (address in listOf("Output 1", "Output 2", "Output 3", "Output 4")) {
            check(words().count { it.contains(address) } == 1) { "$address is not there once: ${words()}" }
        }
        close()
        say("ok  every output once under More details")
    }

    /** In light and dark mode. The warnings keep their own box and color, and come with it. */
    private fun onlyAProvenChangeIsGreen() {
        val proven = listOf("sign_summary", "sign_summary_vault", "sign_summary_own", "sign_summary_two", "signed_vault", "signed_new_vault",
            "signed_two", "signed_own")
        val other = listOf("sign_summary_none", "sign_summary_unknown", "sign_summary_many", "signed_none", "signed_unknown", "signed_many")
        val withHighFee = listOf("sign_summary_fee", "signed_fee")
        for ((mode, colors) in listOf("LIGHT" to LightPalette, "DARK" to DarkPalette)) {
            for (screen in proven + other + withHighFee) {
                show(screen, appearance = mode)
                val all = nodes()
                val green = all.filter { it.config.getOrNull(ToneKey) == Tone.GREEN_LINE }
                check(green.size == if (screen in other) 0 else 1) { "$screen $mode: ${green.size} green lines" }
                green.forEach { line ->
                    val text = line.children.single { it.words() != null }
                    check(text.words()!!.startsWith("Change checked")) { "$screen: ${text.words()}" }
                    check(text.color() == colors.Green) { "$screen $mode: the line has another color" }
                }
                all.filter { it.words() == text(R.string.change_none) }.forEach {
                    check(it.color() == colors.Ink) { "$screen $mode: no change must have the normal color" }
                }
                if (screen in withHighFee) {
                    val warning = all.single { it.words() == text(R.string.sign_fee_high) }
                    val box = checkNotNull(warning.parent)
                    check((box.config.getOrNull(ToneKey) == Tone.RED) == (screen == "sign_summary_fee")) { "$screen $mode: the fee warning changed" }
                }
                close()
            }
            say("ok  only a proven change is green, $mode")
        }
    }

    private fun SemanticsNode.color(): Color {
        val layouts = mutableListOf<TextLayoutResult>()
        test.runOnMainSync { check(config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)) }
        return layouts.single().layoutInput.style.color
    }

    /** Fifteen inputs, so there are many parts and a new start is easy to see. */
    private fun largePayment(): SignStep.Done {
        val anna = TestSeed(ByteArray(16) { it.toByte() })
        val path = WalletType.SINGLE_NATIVE_SEGWIT.path(0)
        val key = WalletKey.of(anna.fingerprint, path, anna.account("$path").substringAfter("]"))!!
        val wallet = SigningWallet.of(WalletType.SINGLE_NATIVE_SEGWIT, key)!!
        val maker = PaymentMaker(wallet)
        repeat(15) { maker.input(it, 100_000) }
        val psbt = maker.pay(OutputScript.ofSegwit(ByteArray(20) { 1 }), 1_000_000).change(1, 490_000).psbt()
        val payment = (PaymentCheck.check(psbt, wallet, anna.fingerprint) as PaymentResult.Valid).payment
        val approval = (Approval.of(payment, anna.fingerprint) as ApprovalResult.Valid).approval
        val signed = approval.finish(approval.toSign.map { anna.sign(it.path.steps, it.hash) })!!
        val sample = SampleSteps.all.getValue("signed_qr") as SignStep.Done
        return sample.copy(review = Review(approval, anna.fingerprint, null), signed = signed, size = QrSize.SMALL)
    }

    private fun theCodeGoesOn() {
        show("signed_qr", largePayment())
        val total = checkNotNull(part()) { "No QR code on the screen" }.second
        check(total >= 30) { "Only $total parts" }
        for (label in listOf(R.string.details_more, R.string.details_less, R.string.details_more, R.string.details_less)) {
            val before = waitForPart(total / 3..total / 2)
            press(label)
            val after = checkNotNull(part()).first
            check(after in before..before + total / 3) { "${text(label)}: the code was at $before and is now at $after of $total" }
            say("ok  ${text(label)}: part $before, then $after of $total")
        }
        // The other way round, to know that a new start would be seen.
        val before = waitForPart(total / 3..total / 2)
        press(R.string.signed_faster)
        val (after, fewer) = checkNotNull(part())
        check(fewer < total && after < before) { "A new start was not seen: $before of $total, then $after of $fewer" }
        say("ok  another size starts again: part $before of $total, then $after of $fewer")
        close()
    }

    private fun press(label: Int) {
        val all = nodes()
        val target = all.last { node ->
            node.config.getOrNull(SemanticsActions.OnClick) != null &&
                (node.words() == text(label) || node.children.any { it.words() == text(label) })
        }
        test.runOnMainSync { check(target.config[SemanticsActions.OnClick].action!!.invoke()) }
        // The moving code never lets the app be idle, so the test looks until the page has changed.
        if (label == R.string.signed_faster) Thread.sleep(300)
        else check((1..20).any { Thread.sleep(50); words().none { it == text(label) } }) { "${text(label)} did nothing" }
    }

    private fun waitForPart(wanted: IntRange): Int {
        repeat(60) { part()?.first?.let { if (it in wanted) return it } }
        error("The code never came to $wanted")
    }

    /** What a camera would read now: the number of the part, and how many there are. */
    private fun part(): Pair<Int, Int>? {
        repeat(5) {
            val screen = test.uiAutomation.takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val node = nodes().first { it.words() == text(R.string.signed_qr) }
            val at = node.boundsInWindow
            val (width, height) = node.size.width to node.size.height
            val points = IntArray(width * height)
            screen.getPixels(points, 0, width, at.left.toInt(), at.top.toInt(), width, height)
            try {
                val code = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, points)))).text
                val (number, total) = code.split("/")[1].split("-").map { it.toInt() }
                return number to total
            } catch (_: ReaderException) {
                // Between two pictures. Once more.
            }
        }
        return null
    }
}
