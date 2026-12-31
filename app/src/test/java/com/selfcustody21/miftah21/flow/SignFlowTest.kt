// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AnimatedPsbt
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.PsbtScan
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SignedInputs
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CertificateCheck
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.VERSIONS
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.saved.FakeCipher
import com.selfcustody21.miftah21.saved.VaultFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Sign transaction, from the menu, with a fake card. */
class SignFlowTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val cipher = FakeCipher()
    private val file by lazy { File(folder.root, "vaults") }
    private val flow by lazy { CardFlow(testReader(), inBackground = { it() }, store = VaultFile(file, cipher)) }

    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val card = FakeCard(V12_5, seed = PublishedKeys.ABANDON_SEED)

    private fun single(type: WalletType = WalletType.SINGLE_NATIVE_SEGWIT, account: Int = 0, seed: TestSeed = anna): SigningWallet {
        val path = type.path(account)
        return SigningWallet.of(type, WalletKey.of(seed.fingerprint, path, seed.account("$path").substringAfter("]"))!!)!!
    }

    private fun vault(vararg seeds: TestSeed, needed: Int = 2) = seeds.joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
        .let { (Vault.parse("wsh(sortedmulti($needed,$it))") as VaultResult.Valid).vault }

    private val shared = vault(anna, ben)

    /** Leaves 40,000 sats, with a fee of 1,000. */
    private fun payment(wallet: SigningWallet = single(), change: PaymentMaker.() -> Unit = {}) =
        PaymentMaker(wallet).input(0, 100_000).pay(friend, 40_000).change(2, 59_000).apply(change).psbt()

    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun tap(card: FakeCard = this.card) = flow.onCard(card.newTap())

    private fun sendPin(pin: String = "1234") {
        pin.forEach(flow.pin::add)
        flow.submitPin()
    }

    private fun open(card: FakeCard = this.card) {
        flow.leave()
        tap(card)
        flow.openPin()
        sendPin()
        tap(card)
        flow.open(CardAction.SIGN)
    }

    private fun scan(psbt: Psbt) = flow.onScanned(QrFound.OfPayment(PsbtResult.Valid(psbt)))

    private fun scanVault(vault: Vault) {
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(VaultResult.Valid(vault)))
    }

    private fun readKey(card: FakeCard = this.card) {
        at<SignStep.ReadKey>()
        flow.continueSigning()
        sendPin()
        tap(card)
    }

    private fun save(vararg vaults: Pair<String, Vault>) {
        VaultFile(file, cipher).write(vaults.map { SavedVault(it.first, it.second) })
    }

    private fun refused(problem: PaymentProblem) = assertEquals(problem, at<SignStep.Scan>().problem)

    @Test
    fun everySingleWalletUntilTheReview() {
        val types = listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_NESTED_SEGWIT, WalletType.SINGLE_LEGACY)
        for (version in VERSIONS) for (type in types) for (account in listOf(0, 3)) {
            val card = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
            // All these cards are the same one for the app, so it must forget the last key.
            flow.onHidden()
            open(card)
            scan(payment(single(type, account)))
            readKey(card)
            assertEquals(40_000, at<SignStep.Summary>().review.receivers.single().amount)
            assertEquals(1_000, at<SignStep.Summary>().review.payment.fee)
            assertEquals(0, card.hashesSigned.size)
            flow.stopSigning()
            at<Step.Overview>()
        }
    }

    @Test
    fun everyAddressMustBeSeen() {
        open()
        scan(payment { repeat(3) { pay(friend, 5_000L + it) } })
        // 15,003 sats more than there are.
        readKey()
        refused(PaymentProblem.WRONG_AMOUNTS)
        flow.scanPayment()
        scan(PaymentMaker(single()).input(0, 100_000).pay(friend, 1_000).own(AddressPlace(false, 3), 50_000).pay(friend, 2_000)
            .change(1, 43_500).pay(friend, 3_000).psbt())
        // All on one page, so none can be missed.
        assertEquals(listOf(1_000L, 2_000L, 3_000L), at<SignStep.Summary>().review.receivers.map { it.amount })
        assertTrue(at<SignStep.Summary>().canSign)
        flow.back()
        assertNull(at<SignStep.Scan>().problem)
        flow.back()
        at<Step.Overview>()
    }

    /** The first tap is needed only once, until the app goes to the background. */
    @Test
    fun theKeyIsReadOnlyOnce() {
        open()
        scan(payment())
        readKey()
        at<SignStep.Summary>()
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(payment())
        at<SignStep.Summary>()
        // Another account or type needs another key.
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(payment(single(account = 1)))
        at<SignStep.ReadKey>()

        // Also after going back to the start and tapping the card again.
        open()
        scan(payment())
        at<SignStep.Summary>()
        flow.back()
        flow.onHidden()
        open()
        scan(payment())
        at<SignStep.ReadKey>()
    }

    @Test
    fun theKeyFromExportIsUsedToo() {
        open()
        flow.back()
        flow.open(CardAction.EXPORT_WALLET)
        flow.continueExport()
        sendPin()
        tap()
        at<Step.ShowExport>()
        flow.back()
        assertNull(flow.exported)
        flow.open(CardAction.SIGN)
        scan(payment())
        at<SignStep.Summary>()
    }

    @Test
    fun aKeyIsNeverUsedForAnotherCard() {
        open()
        scan(payment())
        readKey()
        at<SignStep.Summary>()
        flow.stopSigning()
        flow.back()
        val twin = FakeCard(V12_5, seed = PublishedKeys.ABANDON_SEED, name = "twin")
        tap(twin)
        flow.openPin()
        sendPin()
        tap(twin)
        flow.open(CardAction.SIGN)
        scan(payment())
        at<SignStep.ReadKey>()
    }

    @Test
    fun theFirstTapGoesWrong() {
        open()
        scan(payment())
        flow.continueSigning()
        assertTrue(at<Step.EnterPin>().task is PinTask.ReadKey)
        flow.back()
        at<SignStep.ReadKey>()
        flow.continueSigning()
        sendPin("9999")
        tap()
        assertEquals(PinProblem.WRONG, at<Step.EnterPin>().problem)
        sendPin()
        card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == "KEY" } }
        tap()
        card.faultAt = { _, _ -> null }
        assertTrue(at<Step.PinTap>().isPinRight)
        card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == "PIN" } }
        tap()
        card.faultAt = { _, _ -> null }
        assertEquals(Reason.TRY_MAY_BE_USED, at<Step.CheckAgain>().reason)
        tap()
        assertTrue(at<Step.EnterPin>().task is PinTask.ReadKey)
        sendPin()
        tap(FakeCard(V12_5, name = "other"))
        assertEquals(CardError.DIFFERENT_CARD, at<Step.PinTap>().problem)
        tap()
        at<SignStep.Summary>()
    }

    @Test
    fun paymentsThatAreRefused() {
        open()
        for (problem in PaymentProblem.entries) {
            flow.scanPayment()
            flow.onScanned(QrFound.OfPayment(PsbtResult.Invalid(problem)))
            refused(problem)
            // The camera is closed, so nothing more is read.
            scan(payment())
            refused(problem)
        }
        flow.scanPayment()
        scan(payment(single(seed = ben)))
        refused(PaymentProblem.OTHER_WALLET)
        flow.scanPayment()
        scan(payment { pay(PublishedKeys.hex("51"), 0) })
        readKey()
        refused(PaymentProblem.UNKNOWN_OUTPUT)
    }

    @Test
    fun aHighFeeMustBeConfirmed() {
        open()
        scan(PaymentMaker(single()).input(0, 100_000).pay(friend, 40_000).change(2, 50_000).psbt())
        readKey()
        assertFalse(at<SignStep.Summary>().canSign)
        flow.toggleFee()
        assertTrue(at<SignStep.Summary>().canSign)
        // It must be confirmed again after going back.
        flow.back()
        scan(PaymentMaker(single()).input(0, 100_000).pay(friend, 40_000).change(2, 50_000).psbt())
        assertFalse(at<SignStep.Summary>().canSign)
    }

    @Test
    fun onlyOwnAddresses() {
        open()
        scan(PaymentMaker(single()).input(0, 100_000).change(2, 99_000).psbt())
        readKey()
        assertEquals(0, at<SignStep.Summary>().review.payment.leaving)
        flow.back()
        at<SignStep.Scan>()
    }

    @Test
    fun cardsThatMayNotSign() {
        val card = SampleOverview.of(this.card, flow)
        val twoFactor = CardFlow(testReader(), start = card.copy(card = card.card.copy(has2FA = true)))
        twoFactor.open(CardAction.SIGN)
        assertEquals(SignStop.TWO_FACTOR, (twoFactor.step as SignStep.Refused).reason)
        twoFactor.back()
        assertTrue(twoFactor.step is Step.Overview)
        val red = CardFlow(testReader(), start = card.copy(card = card.card.copy(certificate = CertificateCheck.Mismatch)))
        red.open(CardAction.SIGN)
        assertTrue(red.step is Step.Overview)
    }

    private object SampleOverview {
        fun of(card: FakeCard, flow: CardFlow): Step.Overview {
            flow.onCard(card.newTap())
            flow.openPin()
            "1234".forEach(flow.pin::add)
            flow.submitPin()
            flow.onCard(card.newTap())
            return flow.step as Step.Overview
        }
    }

    @Test
    fun aScannedVault() {
        open()
        scan(payment(SigningWallet.of(shared)))
        assertNull(at<SignStep.AskVault>().problem)
        // Nothing is saved, so there is nothing to use.
        flow.useSavedVault()
        at<SignStep.AskVault>()
        scanVault(vault(anna, carl))
        assertTrue(at<SignStep.ShowVault>().canContinue)
        flow.continueSigning()
        assertEquals(PaymentProblem.OTHER_WALLET, at<SignStep.AskVault>().problem)
        scanVault(shared)
        flow.back()
        at<SignStep.AskVault>()
        scanVault(shared)
        flow.continueSigning()
        val summary = at<SignStep.Summary>()
        assertEquals(0 to 2, summary.review.payment.signatures to summary.review.payment.threshold)
        assertNull(summary.review.vaultName)
    }

    /** One output says that it is change, but it is an address of somebody else. */
    @Test
    fun falseChangeIsRefused() {
        val wallet = SigningWallet.of(shared)
        open()
        scan(payment(wallet) { outputs += PaymentMaker.Output(friend, 0, claims(AddressPlace(true, 5))) })
        scanVault(shared)
        flow.continueSigning()
        refused(PaymentProblem.FALSE_CHANGE)
        assertTrue(at<SignStep.Scan>().isVault)
    }

    @Test
    fun theSavedVaultThatFits() {
        val three = vault(anna, ben, carl)
        save("Family" to shared, "Company" to three)
        open()
        scan(payment(SigningWallet.of(three)))
        // It is asked without a button.
        assertEquals(Work.SAVED_VAULTS, flow.work)
        flow.onUnlocked(false)
        at<SignStep.AskVault>()
        flow.useSavedVault()
        flow.onUnlocked(true)
        // Both have this card, but only one fits the payment.
        assertEquals("Company", at<SignStep.Summary>().review.vaultName)
        flow.stopSigning()
        assertEquals("Open until the app is left", 2, flow.savedVaults?.size)
        flow.open(CardAction.SIGN)
        // Only the card itself is in a saved vault too.
        scan(payment(SigningWallet.of(vault(anna, TestSeed(ByteArray(16) { 5 })))))
        assertNull(at<SignStep.AskVault>().problem)
    }

    /** One key of the saved vault was swapped, as an attacker would do. */
    @Test
    fun aVaultThatConflictsWithASavedOneCannotSign() {
        save("Family" to shared)
        val swapped = (Vault.parse(
            shared.descriptor.substringBefore("#").replace(shared.keys[1].xpub, vault(anna, carl).keys[1].xpub),
        ) as VaultResult.Valid).vault
        open()
        scan(payment(SigningWallet.of(swapped)))
        flow.onUnlocked(false)
        scanVault(swapped)
        flow.onUnlocked(false)
        assertFalse(at<SignStep.ShowVault>().canContinue)
        flow.continueSigning()
        at<SignStep.ShowVault>()
        flow.compareVault()
        flow.onUnlocked(true)
        val shown = at<SignStep.ShowVault>()
        assertEquals("Family", shown.wallet.differences.single().saved.name)
        flow.continueSigning()
        assertTrue(flow.step === shown)
        // The right one is recognized.
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(payment(SigningWallet.of(shared)))
        assertEquals("Family", at<SignStep.Summary>().review.vaultName)
    }

    /** From the payment to the PIN. */
    private fun approve() {
        flow.continueSigning()
        assertTrue(at<Step.EnterPin>().task is PinTask.Sign)
    }

    private fun sign(card: FakeCard = this.card) {
        approve()
        sendPin()
        tap(card)
    }

    @Test
    fun aSingleWalletSigns() {
        for (type in listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_NESTED_SEGWIT, WalletType.SINGLE_LEGACY)) {
            flow.onHidden()
            open()
            scan(payment(single(type)))
            readKey()
            val before = card.hashesSigned.size
            sign()
            val done = at<SignStep.Done>()
            assertEquals(1, card.hashesSigned.size - before)
            assertTrue(done.signed.isComplete)
            assertEquals(0, flow.pin.length)
            // What the wallet app reads.
            for (size in QrSize.entries) {
                val scan = AnimatedPsbt()
                val read = done.signed.parts(size).map(scan::add).last() as PsbtScan.Finished
                assertEquals(1, (read.result as PsbtResult.Valid).psbt.let { signaturesIn(it, single(type)) })
            }
        }
    }

    private fun signaturesIn(psbt: Psbt, wallet: SigningWallet) =
        when (val result = PaymentCheck.check(psbt, wallet, anna.fingerprint)) {
            is PaymentResult.Valid -> result.payment.signatures
            // A complete payment is not signed again.
            is PaymentResult.Invalid -> if (result.problem == PaymentProblem.ALREADY_SIGNED) 1 else 0
        }

    @Test
    fun theQrCodeAndLeaving() {
        open()
        scan(payment())
        readKey()
        sign()
        val done = at<SignStep.Done>()
        assertEquals(QrSize.MEDIUM, done.size)
        flow.changeQrSize(QrSize.SMALL)
        assertEquals(QrSize.SMALL, at<SignStep.Done>().size)
        flow.otherQrType()
        assertTrue(at<SignStep.Done>().isChoosing)
        flow.back()
        assertFalse(at<SignStep.Done>().isChoosing)
        val shown = flow.step
        flow.back()
        at<SignStep.Leave>()
        flow.back()
        assertTrue(flow.step === shown)
        flow.continueSigning()
        at<SignStep.Leave>()
        flow.continueSigning()
        assertTrue(flow.step === shown)
        flow.continueSigning()
        flow.stopSigning()
        assertTrue(at<Step.Overview>().card.pinEntered)
        // The next payment needs no new start.
        flow.open(CardAction.SIGN)
        scan(payment(single(account = 1)))
        at<SignStep.ReadKey>()
    }

    @Test
    fun bothSignersOfAVault() {
        val wallet = SigningWallet.of(shared)
        open()
        scan(payment(wallet))
        scanVault(shared)
        flow.continueSigning()
        sign()
        val first = at<SignStep.Done>().signed
        assertFalse(first.isComplete)
        val second = FakeCard(V12_5, seed = ByteArray(16) { it.toByte() }, name = "ben")
        open(second)
        scan(first.payment.psbt)
        scanVault(shared)
        flow.continueSigning()
        assertEquals(1, at<SignStep.Summary>().review.payment.signatures)
        sign(second)
        assertTrue(at<SignStep.Done>().signed.isComplete)
        // The first card has nothing more to do.
        open()
        scan(first.payment.psbt)
        scanVault(shared)
        flow.continueSigning()
        refused(PaymentProblem.ALREADY_SIGNED)
    }

    /** Never sent again by itself. The user enters the PIN, and exactly the same payment is signed. */
    @Test
    fun aCardLostWhileSigning() {
        open()
        scan(PaymentMaker(single()).input(0, 60_000).input(1, 50_000).pay(friend, 40_000).change(2, 69_000).psbt())
        readKey()
        flow.toggleUnproven()
        approve()
        val review = (at<Step.EnterPin>().task as PinTask.Sign).review
        sendPin()
        card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == "SIGN" } }
        tap()
        card.faultAt = { _, _ -> null }
        assertEquals(1, card.hashesSigned.size)
        val again = at<Step.EnterPin>()
        assertEquals(PinProblem.CARD_GONE, again.problem)
        assertTrue((again.task as PinTask.Sign).review === review)
        assertEquals(0, flow.pin.length)
        sendPin()
        tap()
        assertEquals(3, card.hashesSigned.size)
        assertEquals(2, flow.inputsSigned)
        assertTrue(at<SignStep.Done>().signed.isComplete)
    }

    /** The amounts could be false, so the user must agree to that first. The payment itself is not blocked. */
    @Test
    fun amountsThatAreNotProvenNeedATick() {
        open()
        scan(PaymentMaker(single()).input(0, 60_000).input(1, 50_000).pay(friend, 40_000).change(2, 69_000).psbt())
        readKey()
        val summary = at<SignStep.Summary>()
        assertTrue(summary.review.payment.hasUnprovenAmounts && !summary.isUnprovenConfirmed && !summary.canSign)
        flow.continueSigning()
        at<SignStep.Summary>()
        flow.toggleUnproven()
        flow.toggleUnproven()
        flow.continueSigning()
        at<SignStep.Summary>()
        flow.toggleUnproven()
        flow.continueSigning()
        sendPin()
        tap()
        at<SignStep.Done>()
        // Both warnings: both ticks.
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(PaymentMaker(single()).input(2, 60_000).input(3, 50_000).pay(friend, 40_000).psbt())
        assertTrue(at<SignStep.Summary>().review.payment.isFeeHigh)
        flow.toggleUnproven()
        assertFalse(at<SignStep.Summary>().canSign)
        flow.toggleFee()
        assertTrue(at<SignStep.Summary>().canSign)
        flow.toggleUnproven()
        assertFalse(at<SignStep.Summary>().canSign)
    }

    /** "What does this mean?" and back: the same payment, with the same ticks. */
    @Test
    fun theExplanationOfTheAmountsChangesNothing() {
        open()
        scan(PaymentMaker(single()).input(0, 60_000).input(1, 50_000).pay(friend, 40_000).change(2, 69_000).psbt())
        readKey()
        for (isConfirmed in listOf(false, true)) {
            if (isConfirmed) flow.toggleUnproven()
            val before = at<SignStep.Summary>()
            assertEquals(isConfirmed, before.isUnprovenConfirmed)
            flow.explainPayment(Unusual.AMOUNTS)
            assertEquals(Unusual.AMOUNTS, at<SignStep.Explain>().what)
            // Nothing is signed or ticked from here.
            flow.toggleUnproven()
            flow.continueSigning()
            at<SignStep.Explain>()
            flow.back()
            assertTrue(flow.step === before)
        }
        // This payment has no far address, so there is no such page.
        flow.explainPayment(Unusual.ADDRESS)
        at<SignStep.Summary>()
        flow.continueSigning()
        sendPin()
        tap()
        at<SignStep.Done>()
    }

    /** Before and after signing, with the real number, and back to the same payment or QR code. */
    @Test
    fun anOwnAddressFarAwayIsExplained() {
        open()
        scan(PaymentMaker(single()).input(0, 100_000).pay(friend, 40_000).change(5_000_000, 59_000).psbt())
        readKey()
        val before = at<SignStep.Summary>()
        assertEquals(listOf(AddressPlace(true, 5_000_000)), before.review.payment.farAway.map { it.place })
        flow.explainPayment(Unusual.ADDRESS)
        assertTrue(at<SignStep.Explain>().from === before)
        flow.back()
        assertTrue(flow.step === before)
        flow.explainPayment(Unusual.AMOUNTS)
        assertTrue("One coin has a proven amount", flow.step === before)
        flow.continueSigning()
        sendPin()
        tap()
        val done = at<SignStep.Done>()
        flow.explainPayment(Unusual.ADDRESS)
        assertTrue(at<SignStep.Explain>().from === done)
        flow.back()
        assertTrue(flow.step === done)
        // In the background, everything is forgotten, also from the explanation.
        flow.explainPayment(Unusual.ADDRESS)
        flow.onHidden()
        at<Step.FirstTap>()
    }

    /** The limit is the same as before, and an address of somebody else never counts. */
    @Test
    fun onlyOwnAddressesFromTheLimitOnAreFarAway() {
        open()
        val maker = PaymentMaker(single()).input(0, 100_000).pay(friend, 1_000).change(99_999, 10_000).change(100_000, 20_000)
            .own(AddressPlace(false, 7_250_000), 30_000).own(AddressPlace(false, 3), 38_000)
        scan(maker.psbt())
        readKey()
        val far = at<SignStep.Summary>().review.payment.farAway
        assertEquals(listOf("1/100000", "0/7250000"), far.map { "${it.place}" })
    }

    /** Android can make the screen of the app again while the app itself goes on. */
    @Test
    fun theSignedAmountsAreKeptForANewScreen() {
        val activity = File("src/main/java/com/selfcustody21/miftah21/MainActivity.kt").readText()
        assertTrue("signedInputs = SignedInputs.ofThisApp," in activity)
        val signed = SignedInputs()
        fun two(second: Long) = PaymentMaker(single()).input(0, 60_000).input(1, 50_000) { claimedAmount = second }
            .pay(friend, 40_000).change(2, 60_000 + second - 41_000).psbt()
        for (amount in listOf(50_000L, 70_000L)) {
            val flow = CardFlow(testReader(), inBackground = { it() }, signedInputs = signed)
            fun pinAndTap() {
                "1234".forEach(flow.pin::add)
                flow.submitPin()
                flow.onCard(card.newTap())
            }
            flow.onCard(card.newTap())
            flow.openPin()
            pinAndTap()
            flow.open(CardAction.SIGN)
            flow.onScanned(QrFound.OfPayment(PsbtResult.Valid(two(amount))))
            flow.continueSigning()
            pinAndTap()
            if (amount == 50_000L) {
                flow.toggleUnproven()
                flow.continueSigning()
                pinAndTap()
                assertTrue("${flow.step}", flow.step is SignStep.Done)
            } else {
                assertEquals(PaymentProblem.CHANGED_AMOUNT, (flow.step as SignStep.Scan).problem)
            }
        }
    }

    /** Decision 1: the same input with another amount is a known trick to steal money as a fee. */
    @Test
    fun theSameInputWithAnotherAmountIsRefused() {
        fun two(first: Long, second: Long) = PaymentMaker(single()).input(0, first).input(1, 50_000) { claimedAmount = second }
            .pay(friend, 40_000).change(2, first + second - 41_000).psbt()
        open()
        scan(two(60_000, 50_000))
        readKey()
        assertTrue(at<SignStep.Summary>().review.payment.hasUnprovenAmounts)
        // Only looking at it is not signing it.
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(two(60_000, 70_000))
        at<SignStep.Summary>()
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(two(60_000, 50_000))
        flow.toggleUnproven()
        approve()
        sendPin()
        // Also when the card was lost, because it may have signed.
        card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == "SIGN" } }
        tap()
        card.faultAt = { _, _ -> null }
        at<Step.EnterPin>()
        // Also after the background.
        flow.onHidden()
        open()
        scan(two(60_000, 70_000))
        readKey()
        refused(PaymentProblem.CHANGED_AMOUNT)
        flow.scanPayment()
        scan(two(60_000, 50_000))
        at<SignStep.Summary>()
    }

    @Test
    fun aFalseSignatureIsRefused() {
        open()
        scan(payment())
        readKey()
        approve()
        sendPin()
        card.faultAt = { _, name -> Fault.ZEROS.takeIf { name == "SIGN" } }
        tap()
        card.faultAt = { _, _ -> null }
        assertFalse("${flow.step}", flow.step is SignStep.Done)
        assertNull(flow.work)
    }

    /** The memory still has the key of the old seed, but the card must prove its key in the signing tap. */
    @Test
    fun theCardHasAnotherSeedNow() {
        open()
        scan(payment())
        readKey()
        approve()
        card.eraseSeed()
        card.importSeed(ByteArray(16) { 9 })
        sendPin()
        tap()
        assertEquals(SignStop.OTHER_KEY, at<SignStep.Refused>().reason)
        assertEquals(0, card.hashesSigned.size)
    }

    @Test
    fun aHighFeeCannotBeSignedByMistake() {
        open()
        scan(PaymentMaker(single()).input(0, 100_000).pay(friend, 40_000).change(2, 50_000).psbt())
        readKey()
        flow.continueSigning()
        at<SignStep.Summary>()
        flow.toggleFee()
        flow.continueSigning()
        at<Step.EnterPin>()
        flow.back()
        assertFalse(at<SignStep.Summary>().canSign)
    }

    @Test
    fun aWrongPinWhileSigning() {
        open()
        scan(payment())
        readKey()
        approve()
        sendPin("9999")
        tap()
        assertEquals(PinProblem.WRONG, at<Step.EnterPin>().problem)
        assertEquals(0, card.hashesSigned.size)
        sendPin()
        card.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == "PIN" } }
        tap()
        card.faultAt = { _, _ -> null }
        tap()
        assertTrue(at<Step.EnterPin>().task is PinTask.Sign)
        sendPin()
        tap()
        val done = at<SignStep.Done>()
        assertEquals(anna.fingerprint.uppercase(), done.card.masterFingerprint)
    }

    /** Whatever goes wrong inside the check, nothing is shown that could be sent. */
    @Test
    fun signaturesThatDoNotFitGiveNoQrCode() {
        open()
        scan(payment())
        readKey()
        val address = at<SignStep.Summary>()
        for (wrong in listOf(emptyList(), listOf(ByteArray(0)), listOf(ByteArray(70)))) {
            val check = SignStep.CheckSigned(address.card, address.identity, address.review, wrong)
            val result = flow.checkSigned(check)
            assertTrue(result is SignStep.Different)
            val flow = CardFlow(testReader(), start = result)
            flow.back()
            assertTrue(flow.step is Step.Overview)
        }
    }

    @Test
    fun leavingForgetsThePayment() {
        open()
        scan(payment())
        readKey()
        at<SignStep.Summary>()
        flow.onHidden()
        assertEquals(Step.FirstTap(), flow.step)
    }

    private fun assertGone(isGone: Boolean) = assertEquals(Step.FirstTap(isSignedGone = isGone), flow.step)

    /** The QR code was on the screen, and the app was left. */
    @Test
    fun theStartPageSaysThatTheQrCodeIsGone() {
        fun signed() {
            open()
            scan(payment { change(5_000_000, 0) })
            readKey()
            sign()
            at<SignStep.Done>()
        }
        val ways = listOf<() -> Unit>({}, flow::otherQrType, flow::continueSigning, { flow.explainPayment(Unusual.ADDRESS) })
        for (way in ways) {
            signed()
            way()
            flow.onHidden()
            assertGone(true)
            // Leaving once more is not a step of the user.
            flow.onHidden()
            assertGone(true)
            assertTrue("payment" !in "${flow.step}")
        }
        // Each next step takes it away.
        flow.openSettings()
        flow.back()
        assertGone(false)
        signed()
        flow.onHidden()
        flow.onCard(null)
        assertFalse(at<Step.FirstTap>().isSignedGone)
        signed()
        flow.onHidden()
        tap()
        at<Step.Overview>()
        flow.back()
        assertGone(false)
        // The user finished it.
        signed()
        flow.continueSigning()
        flow.stopSigning()
        flow.onHidden()
        assertGone(false)
    }

    /** Also while the vault of the payment is being saved. */
    @Test
    fun theQrCodeIsAlsoGoneBehindTheNameOfAVault() {
        for (isNaming in listOf(false, true)) {
            open()
            scan(payment(SigningWallet.of(shared)))
            scanVault(shared)
            if (isNaming) flow.toggleKeysCompared()
            flow.continueSigning()
            at<SignStep.Summary>()
            sign()
            at<SignStep.Done>()
            flow.saveVault()
            at<AddressStep.AskSave>()
            if (isNaming) {
                flow.nameVault()
                at<AddressStep.NameVault>()
            }
            flow.onHidden()
            assertGone(true)
        }
    }

    /** Not shown yet: before the card, and while it signs. */
    @Test
    fun nothingIsGoneBeforeTheQrCodeWasShown() {
        open()
        scan(payment())
        readKey()
        approve()
        flow.onHidden()
        assertGone(false)
        open()
        scan(payment())
        readKey()
        approve()
        sendPin()
        card.faultAt = { _, name -> if (name == "SIGN") flow.onHidden().let { null } else null }
        tap()
        card.faultAt = { _, _ -> null }
        assertFalse(at<Step.FirstTap>().isSignedGone)
    }

    /** What the start page promises: the same payment again is fine, but not with another amount for a coin. */
    @Test
    fun afterTheQrCodeIsGoneAnotherAmountIsRefused() {
        fun two(second: Long) = PaymentMaker(single()).input(0, 60_000).input(1, 50_000) { claimedAmount = second }
            .pay(friend, 40_000).change(2, 60_000 + second - 41_000).psbt()
        fun again(second: Long) {
            open()
            scan(two(second))
            // The key is kept until the app is left.
            if (flow.step is SignStep.ReadKey) readKey()
        }
        again(50_000)
        flow.toggleUnproven()
        sign()
        at<SignStep.Done>()
        flow.onHidden()
        assertGone(true)
        again(70_000)
        refused(PaymentProblem.CHANGED_AMOUNT)
        again(50_000)
        at<SignStep.Summary>()
    }

    /** On the phone the checks run in the background. An answer that comes late changes nothing. */
    @Test
    fun aLateCheckIsIgnored() {
        val waiting = mutableListOf<() -> Unit>()
        val flow = CardFlow(testReader(), inBackground = { waiting += it })
        SampleOverview.of(card, flow)
        flow.open(CardAction.SIGN)
        flow.onScanned(QrFound.OfPayment(PsbtResult.Valid(payment())))
        flow.continueSigning()
        "1234".forEach(flow.pin::add)
        flow.submitPin()
        flow.onCard(card.newTap())
        assertTrue(flow.step is SignStep.Check)
        flow.back()
        waiting.forEach { it() }
        assertTrue(flow.step is SignStep.Scan)
    }
}
