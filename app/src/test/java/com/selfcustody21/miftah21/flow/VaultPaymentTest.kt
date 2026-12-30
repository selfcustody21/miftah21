// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.InputField
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.Multisig
import com.selfcustody21.miftah21.bitcoin.OutputScript
import com.selfcustody21.miftah21.bitcoin.OutputUse
import com.selfcustody21.miftah21.bitcoin.PathStep
import com.selfcustody21.miftah21.bitcoin.Payment
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.PsbtField
import com.selfcustody21.miftah21.bitcoin.PsbtFields
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.saved.FakeCipher
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultFile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Signing a vault payment: Miftah21 finds the saved vault by itself, or signs without it and says what it cannot prove. */
class VaultPaymentTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val cipher = FakeCipher()
    private val file by lazy { File(folder.root, "vaults") }
    private var asked = 0
    private var now = 0L
    private val flow by lazy {
        CardFlow(testReader(), clock = { now }, inBackground = { it() }, store = VaultFile(file, cipher), askUnlock = { asked++ })
    }

    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val dora = TestSeed(ByteArray(16) { 8 })
    private val emil = TestSeed(ByteArray(16) { 7 })
    private val friend = PublishedKeys.hex("0014751e76e8199196d454941c45d1b3a323f1433bd6")
    private val card = FakeCard(V12_5, seed = PublishedKeys.ABANDON_SEED)

    private fun vault(
        vararg seeds: TestSeed, needed: Int = 2, path: String = "m/48'/0'/0'/2'", form: (String) -> String = { "wsh($it)" },
    ) = seeds.joinToString(",") { "${it.account(path)}/<0;1>/*" }
        .let { (Vault.parse(form("sortedmulti($needed,$it)")) as VaultResult.Valid).vault }

    private val family = vault(anna, ben, carl)

    private fun maker(vault: Vault) = PaymentMaker(SigningWallet.of(vault))
    private fun payment(vault: Vault = family, change: PaymentMaker.() -> Unit = { change(2, 59_000) }) =
        maker(vault).input(0, 100_000).pay(friend, 40_000).apply(change).psbt()

    /** Everything goes to somebody else. */
    private fun all(vault: Vault = family) = payment(vault) { pay(friend, 59_000) }

    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun tap(card: FakeCard = this.card) = flow.onCard(card.newTap())

    private fun sendPin() {
        "1234".forEach(flow.pin::add)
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

    private fun again(psbt: Psbt) {
        flow.stopSigning()
        flow.open(CardAction.SIGN)
        scan(psbt)
    }

    private fun scanVault(vault: Vault, name: String? = null) {
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(VaultResult.Valid(vault, name)))
    }

    private fun save(vararg vaults: Pair<String, Vault>) {
        VaultFile(file, cipher).write(vaults.map { SavedVault(it.first, it.second) })
    }

    private fun answer(isUnlocked: Boolean = true) {
        assertEquals(Work.SAVED_VAULTS, flow.work)
        flow.onUnlocked(isUnlocked)
    }

    private fun review(): Review = when (val step = flow.step) {
        is SignStep.Summary -> step.review
        else -> error("At $step")
    }

    private fun sign(card: FakeCard = this.card): SignStep.Done {
        flow.continueSigning()
        sendPin()
        tap(card)
        return at()
    }

    private fun refused(problem: PaymentProblem) = assertEquals(problem, at<SignStep.Scan>().problem)

    @Test
    fun theRightVaultAmongMany() {
        save("Two" to vault(anna, dora), "Family" to family, "Company" to vault(anna, dora, emil), "Not mine" to vault(dora, emil))
        open()
        scan(payment())
        // Only the screen lock. No list and no button.
        answer()
        assertEquals("Family", review().vaultName)
        assertEquals(listOf(OutputUse.LEAVES, OutputUse.CHANGE), review().payment.outputs.map { it.use })
        assertEquals(1, asked)
        // The lock is not asked again while the app is in front.
        again(payment(vault(anna, dora, emil)))
        assertEquals("Company", review().vaultName)
        flow.stopSigning()
        flow.open(CardAction.VERIFY_ADDRESS)
        assertNotNull(flow.savedVaults)
        flow.back()
        flow.leave()
        assertNull(flow.savedVaults)
        open()
        scan(payment())
        answer()
        assertEquals(2, asked)
        val done = sign()
        assertNull("It is saved already", done.newVault)
        assertEquals(1, done.signed.payment.signatures)
    }

    @Test
    fun leavingClosesTheVaults() {
        save("Family" to family)
        open()
        scan(payment())
        answer()
        assertNotNull(flow.savedVaults)
        flow.onHidden()
        assertNull(flow.savedVaults)
        at<Step.FirstTap>()
        // In the middle of the question.
        open()
        scan(payment())
        flow.onHidden()
        assertTrue("Android's own question covers the app", flow.isAskingUnlock)
        now += CardFlow.MAX_UNLOCK_MS + 1
        flow.onUnlocked(true)
        at<Step.FirstTap>()
        assertNull(flow.savedVaults)
        // While it works, an answer that comes too late changes nothing.
        open()
        scan(payment())
        flow.leave()
        flow.onUnlocked(true)
        at<Step.FirstTap>()
        assertNull(flow.savedVaults)
    }

    /** Nobody knows which vault it is from before the saved ones were compared. */
    @Test
    fun alsoWithoutChangeTheSavedVaultsAreOpened() {
        save("Family" to family)
        for ((at, version) in listOf(V12_5, V16).withIndex()) {
            val card = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
            open(card)
            scan(all())
            answer()
            assertEquals(at + 1, asked)
            assertEquals("Family", review().vaultName)
            assertEquals(2, review().payment.threshold)
            assertTrue(review().payment.outputs.none { it.isClaimed || it.mayBeOwn })
            assertEquals(1, sign(card).signed.payment.signatures)
            assertEquals("Each key once in a tap", card.pathsRead.distinct(), card.pathsRead)
        }
    }

    @Test
    fun withoutChangeAndWithoutSavedVaultsNothingIsAsked() {
        open()
        scan(all())
        assertEquals(0, asked)
        assertNull(review().vaultName)
        assertEquals(1, sign().signed.payment.signatures)
        // Another vault is saved, and it does not fit.
        save("Other" to vault(dora, emil))
        open()
        scan(all())
        answer()
        assertNull(review().vaultName)
        assertEquals(1, sign().signed.payment.signatures)
    }

    /** While the saved vaults are locked, no way leads around them. */
    @Test
    fun lockedVaultsMustBeOpenedFirst() {
        save("Family" to family)
        for (payment in listOf(payment(), all(), all(vault(anna, dora)))) {
            fun assertStopped() {
                at<SignStep.AskVault>()
                assertTrue(flow.areVaultsLocked)
                flow.continueWithoutVault()
                at<SignStep.AskVault>()
                assertNull(flow.work)
            }
            open()
            asked = 0
            scan(payment)
            assertEquals("Asked at once", 1, asked)
            answer(isUnlocked = false)
            assertStopped()
            // The button, and cancelled again.
            flow.useSavedVault()
            answer(isUnlocked = false)
            assertStopped()
            // A scanned vault is not enough: it must be compared first.
            scanVault(family)
            answer(isUnlocked = false)
            flow.toggleKeysCompared()
            flow.continueSigning()
            assertFalse(at<SignStep.ShowVault>().canContinue)
            flow.back()
            assertStopped()
            flow.scanVault()
            flow.back()
            assertStopped()
            // A new scan asks again.
            flow.back()
            scan(payment)
            answer(isUnlocked = false)
            assertStopped()
            again(payment)
            answer(isUnlocked = false)
            assertStopped()
            // Also after the app was left.
            flow.leave()
            open()
            scan(payment)
            answer(isUnlocked = false)
            assertStopped()
            assertEquals(6, asked)
        }
        assertEquals(0, card.hashesSigned.size)
    }

    /** When Android cannot open the file any more, the user can delete it and go on. */
    @Test
    fun vaultsThatCannotBeOpenedCanBeDeleted() {
        val broken = mapOf<StoreProblem, () -> Unit>(
            StoreProblem.NO_SCREEN_LOCK to { cipher.hasScreenLock = false },
            StoreProblem.KEY_LOST to { cipher.key = null },
            StoreProblem.CHANGED to { file.writeBytes(ByteArray(50)) },
            StoreProblem.FAILED to {
                file.delete()
                file.mkdir()
            },
        )
        for ((problem, breakIt) in broken) for (payment in listOf(payment(), all())) {
            cipher.hasScreenLock = true
            save("Family" to family)
            breakIt()
            open()
            scan(payment)
            if (problem != StoreProblem.NO_SCREEN_LOCK) answer()
            val failed = at<VaultsFailed>()
            assertEquals(problem, failed.problem)
            assertTrue("$problem", failed.problem.mayDeleteAll(flow.hasSavedVaults, flow.areVaultsLocked))
            // Back does not open a way around it.
            flow.back()
            flow.continueWithoutVault()
            at<SignStep.AskVault>()
            flow.useSavedVault()
            if (problem != StoreProblem.NO_SCREEN_LOCK) answer()
            at<VaultsFailed>()
            flow.deleteVault()
            flow.confirmDeleteVault()
            at<SignStep.AskVault>()
            assertFalse(flow.hasSavedVaults || flow.areVaultsLocked)
            flow.continueWithoutVault()
            assertNull(review().vaultName)
        }
        // Not when it can work the next time, and not when only the saving did not work.
        assertFalse(StoreProblem.NOT_UNLOCKED.mayDeleteAll(hasSaved = true, areLocked = true))
        assertFalse(StoreProblem.FAILED.mayDeleteAll(hasSaved = true, areLocked = false))
        assertFalse(StoreProblem.NO_SCREEN_LOCK.mayDeleteAll(hasSaved = false, areLocked = false))
    }

    @Test
    fun withoutTheVaultChangeIsNeverCalledMine() {
        for (saved in listOf(emptyList(), listOf("Other" to vault(anna, dora)))) {
            save(*saved.toTypedArray())
            if (saved.isEmpty()) file.delete()
            asked = 0
            open()
            scan(payment())
            if (saved.isNotEmpty()) answer()
            assertTrue(at<SignStep.AskVault>().canGoWithout)
            assertFalse("Nothing to open", flow.areVaultsLocked)
            flow.continueWithoutVault()
            val payment = review().payment
            assertEquals(99_000, payment.leaving)
            assertTrue(payment.outputs.all { it.use == OutputUse.LEAVES && it.place == null })
            assertEquals(listOf(false, true), payment.outputs.map { it.isClaimed })
            val done = sign()
            assertTrue(done.signed.payment.outputs[1].isClaimed)
            assertNull("Nothing is known that could be saved", done.newVault)
            assertEquals(1, done.signed.payment.signatures)
        }
    }

    @Test
    fun aCancelledScreenLock() {
        save("Family" to family)
        open()
        scan(payment())
        answer(isUnlocked = false)
        assertNull(flow.savedVaults)
        at<SignStep.AskVault>()
        assertTrue("Open saved vaults comes first", flow.areVaultsLocked)
        flow.useSavedVault()
        answer(isUnlocked = false)
        assertTrue(flow.areVaultsLocked)
        // This button really opens them.
        flow.useSavedVault()
        answer()
        assertEquals("Family", review().vaultName)
        assertFalse(flow.areVaultsLocked)
        flow.leave()
        open()
        scan(payment())
        answer(isUnlocked = false)
        again(payment())
        answer()
        assertEquals("Family", review().vaultName)
    }

    /** What an attacker would do: nearly the saved vault. */
    @Test
    fun aChangedVaultIsRefused() {
        save("Company" to vault(anna, dora, emil), "Family" to family)
        val changed = mapOf(
            "another key" to vault(anna, ben, TestSeed(ByteArray(16) { 5 })),
            "one key less" to vault(anna, ben),
            "another rule" to vault(anna, ben, carl, needed = 1),
            "another type" to vault(anna, ben, carl) { "sh(wsh($it))" },
            "another path" to vault(anna, ben, carl, path = "m/48'/0'/1'/2'"),
        )
        open()
        for ((what, vault) in changed) {
            // Also without change.
            for (payment in listOf(payment(vault), all(vault))) {
                again(payment)
                if (flow.savedVaults == null) answer()
                assertEquals(what, PaymentProblem.CHANGED_VAULT, at<SignStep.Scan>().problem)
                // Only with exactly the same keys it may be a second vault of the same signers.
                assertEquals(what, what == "another rule" || what == "another type", at<SignStep.Scan>().mayBeOtherVault)
                flow.continueWithoutVault()
                refused(PaymentProblem.CHANGED_VAULT)
            }
        }
        // The names of the other keys are changed too.
        again(renamed(payment(vault(anna, ben, TestSeed(ByteArray(16) { 5 })))))
        refused(PaymentProblem.CHANGED_VAULT)
        assertFalse(at<SignStep.Scan>().mayBeOtherVault)
        assertEquals(0, card.hashesSigned.size)
    }

    /** Two real vaults with the same signers. The second one works after it is saved, and not before. */
    @Test
    fun twoVaultsWithTheSameSigners() {
        val second = vault(anna, ben, carl, needed = 3)
        save("Family" to family)
        open()
        scan(payment(second))
        answer()
        refused(PaymentProblem.CHANGED_VAULT)
        assertTrue(at<SignStep.Scan>().mayBeOtherVault)
        flow.continueWithoutVault()
        flow.continueSigning()
        refused(PaymentProblem.CHANGED_VAULT)
        // The names of the keys are changed too.
        scanAgain(renamed(payment(second)))
        refused(PaymentProblem.CHANGED_VAULT)
        assertFalse(at<SignStep.Scan>().mayBeOtherVault)
        // One input of each vault.
        val both = listOf(family, second).map { maker(it).input(0, 50_000).input(1, 50_000).pay(friend, 99_000).psbt() }
        scanAgain(both[0].withInputs(listOf(both[0].inputs[0], both[1].inputs[1])))
        assertFalse(at<SignStep.Scan>().mayBeOtherVault)
        assertEquals(0, card.hashesSigned.size)
        // Another saved vault with other keys: no advice.
        flow.leave()
        save("Family" to family, "Company" to vault(anna, ben, dora))
        open()
        scan(payment(second))
        answer()
        refused(PaymentProblem.CHANGED_VAULT)
        assertFalse(at<SignStep.Scan>().mayBeOtherVault)
        flow.leave()
        save("Family" to family, "Second" to second)
        open()
        scan(payment(second))
        answer()
        assertEquals("Second", review().vaultName)
        assertEquals(3, sign().signed.payment.threshold)
    }

    /** The same advice for a vault that is scanned for the payment. */
    @Test
    fun aScannedVaultWithTheSameSigners() {
        save("Family" to family)
        for ((vault, isAdvised) in listOf(vault(anna, ben, carl, needed = 3) to true, vault(anna, ben, dora) to false)) {
            open()
            scan(payment(vault))
            answer(isUnlocked = false)
            scanVault(vault)
            flow.compareVault()
            answer()
            assertFalse(at<SignStep.ShowVault>().canContinue)
            assertEquals(isAdvised, at<SignStep.ShowVault>().mayBeOtherVault)
            flow.leave()
        }
    }

    /** Other fingerprints for all keys but the card's. */
    private fun renamed(psbt: Psbt) = psbt.withInputs(psbt.inputs.map { input ->
        PsbtFields(input.all.map { field ->
            val isOther = field.type == InputField.KEY && field.value.take(4) != PublishedKeys.hex(anna.fingerprint).toList()
            if (isOther) PsbtField(field.key, byteArrayOf(1, 2, 3, 4) + field.value.drop(4)) else field
        })
    })

    @Test
    fun falseChangeWithMyKeyAndTwoOthers() {
        save("Family" to family)
        val thief = maker(vault(anna, dora, emil))
        val place = AddressPlace(true, 2)
        val false1 = PaymentMaker.Output(thief.script(place).output, 59_000, thief.claims(place))
        // Or with the true names, for a false address.
        val false2 = PaymentMaker.Output(thief.script(place).output, 59_000, maker(family).claims(place))
        open()
        for (output in listOf(false1, false2)) {
            again(payment { outputs += output })
            if (flow.savedVaults == null) answer()
            refused(PaymentProblem.FALSE_CHANGE)
            assertTrue(at<SignStep.Scan>().isVault)
        }
        // Without the vault it can be signed, but it is never called change.
        flow.leave()
        file.delete()
        open()
        for (output in listOf(false1, false2)) {
            again(payment { outputs += output })
            flow.continueWithoutVault()
            assertEquals(99_000, review().payment.leaving)
            assertTrue(review().payment.outputs[1].isClaimed)
        }
    }

    @Test
    fun theUserIsAskedOnlyWhenTwoVaultsProveEverything() {
        // The same vault, saved under two names by an older version or by hand.
        save("One" to family, "Two" to family)
        open()
        scan(payment())
        answer()
        assertEquals(listOf("One", "Two"), at<SignStep.ChooseVault>().fitting.map { it.name })
        flow.chooseVault(at<SignStep.ChooseVault>().fitting[1])
        assertEquals("Two", review().vaultName)
    }

    @Test
    fun aNewVaultIsSavedOnlyAfterSigning() {
        open()
        scan(payment())
        scanVault(family, "From the app")
        flow.saveVault()
        at<SignStep.ShowVault>()
        flow.continueSigning()
        flow.saveVault()
        assertNull(review().vaultName)
        val done = sign()
        assertNotNull(done.newVault)
        flow.saveVault()
        at<AddressStep.AskSave>()
        flow.back()
        assertTrue("The signed payment is still there", flow.step === done)
        assertFalse(done.review.isVaultTrusted)
        flow.saveVault()
        flow.nameVault()
        at<AddressStep.AskSave>()
        flow.toggleKeysCompared()
        flow.back()
        assertTrue(at<SignStep.Done>().review.isVaultTrusted)
        flow.saveVault()
        flow.nameVault()
        assertEquals("From the app", flow.vaultName.text)
        flow.vaultName.type("Family")
        flow.continueVaultName()
        answer()
        assertNull(at<SignStep.Done>().newVault)
        assertTrue(at<SignStep.Done>().signed === done.signed)
        assertEquals(listOf("Family"), (VaultFile(file, cipher).open() as StoreResult.Opened).vaults.map { it.name })
        again(payment())
        assertEquals("Family", review().vaultName)
    }

    /** The scanned vault does not fit. When it only looks right, there is no way around it. */
    @Test
    fun aWrongScannedVault() {
        open()
        scan(payment())
        scanVault(vault(anna, dora, emil))
        flow.continueSigning()
        assertEquals(PaymentProblem.OTHER_WALLET, at<SignStep.AskVault>().problem)
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        scanVault(vault(anna, ben, carl, needed = 1))
        flow.continueSigning()
        assertFalse(at<SignStep.AskVault>().canGoWithout)
        flow.continueWithoutVault()
        at<SignStep.AskVault>()
    }

    /** The payment can be signed without the tick. Only the words about the change are different. */
    @Test
    fun theTickBeforeSigning() {
        for (isConfirmed in listOf(false, true)) {
            open()
            scan(payment())
            scanVault(family)
            assertFalse(at<SignStep.ShowVault>().wallet.isConfirmed)
            if (isConfirmed) flow.toggleKeysCompared()
            flow.continueSigning()
            assertEquals(isConfirmed, review().isVaultTrusted)
            assertEquals(isConfirmed, sign().review.isVaultTrusted)
        }
        save("Family" to family)
        open()
        scan(payment())
        answer()
        assertTrue(review().isVaultTrusted)
    }

    /** Every way back leads to the same question, still without the way around it. */
    @Test
    fun aRefusedVaultStaysRefused() {
        val payment = payment()
        val wrong = vault(anna, ben, TestSeed(ByteArray(16) { 5 }))
        fun assertStopped() {
            val ask = at<SignStep.AskVault>()
            assertEquals(PaymentProblem.OTHER_WALLET, ask.problem)
            assertFalse(ask.canGoWithout)
            flow.continueWithoutVault()
            at<SignStep.AskVault>()
        }
        open()
        scan(payment)
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        scanVault(wrong)
        flow.continueSigning()
        assertStopped()
        flow.scanVault()
        flow.back()
        assertStopped()
        scanVault(wrong)
        flow.back()
        assertStopped()
        // A vault that has nothing to do with it changes nothing. After that, the first problem is shown again.
        scanVault(vault(anna, dora, emil))
        flow.continueSigning()
        assertFalse(at<SignStep.AskVault>().canGoWithout)
        flow.scanVault()
        flow.back()
        assertStopped()
        // The same payment again, also after the menu, and also when the wallet app wrote it in another way.
        flow.back()
        scan(payment)
        assertStopped()
        again(renamed(payment))
        assertStopped()
        // Another payment is not touched.
        again(payment { change(3, 58_000) })
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        // The right vault ends it.
        again(payment)
        assertStopped()
        scanVault(family)
        flow.continueSigning()
        review()
        again(payment)
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        // And so does leaving the app.
        scanVault(wrong)
        flow.continueSigning()
        assertStopped()
        open()
        scan(payment)
        assertTrue(at<SignStep.AskVault>().canGoWithout)
    }

    /** A scanned vault that only looks like a saved one is a refusal too, and every way back says why. */
    @Test
    fun aVaultThatLooksLikeASavedOneStaysRefused() {
        // The card's key at another place, so the right vault does not look like the saved one.
        val right = vault(anna, dora, path = "m/48'/0'/1'/2'")
        val payment = payment(right)
        val changed = vault(anna, ben, TestSeed(ByteArray(16) { 5 }))
        fun assertStopped() {
            val ask = at<SignStep.AskVault>()
            assertEquals(PaymentProblem.DIFFERENT_VAULT, ask.problem)
            assertFalse(ask.canGoWithout)
            flow.continueWithoutVault()
            at<SignStep.AskVault>()
        }
        fun start() {
            open()
            scan(payment)
            answer()
            assertTrue(at<SignStep.AskVault>().canGoWithout)
            assertNull(at<SignStep.AskVault>().problem)
            scanVault(changed)
            assertTrue(at<SignStep.ShowVault>().wallet.differences.isNotEmpty())
        }
        save("Family" to family)
        start()
        flow.back()
        assertStopped()
        // "Scan another vault", then Back.
        scanVault(changed)
        flow.scanVault()
        at<SignStep.ScanVault>()
        flow.back()
        assertStopped()
        // The first time already with "Scan another vault".
        start()
        flow.scanVault()
        flow.back()
        assertStopped()
        // A QR code that is no vault, then Back.
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(VaultResult.Invalid(VaultProblem.NOT_A_VAULT)))
        flow.back()
        assertStopped()
        // A new scan of the same payment, from the same page and from the menu.
        flow.back()
        scan(payment)
        assertStopped()
        again(payment)
        assertStopped()
        // The search in the saved vaults.
        flow.useSavedVault()
        assertStopped()
        // The right vault ends it.
        scanVault(right)
        flow.continueSigning()
        review()
        // Leaving the app forgets it, like everything else.
        start()
        flow.leave()
        open()
        scan(payment)
        answer()
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        assertEquals(0, card.hashesSigned.size)
    }

    /** The saved vaults are opened after the refusal, and none of them fits. */
    @Test
    fun aRefusedVaultStaysRefusedAfterTheSavedOnes() {
        save("Other" to vault(dora, emil))
        open()
        scan(payment())
        answer(isUnlocked = false)
        scanVault(vault(anna, ben, carl, needed = 1))
        answer(isUnlocked = false)
        flow.compareVault()
        answer()
        flow.continueSigning()
        assertFalse(at<SignStep.AskVault>().canGoWithout)
        flow.useSavedVault()
        assertFalse(at<SignStep.AskVault>().canGoWithout)
        flow.continueWithoutVault()
        at<SignStep.AskVault>()
    }

    /** The vaults were opened only for a scanned vault, so nobody looked for this payment in them. */
    @Test
    fun aVaultThatWasComparedDoesNotReplaceTheSearch() {
        save("Family" to family)
        for (payment in listOf(payment(vault(anna, ben, dora)), all(vault(anna, ben, dora)))) {
            for (scanned in listOf(family, vault(anna, emil, path = "m/48'/0'/1'/2'"))) {
                open()
                scan(payment)
                answer(isUnlocked = false)
                scanVault(scanned)
                answer()
                // Back from the vault, and also after it was tried.
                flow.back()
                at<SignStep.AskVault>()
                assertTrue("Not said that no vault fits", flow.mustCompareFirst)
                scanVault(scanned)
                flow.continueSigning()
                assertNotNull(at<SignStep.AskVault>().problem)
                assertTrue(flow.mustCompareFirst)
                flow.continueWithoutVault()
                if (flow.step is SignStep.AskVault) flow.useSavedVault()
                refused(PaymentProblem.CHANGED_VAULT)
            }
        }
        assertEquals(0, card.hashesSigned.size)
    }

    /** What was found out counts only for this payment, and only while these vaults are open. */
    @Test
    fun theSearchIsForgotten() {
        val other = vault(anna, dora, emil)
        save("Family" to vault(ben, carl))
        open()
        scan(payment(other))
        answer()
        assertFalse("Searched", flow.mustCompareFirst)
        assertTrue(at<SignStep.AskVault>().canGoWithout)
        flow.scanVault()
        flow.back()
        assertFalse("Still the same payment", flow.mustCompareFirst)
        // The vault is saved now, and the app was left.
        flow.leave()
        assertFalse(flow.mustCompareFirst)
        save("Family" to vault(ben, carl), "Company" to other)
        open()
        scan(payment(other))
        answer(isUnlocked = false)
        flow.continueWithoutVault()
        at<SignStep.AskVault>()
        flow.useSavedVault()
        answer()
        assertEquals("Company", review().vaultName)
    }

    /** Several fit, so "no saved vault fits" would be false. */
    @Test
    fun backFromTheChoiceBetweenVaults() {
        save("One" to family, "Two" to family)
        open()
        scan(payment())
        answer()
        at<SignStep.ChooseVault>()
        flow.scanVault()
        flow.back()
        at<SignStep.AskVault>()
        assertTrue(flow.mustCompareFirst)
        flow.continueWithoutVault()
        at<SignStep.ChooseVault>()
        flow.back()
        assertNull(at<SignStep.Scan>().problem)
    }

    /** The payment lies about the card's key. The card proves it before it gets a single hash. */
    @Test
    fun theCardMustProveItsKey() {
        for (version in listOf(V12_5, V16)) {
            val other = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
            open(other)
            // Somebody else's vault, with the name of this card on the first key.
            scan(named(all(vault(ben, carl)), ben, anna))
            flow.continueSigning()
            sendPin()
            tap(other)
            assertEquals(SignStop.OTHER_KEY, at<SignStep.Refused>().reason)
            assertEquals(0, other.hashesSigned.size)
        }
    }

    /** [from] says that it is [to]: only the name, never the key. */
    private fun named(psbt: Psbt, from: TestSeed, to: TestSeed) = psbt.withInputs(psbt.inputs.map { input ->
        PsbtFields(input.all.map { field ->
            val isFrom = field.type == InputField.KEY && field.value.take(4) == PublishedKeys.hex(from.fingerprint).toList()
            if (isFrom) PsbtField(field.key, PublishedKeys.hex(to.fingerprint) + field.value.drop(4)) else field
        })
    })

    /** Two inputs, from [first] and [second], at these places. */
    private fun mixed(first: Vault, second: Vault, at: Int = 0, secondAt: Int = 1): Psbt {
        // The older payments pay to the scripts of one vault, so in a mix they would not fit.
        val isProven = first === second
        val (one, other) = listOf(first, second).map { vault ->
            maker(vault).input(at, 50_000) { hasPreviousPayment = isProven }.input(secondAt, 50_000) { hasPreviousPayment = isProven }
                .pay(friend, 99_000).psbt()
        }
        return one.withInputs(listOf(one.inputs[0], other.inputs[1]))
    }

    /** The same type, the same rule and the same account of the card. Only the other keys are from another vault. */
    @Test
    fun inputsFromTwoVaultsAreRefused() {
        val otherKey = vault(anna, ben, dora)
        val otherPath = listOf(anna.account("m/48'/0'/0'/2'"), ben.account("m/48'/0'/0'/2'"), carl.account("m/48'/0'/7'/2'"))
            .joinToString(",") { "$it/<0;1>/*" }.let { (Vault.parse("wsh(sortedmulti(2,$it))") as VaultResult.Valid).vault }
        val right = mixed(family, family)
        fun without(at: Int) = right.withInputs(right.inputs.mapIndexed { number, input ->
            // The name of one key is missing in one input.
            if (number != at) input else PsbtFields(input.all.filterNot {
                it.type == InputField.KEY && it.value.take(4) == PublishedKeys.hex(carl.fingerprint).toList()
            })
        })
        open()
        scan(right)
        review()
        for ((what, psbt) in mapOf(
            "another key" to mixed(family, otherKey), "the other order" to mixed(otherKey, family),
            "another path" to mixed(family, otherPath), "a name is missing" to without(0), "or here" to without(1),
            // The names are the same, but one place has only one script.
            "the same place" to named(mixed(family, otherKey, at = 3, secondAt = 3), dora, carl),
        )) {
            again(psbt)
            assertEquals(what, PaymentProblem.OTHER_WALLET, at<SignStep.Scan>().problem)
        }
        // The very same address twice is normal.
        again(mixed(family, family, at = 3, secondAt = 3))
        review()
    }

    /** With other names everything looks the same. This cannot be found without the vault, so the user is told. */
    @Test
    fun namesAreNoProof() {
        open()
        scan(mixed(family, family))
        assertTrue(review().payment.mayBeMixed)
        val done = sign()
        assertTrue(done.signed.payment.mayBeMixed)
        assertEquals(listOf(anna.fingerprint), done.signed.payment.signers.filter { it.hasSigned }.map { it.fingerprint })
        again(all())
        assertFalse("One input is only from one vault", review().payment.mayBeMixed)
        // With the vault it is proven.
        save("Family" to family)
        open()
        scan(mixed(family, family))
        answer()
        assertFalse(review().payment.mayBeMixed)
    }

    /** Only what is the same in every input is shown as a signer. */
    @Test
    fun signersAreTheSameInEveryInput() {
        val two = mixed(family, family)
        open()
        scan(two)
        assertEquals(
            setOf(anna, ben, carl).map { it.fingerprint }.toSet(), review().payment.signers.map { it.fingerprint }.toSet(),
        )
        // Inputs that the check would never let through.
        val (one, other) = listOf(family, vault(anna, ben, dora)).map { vault ->
            val psbt = maker(vault).input(0, 50_000).pay(friend, 49_000).psbt()
            (PaymentCheck.check(psbt, SigningWallet.NO_VAULT, anna.fingerprint) as PaymentResult.Valid).payment
        }
        val psbt = two.withInputs(listOf(one.psbt.inputs[0], other.psbt.inputs[0]))
        val both = Payment(psbt, SigningWallet.NO_VAULT, one.inputs + other.inputs, one.outputs)
        assertEquals(setOf(anna.fingerprint, ben.fingerprint), both.signers.map { it.fingerprint }.toSet())
    }

    /** The payment or the vault says that two keys are from this card, and one of them is not. */
    @Test
    fun everyKeyOfTheCardIsProven() {
        val keys = listOf(anna.account("m/48'/0'/0'/2'"), ben.account("m/48'/0'/1'/2'"), carl.account("m/48'/0'/0'/2'"))
        fun vault(keys: List<String>) =
            (Vault.parse("wsh(sortedmulti(2,${keys.joinToString(",") { "$it/<0;1>/*" }}))") as VaultResult.Valid).vault
        val real = vault(listOf(keys[0], anna.account("m/48'/0'/1'/2'"), keys[2]))
        val swapped = vault(listOf(keys[0], keys[1].replace(ben.fingerprint, anna.fingerprint), keys[2]))
        for (isSaved in listOf(false, true)) for (version in listOf(V12_5, V16)) for ((vault, isRight) in listOf(real to true, swapped to false)) {
            file.delete()
            if (isSaved) save("Mine" to vault)
            val card = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
            open(card)
            scan(mixed(vault, vault))
            if (isSaved) answer()
            assertEquals(isSaved, review().vaultName != null)
            flow.continueSigning()
            sendPin()
            tap(card)
            if (isRight) {
                assertEquals(1, at<SignStep.Done>().signed.payment.signatures)
                assertEquals("Each key once in a tap", card.pathsRead.distinct(), card.pathsRead)
            } else {
                assertEquals(SignStop.OTHER_KEY, at<SignStep.Refused>().reason)
                assertEquals("Before the first signature", 0, card.hashesSigned.size)
            }
        }
    }

    @Test
    fun scriptsThatDoNotFitAreRefused() {
        fun changed(psbt: Psbt, change: (PsbtField) -> PsbtField?) =
            psbt.withInputs(psbt.inputs.map { PsbtFields(it.all.mapNotNull(change)) })
        val good = all()
        val otherScript = Multisig.script(1, maker(family).script(AddressPlace(false, 0)).keys)
        open()
        scan(changed(good) { if (it.type == InputField.WITNESS_SCRIPT) PsbtField(it.key, otherScript) else it })
        refused(PaymentProblem.NOT_VALID)
        scanAgain(changed(good) { it.takeIf { it.type != InputField.WITNESS_SCRIPT } })
        refused(PaymentProblem.NOT_VALID)
        // The card is not in this vault.
        scanAgain(all(vault(ben, carl)))
        refused(PaymentProblem.OTHER_CARD)
        // An unusual place.
        scanAgain(changed(good) {
            if (it.type == InputField.KEY) PsbtField(it.key, PaymentMaker.origin(anna.fingerprint, listOf(PathStep(1, false)))) else it
        })
        refused(PaymentProblem.OTHER_PATH)
        // Two inputs from different vaults.
        val two = maker(family).input(0, 50_000).input(1, 50_000).pay(friend, 99_000).psbt()
        val other = maker(vault(anna, dora)).input(0, 50_000).input(1, 50_000).pay(friend, 99_000).psbt()
        scanAgain(two.withInputs(listOf(two.inputs[0], other.inputs[1])))
        refused(PaymentProblem.OTHER_WALLET)
        // Legacy needs the whole older payment, also here.
        for (type in listOf<(String) -> String>({ "sh($it)" }, { "sh(wsh($it))" })) {
            scanAgain(all(vault(anna, ben, form = type)))
            assertEquals(1, sign().signed.payment.signatures)
            flow.stopSigning()
            flow.open(CardAction.SIGN)
        }
    }

    /** Without the vault, only the payment says where the card's keys are. */
    @Test
    fun onlyBitcoinPathsWithoutTheVault() {
        val keys = "${anna.account("m/48'/0'/0'/2'")}/<0;1>/*,${ben.account("m/48'/0'/0'/2'")}/<0;1>/*"
        val good = all((Vault.parse("wsh(sortedmulti(2,$keys))") as VaultResult.Valid).vault)
        fun at(vararg account: PathStep, owner: TestSeed = anna) = good.withInputs(good.inputs.map { input ->
            PsbtFields(input.all.map { field ->
                val isOwner = field.type == InputField.KEY && field.value.take(4) == PublishedKeys.hex(owner.fingerprint).toList()
                val path = account.toList() + PathStep(0, false) + PathStep(0, false)
                if (isOwner) PsbtField(field.key, PaymentMaker.origin(owner.fingerprint, path)) else field
            })
        })
        fun hard(vararg numbers: Int) = numbers.map { PathStep(it, true) }.toTypedArray()
        open()
        scan(at(*hard(48, 0, 0, 2)))
        review()
        for ((account, problem) in listOf(
            hard(48, 2, 0, 2) to PaymentProblem.OTHER_PATH, hard(44, 60, 0) to PaymentProblem.OTHER_PATH,
            hard(84, 145, 0) to PaymentProblem.OTHER_PATH, arrayOf(PathStep(48, true), PathStep(0, false)) to PaymentProblem.OTHER_PATH,
            hard(48, 1, 0, 2) to PaymentProblem.TESTNET,
            hard(86, 0, 0) to PaymentProblem.TAPROOT, hard(48, 0, 0, 3) to PaymentProblem.TAPROOT,
        )) {
            again(at(*account))
            assertEquals(account.joinToString("/"), problem, at<SignStep.Scan>().problem)
        }
        // Paths of the others say nothing about this card, and a path of no standard has no coin.
        again(at(*hard(48, 2, 0, 2), owner = ben))
        review()
        again(at(*hard(45, 7)))
        review()
        assertEquals(0, card.hashesSigned.size)
    }

    private fun scanAgain(psbt: Psbt) {
        flow.scanPayment()
        scan(psbt)
    }

    @Test
    fun onlyRealMultisigScriptsAreRead() {
        val keys = maker(family).script(AddressPlace(false, 0)).keys
        for (needed in 1..3) {
            val script = Multisig.script(needed, keys)
            val read = checkNotNull(Multisig.read(script))
            assertEquals(needed, read.threshold)
            assertEquals(keys.map { it.toList() }, read.keys.map { it.toList() })
            for (at in listOf(0, 1, script.size - 2, script.size - 1)) {
                assertNull("$at", Multisig.read(script.copyOf().also { it[at] = 0 }))
            }
            assertNull(Multisig.read(script.dropLast(1).toByteArray()))
            assertNull(Multisig.read(script + 0))
        }
        assertNull(Multisig.read(Multisig.script(4, keys)))
        assertNull(Multisig.read(Multisig.script(2, listOf(keys[0], keys[0]))))
        assertNull(Multisig.read(ByteArray(0)))
        assertNull(Multisig.read(OutputScript.ofKeyHash(ByteArray(20))))
        assertEquals(10, KeyPath.MAX_STEPS)
    }

    private fun path(steps: Int) = "m" + "/0'".repeat(steps - 1) + "/2'"

    private fun deep(ownSteps: Int, otherSteps: Int) =
        "wsh(sortedmulti(2,${anna.account(path(ownSteps))}/<0;1>/*,${ben.account(path(otherSteps))}/<0;1>/*))"

    @Test
    fun aNewVaultMustHaveRoomForAddresses() {
        for ((own, other) in listOf(8 to 8, 9 to 4, 4 to 9, 10 to 10)) {
            val result = Vault.parse(deep(own, other))
            if (own == 8) assertEquals(8, (result as VaultResult.Valid).vault.keys[0].path.steps.size)
            else assertEquals("$own $other", VaultResult.Invalid(VaultProblem.LONG_PATH), result)
        }
        // At the limit everything works.
        val vault = (Vault.parse(deep(8, 8)) as VaultResult.Valid).vault
        save("Deep" to vault)
        open()
        scan(payment(vault))
        answer()
        assertEquals("Deep", review().vaultName)
        assertEquals(1, sign().signed.payment.signatures)
    }

    /** A file of an older version still opens. It can be renamed and deleted, but it is never used for a payment. */
    @Test
    fun anOldSavedVaultWithALongPathIsNeverUsed() {
        for ((own, other) in listOf(9 to 4, 10 to 10, 4 to 9)) {
            val old = checkNotNull(Vault.ofDescriptor(deep(own, other)))
            save("Old" to old, "Family" to family)
            open()
            scan(payment(old))
            answer()
            refused(PaymentProblem.LONG_PATH)
            assertEquals(listOf("Old", "Family"), flow.savedVaults?.map { it.name })
            // The other vault in the same file works.
            scanAgain(payment())
            assertEquals("Family", review().vaultName)
        }
    }
}
