// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import com.selfcustody21.miftah21.bitcoin.AddressKeys
import com.selfcustody21.miftah21.bitcoin.AddressPlace
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.AddressResult
import com.selfcustody21.miftah21.bitcoin.Base58
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.PathStep
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.QrType
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultDifference
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.WalletClaim
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.CameraState
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CertificateCheck
import com.selfcustody21.miftah21.card.ResetStop
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.flow.AddressCheck
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.AddressWallet
import com.selfcustody21.miftah21.flow.DeleteAllVaults
import com.selfcustody21.miftah21.flow.ExportField
import com.selfcustody21.miftah21.flow.ImportOutcome
import com.selfcustody21.miftah21.flow.NameOutcome
import com.selfcustody21.miftah21.flow.NewPinProblem
import com.selfcustody21.miftah21.flow.NotKnown
import com.selfcustody21.miftah21.flow.PinProblem
import com.selfcustody21.miftah21.flow.PinTask
import com.selfcustody21.miftah21.flow.Place
import com.selfcustody21.miftah21.flow.Reason
import com.selfcustody21.miftah21.flow.RemoveOutcome
import com.selfcustody21.miftah21.flow.ResetOutcome
import com.selfcustody21.miftah21.flow.Review
import com.selfcustody21.miftah21.flow.SavedStep
import com.selfcustody21.miftah21.flow.SetUpOutcome
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.Unusual
import com.selfcustody21.miftah21.flow.UnblockOutcome
import com.selfcustody21.miftah21.flow.VaultsFailed
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.settings.AppWithAccess

/** Every screen, with made-up data. Not in release builds. */
object SampleSteps {
    private val identity = CardIdentity(setOf("sample"))
    private val card = SampleCards.all.getValue("pinneeded")
    private val ready = SampleCards.all.getValue("ready")
    private val readyV12 = ready.copy(version = AppletVersion(0, 12, 0, 5))
    private val multisig = ExportChoice(WalletType.MULTISIG_NATIVE_SEGWIT)
    private val longPath = KeyPath(List(KeyPath.MAX_ACCOUNT_STEPS) { PathStep(Int.MAX_VALUE, true) })
    private val custom = ExportChoice(customPath = KeyPath(listOf(PathStep(45, true), PathStep(3, false))))
    private fun edit(field: ExportField) = Step.EditExport(ready, identity, ExportChoice(), field)
    private val emptied = SampleCards.all.getValue("noseed_nopin")
    private val unverified = SampleCards.all.getValue("noseed").copy(certificate = CertificateCheck.UnknownMaker)
    private val checkRemoved = Step.CheckRemoved(readyV12, identity)
    private val new = SampleCards.all.getValue("new")
    private val newV12 = new.copy(version = readyV12.version)
    private val importTask = PinTask.ImportSeed("73C5DA0A", 12, false)
    private val refused = newV12.copy(refusedSetUp = true)
    private val locked = SampleCards.all.getValue("locked").copy(version = readyV12.version)
    private val reset = Step.ConfirmReset(readyV12, identity, hasBackup = true)
    private val lockedV16 = SampleCards.all.getValue("locked")
    /** From the official BIP39 examples. */
    private const val WORDS = "legal winner thank year wave sausage"
    private val longName = "The card for my savings, number 3 of 5, kept at the second place"
    private val lastTry = card.copy(pinTriesLeft = 1)

    private const val SEGWIT = "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu"
    private val single = AddressWallet.Single()
    private fun address(text: String) = (BitcoinAddress.parse(text) as AddressResult.Valid).address
    private val check = AddressCheck(address(SEGWIT), single)
    private val singlePath = listOf(WalletType.SINGLE_NATIVE_SEGWIT.path(0))

    /** Made from the published examples of BIP32 and BIP39. Never use them for money. */
    private fun shared(text: String) = AddressWallet.Shared((Vault.parse(text) as VaultResult.Valid).vault)
    private val twoOfThree = shared(
        "wsh(sortedmulti(2,[73c5da0a/48h/0h/0h/2h]xpub6DkFAXWQ2dHxq2vatrt9qyA3bXYU4ToWQwCHbf5XB2mSTexcHZCeKS1" +
        "VZYcPoBd5X8yVcbXFHJR9R8UCVpt82VX1VhR28mCyxUFL4r6KFrf/<0;1>/*,[3442193e/48h/0h/0h/2h]xpub6E64WfdQwBGz" +
        "85XhbZryr9gUGUPBgoSu5WV6tJWpzAvgAmpVpdPHkT3XYm9R5J6MeWzvLQoz4q845taC9Q28XutbptxAmg7q8QPkjvTL4oi/<0;1" +
        ">/*,[bd16bee5/48h/0h/0h/2h]xpub6DwQ4gBCmJZM3TaKogP41tpjuEwnMH2nWEi3PFev37LfsWPvjZrh1GfAG8xvoDYMPWGKG" +
        "1oBPMCfKpkVbJtUHRaqRdCb6X6o1e9PQTVK88a/<0;1>/*))#mf77x92z",
    )
    private val confirmed by lazy { twoOfThree.copy(isConfirmed = true) }

    /** The card has another path in two saved vaults. */
    private val second by lazy { twoOfThree.copy(second = listOf("Savings", "W".repeat(30))) }
    private val threeOfFive = shared(
        "wsh(sortedmulti(3,[3442193e/48h/0h/0h/2h]xpub6E64WfdQwBGz85XhbZryr9gUGUPBgoSu5WV6tJWpzAvgAmpVpdPHkT3" +
        "XYm9R5J6MeWzvLQoz4q845taC9Q28XutbptxAmg7q8QPkjvTL4oi/<0;1>/*,[bd16bee5/48h/0h/0h/2h]xpub6DwQ4gBCmJZM" +
        "3TaKogP41tpjuEwnMH2nWEi3PFev37LfsWPvjZrh1GfAG8xvoDYMPWGKG1oBPMCfKpkVbJtUHRaqRdCb6X6o1e9PQTVK88a/<0;1" +
        ">/*,[73c5da0a/48h/0h/0h/2h]xpub6DkFAXWQ2dHxq2vatrt9qyA3bXYU4ToWQwCHbf5XB2mSTexcHZCeKS1VZYcPoBd5X8yVc" +
        "bXFHJR9R8UCVpt82VX1VhR28mCyxUFL4r6KFrf/<0;1>/*,[41d63b50/48h/0h/0h/2h]xpub6DuE9tmT2f7qUpcAK7bBvrhS1u" +
        "f8x2c4paV6tdGRD1htEcueVE2xk9ynFQfQZMK7tNNfhspnFQsd6HkJnhGzkZyDVhdCvcBsf3fenyt5qde/<0;1>/*,[ad85d955/" +
        "48h/0h/0h/2h]xpub6E2Fq2iqthpxqcuELCbz3qpp3GFvVrfhNuxiZPtCd7fynmMSu5gytQoMtbnutgPSNAmeDGXYZXS8gZppmFS" +
        "Ld3mT5iar8Gz5bTD38qxN6Gf/<0;1>/*))#mxjtcvex",
    )
    private val nothing = object : AddressKeys() {
        override fun scriptAt(place: AddressPlace) = null
    }
    private val found = AddressStep.Done(ready, identity, check, nothing, singlePath, AddressPlace(false, 0), 100)

