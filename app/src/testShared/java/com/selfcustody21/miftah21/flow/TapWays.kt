// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import com.selfcustody21.miftah21.bitcoin.PaymentMaker
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.bitcoin.WalletType
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.FakeCard
import com.selfcustody21.miftah21.card.FakeCard.Companion.V12_5
import com.selfcustody21.miftah21.card.FakeCard.Companion.V16
import com.selfcustody21.miftah21.card.Fault
import com.selfcustody21.miftah21.card.TestSeed

/** The way from the opening screen to each tap screen. Every way gives the card that is asked for there. */
class TapWays(
    private val flow: CardFlow,
    /** Presses buttons. */
    private val press: (() -> Unit) -> Unit,
    /** Holds a card on the phone and waits for the result. */
    private val tap: (FakeCard) -> Unit,
    /** Scans a published seed with the camera. */
    private val scan: () -> Unit,
) {
    private var made = 0

    private fun type(text: String) = text.forEach(flow.pin::add)
    private fun empty() = FakeCard(V12_5, hasSeed = false, name = "empty ${made++}")

    private fun unlocked(card: FakeCard) = card.also {
        tap(it)
        press {
            flow.openPin()
            type("1234")
            flow.submitPin()
        }
    }

    private fun menu(card: FakeCard, action: CardAction) = card.also {
        tap(unlocked(it))
        press { flow.open(action) }
    }

    private fun sendPin() {
        type("1234")
        flow.submitPin()
    }

    /** The card does what [command] says, but its answer is lost. */
    private fun lose(card: FakeCard, command: String) = card.also {
        it.faultAt = { _, name -> Fault.LOST_AFTER.takeIf { name == command } }
        tap(it)
        it.faultAt = { _, _ -> null }
    }

    private fun export() = menu(FakeCard(V12_5), CardAction.EXPORT_WALLET).also {
        press {
            flow.continueExport()
            sendPin()
        }
    }

    private fun verify() = menu(FakeCard(V12_5), CardAction.VERIFY_ADDRESS).also {
        press {
            flow.typeAddress()
            "bc1qcr8te4kr609gcawutmrza0j4xv80jy8z306fyu".forEach(flow.typedAddress::add)
            flow.continueAddress()
            sendPin()
        }
    }

    private fun verifyInVault() = menu(FakeCard(V12_5), CardAction.VERIFY_ADDRESS).also {
        press {
            flow.chooseWallet()
            flow.scanVault()
            flow.onScanned(QrFound.OfVault(Vault.parse(PUBLISHED_VAULT)))
            flow.typeAddress()
            "bc1qhs4u273g4azq7kqqpe6vh5wfhasfmrq7nheyzsnq77humd7rwtkqagvakf".forEach(flow.typedAddress::add)
            flow.continueAddress()
            sendPin()
        }
    }

    /** The published wallet of BIP84. */
    private val seed = TestSeed(FakeCard.SEED)
    private val wallet = WalletType.SINGLE_NATIVE_SEGWIT.let {
        SigningWallet.of(it, WalletKey.of(seed.fingerprint, it.path(0), seed.account("${it.path(0)}").substringAfter("]"))!!)!!
    }

    private fun signing(wallet: SigningWallet): FakeCard {
        // Or the key is still known, and the first tap is not needed.
        press(flow::onHidden)
        val card = menu(FakeCard(V12_5), CardAction.SIGN)
        val payment = PaymentMaker(wallet).input(0, 100_000).input(1, 50_000).change(0, 149_000).psbt()
        press { flow.onScanned(QrFound.OfPayment(PsbtResult.Valid(payment))) }
        return card
    }

    private fun readKey() = signing(wallet).also {
        press {
            flow.continueSigning()
            sendPin()
        }
    }

    private fun sign() = signing(wallet).also { card ->
        press {
            // Two inputs without their earlier payments.
            flow.toggleUnproven()
            flow.continueSigning()
            sendPin()
        }
        tap(card)
        toPin()
    }

    private fun signInVault() = listOf(seed, TestSeed(ByteArray(16) { 9 })).joinToString(",", "wsh(sortedmulti(2,", "))") {
        it.account("m/48'/0'/0'/2'") + "/<0;1>/*"
    }.let { (Vault.parse(it) as VaultResult.Valid).vault }.let { vault ->
        signing(SigningWallet.of(vault)).also {
            press {
                flow.scanVault()
                flow.onScanned(QrFound.OfVault(VaultResult.Valid(vault)))
                flow.continueSigning()
            }
            toPin()
        }
    }

    /** On the phone the checks run in the background. */
    private fun toPin() {
        repeat(200) { if (flow.step !is SignStep.Summary) Thread.sleep(20) }
        press {
            flow.toggleUnproven()
            flow.continueSigning()
            sendPin()
        }
    }

    private fun name() = menu(FakeCard(V12_5), CardAction.CARD_NAME).also {
        press {
            flow.name.type("New")
            flow.continueName()
            sendPin()
        }
    }

    private fun remove() = menu(FakeCard(V12_5), CardAction.REMOVE_SEED).also {
        press {
            flow.toggleBackup()
            flow.continueRemove()
            sendPin()
        }
    }

    private fun reset(version: AppletVersion) = FakeCard(version, fixedNfcNumber = "04a1").also {
        tap(it)
        press {
            flow.open(CardAction.FACTORY_RESET)
            flow.toggleBackup()
            flow.continueReset()
            CardFlow.RESET_WORD.forEach(flow::typeReset)
            flow.submitReset()
        }
    }

    private fun setUp(name: String = "") = FakeCard(
        V12_5, isSetUp = false, hasSeed = false, pinTries = 3, label = ByteArray(0), name = "new ${made++}",
    ).also {
        tap(it)
        press {
            flow.open(CardAction.SET_UP)
            repeat(2) {
                type("1234")
                flow.continueSetUp()
            }
            val puk = String(CharArray(flow.puk.length) { place -> flow.puk[place] })
            flow.continueSetUp()
            puk.forEach(flow.typedPuk::add)
            flow.continueSetUp()
            flow.name.type(name)
            if (name.isEmpty()) flow.skipName() else flow.continueSetUp()
        }
    }

    private fun afterWords(passphrase: Boolean) = press {
        flow.continueWords()
        if (passphrase) {
            repeat(2) {
                "TREZOR".forEach(flow.passphrase::add)
                flow.continuePassphrase()
            }
        } else {
            flow.noPassphrase()
        }
        flow.continueImport()
        sendPin()
    }

    private fun typeSeed(passphrase: Boolean) = menu(empty(), CardAction.IMPORT_SEED).also {
        press {
            flow.knowMaker()
            flow.chooseWordCount(12)
            repeat(12) { place ->
                val word = if (place == 11) "about" else "abandon"
                word.take(4).forEach(flow.words::add)
                flow.chooseWord(word)
            }
        }
        afterWords(passphrase)
    }

    private fun scanSeed(passphrase: Boolean) = menu(empty(), CardAction.IMPORT_SEED).also {
        press { flow.knowMaker() }
        press { flow.scanSeed() }
        scan()
        afterWords(passphrase)
    }

    private fun change() = menu(FakeCard(V12_5), CardAction.CHANGE_PIN).also {
        press {
            for (pin in listOf("1234", "5678", "5678")) {
                type(pin)
                flow.continueChange()
            }
        }
    }

    private fun unblock(version: AppletVersion) = FakeCard(version, pinTries = 0).also {
        tap(it)
        press {
            flow.open(CardAction.UNBLOCK_PIN)
            flow.continueUnblock()
            flow.choosePukMaker(PukMaker.OTHER_APP)
            "87654321".forEach(flow.typedPuk::add)
            flow.continueUnblock()
            if (version == V16) {
                repeat(2) {
                    type("5678")
                    flow.continueChange()
                }
            }
        }
    }

    val withCamera: Map<String, () -> FakeCard> = mapOf(
        "Import seed, scanned" to { scanSeed(passphrase = false) },
        "Import seed, scanned, with a passphrase" to { scanSeed(passphrase = true) },
    )

    val all: Map<String, () -> FakeCard> = mapOf(
        "Opening screen" to { FakeCard(V12_5) },
        "Check PIN" to { unlocked(FakeCard(V12_5)) },
        "Certificate, another tap" to {
            // Its own key: a finished check of another card must not count for it.
            FakeCard(V16, name = "not checked yet").also {
                it.answerWith = { command -> if (command == "CHALLENGE") 0x6F00 else null }
                tap(it)
                it.answerWith = { null }
                press(flow::checkMakerAgain)
            }
        },
        "Export wallet" to ::export,
        "Verify address" to ::verify,
        "Verify address, vault" to ::verifyInVault,
        "Sign transaction, read key" to ::readKey,
        "Sign transaction" to ::sign,
        "Sign transaction, vault" to ::signInVault,
        "Card name" to ::name,
        "Card name, check" to { lose(name(), "SET LABEL") },
        "Remove seed" to ::remove,
        "Remove seed, check" to { lose(remove(), "REMOVE") },
        "Factory reset, five taps" to { reset(V12_5) },
        "Factory reset, second tap" to { reset(V12_5).also(tap) },
        "Factory reset, one tap" to { reset(V16) },
        "Factory reset, check" to { lose(reset(V16), "RESET") },
        "Set up card" to { setUp() },
        "Set up card, with a name" to { setUp("Card 1") },
        "Set up card, check" to { lose(setUp(), "SETUP") },
        "Import seed, typed" to { typeSeed(passphrase = false) },
        "Import seed, typed, with a passphrase" to { typeSeed(passphrase = true) },
        "Import seed, check" to { lose(typeSeed(passphrase = false), "IMPORT") },
        "Import seed, compare" to {
            lose(typeSeed(passphrase = false), "IMPORT").also {
                tap(it)
                press(::sendPin)
            }
        },
        "Change PIN" to ::change,
        "Change PIN, check" to { lose(change(), "CHANGE") },
        "Change PIN, find the PIN" to {
            lose(change(), "CHANGE").also {
                tap(it)
                press {
                    flow.continueChange()
                    type("5678")
                    flow.submitPin()
                }
            }
        },
        "Unblock PIN" to { unblock(V12_5) },
        "Unblock PIN, new card" to { unblock(V16) },
        "Unblock PIN, check" to { lose(unblock(V12_5), "UNBLOCK") },
    ) + withCamera
}

/** From BIP129. */
private const val PUBLISHED_VAULT =
    "wsh(sortedmulti(2,[b7868815/48'/0'/0'/2']xpub6FA5rfxJc94K1kNtxRby1hoHwi7YDyTWwx1KUR3FwskaF6HzCbZMz3z" +
        "QwGnCqdiFeMTPV3YneTGS2YQPiuNYsSvtggWWMQpEJD4jXU7ZzEh/**,[eedff89a/48'/0'/0'/2']xpub6EhJvMneoLWAf8cuy" +
        "LBLQiKiwh89RAmqXEqYeFuaCEHdHwxSRfzLrUxKXEBap7nZSHAYP7Jfq6gZmucotNzpMQ9Sb1nTqerqW8hrtmx6Y6o/**))"
