// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.AnimatedVault
import com.selfcustody21.miftah21.bitcoin.BlueWalletCodes
import com.selfcustody21.miftah21.bitcoin.NunchukCodes
import com.selfcustody21.miftah21.bitcoin.VaultScan
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultKeys
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.saved.FakeCipher
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultFile
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.ui.Doubt
import com.selfcustody21.miftah21.ui.confirmedTexts
import com.selfcustody21.miftah21.ui.doubt
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Saving vaults and using them again, with a fake card and a key in memory. */
class SavedVaultsTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val cipher = FakeCipher()
    private val file by lazy { File(folder.root, "vaults") }
    private var asked = 0
    private var now = 0L
    private val flow by lazy { newFlow() }
    private fun newFlow() = CardFlow(
        testReader(),
        clock = { now }, inBackground = { it() }, store = VaultFile(file, cipher), askUnlock = { asked++ },
    )

    private val vaults = javaClass.getResource("/address/vaults.txt")!!.readText().trim().lines()
        .filter { !it.startsWith("#") }.map { it.split("|") }
    private val text = vaults[0][0]
    private val card = FakeCard(V12_5, seed = PublishedKeys.ABANDON_SEED)
    private val swapped by lazy {
        val keys = vault(text).keys.map { it.xpub }
        text.substringBefore("#").replace(keys[1], vault(vaults[4][0]).keys.first { it.xpub !in keys }.xpub)
    }

    private fun vault(text: String) = (Vault.parse(text) as VaultResult.Valid).vault
    private fun saved(): List<SavedVault> = (VaultFile(file, cipher).open() as StoreResult.Opened).vaults
    private fun save(vararg all: Pair<String, String>) {
        VaultFile(file, cipher).write(all.map { SavedVault(it.first, vault(it.second)) })
    }

    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private val wallet get() = at<AddressStep.Start>().wallet as AddressWallet.Shared

    private fun answer(isUnlocked: Boolean = true) {
        assertEquals(Work.SAVED_VAULTS, flow.work)
        assertTrue(flow.isAskingUnlock)
        flow.onUnlocked(isUnlocked)
    }

    private fun open(card: FakeCard = this.card) {
        flow.leave()
        flow.onCard(card.newTap())
        flow.openPin()
        sendPin(card)
        flow.open(CardAction.VERIFY_ADDRESS)
        flow.chooseWallet()
    }

    private fun sendPin(card: FakeCard = this.card) {
        "1234".forEach(flow.pin::add)
        flow.submitPin()
        flow.onCard(card.newTap())
    }

    private fun scanVault(text: String) {
        flow.scanVault()
        flow.onScanned(QrFound.OfVault(Vault.parse(text)))
    }

    private fun check(address: String, card: FakeCard = this.card) {
        flow.scanAddress()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(address)))
        sendPin(card)
    }

    private fun name(text: String) {
        flow.vaultName.type(text)
        flow.continueVaultName()
    }

    private fun saveChecked(name: String) {
        flow.saveVault()
        if (!at<AddressStep.AskSave>().wallet.isConfirmed) flow.toggleKeysCompared()
        flow.nameVault()
        name(name)
    }

    /** Green does not depend on saving, but saving needs the tick. A saved vault does not ask for it. */
    @Test
    fun onlyConfirmedKeysAreSaved() {
        open()
        scanVault(text)
        check(vaults[0][1])
        flow.saveVault()
        flow.nameVault()
        at<AddressStep.AskSave>()
        flow.toggleKeysCompared()
        // Not saved, and green: the tick was given.
        flow.back()
        assertNull(at<AddressStep.Done>().doubt)
        assertFalse(file.exists())
        saveChecked("Family")
        answer()
        assertNull(at<AddressStep.Done>().doubt)
        open()
        flow.useSavedVault()
        answer()
        flow.toggleKeysCompared()
        assertFalse(wallet.isConfirmed)
        check(vaults[0][1])
        assertEquals(R.string.address_in_vault, at<AddressStep.Done>().confirmedTexts()?.confirmed)
    }

    /** Saved by an older version, with a key at a path that no card can sign for. It opens, but it is never green. */
    @Test
    fun aSavedVaultWithALongPathIsNeverGreen() {
        for (steps in listOf(9, 10)) {
            val own = TestSeed(PublishedKeys.ABANDON_SEED).account("m/48'/0'/0'/2'")
            val other = TestSeed(ByteArray(16) { 7 }).account("m" + "/1'".repeat(steps))
            val old = checkNotNull(Vault.ofDescriptor("wsh(sortedmulti(2,$own/<0;1>/*,$other/<0;1>/*))"))
            VaultFile(file, cipher).write(listOf(SavedVault("Old", old)))
            open()
            flow.useSavedVault()
            answer()
            assertEquals("Old", wallet.name)
            check(checkNotNull(VaultKeys(old).addressAt(AddressPlace(false, 0))).text)
            val done = at<AddressStep.Done>()
            assertEquals(Doubt.LONG_PATH, done.doubt)
            assertNull(done.confirmedTexts())
        }
    }

    /** The card has another path in the saved vault. A note, and nothing is blocked. */
    @Test
    fun theSameCardInAnotherVaultGetsANote() {
        val own = TestSeed(PublishedKeys.ABANDON_SEED).account("m/48'/0'/7'/2'")
        val other = TestSeed(ByteArray(16) { 7 }).account("m/48'/0'/0'/2'")
        val second = "wsh(sortedmulti(2,$own/<0;1>/*,$other/<0;1>/*))"
        save("Family" to text, "Strangers" to vaults[4][0].replace("73c5da0a", "73c5da0b").substringBefore("#"))
        open()
        scanVault(second)
        answer()
        assertEquals(listOf("Family"), wallet.second)
        assertTrue(wallet.isCompared && wallet.differences.isEmpty() && !wallet.isConfirmed)
        val address = checkNotNull(VaultKeys(vault(second)).addressAt(AddressPlace(false, 0))).text
        check(address)
        assertEquals(Doubt.NOT_CONFIRMED, at<AddressStep.Done>().doubt)
        flow.toggleKeysCompared()
        assertEquals(listOf("Family"), (at<AddressStep.Done>().wallet as AddressWallet.Shared).second)
        assertNull(at<AddressStep.Done>().doubt)
        saveChecked("Second")
        answer()
        assertEquals(3, saved().size)
        // Exactly a saved vault: no note.
        open()
        scanVault(text)
        answer()
        assertEquals(emptyList<String>(), wallet.second)
    }

    /** The tick does not help against a difference, or when nothing was compared. */
    @Test
    fun theTickDoesNotMakeADifferentVaultGreen() {
        save("Family" to text)
        val other = text.substringBefore("#").replace("(2,", "(1,")
        val address = checkNotNull(VaultKeys(vault(other)).addressAt(AddressPlace(false, 0))).text
        for ((isUnlocked, doubt) in listOf(true to Doubt.DIFFERENT_VAULT, false to Doubt.NOT_COMPARED)) {
            open()
            scanVault(other)
            answer(isUnlocked)
            flow.toggleKeysCompared()
            assertTrue(wallet.isConfirmed)
            check(address)
            assertEquals(doubt, at<AddressStep.Done>().doubt)
            assertNull(at<AddressStep.Done>().confirmedTexts())
            flow.toggleKeysCompared()
            assertEquals(doubt, at<AddressStep.Done>().doubt)
        }
    }

    /** The name from the QR code is only a start. Any language is saved and read back. */
    @Test
    fun aNameInAnotherLanguage() {
        open()
        scanVault("addwallet Family&$text")
        check(vaults[0][1])
        flow.saveVault()
        flow.toggleKeysCompared()
        flow.nameVault()
        assertEquals("Family", flow.vaultName.text)
        for (bad in listOf("", "  ", "\u062e".repeat(31), "legal winner thank year wave sausage")) {
            name(bad)
            at<AddressStep.NameVault>()
        }
        val arabic = "\u062e\u0632\u0646\u0629 \u0627\u0644\u0639\u0627\u0626\u0644\u0629 2"
        name(" $arabic ")
        answer()
        assertEquals(listOf(arabic), saved().map { it.name })
        open()
        flow.useSavedVault()
        answer()
        assertEquals(arabic, (at<AddressStep.Start>().wallet as AddressWallet.Shared).name)
    }

    /** Saved from one app and scanned from another, with another name: still the same saved vault. */
    @Test
    fun theSavedVaultFromAnotherApp() {
        open()
        scanVault(text)
        check(vaults[0][1])
        saveChecked("Family")
        answer()
        val nunchuk = listOf(NunchukCodes.output(vault(text)), NunchukCodes.legacy(vault(text))).map(NunchukCodes::parts)
        for (code in nunchuk + listOf(BlueWalletCodes.setup(vault(text)))) {
            flow.leave()
            open()
            flow.scanVault()
            val scan = AnimatedVault()
            val found = code.firstNotNullOf { scan.add(it) as? VaultScan.Finished }
            flow.onScanned(QrFound.OfVault(found.result))
            flow.compareVault()
            answer()
            val wallet = at<AddressStep.Start>().wallet as AddressWallet.Shared
            assertEquals("Family", wallet.name)
            assertTrue(wallet.isCompared && wallet.differences.isEmpty())
            check(vaults[0][1])
            assertFalse(at<AddressStep.Done>().canSave)
        }
    }

    @Test
    fun saveAndUseAgain() {
        open()
        scanVault(text)
        // Not before the card proved its key.
        flow.saveVault()
        at<AddressStep.Start>()
        check(vaults[0][1])
        assertFalse(flow.hasSavedVaults)
        saveChecked("Family")
        assertFalse("nothing before the unlock", file.exists())
        answer()
        assertEquals("Family", (at<AddressStep.Done>().wallet as AddressWallet.Shared).name)
        assertFalse(at<AddressStep.Done>().canSave)
        assertEquals(listOf("Family" to vault(text).descriptor), saved().map { it.name to it.vault.descriptor })
        assertEquals("", flow.vaultName.text)

        // Like after an app update: everything is new, only the file and the key are the same.
        val before = asked
        open()
        assertNull(flow.savedVaults)
        flow.useSavedVault()
        answer()
        assertEquals(before + 1, asked)
        assertTrue(wallet.isAutomatic)
        assertEquals("Family", wallet.name)
        card.sent.clear()
        check(vaults[0][2])
        assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
        assertTrue("the card proves its key each time", "KEY" in card.sent)
        flow.leave()
        assertNull(flow.savedVaults)
    }

    @Test
    fun notOfferedWithoutProofOrScreenLock() {
        open()
        scanVault(text)
        check(vaults[0][6])
        assertEquals(AddressOutcome.NOT_FOUND, at<AddressStep.Done>().outcome)
        assertFalse(at<AddressStep.Done>().canSave)
        flow.saveVault()
        at<AddressStep.Done>()
        cipher.hasScreenLock = false
        open()
        scanVault(text)
        check(vaults[0][1])
        assertFalse(flow.canSaveVaults)
        flow.saveVault()
        flow.toggleKeysCompared()
        flow.nameVault()
        at<AddressStep.AskSave>()
        assertEquals(0, asked)
        assertFalse(file.exists())
    }

    @Test
    fun aSavedVaultDoesNotReplaceTheProofOfTheCard() {
        // Somebody saved a vault with the fingerprint of this card, but with another key.
        val own = vault(text).keys.first { it.fingerprint == "73c5da0a" }.xpub
        val attacker = vault(vaults[4][0]).keys.first { key -> vault(text).keys.none { it.xpub == key.xpub } }.xpub
        save("Family" to text.substringBefore("#").replace(own, attacker))
        open()
        flow.useSavedVault()
        answer()
        assertEquals("Family", wallet.name)
        check(vaults[0][1])
        at<AddressStep.NotInVault>()
    }

    @Test
    fun choosesOnlyWhenExactlyOneFits() {
        save("One" to text, "Other" to vaults[12][0])
        open()
        flow.useSavedVault()
        answer()
        at<AddressStep.ChooseVault>()
        flow.chooseVault(flow.savedVaults!![1])
        assertEquals("Other", wallet.name)
        assertFalse(wallet.isAutomatic)
        // Another card: no vault has its fingerprint.
        val stranger = FakeCard(V12_5, seed = "another seed".toByteArray())
        save("One" to text)
        open(stranger)
        flow.useSavedVault()
        answer()
        at<AddressStep.ChooseVault>()
        flow.chooseVault(flow.savedVaults!![0])
        check(vaults[0][1], stranger)
        at<AddressStep.NotInVault>()
    }

    @Test
    fun aScannedVaultIsComparedWithSavedOnes() {
        save("Family" to text)
        open()
        scanVault(vaults[1][0])
        answer()
        assertEquals("Family", wallet.name)
        assertEquals(0, wallet.differences.size)

        open()
        scanVault(swapped)
        answer()
        assertNull(wallet.name)
        assertEquals(1, wallet.differences.single().swapped.size)

        open()
        scanVault("addwallet Family&${vaults[12][0].substringBefore("#")}")
        answer()
        assertTrue(wallet.differences.single().isSameName)

        // The user says no: the vault can be used, but it says that nothing was compared.
        open()
        scanVault(swapped)
        answer(isUnlocked = false)
        assertFalse(wallet.isCompared)
        assertEquals(0, wallet.differences.size)
        flow.compareVault()
        answer()
        assertTrue(wallet.isCompared)
        assertEquals(1, wallet.differences.size)
    }

    @Test
    fun nothingIsEverReplaced() {
        save("Family" to text)
        val attack = text.substringBefore("#").replace("(2,", "(1,")
        open()
        scanVault(attack)
        answer()
        check(checkNotNull(VaultKeys(vault(attack)).addressAt(AddressPlace(false, 0))).text)
        saveChecked("family")
        answer()
        assertTrue(at<AddressStep.SaveConflict>().isNameTaken)
        flow.continueVaultName()
        assertNull("no way around it", flow.work)
        flow.back()
        name("Second")
        answer()
        assertFalse(at<AddressStep.SaveConflict>().isNameTaken)
        assertEquals(1, saved().size)
        flow.continueVaultName()
        answer()
        at<AddressStep.Done>()
        assertEquals(listOf("Family", "Second"), saved().map { it.name })
        assertTrue(saved()[0].vault.isSame(vault(text)))
    }

    @Test
    fun renameAndDelete() {
        save("One" to text, "Two" to vaults[12][0])
        flow.openSettings()
        flow.openSavedVaults()
        answer(isUnlocked = false)
        at<Step.Settings>()
        assertNull(flow.savedVaults)
        flow.openSavedVaults()
        answer()
        at<SavedStep.All>()
        flow.openSavedVault(flow.savedVaults!![0])
        flow.renameVault()
        name("two")
        answer()
        assertTrue(at<SavedStep.Rename>().isTaken)
        name("   ")
        at<SavedStep.Rename>()
        name("ONE")
        answer()
        assertEquals("ONE", at<SavedStep.One>().saved.name)
        assertEquals(listOf("ONE", "Two"), saved().map { it.name })
        flow.deleteVault()
        assertEquals(2, saved().size)
        flow.confirmDeleteVault()
        answer(isUnlocked = false)
        assertEquals(2, saved().size)
        flow.confirmDeleteVault()
        answer()
        assertEquals(listOf("Two"), flow.savedVaults!!.map { it.name })
        flow.openSavedVault(flow.savedVaults!![0])
        flow.deleteVault()
        flow.confirmDeleteVault()
        answer()
        assertFalse(file.exists())
        // Nothing is saved, so there is nothing to unlock.
        val before = asked
        flow.back()
        flow.openSavedVaults()
        at<SavedStep.All>()
        assertEquals(before, asked)
    }

    /** Two names from an older version that look the same. Only the chosen one is renamed or deleted. */
    @Test
    fun theChosenVaultOfTwoThatLookTheSame() {
        fun choose(at: Int) {
            flow.leave()
            flow.openSettings()
            flow.openSavedVaults()
            answer()
            flow.openSavedVault(flow.savedVaults!![at])
        }
        val old = "Family\u3164"
        save("Family" to text, old to vaults[12][0])
        choose(1)
        flow.renameVault()
        name("family")
        answer()
        assertTrue(at<SavedStep.Rename>().isTaken)
        name("Second")
        answer()
        assertEquals(listOf("Family", "Second"), saved().map { it.name })
        save("Family" to text, old to vaults[12][0])
        choose(0)
        flow.deleteVault()
        flow.confirmDeleteVault()
        answer()
        assertEquals(listOf(old), saved().map { it.name })
    }

    @Test
    fun problemsAreShownAndNothingIsUsed() {
        fun openList(): StoreProblem {
            flow.leave()
            flow.openSettings()
            flow.openSavedVaults()
            if (flow.work != null) answer()
            assertNull(flow.savedVaults)
            return at<VaultsFailed>().problem
        }
        save("Family" to text)
        val good = file.readBytes()
        file.writeBytes(good.copyOf().also { it[40] = (it[40] + 1).toByte() })
        assertEquals(StoreProblem.CHANGED, openList())
        open()
        flow.useSavedVault()
        answer()
        assertEquals(StoreProblem.CHANGED, at<VaultsFailed>().problem)
        flow.back()
        assertTrue(at<AddressStep.Start>().wallet is AddressWallet.Single)
        file.writeBytes(good)
        cipher.isUnlocked = false
        assertEquals(StoreProblem.NOT_UNLOCKED, openList())
        cipher.isUnlocked = true
        cipher.hasScreenLock = false
        cipher.key = null
        assertEquals(StoreProblem.NO_SCREEN_LOCK, openList())
        cipher.hasScreenLock = true
        assertEquals(StoreProblem.KEY_LOST, openList())
        flow.deleteVault()
        assertTrue(file.exists())
        flow.confirmDeleteVault()
        assertFalse(file.exists())
        at<SavedStep.All>()
    }

    /** The two minutes go on while the phone sleeps. A clock that stops then would give a late answer more time. */
    @Test
    fun theAppGivesAClockThatCountsSleep() {
        val activity = File("src/main/java/com/selfcustody21/miftah21/MainActivity.kt").readText()
        assertTrue("clock = SystemClock::elapsedRealtime," in activity)
    }

    @Test
    fun leavingWhileAndroidAsks() {
        save("Family" to text)
        flow.openSettings()
        flow.openSavedVaults()
        "12".forEach(flow.pin::add)
        flow.onHidden()
        assertEquals(0, flow.pin.length)
        answer()
        at<SavedStep.All>()
        flow.onHidden()
        at<Step.FirstTap>()
        // An answer that comes much later.
        flow.openSettings()
        flow.openSavedVaults()
        now += CardFlow.MAX_UNLOCK_MS + 1
        flow.onUnlocked(true)
        at<Step.FirstTap>()
        assertNull(flow.savedVaults)
        // An answer to nothing.
        flow.onUnlocked(true)
        at<Step.FirstTap>()
    }
}