    private val vaultCard = ready.copy(masterFingerprint = "73C5DA0A")
    private val vaultPath = listOf(WalletType.MULTISIG_NATIVE_SEGWIT.path(0))
    private val inVault = found.copy(
        card = vaultCard, check = AddressCheck(address("bc1q6enyvy9r794w6c8c6palsydmkkrksa68j4mprmlwjnnanl7zssasgxc569"), confirmed), cardPaths = vaultPath,
    )

    private val family = SavedVault("Family", twoOfThree.vault)
    private val company = SavedVault("Company", threeOfFive.vault)
    val savedVaults = listOf(family, company)
    private val listed = twoOfThree.copy(name = "Family")

    /** From a file of an older version: the last key is 9 steps deep. */
    private val longVault = family.vault.keys.last().let { key ->
        val deep = Base58.encode(Base58.decode(key.xpub)!!.also { it[4] = 9 })
        val text = family.vault.descriptor.substringBefore("#").replace(key.xpub, deep)
            .replace("${key.fingerprint}/${key.path.withoutRoot}", "${key.fingerprint}/" + "0'/".repeat(8) + key.path.steps.last())
        AddressWallet.Shared(checkNotNull(Vault.ofDescriptor(text)), "Old vault")
    }

    /** One key is swapped, like an attacker would do. */
    private val swapped = shared(
        family.vault.descriptor.substringBefore("#").replace(family.vault.keys[1].xpub, company.vault.keys[3].xpub),
    ).let { it.copy(differences = VaultDifference.find(it.vault, null, listOf(family))) }

