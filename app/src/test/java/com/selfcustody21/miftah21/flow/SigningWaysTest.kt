// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.ReadResult
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.saved.FakeCipher
import com.selfcustody21.miftah21.saved.VaultFile
import java.io.File
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Goes all ways through the signing pages by itself, in every order: every button, every answer to the screen lock, every
 * vault, a new scan, and Back also while Miftah21 still works.
 */
class SigningWaysTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val cipher = FakeCipher()

    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val dora = TestSeed(ByteArray(16) { 8 })
    private val emil = TestSeed(ByteArray(16) { 7 })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val card: CardOverview
    private val identity: CardIdentity

    init {
        val read = testReader().read(FakeCard(FakeCard.V12_5, seed = PublishedKeys.ABANDON_SEED).newTap()) as ReadResult.Card
        card = read.overview.copy(masterFingerprint = anna.fingerprint)
        identity = read.identity
    }

    private fun vault(vararg seeds: TestSeed, path: String = "m/48'/0'/0'/2'") = seeds.joinToString(",") { "${it.account(path)}/<0;1>/*" }
        .let { (Vault.parse("wsh(sortedmulti(2,$it))") as VaultResult.Valid).vault }

    private val family = vault(anna, ben, carl)
    private val changed = vault(anna, ben, dora)

    /** No key of a saved vault: also the card's own key is another one. */
    private val unrelated = vault(anna, emil, path = "m/48'/0'/1'/2'")

    private fun payment(vault: Vault, hasChange: Boolean) = PaymentMaker(SigningWallet.of(vault)).input(0, 100_000)
        .pay(friend, 40_000).apply { if (hasChange) change(2, 59_000) else pay(friend, 59_000) }.psbt()

    /** One try from the start. Slow work waits until [Way.FINISH], so everything else can come before it. */
    private inner class Try(private val file: File, private val payment: Psbt) {
        private val jobs = ArrayDeque<() -> Unit>()
        val flow = CardFlow(
            start = SignStep.Scan(card, identity), clock = { 0 }, inBackground = jobs::add, store = VaultFile(file, cipher),
        )

        /** Everything that happened, without the order. Two ways to the same page are the same only when this is the same too. */
        private val history = sortedSetOf<String>()

        fun go(way: Way) {
            when (way) {
                Way.SCAN -> {
                    flow.scanPayment()
                    flow.onScanned(QrFound.OfPayment(PsbtResult.Valid(payment)))
                }
                Way.FINISH -> jobs.removeFirstOrNull()?.invoke()
                Way.UNLOCK -> if (flow.isAskingUnlock) flow.onUnlocked(true)
                Way.CANCEL_UNLOCK -> if (flow.isAskingUnlock) flow.onUnlocked(false)
                Way.BACK -> flow.back()
                Way.SAVED -> flow.useSavedVault()
                Way.WITHOUT -> flow.continueWithoutVault()
                Way.SCAN_VAULT -> flow.scanVault()
                Way.RIGHT -> found(family)
                Way.CHANGED -> found(changed)
                Way.UNRELATED -> found(unrelated)
                Way.COMPARE -> flow.compareVault()
                Way.TICK -> flow.toggleKeysCompared()
                Way.CONTINUE -> flow.continueSigning()
                Way.CHOOSE -> (flow.step as? SignStep.ChooseVault)?.let { flow.chooseVault(it.fitting[0]) }
            }
        }

        private fun found(vault: Vault) = flow.onScanned(QrFound.OfVault(VaultResult.Valid(vault)))

        /** What the next button can depend on. */
        fun page() = when (val step = flow.step) {
            is SignStep.AskVault -> "AskVault ${step.problem} ${step.canGoWithout}"
            is SignStep.ShowVault -> "ShowVault ${step.wallet.vault.keys.map { it.fingerprint }} ${step.wallet.isCompared} " +
                "${step.wallet.isConfirmed} ${step.wallet.differences.size}"
            is SignStep.Check -> "Check ${step.wallet.vault?.keys?.map { it.fingerprint }}"
            is SignStep.Scan -> "Scan ${step.problem}"
            else -> step::class.java.simpleName
        } + " ${flow.work} ${flow.isAskingUnlock} ${jobs.size} ${flow.areVaultsLocked} ${flow.mustCompareFirst}"

        /** The last way did nothing. */
        var isSame = false
            private set

        fun after(ways: List<Way>): String {
            for (way in ways) {
                val before = page()
                go(way)
                isSame = page() == before
                if (!isSame) history += "$way at ${before.substringBefore(' ')}"
            }
            return "${page()} $history"
        }
    }

    private enum class Way {
        SCAN, FINISH, UNLOCK, CANCEL_UNLOCK, BACK, SAVED, WITHOUT, SCAN_VAULT, RIGHT, CHANGED, UNRELATED, COMPARE, TICK, CONTINUE, CHOOSE,
    }

    private class Seen {
        val pages = mutableSetOf<Class<out Step>>()

        /** The shortest way to a summary without the vault. */
        var withoutVault: List<Way>? = null
        var withVault: List<Way>? = null

        fun add(step: Step, ways: List<Way>) {
            pages += step::class.java
            if (step is SignStep.Summary) {
                if (step.review.payment.wallet.isUnknown) withoutVault = withoutVault ?: ways
                else withVault = withVault ?: ways
            }
        }
    }

    private fun saved(vararg vaults: Pair<String, Vault>) = File(folder.root, vaults.joinToString("-") { it.first }).also { file ->
        VaultFile(file, cipher).write(vaults.map { SavedVault(it.first, it.second) })
    }

    /** Every order of up to [LENGTH] ways, but at most [LIMIT] different places. Stops early when [isEnough]. */
    private fun everyOrder(file: File, payment: Psbt, isEnough: Seen.() -> Boolean = { false }) = Seen().apply {
        // On the same page the same way does nothing again, so it is not tried after every other start.
        val nothing = mutableSetOf<Pair<String, Way>>()
        val known = mutableSetOf<String>()
        var last = listOf(emptyList<Way>() to "")
        for (length in 1..LENGTH) {
            val next = mutableListOf<Pair<List<Way>, String>>()
            for ((start, page) in last) for (way in Way.entries) {
                if (known.size >= LIMIT || isEnough()) return@apply
                if (page to way in nothing) continue
                val ways = start + way
                val one = Try(file, payment)
                val place = one.after(ways)
                if (one.isSame) nothing += page to way
                if (!known.add(place)) continue
                add(one.flow.step, ways)
                next += ways to one.page()
            }
            last = next
        }
    }

    /** Longer ways, always the same ones. Here nothing is left out because it looks known. */
    private fun longWays(file: File, payment: Psbt) = Seen().apply {
        val random = Random(1)
        repeat(300) {
            val one = Try(file, payment)
            val ways = mutableListOf<Way>()
            repeat(60) {
                ways += Way.entries[random.nextInt(Way.entries.size)]
                one.go(ways.last())
                add(one.flow.step, ways.toList())
            }
        }
    }

    @Test
    fun noWayAroundASavedVaultThatIsDifferent() {
        val file = saved("Family" to family)
        for (hasChange in listOf(true, false)) {
            val payment = payment(changed, hasChange)
            for (seen in listOf(everyOrder(file, payment), longWays(file, payment))) {
                assertEquals("Without the vault, change $hasChange", null, seen.withoutVault)
                assertEquals("With a vault, change $hasChange", null, seen.withVault)
                val pages = setOf(
                    SignStep.Scan::class.java, SignStep.AskVault::class.java, SignStep.ScanVault::class.java,
                    SignStep.ShowVault::class.java, SignStep.FindVault::class.java, SignStep.Check::class.java,
                )
                assertTrue("${seen.pages}", seen.pages.containsAll(pages))
            }
        }
    }

    /** The same search finds the allowed ways, so it really looks. */
    @Test
    fun theAllowedWaysAreFound() {
        for (hasChange in listOf(true, false)) {
            val none = everyOrder(saved("Family" to family), payment(vault(anna, dora, emil), hasChange)) { withoutVault != null }
            assertNotNull("No saved vault fits, change $hasChange", none.withoutVault)
            assertTrue("${none.withoutVault}", none.withoutVault!!.count { it == Way.FINISH } >= 3)
            val right = everyOrder(saved("Family" to family), payment(family, hasChange)) { withVault != null }
            assertEquals(null, right.withoutVault)
            assertNotNull(right.withVault)
            val two = everyOrder(saved("One" to family, "Two" to family), payment(family, hasChange))
            assertEquals("Two fit, change $hasChange", null, two.withoutVault)
            assertTrue(SignStep.ChooseVault::class.java in two.pages)
        }
    }

    private companion object {
        const val LENGTH = 14
        const val LIMIT = 2_000
    }
}
