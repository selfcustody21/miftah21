// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.AddressKind
import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.PublishedKeys
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SingleKeys
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultKeys
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.TestSeed
import com.selfcustody21.miftah21.card.testReader
import com.selfcustody21.miftah21.saved.FakeCipher
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultFile
import com.selfcustody21.miftah21.ui.confirmedTexts
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Verify address, starting with the address. Miftah21 chooses where to look. */
class AddressFirstTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val cipher = FakeCipher()
    private val file by lazy { File(folder.root, "vaults") }
    private var asked = 0

    /** When not null, the phone's work waits here. */
    private var waiting: MutableList<() -> Unit>? = null
    private val flow by lazy {
        CardFlow(
            testReader(), inBackground = { work -> waiting?.add(work) ?: work() },
            store = VaultFile(file, cipher), askUnlock = { asked++ },
        )
    }

    private val anna = TestSeed(PublishedKeys.ABANDON_SEED)
    private val ben = TestSeed(ByteArray(16) { it.toByte() })
    private val carl = TestSeed(ByteArray(16) { 9 })
    private val dora = TestSeed(ByteArray(16) { 8 })
    private val card = FakeCard(V12_5, seed = PublishedKeys.ABANDON_SEED)

    private fun vault(vararg seeds: TestSeed, needed: Int = 2, form: (String) -> String = { "wsh($it)" }) =
        seeds.joinToString(",") { "${it.account("m/48'/0'/0'/2'")}/<0;1>/*" }
            .let { (Vault.parse(form("sortedmulti($needed,$it)")) as VaultResult.Valid).vault }

    private val family = vault(anna, ben, carl)
    private val nested: (String) -> String = { "sh(wsh($it))" }

    private fun addressIn(vault: Vault, place: AddressPlace = AddressPlace(false, 3)) = VaultKeys(vault).addressAt(place)!!.text

    private fun single(type: WalletType, place: AddressPlace = AddressPlace(false, 3), account: Int = 0): String {
        val key = WalletKey.of(
            anna.fingerprint, type.path(account), anna.account("${type.path(account)}").substringAfter("]"),
        )!!
        return SingleKeys(type, key.node!!).addressAt(place)!!.text
    }

    private inline fun <reified T : Step> at(): T {
        assertTrue("${flow.step}", flow.step is T)
        assertNull(flow.work)
        return flow.step as T
    }

    private fun open(card: FakeCard = this.card) {
        flow.leave()
        flow.onCard(card.newTap())
        flow.openPin()
        prove(card)
        flow.open(CardAction.VERIFY_ADDRESS)
        assertEquals(AddressWallet.Automatic, at<AddressStep.Start>().wallet)
    }

    /** The PIN and one tap. */
    private fun prove(card: FakeCard = this.card) {
        "1234".forEach(flow.pin::add)
        flow.submitPin()
        flow.onCard(card.newTap())
    }

    private fun scan(address: String) {
        flow.scanAddress()
        flow.onScanned(QrFound.Address(BitcoinAddress.parse(address)))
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

    private fun found(): AddressStep.Done = at<AddressStep.Done>().also {
        assertEquals(AddressOutcome.FOUND, it.outcome)
        assertNotNull(it.confirmedTexts())
    }

    private val names get() = at<AddressStep.Nowhere>().places.map { place ->
        when (val wallet = place.wallet) {
            is AddressWallet.Shared -> wallet.name ?: "scanned"
            is AddressWallet.Single -> "single ${wallet.account}"
            AddressWallet.Automatic -> "?"
        }
    }

    @Test
    fun aSingleAddressNeverAsksForVaults() {
        save("Family" to family)
        for (type in listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_LEGACY, WalletType.SINGLE_NESTED_SEGWIT)) {
            for (place in listOf(AddressPlace(false, 3), AddressPlace(true, 99))) {
                open()
                scan(single(type, place))
                assertEquals(null, at<Step.EnterPin>().problem)
                prove()
                assertEquals(place, found().place)
            }
        }
        assertEquals(0, asked)
        // Not found: these two types can only be from a single wallet.
        for (type in listOf(WalletType.SINGLE_NATIVE_SEGWIT, WalletType.SINGLE_LEGACY)) {
            open()
            scan(single(type, account = 4))
            prove()
            assertEquals(AddressOutcome.NOT_FOUND, at<AddressStep.Done>().outcome)
        }
        assertEquals(0, asked)
    }

    @Test
    fun aVaultAddressIsFoundBeforeTheCardIsNeeded() {
        save("Two" to vault(anna, dora), "Other type" to vault(anna, ben, form = nested), "Family" to family)
        for (version in listOf(V12_5, V16)) for (place in listOf(AddressPlace(false, 0), AddressPlace(true, 99))) {
            val card = FakeCard(version, seed = PublishedKeys.ABANDON_SEED)
            open(card)
            val sent = card.sent.size
            scan(addressIn(family, place))
            answer()
            assertEquals("Family", at<AddressStep.InVault>().wallet.name)
            assertNull("Not green before the card proved its key", flow.step.confirmedTexts())
            assertEquals(sent, card.sent.size)
            flow.proveVault()
            prove(card)
            assertEquals(place, found().place)
            assertEquals("Family", (found().wallet as AddressWallet.Shared).name)
            assertFalse(found().canSave)
            // The lock is asked once.
            val before = asked
            flow.checkAnotherAddress()
            assertNull(at<AddressStep.Start>().address)
            scan(addressIn(vault(anna, dora)))
            assertEquals("Two", at<AddressStep.InVault>().wallet.name)
            assertEquals(before, asked)
        }
    }

    @Test
    fun theCardIsNotInTheVault() {
        // Its fingerprint is not there: a tap could not prove anything.
        save("Not mine" to vault(ben, dora))
        open()
        scan(addressIn(vault(ben, dora)))
        answer()
        at<AddressStep.NotInVault>().let {
            assertTrue(it.isFound)
            assertEquals("Not mine", it.wallet.name)
            assertNull(it.confirmedTexts())
        }
        flow.back()
        assertNotNull(at<AddressStep.Start>().address)
        // The vault has the fingerprint of this card, but with the key of somebody else.
        val changedKey = family.descriptor.substringBefore("#")
            .replace(anna.account("m/48'/0'/0'/2'").substringAfter("]"), dora.account("m/48'/0'/0'/2'").substringAfter("]"))
        val attack = (Vault.parse(changedKey) as VaultResult.Valid).vault
        flow.leave()
        save("Family" to attack)
        open()
        scan(addressIn(attack))
        answer()
        flow.proveVault()
        prove()
        assertTrue(at<AddressStep.NotInVault>().isFound)
        assertNull(flow.step.confirmedTexts())
        flow.back()
        at<AddressStep.InVault>()
    }

    @Test
    fun startingWithThree() {
        val shared = vault(anna, ben, form = nested)
        // First the single wallet, then the vaults.
        save("Family" to family, "Nested" to shared)
        open()
        scan(addressIn(shared))
        at<Step.EnterPin>()
        prove()
        answer()
        assertEquals("Nested", at<AddressStep.InVault>().wallet.name)
        flow.proveVault()
        prove()
        assertEquals("Nested", (found().wallet as AddressWallet.Shared).name)
        // Nowhere: it says everything that was checked. A vault of another type cannot have it.
        val account4 = single(WalletType.SINGLE_NESTED_SEGWIT, account = 4)
        flow.checkAnotherAddress()
        scan(account4)
        prove()
        assertEquals(listOf("single 0", "Nested"), names)
        assertEquals(100, at<AddressStep.Nowhere>().searched)
        flow.searchFurther()
        assertEquals(500, at<AddressStep.Nowhere>().searched)
        // Another account needs another key of the card.
        flow.editAccount()
        flow.back()
        at<AddressStep.Nowhere>()
        for (account in listOf(3, 4)) {
            flow.editAccount()
            flow.entry.deleteAll()
            account.toString().forEach(flow.entry::add)
            flow.saveEntry()
            prove()
            if (account == 3) assertEquals(listOf("single 3", "Nested"), names)
        }
        assertEquals(AddressWallet.Single(4), found().wallet)
    }

    @Test
    fun aHigherNumber() {
        save("Family" to family)
        for ((address, card) in listOf(
            addressIn(family, AddressPlace(true, 480)) to true,
            single(WalletType.SINGLE_NESTED_SEGWIT, AddressPlace(false, 480)) to false,
        )) {
            open()
            scan(address)
            if (!card) prove()
            answer()
            if (!card) assertEquals(listOf("single 0"), names)
            flow.searchFurther()
            if (card) {
                at<AddressStep.InVault>()
                flow.proveVault()
                prove()
            }
            assertEquals(480, found().place?.number)
        }
    }

    @Test
    fun noVaultIsSaved() {
        open()
        val address = addressIn(family)
        scan(address)
        assertEquals(emptyList<String>(), names)
        assertEquals(0, asked)
        // The wrong vault first.
        scanVault(vault(anna, dora))
        assertEquals(address, at<AddressStep.Start>().address?.text)
        flow.checkAddress()
        assertEquals(listOf("scanned"), names)
        // A vault of another type cannot have this address.
        scanVault(vault(anna, dora, form = nested))
        flow.checkAddress()
        assertEquals(AddressProblem.OTHER_VAULT_TYPE, at<AddressStep.Start>().problem)
        flow.back()
        assertEquals(listOf("scanned"), names)
        scanVault(family, "Family")
        flow.toggleKeysCompared()
        flow.checkAddress()
        assertNull(at<AddressStep.InVault>().wallet.name)
        flow.saveVault()
        at<AddressStep.InVault>()
        flow.proveVault()
        prove()
        // Now it may be saved.
        assertTrue(found().canSave)
        flow.saveVault()
        flow.nameVault()
        flow.continueVaultName()
        answer()
        assertEquals("Family", (found().wallet as AddressWallet.Shared).name)
        assertEquals(1, (VaultFile(file, cipher).open() as StoreResult.Opened).vaults.size)
    }

    @Test
    fun aScannedVaultThatIsSavedOrChanged() {
        save("Family" to family)
        open()
        scan(addressIn(family))
        answer(isUnlocked = false)
        // Cancelled: it waits here, and the address is kept.
        assertEquals(emptyList<String>(), names)
        scanVault(family, "Another name")
        answer()
        at<AddressStep.Start>().let {
            assertEquals("Family", (it.wallet as AddressWallet.Shared).name)
            assertTrue(it.isAutomatic)
        }
        flow.checkAddress()
        flow.proveVault()
        prove()
        assertFalse("It is saved already", found().canSave)

        val changed = vault(anna, ben, dora)
        flow.checkAnotherAddress()
        scan(addressIn(changed))
        assertEquals(listOf("Family"), names)
        scanVault(changed)
        assertEquals(1, (at<AddressStep.Start>().wallet as AddressWallet.Shared).differences.size)
        flow.checkAddress()
        assertEquals(1, at<AddressStep.InVault>().wallet.differences.size)
        flow.proveVault()
        prove()
        assertEquals(AddressOutcome.FOUND, at<AddressStep.Done>().outcome)
        assertNull("Never green", flow.step.confirmedTexts())
    }

    @Test
    fun aCancelledLockCanBeOpenedLater() {
        save("Family" to family)
        open()
        scan(addressIn(family))
        answer(isUnlocked = false)
        flow.useSavedVault()
        answer()
        assertEquals("Family", at<AddressStep.InVault>().wallet.name)
    }

    @Test
    fun pasteAndProblems() {
        open()
        for ((text, problem) in mapOf(
            null to AddressProblem.NOTHING_COPIED,
            "  " to AddressProblem.NOTHING_COPIED,
            "legal winner thank year" to AddressProblem.NOT_VALID,
            "1".repeat(5000) to AddressProblem.NOT_VALID,
            "bc1p0xlxvlhemja6c4dqv22uapctqupfhlxm9h8z3k2e72q4k9hcz7vqzk5jj0" to AddressProblem.TAPROOT,
            "2Mww8dCYPUpKHofjgcXcBCEGmniw9CoaiD2" to AddressProblem.TESTNET,
        )) {
            flow.pasteAddress(text)
            assertEquals(problem, at<AddressStep.Start>().problem)
            assertNull(at<AddressStep.Start>().address)
            assertFalse("What was copied is not kept", text != null && text.isNotBlank() && "${flow.step}".contains(text))
        }
        flow.pasteAddress("bitcoin:${single(WalletType.SINGLE_NATIVE_SEGWIT)}?amount=1\n")
        prove()
        found()
    }

    /** The address stays through all steps, and Back goes to the last screen. */
    @Test
    fun backKeepsTheAddress() {
        open()
        val address = single(WalletType.SINGLE_NATIVE_SEGWIT)
        scan(address)
        flow.back()
        assertEquals(address, at<AddressStep.Start>().address?.text)
        flow.typeAddress()
        flow.back()
        assertEquals(address, at<AddressStep.Start>().address?.text)
        flow.chooseWallet()
        at<AddressStep.Start>().let { assertEquals(AddressWallet.Single() to address, it.wallet to it.address?.text) }
        flow.editAccount()
        flow.entry.deleteAll()
        flow.entry.add('5')
        flow.saveEntry()
        flow.checkAddress()
        flow.back()
        at<AddressStep.Start>().let { assertEquals(AddressWallet.Single(5) to address, it.wallet to it.address?.text) }
        scanVault(family)
        assertEquals(address, at<AddressStep.Start>().address?.text)
        flow.back()
        assertEquals(AddressWallet.Single(5), at<AddressStep.Start>().wallet)
        flow.back()
        assertEquals(AddressWallet.Automatic, at<AddressStep.Start>().wallet)
        flow.checkAddress()
        prove()
        found()
        flow.checkAnotherAddress()
        scan(addressIn(family))
        flow.scanVault()
        flow.back()
        at<AddressStep.Nowhere>()
        scanVault(vault(anna, dora))
        flow.scanVault()
        flow.back()
        at<AddressStep.Nowhere>()
        flow.back()
        assertEquals(addressIn(family), at<AddressStep.Start>().address?.text)
        flow.back()
        at<Step.Overview>()
        flow.open(CardAction.VERIFY_ADDRESS)
        assertNull(at<AddressStep.Start>().address)
    }

    @Test
    fun leavingForgetsEverything() {
        save("Family" to family)
        open()
        val work = mutableListOf<() -> Unit>()
        scan(addressIn(family))
        waiting = work
        flow.onUnlocked(true)
        work.removeAt(0)()
        at<AddressStep.Look>()
        flow.onHidden()
        at<Step.FirstTap>()
        work.forEach { it() }
        at<Step.FirstTap>()
        assertNull(flow.savedVaults)
        // Stopped by the user while it looks.
        waiting = null
        open()
        scan(addressIn(family))
        waiting = work.apply { clear() }
        flow.onUnlocked(true)
        work.removeAt(0)()
        flow.back()
        assertNotNull(at<AddressStep.Start>().address)
        work.forEach { it() }
        at<AddressStep.Start>()
    }

    @Test
    fun everyUsableTypeHasAPlaceToLook() {
        assertEquals(listOf(AddressKind.SEGWIT_SCRIPT, AddressKind.TAPROOT), AddressKind.entries.filter { SingleKeys.typeFor(it) == null })
    }
}