    /** The same keys, but one signature is enough. */
    private val otherRule = shared(family.vault.descriptor.substringBefore("#").replace("multi(${family.vault.threshold},", "multi(1,"))
        .let { it.copy(differences = VaultDifference.find(it.vault, null, listOf(family))) }
    private val payment = SamplePayment.one
    private val many = SamplePayment.many.review
    private val far = SamplePayment.far
    private val farVault = SamplePayment.farInVault(twoOfThree.vault)
    private val inVaultPayment = SamplePayment.ofVault(twoOfThree.vault)
    private val readKey = PinTask.ReadKey(payment.psbt, WalletClaim.Single(WalletType.SINGLE_NATIVE_SEGWIT, 0))
    private fun Review.of(vault: AddressWallet.Shared) = Review(approval, fingerprint, null, vault)
    private fun signed(sample: SamplePayment) = SignStep.Done(vaultCard, identity, sample.review, sample.signed, QrType.UR)
    private val signing: Map<String, Step> = mapOf(
        "sign_scan" to SignStep.Scan(vaultCard, identity),
        "sign_scan_again" to SignStep.Scan(vaultCard, identity, parts = QrFound.Parts(12, 12, 4)),
        "sign_scan_parts" to SignStep.Scan(vaultCard, identity, parts = QrFound.Parts(5, 12)),
        "sign_scan_unclear" to SignStep.Scan(vaultCard, identity),
        "sign_scan_not_allowed" to SignStep.Scan(vaultCard, identity),
        "sign_scan_missing" to SignStep.Scan(vaultCard, identity),
        "scan_live_payment" to SignStep.Scan(vaultCard, identity),
        "sign_read_key" to SignStep.ReadKey(vaultCard, identity, payment.psbt, readKey.claim),
        "tap_read_key" to Step.PinTap(vaultCard, identity, false, task = readKey),
        "sign_pin_gone" to Step.EnterPin(vaultCard, identity, PinProblem.CARD_GONE, readKey),
        "sign_checking" to SignStep.FindVault(vaultCard, identity, payment.psbt),
        "sign_vault" to SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt),
        "sign_vault_compare" to SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt),
        "sign_vault_locked_all" to SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt),
        "sign_vault_wrong" to SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt, PaymentProblem.OTHER_WALLET),
        "sign_vault_other_keys" to
            SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt, PaymentProblem.OTHER_KEYS, canGoWithout = false),
        "sign_vault_looks_like" to
            SignStep.AskVault(vaultCard, identity, inVaultPayment.psbt, PaymentProblem.DIFFERENT_VAULT, canGoWithout = false),
        "sign_vault_scan" to SignStep.ScanVault(vaultCard, identity, inVaultPayment.psbt),
        "sign_vault_scan_bad" to SignStep.ScanVault(vaultCard, identity, inVaultPayment.psbt, VaultProblem.NOT_A_VAULT),
        "sign_vault_show" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, twoOfThree),
        "sign_vault_confirmed" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, confirmed),
        "sign_vault_second" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, second),
        "sign_vault_saved" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, listed),
        "sign_vault_different" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, swapped),
        "sign_vault_other_rule" to SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, otherRule),
        "sign_other_rule" to
            SignStep.Scan(vaultCard, identity, PaymentProblem.CHANGED_VAULT, isVault = true, mayBeOtherVault = true),
        "sign_vault_locked" to
            SignStep.ShowVault(vaultCard, identity, inVaultPayment.psbt, twoOfThree.copy(isCompared = false)),
        "sign_vault_choose" to SignStep.ChooseVault(vaultCard, identity, inVaultPayment.psbt, savedVaults),
        "sign_summary" to SignStep.Summary(vaultCard, identity, payment.review),
        "sign_summary_many" to SignStep.Summary(vaultCard, identity, many),
        "sign_summary_unproven" to SignStep.Summary(vaultCard, identity, SamplePayment.many.review, isUnprovenConfirmed = true),
        "sign_summary_own" to SignStep.Summary(vaultCard, identity, SamplePayment.own.review),
        "sign_summary_fee" to SignStep.Summary(vaultCard, identity, SamplePayment.highFee.review),
        "sign_summary_fee_checked" to
            SignStep.Summary(vaultCard, identity, SamplePayment.highFee.review, isFeeConfirmed = true),
        "sign_summary_vault" to SignStep.Summary(vaultCard, identity, inVaultPayment.review),
        "sign_summary_vault_confirmed" to SignStep.Summary(vaultCard, identity, inVaultPayment.review.of(confirmed)),
        "sign_summary_vault_not_confirmed" to SignStep.Summary(vaultCard, identity, inVaultPayment.review.of(twoOfThree)),
        "sign_summary_vault_second" to SignStep.Summary(vaultCard, identity, inVaultPayment.review.of(second)),
        "sign_summary_more" to SignStep.Summary(vaultCard, identity, payment.review),
        "sign_summary_many_more" to SignStep.Summary(vaultCard, identity, many),
        "sign_summary_vault_more" to SignStep.Summary(vaultCard, identity, inVaultPayment.review),
        "sign_summary_vault_last" to SignStep.Summary(vaultCard, identity, SamplePayment.ofVaultLast(twoOfThree.vault).review),
        "sign_summary_unknown" to SignStep.Summary(vaultCard, identity, SamplePayment.ofUnknownVault().review),
        "sign_summary_unknown_more" to SignStep.Summary(vaultCard, identity, SamplePayment.ofUnknownVault().review),
        "sign_summary_none" to SignStep.Summary(vaultCard, identity, SamplePayment.noChange.review),
        "sign_summary_none_more" to SignStep.Summary(vaultCard, identity, SamplePayment.noChange.review),
        "sign_summary_two" to SignStep.Summary(vaultCard, identity, SamplePayment.twoChanges.review),
        "sign_summary_two_more" to SignStep.Summary(vaultCard, identity, SamplePayment.twoChanges.review),
        "sign_summary_own_more" to SignStep.Summary(vaultCard, identity, SamplePayment.own.review),
        "signed_none" to signed(SamplePayment.noChange),
        "signed_none_more" to signed(SamplePayment.noChange),
        "signed_two" to signed(SamplePayment.twoChanges),
        "signed_two_more" to signed(SamplePayment.twoChanges),
        "signed_many_more" to signed(SamplePayment.many),
        "signed_own_more" to signed(SamplePayment.own),
        "signed_more" to signed(payment),
        "signed_vault_more" to signed(inVaultPayment),
        "signed_unknown" to signed(SamplePayment.ofUnknownVault()),
        "signed_many" to signed(SamplePayment.many),
        "signed_new_vault" to signed(inVaultPayment).copy(newVault = confirmed, review = inVaultPayment.review.of(confirmed)),
        "signed_vault_not_confirmed" to signed(inVaultPayment).copy(newVault = twoOfThree, review = inVaultPayment.review.of(twoOfThree)),
        "signed_new_vault_no_lock" to
            signed(inVaultPayment).copy(newVault = confirmed, review = inVaultPayment.review.of(confirmed)),
        "sign_pin" to Step.EnterPin(vaultCard, identity, task = PinTask.Sign(payment.review)),
        "sign_pin_again" to Step.EnterPin(vaultCard, identity, PinProblem.CARD_GONE, PinTask.Sign(payment.review)),
        "tap_sign" to Step.PinTap(vaultCard, identity, false, task = PinTask.Sign(payment.review)),
        "tap_sign_problem" to
            Step.PinTap(vaultCard, identity, false, CardError.DIFFERENT_CARD, PinTask.Sign(payment.review)),
        "signed_checking" to SignStep.CheckSigned(vaultCard, identity, payment.review, emptyList()),
        "signed_different" to SignStep.Different(vaultCard, identity),
        "signed" to signed(payment),
        "signed_fee" to signed(SamplePayment.highFee),
        "signed_own" to signed(SamplePayment.own),
        "signed_vault" to signed(inVaultPayment),
        "signed_vault_complete" to signed(SamplePayment.ofVaultLast(twoOfThree.vault)),
        "signed_qr" to signed(payment).copy(type = QrType.UR),
        "signed_qr_bbqr" to signed(payment).copy(type = QrType.BBQR),
        "signed_qr_one" to signed(payment).copy(type = signed(payment).signed.types.last()),
        "signed_qr_types" to signed(payment).copy(type = QrType.UR, isChoosing = true),
        "signed_qr_small" to signed(SamplePayment.many).copy(type = QrType.UR, size = QrSize.SMALL),
        "signed_qr_large" to signed(SamplePayment.many).copy(type = QrType.UR, size = QrSize.LARGE),
        "amounts_explain" to SignStep.Explain(SignStep.Summary(vaultCard, identity, many), Unusual.AMOUNTS),
        "sign_summary_far" to SignStep.Summary(vaultCard, identity, far.review),
        "far_explain" to SignStep.Explain(SignStep.Summary(vaultCard, identity, far.review), Unusual.ADDRESS),
        "sign_summary_far_two" to SignStep.Summary(vaultCard, identity, SamplePayment.farTwo.review),
        "far_explain_two" to SignStep.Explain(SignStep.Summary(vaultCard, identity, SamplePayment.farTwo.review), Unusual.ADDRESS),
        "signed_far" to signed(far),
        "far_explain_signed" to SignStep.Explain(signed(far), Unusual.ADDRESS),
        "sign_summary_far_vault" to SignStep.Summary(vaultCard, identity, farVault.review),
        "far_explain_vault" to SignStep.Explain(SignStep.Summary(vaultCard, identity, farVault.review), Unusual.ADDRESS),
        "sign_summary_far_scanned" to SignStep.Summary(vaultCard, identity, farVault.review.of(twoOfThree)),
        "far_explain_scanned" to
            SignStep.Explain(SignStep.Summary(vaultCard, identity, farVault.review.of(twoOfThree)), Unusual.ADDRESS),
        "signed_far_scanned" to signed(farVault).copy(newVault = twoOfThree, review = farVault.review.of(twoOfThree)),
        "signed_leave" to SignStep.Leave(signed(payment)),
    ) + PaymentProblem.entries.associate { "sign_problem_$it" to SignStep.Scan(vaultCard, identity, it) } +
        SignStop.entries.associate { "sign_refused_$it" to SignStep.Refused(vaultCard, identity, it) }

    private fun inOne(wallet: AddressWallet.Shared) =
        AddressStep.InVault(vaultCard, identity, inVault.check.address, wallet, 0, emptyList())
    private fun nowhere(vararg places: Place) =
        AddressStep.Nowhere(ready, identity, inVault.check.address, places.toList())
    private val askSave = AddressStep.AskSave(inVault)
    private val settings = Step.Settings(Step.FirstTap())
    private val about = Step.About(settings)

    /** What is typed as the name of a vault. */
    val vaultNames = mapOf("save_name" to "Family", "saved_rename_taken" to "Company", "save_name_long" to "W".repeat(31),
        "save_name_arabic" to "\u062e\u0632\u0646\u0629 \u0627\u0644\u0639\u0627\u0626\u0644\u0629 2", "save_name_secret" to WORDS, "saved_rename" to "Family",
    )

    /** What is typed in [AddressStep.Type]. */
    val typed = mapOf("address_typed" to SEGWIT, "address_typed_wrong" to SEGWIT.dropLast(1) + "v")

    val all: Map<String, Step> = SampleCards.all.mapValues { Step.Overview(it.value, identity) } + signing + mapOf(
        "opening" to Step.FirstTap(),
        "covered" to Step.FirstTap(),
        "screen_reader" to Step.FirstTap(),
        "nfc_off" to Step.FirstTap(),
        "opening_stopped" to Step.FirstTap(pinCheckStopped = true),
        "settings" to Step.Settings(Step.FirstTap()),
        "about" to about,
        "licenses" to Step.Licenses(about),
        "license" to Step.LicenseText(about, null),
        "pin" to Step.EnterPin(card, identity),
        "pin_maker_after" to Step.EnterPin(SampleCards.all.getValue("pinneeded_v15"), identity),
        "pin_two" to Step.EnterPin(SampleCards.all.getValue("pin_two_left"), identity),
        "pin_typed" to Step.EnterPin(card, identity),
        "pin_shown" to Step.EnterPin(card, identity),
        "pin_toolong_shown" to Step.EnterPin(card, identity),
        "pin_wrong" to Step.EnterPin(card.copy(pinTriesLeft = 4), identity, PinProblem.WRONG),
        "pin_wrong_last" to Step.EnterPin(lastTry, identity, PinProblem.WRONG),
        "pin_wrong_last_shown" to Step.EnterPin(lastTry, identity, PinProblem.WRONG),
        "pin_not_accepted" to Step.EnterPin(card, identity, PinProblem.NOT_ACCEPTED),
        "last_try" to Step.ConfirmLastTry(lastTry, identity),
        "tap_pin" to Step.PinTap(card, identity, false),
        "tap_export" to Step.PinTap(ready, identity, false, task = PinTask.Export(ExportChoice())),
        "export" to Step.ChooseExport(ready, identity, ExportChoice()),
        "export_v12" to Step.ChooseExport(readyV12, identity, ExportChoice(WalletType.SINGLE_LEGACY)),
        "export_multisig" to Step.ChooseExport(ready, identity, multisig),
        "export_custom" to Step.ChooseExport(ready, identity, ExportChoice(customPath = longPath)),
        "export_custom_standard" to Step.ChooseExport(ready, identity, ExportChoice(customPath = WalletType.SINGLE_NATIVE_SEGWIT.path(3))),
        "account" to edit(ExportField.ACCOUNT),
        "account_big" to edit(ExportField.ACCOUNT),
        "path" to edit(ExportField.PATH),
        "path_long" to edit(ExportField.PATH),
        "path_incomplete" to edit(ExportField.PATH),
        "path_taproot" to edit(ExportField.PATH),
        "path_taproot_v12" to edit(ExportField.PATH).copy(card = readyV12),
        "path_coin" to edit(ExportField.PATH),
        "key_hidden" to Step.ShowExport(ready, identity, ExportChoice()),
        "key_visible" to Step.ShowExport(ready, identity, ExportChoice()),
        "key_visible_multisig" to Step.ShowExport(ready, identity, multisig),
        "key_visible_nested" to Step.ShowExport(ready, identity, ExportChoice(WalletType.SINGLE_NESTED_SEGWIT)),
        "key_hidden_custom" to Step.ShowExport(ready, identity, custom),
        "address" to AddressStep.Start(ready, identity),
        "address_known" to AddressStep.Start(ready, identity, address = address(SEGWIT)),
        "address_not_copied" to AddressStep.Start(ready, identity, problem = AddressProblem.NOTHING_COPIED),
        "address_choose" to AddressStep.Start(ready, identity, single),
        "address_choose_known" to AddressStep.Start(ready, identity, single, address(SEGWIT)),
        "address_look" to AddressStep.Look(ready, identity, inVault.check.address, emptyList()),
        "address_in_vault" to inOne(listed),
        "address_in_vault_scanned" to inOne(twoOfThree),
        "address_in_vault_second" to inOne(second),
        "address_in_vault_different" to inOne(swapped),
        "address_nowhere" to nowhere(Place(single, nothing, singlePath, 100), Place(listed, nothing, searched = 100)),
        "address_nowhere_vault" to nowhere(Place(listed, nothing, searched = 500), Place(twoOfThree, nothing, searched = 500)),
        "address_nowhere_locked_all" to nowhere(Place(single, nothing, singlePath, 100)),
        "address_needs_vault" to nowhere(),
        "address_needs_vault_locked_all" to nowhere(),
        "vault_scanned_saved" to AddressStep.Start(vaultCard, identity, listed, inVault.check.address, isAutomatic = true),
        "vault_scanned_new" to AddressStep.Start(vaultCard, identity, twoOfThree, inVault.check.address, isAutomatic = true),
        "vault_scanned_confirmed" to AddressStep.Start(vaultCard, identity, confirmed, inVault.check.address, isAutomatic = true),
        "vault_scanned_different" to AddressStep.Start(vaultCard, identity, swapped, inVault.check.address, isAutomatic = true),
        "vault_scanned_type" to AddressStep.Start(
            vaultCard, identity, twoOfThree, address(SEGWIT), AddressProblem.OTHER_VAULT_TYPE, isAutomatic = true,
        ),
        "vault_found_not_yours" to AddressStep.NotInVault(ready, identity, listed, AddressCheck(inVault.check.address, listed), isFound = true),
        "address_account" to AddressStep.EditAccount(ready, identity, AddressWallet.Single(5)),
        "address_scan" to AddressStep.Scan(ready, identity, single),
        "address_scan_not_allowed" to AddressStep.Scan(ready, identity, single),
        "address_type" to AddressStep.Type(ready, identity, single),
        "address_typed" to AddressStep.Type(ready, identity, single),
        "address_typed_wrong" to AddressStep.Type(ready, identity, single, AddressProblem.NOT_VALID),
        "tap_address" to Step.PinTap(ready, identity, false, task = PinTask.VerifyAddress(check)),
        "tap_address_lost" to Step.PinTap(ready, identity, false, CardError.CARD_LOST, PinTask.VerifyAddress(check), isPinRight = true),
        "tap_address_lift" to Step.PinTap(ready, identity, false, CardError.CARD_LOST, PinTask.VerifyAddress(check), isPinRight = true),
        "address_search" to AddressStep.Search(ready, identity, check, nothing, singlePath),
        "address_found" to found,
        "address_found_change" to found.copy(place = AddressPlace(true, 99)),
        "address_found_unverified" to found.copy(card = ready.copy(certificate = CertificateCheck.UnknownMaker)),
        "address_found_link" to found.copy(check = check.copy(address(SEGWIT).copy(hasOtherWays = true))),
        "address_found_legacy" to
            found.copy(check = AddressCheck(address("1LqBGSKuX5yYUonjxT5qGfpUsXKYYWeabA"), AddressWallet.Single(Int.MAX_VALUE))),
        "address_not_found" to found.copy(place = null),
        "vault_scan" to AddressStep.ScanVault(ready, identity),
        "vault_scan_parts" to AddressStep.ScanVault(ready, identity, parts = QrFound.Parts(5, 12)),
        "scan_live_vault" to AddressStep.ScanVault(ready, identity),
        "vault" to AddressStep.Start(ready, identity, twoOfThree),
        "vault_five" to AddressStep.Start(ready, identity, threeOfFive),
        "vault_confirmed" to AddressStep.Start(ready, identity, confirmed),
        "vault_second" to AddressStep.Start(vaultCard, identity, second),
        "vault_saved" to AddressStep.Start(vaultCard, identity, listed.copy(isAutomatic = true)),
        "vault_saved_long_path" to AddressStep.Start(vaultCard, identity, longVault),
        "vault_different" to AddressStep.Start(vaultCard, identity, swapped),
        "vault_locked" to AddressStep.Start(vaultCard, identity, twoOfThree.copy(isCompared = false)),
        "vault_choose" to AddressStep.ChooseVault(vaultCard, identity),
        "vault_choose_none" to AddressStep.ChooseVault(ready.copy(masterFingerprint = "00000000"), identity),
        "vault_found_no_lock" to inVault,
        "vault_found_saved" to inVault.copy(check = inVault.check.copy(wallet = listed)),
        "vault_found_long_path" to inVault.copy(check = inVault.check.copy(wallet = longVault)),
        "vault_found_different" to inVault.copy(check = inVault.check.copy(wallet = swapped)),
        "vault_found_different_change" to
            inVault.copy(check = inVault.check.copy(wallet = swapped), place = AddressPlace(true, 3)),
        "vault_found_not_compared" to inVault.copy(check = inVault.check.copy(wallet = twoOfThree.copy(isCompared = false))),
        "vault_found_not_confirmed" to inVault.copy(check = inVault.check.copy(wallet = twoOfThree)),
        "vault_found_not_confirmed_change" to
            inVault.copy(check = inVault.check.copy(wallet = twoOfThree), place = AddressPlace(true, 3)),
        "vault_found_second" to inVault.copy(check = inVault.check.copy(wallet = second.copy(isConfirmed = true))),
        "save_ask" to askSave,
        "save_ask_not_confirmed" to AddressStep.AskSave(inVault.copy(check = inVault.check.copy(wallet = second))),
        "save_name" to AddressStep.NameVault(askSave),
        "save_name_empty" to AddressStep.NameVault(askSave),
        "save_name_arabic" to AddressStep.NameVault(askSave),
        "save_name_secret" to AddressStep.NameVault(askSave),
        "save_name_long" to AddressStep.NameVault(askSave),
        "save_conflict" to AddressStep.SaveConflict(AddressStep.NameVault(askSave), swapped.differences),
        "save_conflict_name" to AddressStep.SaveConflict(
            AddressStep.NameVault(askSave), VaultDifference.find(threeOfFive.vault, "Family", listOf(family)),
        ),
        "settings_saved" to settings,
        "saved_list" to SavedStep.All(settings),
        "saved_empty" to SavedStep.All(settings),
        "saved_empty_no_lock" to SavedStep.All(settings),
        "saved_one" to SavedStep.One(settings, family),
        "saved_rename" to SavedStep.Rename(settings, family),
        "saved_rename_taken" to SavedStep.Rename(settings, family, isTaken = true),
        "saved_delete" to SavedStep.Delete(settings, family),
        "saved_delete_all" to DeleteAllVaults(VaultsFailed(StoreProblem.CHANGED, settings)),
        "vault_not_yours" to AddressStep.NotInVault(ready, identity, twoOfThree),
        "vault_found" to inVault,
        "vault_found_change" to inVault.copy(place = AddressPlace(true, 7)),
        "vault_not_found" to inVault.copy(place = null),
        "opening_remove" to Step.FirstTap(notKnown = NotKnown.REMOVED),
        "opening_reset" to Step.FirstTap(notKnown = NotKnown.RESET),
        "opening_signed_gone" to Step.FirstTap(isSignedGone = true),
        "opening_import" to Step.FirstTap(notKnown = NotKnown.IMPORTED),
        "ask_maker_none" to Step.AskMaker(unverified.copy(certificate = CertificateCheck.None), identity),
        "ask_maker_unknown" to Step.AskMaker(unverified, identity),
        "red_explain" to Step.ExplainRed(Step.Overview(SampleCards.all.getValue("maker_mismatch"), identity)),
        "ask_maker_not_checked" to Step.AskMaker(unverified.copy(certificate = null), identity),
        "import_count_unverified" to Step.ChooseWordCount(unverified, identity),
        "import_fingerprint_unverified" to Step.ConfirmFingerprint(unverified, identity, 12, "73C5DA0A", false),
        "import_count" to Step.ChooseWordCount(emptied, identity),
        "scan_live" to Step.ScanSeed(emptied, identity),
        "scan" to Step.ScanSeed(emptied, identity),
        "scan_other" to Step.ScanSeed(emptied, identity, isOther = true),
        "scan_not_allowed" to Step.ScanSeed(emptied, identity),
        "scan_missing" to Step.ScanSeed(emptied, identity),
        "scan_broken" to Step.ScanSeed(emptied, identity),
        "import_word" to Step.TypeWord(emptied, identity, 12, 0),
        "import_word_typed" to Step.TypeWord(emptied, identity, 24, 22),
        "import_word_none" to Step.TypeWord(emptied, identity, 12, 2),
        "import_words12" to Step.CheckWords(emptied, identity, 12),
        "import_words24_wrong" to Step.CheckWords(emptied, identity, 24, isWrong = true),
        "import_pass" to Step.TypePassphrase(emptied, identity, 12),
        "import_pass_typed" to Step.TypePassphrase(emptied, identity, 12),
        "import_pass_long_shown" to Step.TypePassphrase(emptied, identity, 12),
        "import_pass_repeat" to Step.TypePassphrase(emptied, identity, 12, isRepeat = true),
        "import_pass_different" to Step.TypePassphrase(emptied, identity, 12, isDifferent = true),
        "import_fingerprint" to Step.ConfirmFingerprint(emptied, identity, 12, "73C5DA0A", false),
        "tap_import" to Step.PinTap(emptied, identity, false, task = importTask),
        "import_check" to Step.CheckImport(emptied, identity, importTask),
        "import_check_problem" to Step.CheckImport(emptied, identity, importTask, CardError.CARD_LOST),
        "tap_compare" to Step.PinTap(ready, identity, false, task = PinTask.CompareSeed("73C5DA0A", true)),
        "import_none" to Step.NotImported(emptied, identity, importTask),
        "import_not_sure" to Step.ImportNotSure(emptied, Step.CheckImport(emptied, identity, importTask)),
        "import_done" to Step.ImportResult(ImportOutcome.DONE, ready, identity),
        "import_bad" to Step.ImportResult(ImportOutcome.WRONG_SEED, ready, identity),
        "import_bad_tap" to Step.ImportResult(ImportOutcome.WRONG_SEED, ready, null),
        "import_other" to Step.ImportResult(ImportOutcome.OTHER_SEED, ready, identity),
        "import_already" to Step.ImportResult(ImportOutcome.ALREADY_SEEDED, ready, identity),
        "opening_unblock" to Step.FirstTap(notKnown = NotKnown.UNBLOCKED),
        "unblock" to Step.ExplainUnblock(lockedV16, identity),
        "unblock_old" to Step.ExplainUnblock(locked, identity),
        "unblock_puk" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_typed" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_part" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_hidden" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_foreign" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_other" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_other_typed" to Step.TypePuk(lockedV16, identity),
        "unblock_puk_other_wrong" to Step.TypePuk(lockedV16.copy(pukTriesLeft = 4), identity, isWrong = true),
        "unblock_puk_wrong" to Step.TypePuk(lockedV16.copy(pukTriesLeft = 4), identity, isWrong = true),
        "unblock_puk_last" to Step.TypePuk(lockedV16.copy(pukTriesLeft = 1), identity, isWrong = true),
        "unblock_last" to Step.ConfirmLastPuk(lockedV16.copy(pukTriesLeft = 1), identity),
        "unblock_last_old" to Step.ConfirmLastPuk(locked.copy(pukTriesLeft = 1), identity),
        "tap_unblock" to Step.UnblockTap(lockedV16, identity, false),
        "tap_unblock_old" to Step.UnblockTap(locked, identity, false),
        "tap_unblock_problem" to Step.UnblockTap(locked, identity, false, CardError.CARD_LOST),
        "unblock_check" to Step.CheckUnblock(lockedV16, identity),
        "unblock_check_problem" to Step.CheckUnblock(lockedV16, identity, CardError.CARD_LOST),
        "unblock_done" to Step.UnblockDone(UnblockOutcome.NEW_PIN, ready, identity),
        "unblock_done_old" to Step.UnblockDone(UnblockOutcome.OLD_PIN, card.copy(version = readyV12.version), identity),
        "unblock_still" to Step.UnblockDone(UnblockOutcome.STILL_LOCKED, lockedV16.copy(pukTriesLeft = 4), identity),
        "unblock_still_puk" to Step.UnblockDone(UnblockOutcome.STILL_LOCKED, lockedV16.copy(pukTriesLeft = 0), identity),
        "puk_locked" to Step.Overview(lockedV16.copy(pukTriesLeft = 0), identity),
        "puk_locked_old" to Step.Overview(locked.copy(pukTriesLeft = 0), identity),
        "puk_locked_no_reset" to
            Step.Overview(locked.copy(pukTriesLeft = 0, version = AppletVersion(0, 12, 0, 3)), identity),
        "locked_test_version" to Step.Overview(lockedV16.copy(version = AppletVersion(0, 16, 0, 0)), identity),
        "reset_puk_locked" to Step.ConfirmReset(locked.copy(pukTriesLeft = 0), identity, noPuk = true),
        "opening_name" to Step.FirstTap(notKnown = NotKnown.NAMED),
        "name" to Step.TypeName(ready, identity),
        "name_typed" to Step.TypeName(ready, identity),
        "name_arabic" to Step.TypeName(ready, identity),
        "name_secret" to Step.TypeName(ready, identity),
        "name_long" to Step.TypeName(ready, identity),
        "name_too_long" to Step.TypeName(ready, identity),
        "tap_name" to Step.PinTap(ready, identity, false, task = PinTask.SetName("My card")),
        "tap_name_remove" to Step.PinTap(ready, identity, false, task = PinTask.SetName("")),
        "name_saved" to Step.NameResult(NameOutcome.SAVED, ready, identity),
        "name_saved_long" to Step.NameResult(NameOutcome.SAVED, ready.copy(label = longName), identity),
        "name_removed" to Step.NameResult(NameOutcome.REMOVED, ready.copy(label = null), identity),
        "name_not_saved" to Step.NameResult(NameOutcome.NOT_SAVED, ready.copy(label = null), identity),
        "opening_change" to Step.FirstTap(notKnown = NotKnown.PIN_CHANGED),
        "change_old" to Step.TypeOldPin(ready, identity),
        "change_old_wrong" to Step.TypeOldPin(ready.copy(pinTriesLeft = 4), identity, PinProblem.WRONG, true),
        "change_old_last" to Step.TypeOldPin(ready.copy(pinTriesLeft = 1), identity, PinProblem.WRONG, true),
        "change_new" to Step.TypeNewPin(ready, identity),
        "change_new_same" to Step.TypeNewPin(ready, identity, NewPinProblem.SAME_AS_OLD),
        "change_new_different" to Step.TypeNewPin(ready, identity, NewPinProblem.DIFFERENT),
        "change_repeat" to Step.RepeatNewPin(ready, identity),
        "tap_change" to Step.ChangeTap(ready, identity, false),
        "tap_change_problem" to Step.ChangeTap(ready, identity, false, CardError.DIFFERENT_CARD),
        "change_check" to Step.CheckChange(ready, identity),
        "change_check_problem" to Step.CheckChange(ready, identity, CardError.CARD_LOST),
        "change_unsure" to Step.ChangeNotSure(card, identity),
        "change_unsure_wrong" to Step.ChangeNotSure(card.copy(pinTriesLeft = 4), identity, true),
        "change_unsure_few" to Step.ChangeNotSure(card.copy(pinTriesLeft = 2), identity),
        "change_unsure_few_wrong" to Step.ChangeNotSure(card.copy(pinTriesLeft = 1), identity, true),
        "change_done" to Step.ChangeDone(ready, identity, isFound = false),
        "change_found" to Step.ChangeDone(ready, identity, isFound = true),
        "opening_set_up" to Step.FirstTap(notKnown = NotKnown.SET_UP),
        "card_refused" to Step.Overview(refused, identity),
        "set_up_pin" to Step.ChoosePin(new, identity),
        "set_up_pin_different" to Step.ChoosePin(new, identity, isDifferent = true),
        "set_up_repeat" to Step.RepeatPin(new, identity),
        "set_up_puk" to Step.ShowPuk(new, identity),
        "set_up_type_puk" to Step.RepeatPuk(new, identity),
        "set_up_type_puk_typed" to Step.RepeatPuk(new, identity),
        "set_up_type_puk_foreign" to Step.RepeatPuk(new, identity),
        "set_up_type_puk_wrong" to Step.RepeatPuk(new, identity, isWrong = true),
        "set_up_name" to Step.NameNewCard(new, identity),
        "set_up_name_typed" to Step.NameNewCard(new, identity),
        "set_up_name_arabic" to Step.NameNewCard(new, identity),
        "set_up_name_too_long" to Step.NameNewCard(new, identity),
        "set_up_name_secret" to Step.NameNewCard(new, identity),
        "set_up_tap" to Step.SetUpTap(new, identity),
        "set_up_tap_name" to Step.SetUpTap(new, identity, name = "Card 1"),
        "set_up_tap_problem" to Step.SetUpTap(new, identity, CardError.DIFFERENT_CARD),
        "set_up_check" to Step.CheckSetUp(new, identity),
        "set_up_check_problem" to Step.CheckSetUp(new, identity, CardError.CARD_LOST),
        "set_up_still_new" to Step.SetUpStillNew(new, identity),
        "set_up_done" to Step.SetUpDone(SetUpOutcome.DONE, emptied, identity),
        "set_up_done_name" to
            Step.SetUpDone(SetUpOutcome.DONE, emptied.copy(label = "Card 1"), identity, SetUpName.SAVED),
        "set_up_done_name_long" to
            Step.SetUpDone(SetUpOutcome.DONE, emptied.copy(label = longName), identity, SetUpName.SAVED),
        "set_up_done_no_name" to
            Step.SetUpDone(SetUpOutcome.DONE, emptied.copy(label = null), identity, SetUpName.NOT_SAVED),
        "set_up_done_no_place" to
            Step.SetUpDone(SetUpOutcome.DONE, emptied.copy(label = null), identity, SetUpName.NOT_SUPPORTED),
        "set_up_found_no_name" to Step.SetUpDone(SetUpOutcome.FOUND, emptied, identity, SetUpName.NOT_SAVED),
        "set_up_card_name" to Step.Overview(emptied.copy(label = "Card 1", pinEntered = true), identity),
        "set_up_done_fewer" to
            Step.SetUpDone(SetUpOutcome.DONE, emptied.copy(version = readyV12.version, pukTriesLeft = 3), identity),
        "set_up_found" to Step.SetUpDone(SetUpOutcome.FOUND, emptied, identity),
        "set_up_pin_refused" to Step.SetUpDone(SetUpOutcome.PIN_NOT_ACCEPTED, emptied, identity),
        "set_up_refused" to Step.SetUpDone(SetUpOutcome.REFUSED, refused, identity),
        "set_up_refused_v16" to Step.SetUpDone(SetUpOutcome.REFUSED, new.copy(refusedSetUp = true), identity),
        "reset_refused" to Step.ConfirmReset(refused, identity),
        "reset_result_cannot_see" to Step.ResetResult(ResetOutcome.CANNOT_SEE, refused),
        "opening_count" to Step.FirstTap(countStopped = true),
        "reset" to Step.ConfirmReset(ready, identity),
        "reset_checked" to reset.copy(card = ready),
        "reset_nopin" to Step.ConfirmReset(card, identity),
        "reset_noseed" to Step.ConfirmReset(emptied, identity),
        "reset_old" to Step.ConfirmReset(card.copy(version = AppletVersion(0, 12, 0, 3)), identity),
        "reset_locked" to Step.ConfirmReset(locked, identity),
        "reset_nopuk" to Step.ConfirmReset(locked, identity, noPuk = true),
        "reset_type" to Step.TypeReset(reset),
        "reset_typed" to Step.TypeReset(reset),
        "tap_reset_one" to Step.ResetTap(reset.copy(card = ready)),
        "tap_reset1" to Step.ResetTap(reset),
        "tap_reset3" to Step.ResetTap(reset, done = 2),
        "tap_reset5" to Step.ResetTap(reset, done = 4),
        "tap_reset_problem" to Step.ResetTap(reset, done = 2, problem = CardError.CARD_LOST),
        "reset_result" to Step.ResetResult(ResetOutcome.RESET, new),
        "reset_result_new_identity" to Step.ResetResult(ResetOutcome.RESET_NEW_IDENTITY, newV12),
        "reset_result_risk" to Step.ResetResult(ResetOutcome.RESET, newV12, mayRefuseSetUp = true),
        "reset_result_unconfirmed" to Step.ResetResult(ResetOutcome.EMPTY_NOT_CONFIRMED, newV12),
        "reset_result_other" to Step.ResetResult(ResetOutcome.ANOTHER_CARD_RESET, newV12),
        "reset_result_not" to Step.ResetResult(ResetOutcome.NOT_RESET, card.copy(version = readyV12.version)),
        "reset_unsure" to Step.ResetNotSure(newV12, Step.CheckReset(reset, ResetStop.NO_ANSWER, true)),
        "reset_unsure_used" to
            Step.ResetNotSure(card, Step.CheckReset(reset, ResetStop.NO_ANSWER, true)),
        "reset_check_last" to Step.CheckReset(reset, ResetStop.NO_ANSWER, mayBeReset = true),
        "remove" to Step.ConfirmRemove(ready, identity),
        "remove_checked" to Step.ConfirmRemove(ready, identity, hasBackup = true),
        "remove_2fa" to Step.ConfirmRemove(ready.copy(has2FA = true), identity),
        "tap_remove" to Step.PinTap(ready, identity, false, task = PinTask.RemoveSeed("0A1B2C3D")),
        "remove_check" to checkRemoved,
        "remove_check_problem" to checkRemoved.copy(problem = CardError.DIFFERENT_CARD),
        "removed" to Step.RemoveResult(RemoveOutcome.REMOVED, emptied),
        "removed_new_identity" to
            Step.RemoveResult(RemoveOutcome.REMOVED_NEW_IDENTITY, emptied.copy(version = readyV12.version)),
        "remove_still" to Step.RemoveResult(RemoveOutcome.STILL_THERE, card),
        "remove_unsure" to Step.RemoveNotSure(emptied.copy(version = readyV12.version), checkRemoved),
        "remove_unsure_seed" to Step.RemoveNotSure(card.copy(version = readyV12.version), checkRemoved),
    ) + CardError.entries.associate { "opening_$it" to Step.FirstTap(it) } +
        CardError.entries.associate { "tap_$it" to Step.PinTap(card, identity, false, it) } +
        AddressProblem.entries.associate { "address_scan_$it" to AddressStep.Scan(ready, identity, single, it) } +
        VaultProblem.entries.associate { "vault_scan_$it" to AddressStep.ScanVault(ready, identity, problem = it) } +
        StoreProblem.entries.associate { "saved_failed_$it" to VaultsFailed(it, settings) } +
        Reason.entries.associate { "again_$it" to Step.CheckAgain(identity, it) } +
        ResetStop.entries.associate { "reset_check_$it" to Step.CheckReset(reset, it, mayBeReset = false) }

    /** Names of other apps can be anything. */
    val accessApps = mapOf(
        "access_one" to listOf(AppWithAccess("com.example.passwords", "Password manager", isFromPhone = false)),
        "access_many" to listOf(
            AppWithAccess("com.example.passwords", "Password manager", isFromPhone = false),
            AppWithAccess("com.example.a.very.long.name.of.a.package.that.does.not.fit.on.one.line", "Everything is fine. ".repeat(20), isFromPhone = false),
            AppWithAccess("org.example.reader", "\u202Eقارئ الشاشة", isFromPhone = false),
            AppWithAccess("org.example.quiet", "\u200B", isFromPhone = false),
        ),
    )

    val cameras = mapOf(
        "scan_not_allowed" to CameraState.NOT_ALLOWED,
        "address_scan_not_allowed" to CameraState.NOT_ALLOWED,
        "scan_missing" to CameraState.MISSING,
        "vault_scan" to CameraState.NOT_ALLOWED,
        "scan_broken" to CameraState.BROKEN,
        "sign_scan_not_allowed" to CameraState.NOT_ALLOWED,
        "sign_scan_missing" to CameraState.MISSING,
    )

    /** These pages are shown as on a phone without saved vaults. */
    val withoutSaved = setOf("sign_vault", "sign_vault_wrong", "sign_vault_other_keys", "sign_vault_looks_like")

    /** Typed after deleting what was there. */
    val entries = mapOf(
        "account_big" to "9999999999",
        "path_long" to List(KeyPath.MAX_ACCOUNT_STEPS + 1) { "214748364'" }.joinToString("/"),
        "path_incomplete" to "84'/0'/",
        "path_taproot" to "86'/0'/0'",
        "path_taproot_v12" to "86'/0'/0'",
        "path_coin" to "84'/1'/0'",
    )

    /** The published test wallet of BIP84 ("abandon ... about"). Never use it for money. */
    fun keyFor(step: Step): WalletKey? {
        val choice = (step as? Step.ShowExport)?.choice ?: return null
        val xpub = when {
            choice == custom -> CUSTOM_XPUB
            choice.type == WalletType.MULTISIG_NATIVE_SEGWIT -> MULTISIG_XPUB
            choice.type == WalletType.SINGLE_NESTED_SEGWIT -> NESTED_XPUB
            else -> SINGLE_XPUB
        }
        return WalletKey.of("73c5da0a", choice.path, xpub)!!
    }

    val names = mapOf("name_typed" to "Card 1", "name_long" to longName, "name_too_long" to longName + "!!",
        "name_arabic" to "\u0628\u0637\u0627\u0642\u062a\u064a 1", "name_secret" to WORDS,
        "set_up_name_typed" to "Card 1", "set_up_name_arabic" to "\u0628\u0637\u0627\u0642\u062a\u064a 1",
        "set_up_name_too_long" to longName + "!!", "set_up_name_secret" to WORDS,
    )

    val puks = mapOf(
        "unblock_puk_typed" to "ACDEFGHJKMNP",
        "unblock_puk_part" to "ACDEFG",
        "unblock_puk_hidden" to "ACDEFGHJKMNP",
        "unblock_puk_foreign" to "ACDEFG0",
        "unblock_puk_other_typed" to "Wx-7mm.WWWW@WWWW",
        "set_up_type_puk_typed" to "WWWWWWWWWWWW",
        "set_up_type_puk_foreign" to "ACDEFGHJKMNPQ",
    )
    val pins = mapOf(
        "pin_typed" to "sample",
        "pin_shown" to "0O 1lI|S5@B8#zZ2",
        "pin_wrong_last_shown" to "WWWWWWWWWWWWWWWW",
        "pin_toolong_shown" to "WWWWWWWWWWWWWWWWW",
    )
}

internal const val SINGLE_XPUB =
    "xpub6CatWdiZiodmUeTDp8LT5or8nmbKNcuyvz7WyksVFkKB4RHwCD3XyuvPEbvqAQY3rAPshWcMLoP2fMFMKHPJ4ZeZXYVUhLv1VMrjPC7PW6V"
private const val MULTISIG_XPUB =
    "xpub6DkFAXWQ2dHxq2vatrt9qyA3bXYU4ToWQwCHbf5XB2mSTexcHZCeKS1VZYcPoBd5X8yVcbXFHJR9R8UCVpt82VX1VhR28mCyxUFL4r6KFrf"
private const val NESTED_XPUB =
    "xpub6C6nQwHaWbSrzs5tZ1q7m5R9cPK9eYpNMFesiXsYrgc1P8bvLLAet9JfHjYXKjToD8cBRswJXXbbFpXgwsswVPAZzKMa1jUp2kVkGVUaJa7"
private const val CUSTOM_XPUB =
    "xpub6AxEjxBo7uFvoHiak1ML3nqBU9xKjmfRwtyokYYfa6bdHNEdQtXvf4TeU6gin3VHPXjnD3YCxuWJZtEvwBziHyaC8F8mpypi1ChwAuv8mt9"
