// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.flow

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.selfcustody21.miftah21.about.OtherWork
import com.selfcustody21.miftah21.about.TestNotes
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.AddressKind
import com.selfcustody21.miftah21.bitcoin.AddressResult
import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.ApprovalResult
import com.selfcustody21.miftah21.bitcoin.BitcoinAddress
import com.selfcustody21.miftah21.bitcoin.ExportChoice
import com.selfcustody21.miftah21.bitcoin.PaymentCheck
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.PaymentResult
import com.selfcustody21.miftah21.bitcoin.Psbt
import com.selfcustody21.miftah21.bitcoin.PsbtResult
import com.selfcustody21.miftah21.bitcoin.QrSize
import com.selfcustody21.miftah21.bitcoin.QrType
import com.selfcustody21.miftah21.bitcoin.SavedVault
import com.selfcustody21.miftah21.bitcoin.SeedPhrase
import com.selfcustody21.miftah21.bitcoin.SignedInputs
import com.selfcustody21.miftah21.bitcoin.SignedPayment
import com.selfcustody21.miftah21.bitcoin.SigningWallet
import com.selfcustody21.miftah21.bitcoin.SingleKeys
import com.selfcustody21.miftah21.bitcoin.VaultDifference
import com.selfcustody21.miftah21.bitcoin.VaultKeys
import com.selfcustody21.miftah21.bitcoin.VaultResult
import com.selfcustody21.miftah21.bitcoin.VaultSearch
import com.selfcustody21.miftah21.bitcoin.WalletClaim
import com.selfcustody21.miftah21.bitcoin.WalletKey
import com.selfcustody21.miftah21.camera.QrFound
import com.selfcustody21.miftah21.camera.QrKind
import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardAction
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.CertificateCheck
import com.selfcustody21.miftah21.card.MakerQuestion
import com.selfcustody21.miftah21.card.question
import com.selfcustody21.miftah21.card.CardIdentity
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.CardTransport
import com.selfcustody21.miftah21.card.ChangeResult
import com.selfcustody21.miftah21.card.Erase
import com.selfcustody21.miftah21.card.EraseCheck
import com.selfcustody21.miftah21.card.ImportCheck
import com.selfcustody21.miftah21.card.LabelRules
import com.selfcustody21.miftah21.card.PinResult
import com.selfcustody21.miftah21.card.Puk
import com.selfcustody21.miftah21.card.ReadResult
import com.selfcustody21.miftah21.card.ResetCard
import com.selfcustody21.miftah21.card.ResetStop
import com.selfcustody21.miftah21.card.ResetTapResult
import com.selfcustody21.miftah21.card.ResetWay
import com.selfcustody21.miftah21.card.SatochipReader
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.card.SetUpResult
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.card.TapStep
import com.selfcustody21.miftah21.card.TapWatch
import com.selfcustody21.miftah21.card.UnblockResult
import com.selfcustody21.miftah21.card.UnblockWay
import com.selfcustody21.miftah21.card.menuFor
import com.selfcustody21.miftah21.saved.StoreProblem
import com.selfcustody21.miftah21.saved.StoreResult
import com.selfcustody21.miftah21.saved.VaultStore
import java.io.IOException
import kotlin.concurrent.thread

/** Where the user is. */
sealed interface Step {
    /**
     * The opening screen. [pinCheckStopped]: the app was left while a PIN was being checked.
     * [notKnown]: the app was left before it was known whether this happened to the last card.
     * [countStopped]: the app was left between the taps of a factory reset. Nothing was erased.
     * [isSignedGone]: the QR code of a signed payment was on the screen when the app was left. Nothing about the payment is kept.
     */
    data class FirstTap(
        override val problem: CardError? = null,
        val pinCheckStopped: Boolean = false,
        val notKnown: NotKnown? = null,
        val countStopped: Boolean = false,
        val isSignedGone: Boolean = false,
    ) : Step, WaitsForCard

    /** [opening] comes back after it, with its warnings. */
    data class Settings(val opening: FirstTap) : Step

    data class About(val settings: Settings) : Step

    /** The list of the licenses of other people's work. */
    data class Licenses(val about: About) : Step

    /** One license text. Null [work]: the license of Miftah21. */
    data class LicenseText(val about: About, val work: OtherWork?) : Step

    data class Overview(val card: CardOverview, val identity: CardIdentity) : Step

    /** What it means that the certificate belongs to another card. */
    data class ExplainRed(val overview: Overview) : Step

    data class EnterPin(
        val card: CardOverview,
        val identity: CardIdentity,
        val problem: PinProblem? = null,
        val task: PinTask = PinTask.ShowCard,
    ) : Step

    data class ConfirmLastTry(
        val card: CardOverview,
        val identity: CardIdentity,
        val task: PinTask = PinTask.ShowCard,
    ) : Step

    /**
     * Waiting for the same card. After a [problem] here, the PIN was not sent. Or [isPinRight]: the card accepted it, and
     * was lost while it was only read. A right PIN gives all tries back, so sending it again cannot use one.
     */
    data class PinTap(
        val card: CardOverview,
        val identity: CardIdentity,
        val lastTryConfirmed: Boolean,
        override val problem: CardError? = null,
        val task: PinTask = PinTask.ShowCard,
        val isPinRight: Boolean = false,
    ) : Step, WaitsForCard

    /** The tries left are not known. The same card must be read again, without any PIN. */
    data class CheckAgain(
        val identity: CardIdentity,
        val reason: Reason,
        override val problem: CardError? = null,
        /** An import goes on after this tap. */
        val task: PinTask? = null,
    ) : Step, WaitsForCard

    data class ChooseExport(val card: CardOverview, val identity: CardIdentity, val choice: ExportChoice) : Step

    /** Typing the account number or a custom path. What is typed is in [CardFlow.entry]. */
    data class EditExport(
        val card: CardOverview,
        val identity: CardIdentity,
        val choice: ExportChoice,
        val field: ExportField,
    ) : Step

    /** The result. The key itself is in [CardFlow.exported]. */
    data class ShowExport(val card: CardOverview, val identity: CardIdentity, val choice: ExportChoice) : Step

    /** Shows which seed will be removed. If two-factor confirmation is on, it only explains and stops. */
    data class ConfirmRemove(
        val card: CardOverview,
        val identity: CardIdentity,
        val hasBackup: Boolean = false,
    ) : Step

    /** The remove command was sent, but the result is not known. The next tap only reads the status. */
    data class CheckRemoved(
        val card: CardOverview,
        val identity: CardIdentity,
        override val problem: CardError? = null,
    ) : Step, WaitsForCard

    /** [card] is what the card says now. */
    data class RemoveResult(val outcome: RemoveOutcome, val card: CardOverview) : Step

    /** [now] has another identity than the card from [check], so nothing is known for sure. */
    data class RemoveNotSure(val now: CardOverview, val check: CheckRemoved) : Step

    /**
     * Explains the factory reset and asks about the backup. [noPuk] and [acceptsRisk] are only for a card
     * where [CardOverview.resetIsRisky].
     */
    data class ConfirmReset(
        val card: CardOverview,
        val identity: CardIdentity,
        val hasBackup: Boolean = false,
        val noPuk: Boolean = false,
        val acceptsRisk: Boolean = false,
    ) : Step {
        /** Without a seed on the card there is nothing to back up. */
        val canContinue: Boolean
            get() = card.version.resetWay != ResetWay.NOT_SUPPORTED && (hasBackup || !card.hasSeed) &&
                (!card.resetIsRisky || (noPuk && acceptsRisk))
    }

    /** The user types RESET. What is typed is in [CardFlow.resetWord]. */
    data class TypeReset(val confirmed: ConfirmReset) : Step

    /** Waiting for a reset tap. [done] is how many taps the card has counted. */
    data class ResetTap(
        val confirmed: ConfirmReset,
        val done: Int = 0,
        override val problem: CardError? = null,
    ) : Step, WaitsForCard

    /** The reset stopped. The next tap only reads the status, which also cancels the count. */
    data class CheckReset(
        val confirmed: ConfirmReset,
        val reason: ResetStop,
        val mayBeReset: Boolean,
        override val problem: CardError? = null,
    ) : Step, WaitsForCard

    /** [card] is what the card says now. [mayRefuseSetUp]: its PIN was locked before the reset. */
    data class ResetResult(
        val outcome: ResetOutcome,
        val card: CardOverview,
        val mayRefuseSetUp: Boolean = false,
    ) : Step

    /** [now] has another identity than the card from [check], so nothing is known for sure. */
    data class ResetNotSure(val now: CardOverview, val check: CheckReset) : Step

    /** [isDifferent]: the last two PINs were not the same. */
    data class ChoosePin(
        val card: CardOverview,
        val identity: CardIdentity,
        val isDifferent: Boolean = false,
    ) : Step

    data class RepeatPin(override val card: CardOverview, override val identity: CardIdentity) : SetUpStep

    /** The PUK itself is in [CardFlow.puk]. */
    data class ShowPuk(override val card: CardOverview, override val identity: CardIdentity) : SetUpStep

    data class RepeatPuk(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val isWrong: Boolean = false,
    ) : SetUpStep

    /** The PUK is confirmed. The card name is optional, and is in [CardFlow.name]. */
    data class NameNewCard(override val card: CardOverview, override val identity: CardIdentity) : SetUpStep

    /** After a [problem] here, the PIN and PUK were not sent. An empty [name] is not saved. */
    data class SetUpTap(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val problem: CardError? = null,
        val name: String = "",
    ) : SetUpStep, WaitsForCard

    /** The PIN and PUK were sent, but the result is not known. The next tap only reads the status. */
    data class CheckSetUp(
        override val card: CardOverview,
        override val identity: CardIdentity,
        override val problem: CardError? = null,
    ) : SetUpStep, WaitsForCard

    /** The card still says that it is new. Only the user can start another try. */
    data class SetUpStillNew(override val card: CardOverview, override val identity: CardIdentity) : SetUpStep

    /**
     * Nobody can say who made this card, so the user must know it. Before the words, or before the PIN of [task] when it was
     * only found out later. Then the seed is still in memory, and nothing was sent.
     */
    data class AskMaker(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val task: PinTask.ImportSeed? = null,
    ) : ImportStep {
        val question get() = checkNotNull(card.certificate.question)
    }

    data class ChooseWordCount(override val card: CardOverview, override val identity: CardIdentity) : ImportStep

    /** The camera is open. [isOther]: it is closed, because the QR code was not a seed. */
    data class ScanSeed(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val isOther: Boolean = false,
    ) : ImportStep, ScanStep {
        override val wanted get() = QrKind.SEED
        override val isScanning get() = !isOther
    }

    /** [place] counts from 0. [isFix]: this one word is changed, and then the list comes back. */
    data class TypeWord(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val count: Int,
        val place: Int,
        val isFix: Boolean = false,
    ) : ImportStep

    /** All words. [isWrong]: their checksum is wrong. */
    data class CheckWords(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val count: Int,
        val isWrong: Boolean = false,
    ) : ImportStep

    /** Also asks if there is one at all, but not when [isRepeat]. [isRepeat]: the second time. [isDifferent]: the last two were not the same. */
    data class TypePassphrase(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val count: Int,
        val isRepeat: Boolean = false,
        val isDifferent: Boolean = false,
    ) : ImportStep

    data class ConfirmFingerprint(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val count: Int,
        val fingerprint: String,
        val hasPassphrase: Boolean,
    ) : ImportStep

    /** The seed was sent, but the result is not known. The next tap only reads the status. */
    data class CheckImport(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val task: PinTask.ImportSeed,
        override val problem: CardError? = null,
    ) : ImportStep, WaitsForCard

    /** The card has no seed. Only the user can start another try. */
    data class NotImported(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val task: PinTask.ImportSeed,
    ) : ImportStep

    /** After [CheckImport], a card with another identity and no seed was tapped. */
    data class ImportNotSure(val now: CardOverview, val check: CheckImport) : ImportStep {
        override val card get() = check.card
        override val identity get() = check.identity
    }

    /** [identity] is null when the card has a new one that could not be read. */
    data class ImportResult(val outcome: ImportOutcome, val card: CardOverview, val identity: CardIdentity?) : Step

    /** [name]: only for a card that is set up. */
    data class SetUpDone(
        val outcome: SetUpOutcome,
        val card: CardOverview,
        val identity: CardIdentity,
        val name: SetUpName = SetUpName.NOT_ASKED,
    ) : Step

    /** The name itself is in [CardFlow.name]. */
    data class TypeName(val card: CardOverview, val identity: CardIdentity) : Step

    /** [card] has the name that the card itself gave back. */
    data class NameResult(val outcome: NameOutcome, val card: CardOverview, val identity: CardIdentity) : Step

    /** The PIN that the card has now. [hasNewPin]: the new one is typed already, only the old one was wrong. */
    data class TypeOldPin(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val problem: PinProblem? = null,
        val hasNewPin: Boolean = false,
    ) : ChangeStep

    /** [isUnblock]: this is for Unblock PIN, after the PUK, and not for Change PIN. */
    data class TypeNewPin(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val problem: NewPinProblem? = null,
        val isUnblock: Boolean = false,
    ) : ChangeStep

    data class RepeatNewPin(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val isUnblock: Boolean = false,
    ) : ChangeStep

    data class ConfirmLastChange(override val card: CardOverview, override val identity: CardIdentity) : ChangeStep

    /** After a [problem] here, the PIN was not changed. */
    data class ChangeTap(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val lastTryConfirmed: Boolean,
        override val problem: CardError? = null,
    ) : ChangeStep, WaitsForCard

    /** The PINs were sent, but the result is not known. The next tap only reads the tries. */
    data class CheckChange(val card: CardOverview, val identity: CardIdentity, override val problem: CardError? = null) : Step, WaitsForCard

    /** The old or the new PIN is right. [card] has the tries left now. [isNewWrong]: the card refused the new one. */
    data class ChangeNotSure(
        val card: CardOverview,
        val identity: CardIdentity,
        val isNewWrong: Boolean = false,
    ) : Step {
        /** With only one or two tries, trying both PINs could lock the card. */
        val hasFewTries get() = card.pinTriesLeft <= FEW_TRIES
    }

    /** Says what the PUK does on this version, before anything is typed. */
    data class ExplainUnblock(val card: CardOverview, val identity: CardIdentity) : Step

    /** [hasNewPin]: the new PIN is typed already, only the PUK was wrong. */
    data class TypePuk(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val isWrong: Boolean = false,
        val hasNewPin: Boolean = false,
    ) : ChangeStep

    data class ConfirmLastPuk(override val card: CardOverview, override val identity: CardIdentity) : ChangeStep

    /** After a [problem] here, the PUK was not sent. */
    data class UnblockTap(
        override val card: CardOverview,
        override val identity: CardIdentity,
        val lastTryConfirmed: Boolean,
        override val problem: CardError? = null,
    ) : ChangeStep, WaitsForCard

    /** The PUK was sent, but the result is not known. The next tap only reads the status. */
    data class CheckUnblock(val card: CardOverview, val identity: CardIdentity, override val problem: CardError? = null) : Step, WaitsForCard

    data class UnblockDone(val outcome: UnblockOutcome, val card: CardOverview, val identity: CardIdentity) : Step

    /** [isFound]: after a lost card, the card accepted the PIN that the user entered. */
    data class ChangeDone(val card: CardOverview, val identity: CardIdentity, val isFound: Boolean) : Step
}

private const val FEW_TRIES = 2

/** Something that may or may not have happened to the last card. */
enum class NotKnown { REMOVED, RESET, SET_UP, IMPORTED, PIN_CHANGED, NAMED, UNBLOCKED }

enum class UnblockOutcome {
    /** The PIN is not locked any more, and it is still the old one. */
    OLD_PIN,

    /** The card accepted the new PIN. */
    NEW_PIN,

    /** After a lost card: the PIN is still locked. */
    STILL_LOCKED,
}

enum class NameOutcome { SAVED, REMOVED, NOT_SAVED }

/** A tap screen. On every other screen a card is not used. */
interface WaitsForCard {
    /** Why the last tap here did not work. */
    val problem: CardError?
}

/** The old PIN or the PUK, and the new PIN, are kept in memory only while one of these steps is open. */
sealed interface ChangeStep : Step {
    val card: CardOverview
    val identity: CardIdentity
}

enum class NewPinProblem {
    /** The last two were not the same. */
    DIFFERENT,

    /** It is the PIN that the card already has. */
    SAME_AS_OLD,
}

/** The new PIN, and later the PUK and the card name, are kept in memory only while one of these steps is open. */
sealed interface SetUpStep : Step {
    val card: CardOverview
    val identity: CardIdentity
}

/** The words, passphrase or seed are kept in memory only while one of these steps, or the PIN for it, is open. */
sealed interface ImportStep : Step {
    val card: CardOverview
    val identity: CardIdentity
}

enum class ImportOutcome {
    DONE,

    /** The same card, but not the seed that was typed. */
    WRONG_SEED,

    /** The card was lost, and this one has another identity and another seed. It may be another card. */
    OTHER_SEED,

    /** It got a seed between the first tap and the import. Nothing was sent. */
    ALREADY_SEEDED,
}

enum class SetUpOutcome {
    DONE,

    /** The card was lost during set up, and now it says that it is set up. The PIN is not checked yet. */
    FOUND,
    PIN_NOT_ACCEPTED,
    REFUSED,
}

enum class ResetOutcome {
    RESET,

    /** Reset, and the same card has a new identity. */
    RESET_NEW_IDENTITY,

    /** The card is empty, but it has another identity and nothing proves that it is the first card. */
    EMPTY_NOT_CONFIRMED,

    /** All taps were done with another card than the first one. */
    ANOTHER_CARD_RESET,
    NOT_RESET,

    /** The card looked new before the reset too, and its last answer was lost. The status cannot tell. */
    CANNOT_SEE,
}

enum class RemoveOutcome {
    REMOVED,

    /** Removed, and the same card has a new identity. */
    REMOVED_NEW_IDENTITY,
    STILL_THERE,
}

/** What the PIN is for. The card forgets the PIN after every tap, so each task asks for it. */
sealed interface PinTask {
    data object ShowCard : PinTask

    data class Export(val choice: ExportChoice) : PinTask

    /** The user confirmed the backup of the seed with this [fingerprint]. */
    data class RemoveSeed(val fingerprint: String) : PinTask

    /** The user confirmed this [fingerprint]. The other values are for the way back. */
    data class ImportSeed(val fingerprint: String, val count: Int, val hasPassphrase: Boolean) : PinTask

    /** An import was cut off, and now the card has a seed. Is it the one with this [fingerprint]? */
    data class CompareSeed(val fingerprint: String, val isSameCard: Boolean) : PinTask

    data class VerifyAddress(val check: AddressCheck) : PinTask

    /** The first tap for a payment of a single wallet. Nothing is signed. */
    data class ReadKey(val psbt: Psbt, val claim: WalletClaim.Single) : PinTask

    /** After a lost card, exactly the same approved payment is signed again. */
    data class Sign(val review: Review) : PinTask

    /** An empty [name] removes the name. */
    data class SetName(val name: String) : PinTask

    /** A change of the PIN was cut off. Is this PIN the right one now? */
    data object FindPin : PinTask
}

enum class PinProblem {
    WRONG,

    /** The card refused the format. No try was used. */
    NOT_ACCEPTED,

    /** It was right, but the card was gone before the work was finished. Nothing on the card changed. */
    CARD_GONE,
}

enum class Reason {
    /** The certificate check was not finished. From v0.16 it needs no PIN. */
    MAKER_NOT_CHECKED,

    /** The PIN was sent, but no clear answer came back. */
    TRY_MAY_BE_USED,

    /** The PIN was wrong, and the card did not say how many tries are left. */
    WRONG_PIN,

    /** The PIN was right, but the card was gone before its details were read. */
    RIGHT_PIN_NOT_READ,

    /** The card asked for the PIN again. */
    PIN_ASKED_AGAIN,

    /** The PIN was right, but the card was gone before the remove command was sent. */
    NOT_REMOVED,

    /** The card holds another seed than the one the user confirmed. Nothing was removed. */
    OTHER_SEED,

    /** The PIN was right, but the card was gone before the seed was sent. */
    NOT_IMPORTED,

    /** The name was sent, but could not be read back. */
    NAME_NOT_SURE,
}

/** What the card is doing now. */
enum class Work(val usesPin: Boolean) {
    READING(usesPin = false),
    CHECKING_PIN(usesPin = true),
    EXPORTING(usesPin = true),
    SIGNING(usesPin = true),
    REMOVING(usesPin = true),
    RESETTING(usesPin = false),
    SETTING_UP(usesPin = false),
    IMPORTING(usesPin = true),
    CHANGING_PIN(usesPin = true),
    NAMING(usesPin = true),
    UNBLOCKING(usesPin = false),

    /** No card: Android asks for the fingerprint or screen lock, or the saved vaults are read or written. */
    SAVED_VAULTS(usesPin = false),
}

/**
 * Decides what happens after each tap and each button. No Android code here, so tests can run it
 * with a fake card.
 *
 * One PIN entry is sent at most once. It is kept for another tap only when it is certain that it was not sent, or when the
 * same card accepted it and was lost while it was only read. In every other case it is wiped.
 */
class CardFlow(
    private val reader: SatochipReader = SatochipReader(),
    start: Step = Step.FirstTap(),
    startKey: WalletKey? = null,
    /** Milliseconds, only to measure how long ago something was. The app gives one that also counts while the phone sleeps. */
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    /** Runs slow work, so the screen never waits for it. */
    private val inBackground: (() -> Unit) -> Unit = { thread(name = "Miftah21 search", block = it) },
    private val store: VaultStore? = null,
    /** Shows Android's own question for the fingerprint or screen lock. The answer comes to [onUnlocked]. */
    private val askUnlock: () -> Unit = {},
    startVaults: List<SavedVault>? = null,
    /** Not forgotten when the app is left. See [SignedInputs.ofThisApp]. */
    private val signedInputs: SignedInputs = SignedInputs(),
) {
    val pin = PinEntry()

    /** The new PIN, after it was typed the first time. */
    private val newPin = PinEntry()

    /** The old PIN, after it was typed. Not empty only while a [ChangeStep] is open. */
    private val oldPin = PinEntry()

    /** The new PUK. Not empty only while a [SetUpStep] is open. */
    val puk = PinEntry()

    /** The PUK that is being typed. */
    val typedPuk = PukEntry()

    /** The card name that is being typed. It counts in bytes, like on the card. */
    val name = NameEntry(LabelRules.MAX_BYTES, mayBeEmpty = true) { LabelRules.bytes(it).size }

    /** The seed words. Not empty only during an import. */
    val words = WordEntry()

    /** The passphrase that is being typed. */
    val passphrase = PinEntry(minLength = 1, maxLength = MAX_PASSPHRASE)

    /** The passphrase, after it was typed the first time. */
    private val firstPassphrase = PinEntry(minLength = 1, maxLength = MAX_PASSPHRASE)

    /** The seed that will be sent. Not empty only from [Step.ConfirmFingerprint] until the import is finished. */
    private var seed = ByteArray(0)

    /** The address that is being typed. It is not a secret, so it is always shown. */
    val typedAddress = PinEntry(MIN_ADDRESS, MAX_ADDRESS)

    /** The name for a saved vault that is being typed. */
    val vaultName = NameEntry(SavedVault.MAX_NAME, mayBeEmpty = false, SavedVault::lengthOf)

    /** The saved vaults. Once opened, they stay open until the app is left. Null: still locked. */
    var savedVaults: List<SavedVault>?
        get() = openVaults
        private set(value) {
            fitsNoSaved = null
            openVaults = value
        }
    private var openVaults by mutableStateOf(startVaults)

    /**
     * The payment that was compared with all saved vaults that are open now, and that fits none of them. Forgotten when they
     * change or are locked. The same payment after another scan is a new one.
     */
    private var fitsNoSaved: Psbt? by mutableStateOf(null)

    private fun mustSearch(psbt: Psbt) = !savedVaults.isNullOrEmpty() && fitsNoSaved !== psbt

    /** On [SignStep.AskVault]: the saved vaults are open, but nobody knows yet if one of them fits this payment. */
    val mustCompareFirst get() = (step as? SignStep.AskVault)?.let { mustSearch(it.psbt) } == true

    /** What waits for the fingerprint or screen lock. */
    private var vaultTask: VaultTask? = null
    private var askedAt = 0L

    /** Android's own question covers Miftah21 now, so Miftah21 is not really left. */
    val isAskingUnlock get() = synchronized(lock) { vaultTask != null }

    val hasSavedVaults get() = store?.hasSaved == true

    /** There are saved vaults, but the user did not unlock them. */
    val areVaultsLocked get() = hasSavedVaults && savedVaults == null

    /** Without a screen lock, nothing is saved. */
    val canSaveVaults get() = store?.hasScreenLock == true

    /** What is being typed in [Step.EditExport] or [AddressStep.EditAccount]. */
    val entry = ExportEntry()

    /** What is typed in [Step.TypeReset]. */
    var resetWord by mutableStateOf("")
        private set

    /** The exported key. Not null only while [Step.ShowExport] is open. */
    var exported: WalletKey? by mutableStateOf(startKey)
        private set

    /** The key is hidden until the user asks for it. */
    var isKeyShown by mutableStateOf(false)
        private set

    /** The keys of single wallets that were read since the app came to the front. The signing tap proves them again. */
    private val walletKeys = mutableListOf<Pair<CardIdentity, WalletKey>>()

    /** While the card signs. */
    var inputsSigned by mutableIntStateOf(0)
        private set

    private var currentStep: Step by mutableStateOf(start)

    /** For "Copy report info": the version of the last card that was read, and nothing else about it. In memory only. */
    @Volatile
    var lastVersion: AppletVersion? = null
        private set

    var step: Step
        get() = currentStep
        private set(wanted) {
            val value = withMakerQuestion(withoutRed(wanted))
            if (value !is SetUpStep) puk.clear()
            if (value !is Step.RepeatPuk && value !is Step.TypePuk) typedPuk.clear()
            if (value !is SetUpStep && value !is ChangeStep) newPin.clear()
            // On these screens they are typed again.
            val hasNewPin = (value as? Step.TypeOldPin)?.hasNewPin ?: (value as? Step.TypePuk)?.hasNewPin ?: true
            if (value is Step.TypeNewPin || !hasNewPin) newPin.clear()
            if (value !is ChangeStep || value is Step.TypeOldPin || value is Step.TypePuk) oldPin.clear()
            if (value !is Step.TypeName && value !is SetUpStep && value.pinTask !is PinTask.SetName) name.clear()
            if (value !is AddressStep.Type) typedAddress.clear()
            if (value !is SavedStep.Rename && value !is AddressStep.NameVault && value !is AddressStep.SaveConflict) vaultName.clear()
            if (!value.needsSeed) forgetSeed()
            currentStep = withRefusal(value)
        }

    /**
     * The only place that decides this, for every way: a card with a false certificate can only be unlocked and emptied.
     * What may have happened to it in the last tap is never hidden.
     */
    private fun withoutRed(wanted: Step): Step {
        val (card, identity) = when (wanted) {
            is Step.CheckSetUp, is Step.CheckImport, is Step.ImportNotSure -> return wanted
            is SetUpStep -> wanted.card to wanted.identity
            is ImportStep -> wanted.card to wanted.identity
            is SignStep -> wanted.card to wanted.identity
            is AddressStep -> wanted.card to wanted.identity
            is Step.ChoosePin -> wanted.card to wanted.identity
            is Step.SetUpDone -> wanted.card to wanted.identity
            is Step.ImportResult -> wanted.card to (wanted.identity ?: return wanted)
            is Step.ChooseExport -> wanted.card to wanted.identity
            is Step.EditExport -> wanted.card to wanted.identity
            is Step.ShowExport -> wanted.card to wanted.identity
            is Step.TypeName -> wanted.card to wanted.identity
            is Step.TypeOldPin -> wanted.card to wanted.identity
            is Step.ConfirmLastChange -> wanted.card to wanted.identity
            is Step.ChangeTap -> wanted.card to wanted.identity
            is Step.EnterPin -> if (wanted.task.isForRed) return wanted else wanted.card to wanted.identity
            is Step.ConfirmLastTry -> if (wanted.task.isForRed) return wanted else wanted.card to wanted.identity
            is Step.PinTap -> if (wanted.task.isForRed) return wanted else wanted.card to wanted.identity
            else -> return wanted
        }
        if (!card.isRed) return wanted
        pin.clear()
        forgetKey()
        return Step.Overview(card, identity)
    }

    /** Which PIN is right, and which seed is on the card, may be found out for every card. */
    private val PinTask.isForRed
        get() = this == PinTask.ShowCard || this == PinTask.FindPin || this is PinTask.RemoveSeed || this is PinTask.CompareSeed

    /** What the user said yes to: this card, with this result. Only for one import. */
    private var agreedMaker: Pair<CardIdentity, MakerQuestion>? = null

    private fun agreedFor(card: CardIdentity) = agreedMaker?.takeIf { it.first.isSameCardAs(card) }?.second

    /** Before the words, and again before the PIN: a later tap may have found it out. */
    private fun withMakerQuestion(wanted: Step): Step {
        val (card, identity) = when (wanted) {
            is Step.ChooseWordCount -> wanted.card to wanted.identity
            is Step.EnterPin -> if (wanted.task is PinTask.ImportSeed) wanted.card to wanted.identity else return wanted
            else -> return wanted
        }
        // Not every page knows the result of an earlier tap.
        val certificate = card.certificate ?: reader.knownCertificate(identity)
        val question = certificate.question
        if (question == null || question == agreedFor(identity)) return wanted
        return Step.AskMaker(card.copy(certificate = certificate), identity, (wanted as? Step.EnterPin)?.task as? PinTask.ImportSeed)
    }

    /**
     * Payments that came with a vault that only looks right, and what was wrong with it. Until the right vault is scanned,
     * or the app is left, none of them can be signed without its vault, whichever way the user takes.
     */
    private val refusals = mutableMapOf<List<Byte>, PaymentProblem?>()

    private val Psbt.id get() = transaction.hash.toList()

    private fun withRefusal(value: Step): Step {
        if (value is SignStep.Summary && value.review.payment.wallet.vault != null) {
            refusals.remove(value.review.approval.payment.psbt.id)
        }
        if (value is SignStep.ShowVault && value.wallet.differences.isNotEmpty()) {
            refusals.putIfAbsent(value.psbt.id, PaymentProblem.DIFFERENT_VAULT)
        }
        if (value is SignStep.AskVault) {
            if (!value.canGoWithout) refusals.putIfAbsent(value.psbt.id, value.problem)
            if (value.psbt.id in refusals) return value.copy(problem = value.problem ?: refusals[value.psbt.id], canGoWithout = false)
        }
        // Nothing is signed without the vault while a saved one could still tell that something is wrong.
        if (value is SignStep.Check && value.wallet.isUnknown && (areVaultsLocked || value.psbt.id in refusals)) {
            val canGoWithout = value.psbt.id !in refusals
            return SignStep.AskVault(value.card, value.identity, value.psbt, refusals[value.psbt.id], canGoWithout)
        }
        // The only place that decides this, for every way to a payment without its vault.
        if (value is SignStep.Check && value.wallet.isUnknown && mustSearch(value.psbt)) {
            return SignStep.FindVault(value.card, value.identity, value.psbt)
        }
        return value
    }

    /** Not null while a card is being used. The user can only wait. */
    var work: Work? by mutableStateOf(null)
        private set

    /** Goes up when a tap is finished: the card has answered, or it is lost. Only then it may be taken away. */
    var tapsFinished by mutableIntStateOf(0)
        private set

    private var lastTapFinished: Long? = null

    /** Goes up when a card was found on a screen that does not use it, so the user can be told why nothing happens. */
    var cardsNotNeeded by mutableIntStateOf(0)
        private set

    /** What the PIN of this step is for. */
    private val Step.pinTask: PinTask?
        get() = when (this) {
            is Step.EnterPin -> task
            is Step.ConfirmLastTry -> task
            is Step.PinTap -> task
            is Step.CheckAgain -> task
            else -> null
        }

    private val Step.needsSeed get() = this is ImportStep || pinTask is PinTask.ImportSeed

    private fun forgetSeed() {
        words.clear()
        passphrase.clear()
        firstPassphrase.clear()
        seed.fill(0)
        seed = ByteArray(0)
        agreedMaker = null
    }

    private val lock = Any()

    /** Changes when the app goes to the background, so an answer that comes later is ignored. */
    private var visit = 0

    /** What the card does now, only while a card is used. */
    var tapStep: TapStep? by mutableStateOf(null)
        private set

    init {
        reader.watch = object : TapWatch {
            override fun onStart(step: TapStep) {
                tapStep = step
            }

            override fun onEnd(step: TapStep, milliseconds: Long, isDone: Boolean) = TestNotes.add(step, milliseconds, isDone)
        }
    }

    /**
     * A card was found. Runs on the NFC thread. Null means another kind of card. True when the tap failed: then the card
     * must be taken away before it is used again.
     */
    fun onCard(transport: CardTransport?): Boolean {
        val current: Step
        val currentVisit: Int
        var pinCopy: ByteArray? = null
        var pukCopy: ByteArray? = null
        var newPinCopy: ByteArray? = null
        var seedCopy: ByteArray? = null
        synchronized(lock) {
            if (work != null) return false
            current = step
            if (current !is WaitsForCard) {
                // While a card is lifted, the phone can find it once more. The result is already on the screen.
                val isSameTap = lastTapFinished?.let { clock() - it < SAME_TAP_MS } ?: false
                if (!isSameTap) cardsNotNeeded++
                return false
            }
            work = when (current) {
                is Step.FirstTap, is Step.CheckAgain, is Step.CheckRemoved, is Step.CheckReset,
                is Step.CheckSetUp, is Step.CheckImport, is Step.CheckChange,
                is Step.CheckUnblock,
                -> Work.READING
                is Step.ChangeTap -> {
                    pinCopy = oldPin.copy()
                    newPinCopy = newPin.copy()
                    Work.CHANGING_PIN
                }
                is Step.SetUpTap -> {
                    pinCopy = newPin.copy()
                    pukCopy = puk.copy()
                    Work.SETTING_UP
                }
                is Step.UnblockTap -> {
                    pukCopy = oldPin.copy()
                    if (current.card.version.unblockWay == UnblockWay.NEW_PIN) newPinCopy = newPin.copy()
                    Work.UNBLOCKING
                }
                is Step.ResetTap -> Work.RESETTING
                is Step.PinTap -> {
                    pinCopy = pin.copy()
                    when (current.task) {
                        PinTask.ShowCard, PinTask.FindPin, is PinTask.CompareSeed -> Work.CHECKING_PIN
                        is PinTask.ImportSeed -> {
                            seedCopy = seed.copyOf()
                            Work.IMPORTING
                        }
                        is PinTask.Export, is PinTask.VerifyAddress, is PinTask.ReadKey -> Work.EXPORTING
                        is PinTask.Sign -> {
                            inputsSigned = 0
                            Work.SIGNING
                        }
                        is PinTask.RemoveSeed -> Work.REMOVING
                        is PinTask.SetName -> Work.NAMING
                    }
                }
                else -> return false
            }
            currentVisit = visit
            tapStep = null
        }
        TestNotes.startTap()
        val watched = transport?.let(::WatchedCard)
        var key: WalletKey? = null
        val next = try {
            nextStep(current, watched, pinCopy, pukCopy, newPinCopy, seedCopy) { key = it }
        } catch (_: RuntimeException) {
            // Android hides an error on this thread, and the screen would wait forever. What the card did is not known.
            listOf(pinCopy, pukCopy, newPinCopy, seedCopy).forEach { it?.fill(0) }
            openingAfter(current, workOf(currentVisit)).copy(problem = CardError.BAD_REPLY, isSignedGone = false)
        }
        synchronized(lock) {
            if (visit != currentVisit) {
                key?.clear()
                return false
            }
            exported = key
            if (next !is Step.PinTap && next !is Step.ConfirmLastTry) pin.clear()
            step = next
            work = null
            lastTapFinished = clock()
            tapsFinished++
            startWork(step)
        }
        return watched?.isLost == true || (next as? WaitsForCard)?.problem != null
    }

    /** Remembers if the card was lost at any time. */
    private class WatchedCard(private val card: CardTransport) : CardTransport by card {
        var isLost = false
            private set

        override fun transceive(command: ByteArray): ByteArray = try {
            card.transceive(command)
        } catch (e: IOException) {
            isLost = true
            throw e
        }
    }

    /** What the phone does by itself on this step, without the card. */
    private fun startWork(next: Step) {
        if (next is AddressStep.Search) search(next)
        if (next is AddressStep.Look) look(next)
        if (next is SignStep.Working) run(next)
    }

    private fun workOf(currentVisit: Int): Work? = synchronized(lock) { work.takeIf { visit == currentVisit } }

    private fun nextStep(
        current: Step,
        transport: CardTransport?,
        pinCopy: ByteArray?,
        pukCopy: ByteArray?,
        newPinCopy: ByteArray?,
        seedCopy: ByteArray?,
        onKey: (WalletKey) -> Unit,
    ): Step = when (current) {
        is Step.PinTap -> afterPin(current, transport, pinCopy!!, seedCopy, onKey)
        is Step.CheckAgain -> when (val result = read(transport, current.identity)) {
            is ReadResult.Card -> afterCheckAgain(current.task, result)
            is ReadResult.Failed -> current.copy(problem = result.error)
        }
        is Step.CheckImport -> checkImport(current, transport)
        is Step.CheckRemoved -> checkRemoved(current, transport)
        is Step.ResetTap -> resetTap(current, transport)
        is Step.CheckReset -> checkReset(current, transport)
        is Step.SetUpTap -> setUpTap(current, transport, pinCopy!!, pukCopy!!)
        is Step.CheckSetUp -> checkSetUp(current, transport)
        is Step.ChangeTap -> changeTap(current, transport, pinCopy!!, newPinCopy!!)
        is Step.UnblockTap -> unblockTap(current, transport, pukCopy!!, newPinCopy)
        is Step.CheckUnblock -> when (val result = read(transport, current.identity)) {
            is ReadResult.Card -> afterCheckUnblock(result.overview, result.identity)
            is ReadResult.Failed -> current.copy(problem = result.error)
        }
        is Step.CheckChange -> when (val result = read(transport, current.identity)) {
            is ReadResult.Card -> changeNotSure(result.overview, result.identity)
            is ReadResult.Failed -> current.copy(problem = result.error)
        }
        else -> when (val result = read(transport, null)) {
            is ReadResult.Card -> Step.Overview(result.overview, result.identity)
            is ReadResult.Failed ->
                (current as? Step.FirstTap ?: Step.FirstTap()).copy(
                    problem = result.error, pinCheckStopped = false, isSignedGone = false,
                )
        }
    }

    private fun read(transport: CardTransport?, expected: CardIdentity?): ReadResult =
        if (transport == null) {
            ReadResult.Failed(CardError.NOT_SATOCHIP)
        } else {
            reader.read(transport, expected).also { if (it is ReadResult.Card) lastVersion = it.overview.version }
        }

    private fun changeTap(tap: Step.ChangeTap, transport: CardTransport?, old: ByteArray, new: ByteArray): Step {
        if (transport == null) {
            old.fill(0)
            new.fill(0)
            return tap.copy(problem = CardError.NOT_SATOCHIP)
        }
        val (card, identity) = tap
        return when (val result = reader.changePin(transport, identity, old, new, tap.lastTryConfirmed)) {
            is ChangeResult.Done -> Step.ChangeDone(result.overview, identity, isFound = false)
            is ChangeResult.NewNotAccepted -> changeNotSure(result.overview, identity, isNewWrong = true)
            is ChangeResult.WrongOld -> when (val left = result.triesLeft) {
                null -> Step.CheckAgain(identity, Reason.WRONG_PIN)
                0 -> Step.Overview(card.copy(pinTriesLeft = 0), identity)
                else -> Step.TypeOldPin(card.copy(pinTriesLeft = left), identity, PinProblem.WRONG, hasNewPin = true)
            }
            ChangeResult.Refused -> Step.TypeOldPin(card, identity, PinProblem.NOT_ACCEPTED)
            ChangeResult.Locked -> Step.Overview(card.copy(pinTriesLeft = 0), identity)
            ChangeResult.ConfirmLastTry -> Step.ConfirmLastChange(card.copy(pinTriesLeft = 1), identity)
            ChangeResult.Unknown -> Step.CheckChange(card, identity)
            is ChangeResult.NotSent -> tap.copy(problem = result.error)
            is ChangeResult.FalseCertificate -> red(card, identity, result.pinTriesLeft)
            ChangeResult.MayHaveUsedATry -> Step.CheckAgain(identity, Reason.TRY_MAY_BE_USED)
        }
    }

    private fun red(card: CardOverview, identity: CardIdentity, pinTriesLeft: Int) =
        Step.Overview(card.copy(certificate = CertificateCheck.Mismatch, pinTriesLeft = pinTriesLeft), identity)

    private fun unblockTap(tap: Step.UnblockTap, transport: CardTransport?, puk: ByteArray, new: ByteArray?): Step {
        if (transport == null) {
            puk.fill(0)
            new?.fill(0)
            return tap.copy(problem = CardError.NOT_SATOCHIP)
        }
        val (card, identity) = tap
        return when (val result = reader.unblock(transport, identity, puk, new, tap.lastTryConfirmed)) {
            is UnblockResult.OldPinWorks -> Step.UnblockDone(UnblockOutcome.OLD_PIN, result.overview, identity)
            is UnblockResult.NewPin -> when (val change = result.change) {
                is ChangeResult.Done -> Step.UnblockDone(UnblockOutcome.NEW_PIN, change.overview, identity)
                is ChangeResult.NewNotAccepted -> changeNotSure(change.overview, identity, isNewWrong = true)
                else -> Step.CheckUnblock(card, identity)
            }
            is UnblockResult.WrongPuk -> when (val left = result.triesLeft) {
                null -> Step.CheckUnblock(card, identity)
                0 -> Step.Overview(card.copy(pukTriesLeft = 0), identity)
                else -> Step.TypePuk(card.copy(pukTriesLeft = left), identity, isWrong = true, hasNewPin = new != null)
            }
            UnblockResult.PukLocked -> Step.Overview(card.copy(pukTriesLeft = 0), identity)
            UnblockResult.ConfirmLastTry -> Step.ConfirmLastPuk(card.copy(pukTriesLeft = 1), identity)
            is UnblockResult.NotLocked -> Step.Overview(result.overview, identity)
            UnblockResult.Unknown -> Step.CheckUnblock(card, identity)
            is UnblockResult.NotSent -> tap.copy(problem = result.error)
        }
    }

    /** The status shows if the PIN is still locked. On newer cards it cannot show which PIN is right now. */
    private fun afterCheckUnblock(card: CardOverview, identity: CardIdentity): Step = when {
        !card.isSetUp -> Step.Overview(card, identity)
        card.pinTriesLeft == 0 -> Step.UnblockDone(UnblockOutcome.STILL_LOCKED, card, identity)
        card.version.unblockWay == UnblockWay.NEW_PIN -> changeNotSure(card, identity)
        else -> Step.UnblockDone(UnblockOutcome.OLD_PIN, card, identity)
    }

    /** A locked or an empty card has no PIN to look for. */
    private fun changeNotSure(card: CardOverview, identity: CardIdentity, isNewWrong: Boolean = false): Step =
        if (card.isSetUp && card.pinTriesLeft > 0) {
            Step.ChangeNotSure(card, identity, isNewWrong)
        } else {
            Step.Overview(card, identity)
        }

    /** An import, or the check of one, goes on with the PIN. The user need not type all words again. */
    private fun afterCheckAgain(task: PinTask?, result: ReadResult.Card): Step {
        if (task == PinTask.FindPin) return changeNotSure(result.overview, result.identity)
        val canGoOn = when (task) {
            is PinTask.ImportSeed -> !result.overview.hasSeed
            is PinTask.CompareSeed -> result.overview.hasSeed
            is PinTask.ReadKey, is PinTask.Sign, is PinTask.VerifyAddress, is PinTask.Export -> result.overview.hasSeed
            is PinTask.SetName -> true
            else -> false
        }
        return if (task != null && canGoOn && result.overview.canEnterPin) {
            Step.EnterPin(result.overview, result.identity, task = task)
        } else {
            Step.Overview(result.overview, result.identity)
        }
    }

    private fun checkImport(current: Step.CheckImport, transport: CardTransport?): Step {
        if (transport == null) return current.copy(problem = CardError.NOT_SATOCHIP)
        return when (val result = reader.readAfterImport(transport, current.identity, current.card.version)) {
            is ImportCheck.Failed -> current.copy(problem = result.error)
            is ImportCheck.Read -> when {
                // Only the fingerprint can tell which seed it is, and that needs the PIN.
                result.overview.hasSeed -> {
                    val compare = PinTask.CompareSeed(current.task.fingerprint, result.isSameCard)
                    if (result.overview.canEnterPin) {
                        Step.EnterPin(result.overview, result.identity, task = compare)
                    } else {
                        Step.Overview(result.overview, result.identity)
                    }
                }
                result.isSameCard -> Step.NotImported(result.overview, result.identity, current.task)
                else -> Step.ImportNotSure(result.overview, current.copy(problem = null))
            }
        }
    }

    private fun checkRemoved(current: Step.CheckRemoved, transport: CardTransport?): Step {
        if (transport == null) return current.copy(problem = CardError.NOT_SATOCHIP)
        return when (val result = reader.checkErased(transport, current.identity, current.card.version)) {
            is EraseCheck.Erased -> Step.RemoveResult(RemoveOutcome.REMOVED, result.overview)
            is EraseCheck.NotErased -> Step.RemoveResult(RemoveOutcome.STILL_THERE, result.overview)
            is EraseCheck.NotSure -> Step.RemoveNotSure(result.overview, current.copy(problem = null))
            is EraseCheck.Failed -> current.copy(problem = result.error)
        }
    }

    private fun setUpTap(tap: Step.SetUpTap, transport: CardTransport?, pin: ByteArray, puk: ByteArray): Step {
        if (transport == null) {
            pin.fill(0)
            puk.fill(0)
            return tap.copy(problem = CardError.NOT_SATOCHIP)
        }
        val identity = tap.identity
        return when (val result = reader.setUp(transport, identity, pin, puk, tap.name)) {
            is SetUpResult.Done -> Step.SetUpDone(SetUpOutcome.DONE, result.overview, identity, result.name)
            is SetUpResult.PinNotAccepted -> Step.SetUpDone(SetUpOutcome.PIN_NOT_ACCEPTED, result.overview, identity)
            is SetUpResult.Refused -> Step.SetUpDone(SetUpOutcome.REFUSED, result.overview, identity)
            is SetUpResult.AlreadySetUp -> Step.Overview(result.overview, identity)
            SetUpResult.Unknown -> Step.CheckSetUp(tap.card, identity)
            is SetUpResult.NotSent -> tap.copy(problem = result.error)
            is SetUpResult.FalseCertificate -> Step.Overview(result.overview, identity)
        }
    }

    private fun checkSetUp(current: Step.CheckSetUp, transport: CardTransport?): Step =
        when (val result = read(transport, current.identity)) {
            is ReadResult.Card ->
                if (result.overview.isSetUp) {
                    // The card takes a name only after the right PIN, and that did not happen yet.
                    val named = if (name.name.isEmpty()) SetUpName.NOT_ASKED else SetUpName.NOT_SAVED
                    Step.SetUpDone(SetUpOutcome.FOUND, result.overview, current.identity, named)
                } else {
                    Step.SetUpStillNew(result.overview, current.identity)
                }
            is ReadResult.Failed -> current.copy(problem = result.error)
        }

    private fun resetTap(tap: Step.ResetTap, transport: CardTransport?): Step {
        if (transport == null) return tap.copy(problem = CardError.NOT_SATOCHIP)
        val (card, identity) = tap.confirmed
        val taps = card.version.resetWay.taps
        val result = if (card.version.resetWay == ResetWay.ONE_TAP) {
            reader.reset(transport, identity)
        } else {
            reader.countReset(transport, identity, card.version, left = taps - tap.done - 1)
        }
        return when (result) {
            ResetTapResult.Counted -> tap.copy(done = tap.done + 1, problem = null)
            is ResetTapResult.Done -> Step.ResetResult(
                when (result.whose) {
                    ResetCard.SAME -> ResetOutcome.RESET
                    ResetCard.NEW_IDENTITY -> ResetOutcome.RESET_NEW_IDENTITY
                    ResetCard.NOT_CONFIRMED -> ResetOutcome.EMPTY_NOT_CONFIRMED
                    ResetCard.ANOTHER -> ResetOutcome.ANOTHER_CARD_RESET
                },
                result.overview,
                mayRefuseSetUp = card.resetIsRisky && result.whose != ResetCard.ANOTHER,
            )
            is ResetTapResult.NotReset -> Step.ResetResult(ResetOutcome.NOT_RESET, result.overview)
            is ResetTapResult.Stopped -> Step.CheckReset(tap.confirmed, result.reason, result.mayBeReset)
            is ResetTapResult.NotSent -> tap.copy(problem = result.error)
        }
    }

    private fun checkReset(current: Step.CheckReset, transport: CardTransport?): Step {
        if (transport == null) return current.copy(problem = CardError.NOT_SATOCHIP)
        val (card, identity) = current.confirmed
        val result =
            reader.checkErased(transport, identity, card.version, Erase.EVERYTHING, current.mayBeReset)
        return when (result) {
            // It looked the same before the reset, so this status proves nothing.
            is EraseCheck.Erased -> if (card.isNew) {
                Step.ResetResult(ResetOutcome.CANNOT_SEE, result.overview)
            } else {
                Step.ResetResult(ResetOutcome.RESET, result.overview, mayRefuseSetUp = card.resetIsRisky)
            }
            is EraseCheck.NotErased -> Step.ResetResult(ResetOutcome.NOT_RESET, result.overview)
            is EraseCheck.NotSure -> Step.ResetNotSure(result.overview, current.copy(problem = null))
            is EraseCheck.Failed -> current.copy(problem = result.error)
        }
    }

    private fun afterPin(
        tap: Step.PinTap,
        transport: CardTransport?,
        pinCopy: ByteArray,
        seedCopy: ByteArray?,
        onKey: (WalletKey) -> Unit,
    ): Step {
        val card = tap.card
        val identity = tap.identity
        if (transport == null) {
            pinCopy.fill(0)
            seedCopy?.fill(0)
            return tap.copy(problem = CardError.NOT_SATOCHIP)
        }
        val task = tap.task
        val result = when (task) {
            PinTask.ShowCard, PinTask.FindPin, is PinTask.CompareSeed ->
                reader.enterPin(transport, identity, pinCopy, tap.lastTryConfirmed)
            is PinTask.Export ->
                reader.exportWallet(transport, identity, pinCopy, task.choice.path, tap.lastTryConfirmed)
            is PinTask.ReadKey -> {
                val path = task.claim.type.path(task.claim.account)
                reader.readOwnKey(transport, identity, pinCopy, path, card.masterFingerprint, tap.lastTryConfirmed)
            }
            is PinTask.VerifyAddress -> when (val wallet = task.check.wallet) {
                is AddressWallet.Single -> {
                    val path = typeFor(task.check).path(wallet.account)
                    reader.readOwnKey(transport, identity, pinCopy, path, card.masterFingerprint, tap.lastTryConfirmed)
                }
                is AddressWallet.Shared ->
                    reader.findInVault(transport, identity, pinCopy, wallet.vault, tap.lastTryConfirmed)
                AddressWallet.Automatic -> error("No wallet was chosen")
            }
            is PinTask.Sign -> reader.sign(
                transport, identity, pinCopy, task.review.approval, tap.lastTryConfirmed,
                // Before the first hash: if the card is lost, a signature may already exist.
                onStart = { signedInputs.remember(task.review.payment) },
                onSigned = { inputsSigned = it },
            )
            is PinTask.SetName -> reader.setName(transport, identity, pinCopy, task.name, tap.lastTryConfirmed)
            is PinTask.RemoveSeed ->
                reader.removeSeed(transport, identity, pinCopy, task.fingerprint, tap.lastTryConfirmed)
            is PinTask.ImportSeed ->
                reader.importSeed(
                    transport, identity, pinCopy, seedCopy!!, task.fingerprint, tap.lastTryConfirmed, agreedTo = agreedFor(identity),
                )
        }
        return when (result) {
            is PinResult.Accepted -> when (task) {
                is PinTask.CompareSeed -> compareSeed(task, result.overview, identity)
                PinTask.FindPin -> Step.ChangeDone(result.overview, identity, isFound = true)
                else -> Step.Overview(result.overview, identity)
            }
            is PinResult.Named -> Step.NameResult(
                if (result.label == null) NameOutcome.REMOVED else NameOutcome.SAVED,
                card.copy(label = result.label, pinTriesLeft = result.pinTriesLeft),
                identity,
            )
            is PinResult.NotNamed -> Step.NameResult(
                NameOutcome.NOT_SAVED, card.copy(label = result.label, pinTriesLeft = result.pinTriesLeft), identity,
            )
            PinResult.MayBeNamed -> Step.CheckAgain(identity, Reason.NAME_NOT_SURE)
            is PinResult.Imported -> Step.ImportResult(ImportOutcome.DONE, result.overview, result.identity)
            is PinResult.WrongSeed -> Step.ImportResult(ImportOutcome.WRONG_SEED, result.overview, result.identity)
            is PinResult.AlreadySeeded -> Step.ImportResult(ImportOutcome.ALREADY_SEEDED, result.overview, identity)
            is PinResult.FalseCertificate -> red(card, identity, result.pinTriesLeft)
            is PinResult.AskMaker -> Step.AskMaker(
                card.copy(certificate = result.certificate, pinTriesLeft = result.pinTriesLeft), identity, task as PinTask.ImportSeed,
            )
            is PinResult.NotImported -> Step.NotImported(result.overview, identity, task as PinTask.ImportSeed)
            PinResult.MayBeImported -> Step.CheckImport(card, identity, task as PinTask.ImportSeed)
            is PinResult.Exported -> {
                val now = card.copy(
                    pinTriesLeft = result.pinTriesLeft,
                    masterFingerprint = result.key.fingerprint.uppercase(),
                    pinEntered = true,
                )
                remember(identity, result.key)
                when (task) {
                    is PinTask.VerifyAddress -> startSearch(now, identity, task, result.key)
                    is PinTask.ReadKey -> {
                        val wallet = SigningWallet.of(task.claim.type, result.key)
                        result.key.clear()
                        if (wallet == null) Step.CheckAgain(identity, Reason.RIGHT_PIN_NOT_READ, task = task)
                        else SignStep.Check(now, identity, task.psbt, wallet)
                    }
                    else -> {
                        onKey(result.key)
                        Step.ShowExport(now, identity, (task as PinTask.Export).choice)
                    }
                }
            }
            is PinResult.VaultRead -> {
                val now = card.copy(
                    pinTriesLeft = result.pinTriesLeft, masterFingerprint = result.fingerprint.uppercase(),
                )
                val check = (task as PinTask.VerifyAddress).check
                val wallet = check.wallet as AddressWallet.Shared
                if (result.paths == null) {
                    AddressStep.NotInVault(now, identity, wallet, check, isFound = check.from is AddressStep.InVault)
                } else {
                    AddressStep.Search(now, identity, check, VaultKeys(wallet.vault), result.paths)
                }
            }
            is PinResult.Signed -> {
                val review = (task as PinTask.Sign).review
                val now = card.copy(
                    pinTriesLeft = result.pinTriesLeft,
                    masterFingerprint = review.fingerprint.uppercase(),
                    pinEntered = true,
                )
                SignStep.CheckSigned(now, identity, review, result.signatures)
            }
            is PinResult.NotSigned ->
                SignStep.Refused(card.copy(pinTriesLeft = result.pinTriesLeft), identity, result.reason)
            is PinResult.Removed -> Step.RemoveResult(
                if (result.identityChanged) RemoveOutcome.REMOVED_NEW_IDENTITY else RemoveOutcome.REMOVED,
                result.overview,
            )
            is PinResult.NotRemoved -> Step.RemoveResult(RemoveOutcome.STILL_THERE, result.overview)
            PinResult.MayBeRemoved -> Step.CheckRemoved(card, identity)
            PinResult.TwoFactorOn -> Step.ConfirmRemove(card.copy(has2FA = true), identity)
            PinResult.OtherSeed -> Step.CheckAgain(identity, Reason.OTHER_SEED)
            is PinResult.Wrong -> when (val left = result.triesLeft) {
                null -> Step.CheckAgain(identity, Reason.WRONG_PIN, task = task)
                0 -> Step.Overview(card.copy(pinTriesLeft = 0), identity)
                // First show the tries again. Few of them change the advice.
                else -> if (task == PinTask.FindPin) {
                    Step.ChangeNotSure(card.copy(pinTriesLeft = left), identity, isNewWrong = true)
                } else Step.EnterPin(card.copy(pinTriesLeft = left), identity, PinProblem.WRONG, task)
            }
            PinResult.Locked -> Step.Overview(card.copy(pinTriesLeft = 0), identity)
            PinResult.Invalid -> Step.EnterPin(card, identity, PinProblem.NOT_ACCEPTED, task)
            PinResult.ConfirmLastTry -> Step.ConfirmLastTry(card.copy(pinTriesLeft = 1), identity, task)
            PinResult.MayHaveUsedATry -> Step.CheckAgain(identity, Reason.TRY_MAY_BE_USED, task = task)
            is PinResult.NotRead -> if (task == PinTask.FindPin) {
                // Not sure yet. The next tap only reads the tries.
                Step.CheckChange(card, identity)
            } else if (task.onlyReads) {
                // The same screen, and the same PIN: this card just accepted it.
                tap.copy(problem = result.error, isPinRight = true)
            } else if (task is PinTask.Sign) {
                // After a right PIN all tries are back, so no other tap is needed first.
                Step.EnterPin(card, identity, PinProblem.CARD_GONE, task)
            } else Step.CheckAgain(
                identity,
                when (task) {
                    is PinTask.RemoveSeed -> Reason.NOT_REMOVED
                    is PinTask.ImportSeed -> Reason.NOT_IMPORTED
                    else -> Reason.RIGHT_PIN_NOT_READ
                },
                task = task,
            )
            is PinResult.Failed ->
                if (result.error == CardError.PIN_NEEDED) {
                    Step.CheckAgain(identity, Reason.PIN_ASKED_AGAIN, task = task)
                } else {
                    // Stopped before the PIN was sent, so the same entry can wait for the next tap.
                    tap.copy(problem = result.error)
                }
        }
    }

    /** Nothing on the card changes, and nothing is signed. */
    private val PinTask.onlyReads
        get() = this is PinTask.VerifyAddress || this is PinTask.ReadKey || this is PinTask.Export ||
            this is PinTask.CompareSeed || this == PinTask.ShowCard

    private fun typeFor(check: AddressCheck) = SingleKeys.typeFor(check.address.kind)!!

    private fun startSearch(card: CardOverview, identity: CardIdentity, task: PinTask.VerifyAddress, key: WalletKey): Step {
        val node = key.node
        val path = key.path
        key.clear()
        if (node == null) return Step.CheckAgain(identity, Reason.RIGHT_PIN_NOT_READ, task = task)
        return AddressStep.Search(card, identity, task.check, SingleKeys(typeFor(task.check), node), listOf(path))
    }

    /** Runs until the address is found, or until the user leaves [current]. */
    private fun search(current: AddressStep.Search) = inBackground {
        val place = current.keys.find(current.check.address, current.numbers) { step === current }
        synchronized(lock) {
            if (step === current) {
                val searched = current.numbers.last + 1
                val (address, wallet) = current.check
                if (place == null && current.check.isAutomatic && wallet is AddressWallet.Single && address.kind == AddressKind.SCRIPT) {
                    // Such an address can also be from a vault. A new account replaces the one before.
                    val others = current.check.from?.places.orEmpty().filter { it.wallet !is AddressWallet.Single }
                    val single = Place(wallet, current.keys, current.cardPaths, searched)
                    lookInVaults(current.card, current.identity, address, listOf(single) + others)
                } else {
                    step = AddressStep.Done(
                        current.card, current.identity, current.check, current.keys, current.cardPaths, place, searched,
                    )
                }
            }
        }
    }

    /** Miftah21 chooses where to look. It asks for the screen lock only when saved vaults are still locked. */
    private fun lookInVaults(card: CardOverview, identity: CardIdentity, address: BitcoinAddress, places: List<Place>) {
        val nowhere = AddressStep.Nowhere(card, identity, address, places)
        if (savedVaults == null && hasSavedVaults) {
            // It stays here when the user cancels.
            step = nowhere
            unlock(VaultTask.Look(nowhere))
        } else {
            step = lookEverywhere(nowhere, savedVaults.orEmpty())
            startWork(step)
        }
    }

    /** The places from before, and all saved vaults that can have such an address. */
    private fun lookEverywhere(nowhere: AddressStep.Nowhere, saved: List<SavedVault>): AddressStep {
        val vaults = saved.map { AddressWallet.Shared(it.vault, it.name) }
            .filter { wallet -> wallet.problemWith(nowhere.address) == null && nowhere.places.none { it.isSameWallet(wallet) } }
            // When two copies of a vault differ only in a name of a key, the one with this card is the better answer.
            .sortedByDescending { it.vault.hasFingerprint(nowhere.card.masterFingerprint) }
        val places = nowhere.places + vaults.map { Place(it, VaultKeys(it.vault)) }
        if (places.isEmpty()) return nowhere
        val until = maxOf(places.maxOf { it.searched }, AddressStep.FIRST_SEARCH)
        return AddressStep.Look(nowhere.card, nowhere.identity, nowhere.address, places, until)
    }

    private fun look(current: AddressStep.Look) = inBackground {
        val isWanted = { step === current }
        val found = current.places.firstNotNullOfOrNull { where ->
            where.keys.find(current.address, where.searched until current.until, isWanted)?.let { where to it }
        }
        synchronized(lock) {
            if (isWanted()) {
                val (card, identity, address) = current
                val places = current.places.map { it.copy(searched = current.until) }
                step = when (val wallet = found?.first?.wallet) {
                    is AddressWallet.Shared -> {
                        val start = AddressStep.Start(card, identity, address = address)
                        // Without this card's fingerprint in the vault, a tap could not prove anything.
                        if (card.masterFingerprint != null && !wallet.vault.hasFingerprint(card.masterFingerprint)) {
                            AddressStep.NotInVault(
                                card, identity, wallet, AddressCheck(address, wallet, isAutomatic = true, from = start), isFound = true,
                            )
                        } else {
                            AddressStep.InVault(card, identity, address, wallet, found.second.number, places)
                        }
                    }
                    // The card gave this key before.
                    is AddressWallet.Single -> AddressStep.Done(
                        card, identity, AddressCheck(address, wallet, isAutomatic = true), found.first.keys, found.first.cardPaths,
                        found.second, current.until,
                    )
                    else -> AddressStep.Nowhere(card, identity, address, places)
                }
            }
        }
    }

    /** The small link for users who know better. The address is kept. */
    fun chooseWallet() = onButton {
        val current = step
        val isStart = current is AddressStep.Start && current.wallet == AddressWallet.Automatic
        if (current is AddressStep && (isStart || current is AddressStep.Nowhere)) {
            step = AddressStep.Start(current.card, current.identity, AddressWallet.Single(), current.address, from = current)
        }
    }

    /** The address was found in the vault. Now the card must prove its key. */
    fun proveVault() = onButton {
        val current = step
        if (current is AddressStep.InVault) {
            val last = maxOf(current.number + 1, AddressStep.FIRST_SEARCH)
            askPin(current, AddressCheck(current.address, current.wallet, isAutomatic = true, from = current, numbers = 0 until last))
        }
    }

    /** With the address that is known already. */
    fun checkAddress() = onButton {
        val current = step
        val address = (current as? AddressStep.Start)?.address
        if (current is AddressStep.Start && address != null) {
            useAddress(current, AddressResult.Valid(address), current) { step = current.copy(problem = it) }
        }
    }

    /** [text] is null when nothing was copied. It is read only when the user asks for it, and only an address is kept. */
    fun pasteAddress(text: String?) = onButton {
        val current = step
        if (current is AddressStep.Start) {
            val result = when {
                text.isNullOrBlank() -> AddressResult.Invalid(AddressProblem.NOTHING_COPIED)
                text.length > MAX_PASTED -> AddressResult.Invalid(AddressProblem.NOT_VALID)
                else -> BitcoinAddress.parse(text)
            }
            useAddress(current, result, current) { step = current.copy(address = null, problem = it) }
        }
    }

    /** A copy, because the user can hide the other one. Only standard wallets: Miftah21 signs nothing else. */
    private fun remember(identity: CardIdentity, key: WalletKey) {
        val copy = key.text?.let { WalletKey.of(key.fingerprint, key.path, it.substringAfter("]")) } ?: return
        synchronized(lock) {
            walletKeys.removeAll { (card, old) -> card.isSameCardAs(identity) && old.path == copy.path }
            walletKeys += identity to copy
        }
    }

    private fun forgetWalletKeys() = synchronized(lock) {
        walletKeys.forEach { (_, key) -> key.clear() }
        walletKeys.clear()
    }

    /** Runs until it is finished, or until the user leaves [current]. */
    private fun run(current: SignStep.Working) = inBackground {
        val saved = savedVaults
        var fitsNone = false
        val next = try {
            when (current) {
                is SignStep.FindVault -> {
                    val found = VaultSearch.find(current.psbt, saved.orEmpty(), current.card.masterFingerprint.orEmpty())
                    fitsNone = found == VaultSearch.None
                    afterSearch(current, found)
                }
                is SignStep.Check -> check(current)
                is SignStep.CheckSigned -> checkSigned(current)
            }
        } catch (_: RuntimeException) {
            // Without this, Android would close the app. Nothing is signed in any case.
            if (current is SignStep.CheckSigned) SignStep.Different(current.card, current.identity)
            else SignStep.Scan(current.card, current.identity, PaymentProblem.NOT_VALID)
        }
        val shown = synchronized(lock) {
            if (step !== current) return@inBackground
            if (current is SignStep.FindVault && fitsNone && saved === savedVaults) fitsNoSaved = current.psbt
            step = next
            step
        }
        startWork(shown)
    }

    /** The user is asked only when more than one saved vault proves everything. */
    private fun afterSearch(current: SignStep.FindVault, found: VaultSearch): Step {
        val (card, identity, psbt) = current
        return when (found) {
            is VaultSearch.Fits -> SignStep.Check(card, identity, psbt, SigningWallet.of(found.saved.vault), found.saved.name)
            is VaultSearch.Several -> SignStep.ChooseVault(card, identity, psbt, found.all)
            is VaultSearch.Changed ->
                SignStep.Scan(card, identity, PaymentProblem.CHANGED_VAULT, isVault = true, mayBeOtherVault = found.hasSameKeys)
            VaultSearch.None -> if (VaultSearch.hasChange(psbt)) SignStep.AskVault(card, identity, psbt)
            else SignStep.Check(card, identity, psbt, SigningWallet.NO_VAULT)
        }
    }

    /** Only what is exactly the approved payment can be shown. */
    internal fun checkSigned(current: SignStep.CheckSigned): Step {
        val signed = current.review.approval.finish(current.signatures)
        return if (signed == null) SignStep.Different(current.card, current.identity)
        else SignStep.Done(current.card, current.identity, current.review, signed, typeFor(signed))
    }

    /** Every check before the user sees anything of the payment. */
    private fun check(current: SignStep.Check): Step {
        val (card, identity, psbt, wallet, name, newVault) = current
        val fingerprint = card.masterFingerprint.orEmpty()
        fun refuse(problem: PaymentProblem) = if (wallet.vault != null && problem in VaultSearch.WRONG_VAULT) {
            SignStep.AskVault(card, identity, psbt, problem, canGoWithout = !VaultSearch.isChanged(psbt, wallet.vault, fingerprint))
        } else {
            SignStep.Scan(card, identity, problem, isVault = wallet.vault != null || wallet.isUnknown)
        }
        val payment = when (val result = PaymentCheck.check(psbt, wallet, fingerprint)) {
            is PaymentResult.Invalid -> return refuse(result.problem)
            is PaymentResult.Valid -> result.payment
        }
        if (signedInputs.hasOtherAmount(payment)) return refuse(PaymentProblem.CHANGED_AMOUNT)
        return when (val result = Approval.of(payment, fingerprint)) {
            is ApprovalResult.Invalid -> refuse(result.problem)
            is ApprovalResult.Valid ->
                SignStep.Summary(card, identity, Review(result.approval, fingerprint, name, newVault))
        }
    }

    private fun compareSeed(task: PinTask.CompareSeed, card: CardOverview, identity: CardIdentity): Step = when {
        card.masterFingerprint == null -> Step.Overview(card, identity)
        card.masterFingerprint.equals(task.fingerprint, ignoreCase = true) ->
            Step.ImportResult(ImportOutcome.DONE, card, identity)
        else -> Step.ImportResult(
            if (task.isSameCard) ImportOutcome.WRONG_SEED else ImportOutcome.OTHER_SEED, card, identity,
        )
    }

    /** Buttons do nothing while a card is being used. */
    private fun onButton(change: () -> Unit) = synchronized(lock) { if (work == null) change() }

    fun openSettings() = onButton { (step as? Step.FirstTap)?.let { step = Step.Settings(it.copy(isSignedGone = false)) } }

    fun openAbout() = onButton { (step as? Step.Settings)?.let { step = Step.About(it) } }

    fun openLicenses() = onButton { (step as? Step.About)?.let { step = Step.Licenses(it) } }

    /** Null: the license of Miftah21 itself. */
    fun openLicense(work: OtherWork?) = onButton {
        val about = (step as? Step.About) ?: (step as? Step.Licenses)?.about
        if (about != null) step = Step.LicenseText(about, work)
    }

    fun openPin() = onButton {
        val current = step
        if (current is Step.Overview && current.card.canEnterPin) {
            pin.clear()
            step = Step.EnterPin(current.card, current.identity)
        }
    }

    /** The certificate check was not finished. Before v0.16 the card wants the PIN for it. */
    fun checkMakerAgain() = onButton {
        val current = step
        if (current is Step.Overview && current.card.canCheckAgain) {
            step = if (current.card.version.isAtLeast(0, 16)) {
                Step.CheckAgain(current.identity, Reason.MAKER_NOT_CHECKED)
            } else {
                pin.clear()
                Step.EnterPin(current.card, current.identity)
            }
        }
    }

    /** A menu row was chosen. Only what the menu really shows for this card can be opened. */
    fun open(action: CardAction) = onButton {
        val current = step
        if (current is Step.Overview && action in menuFor(current.card)) {
            when (action) {
                CardAction.SET_UP -> startSetUp(current.card, current.identity)
                CardAction.SIGN -> {
                    step = if (!current.card.has2FA) SignStep.Scan(current.card, current.identity)
                    else SignStep.Refused(current.card, current.identity, SignStop.TWO_FACTOR)
                }
                CardAction.IMPORT_SEED -> step = Step.ChooseWordCount(current.card, current.identity)
                CardAction.EXPORT_WALLET ->
                    step = Step.ChooseExport(current.card, current.identity, ExportChoice())
                CardAction.VERIFY_ADDRESS -> step = AddressStep.Start(current.card, current.identity)
                CardAction.REMOVE_SEED -> step = Step.ConfirmRemove(current.card, current.identity)
                CardAction.FACTORY_RESET -> step = confirmReset(current.card, current.identity)
                CardAction.UNBLOCK_PIN -> step = Step.ExplainUnblock(current.card, current.identity)
                CardAction.CHANGE_PIN -> {
                    pin.clear()
                    step = Step.TypeOldPin(current.card, current.identity)
                }
                CardAction.CARD_NAME -> {
                    startName(current.card.label)
                    step = Step.TypeName(current.card, current.identity)
                }
            }
        }
    }

    /** "Yes, continue": the user knows who made this card. */
    fun knowMaker() = onButton {
        val current = step
        if (current is Step.AskMaker) {
            agreedMaker = current.identity to current.question
            pin.clear()
            step = if (current.task == null) Step.ChooseWordCount(current.card, current.identity)
            else Step.EnterPin(current.card, current.identity, task = current.task)
        }
    }

    /** "What does this mean?" in the red box. */
    fun explainRed() = onButton {
        val current = step
        if (current is Step.Overview && current.card.isRed) step = Step.ExplainRed(current)
    }

    /** "What does this mean?" in an orange box of a payment, before and after signing. */
    fun explainPayment(what: Unusual) = onButton {
        val current = step
        val payment = (current as? SignStep.Summary)?.review?.payment ?: (current as? SignStep.Done)?.signed?.payment
        if (current is SignStep && payment != null && payment.has(what)) step = SignStep.Explain(current, what)
    }

    /** With a locked PUK there is nothing left to try first, so the risk is shown at once. */
    private fun confirmReset(card: CardOverview, identity: CardIdentity) =
        Step.ConfirmReset(card, identity, noPuk = card.resetIsRisky && card.pukTriesLeft == 0)

    /** Starts with the name on the card. */
    private fun startName(label: String?) {
        name.type(label.orEmpty())
    }

    fun continueName() = onButton {
        val current = step
        if (current is Step.TypeName && name.isComplete) {
            val typed = name.name
            step = if (typed == current.card.label.orEmpty()) {
                Step.Overview(current.card, current.identity)
            } else {
                pin.clear()
                Step.EnterPin(current.card, current.identity, task = PinTask.SetName(typed))
            }
        }
    }

    private fun startSetUp(card: CardOverview, identity: CardIdentity, isDifferent: Boolean = false) {
        pin.clear()
        step = Step.ChoosePin(card, identity, isDifferent)
    }

    /** "Continue" on a screen where something for the set up is typed or shown. */
    fun continueSetUp() = onButton {
        when (val current = step) {
            is Step.ChoosePin -> if (pin.isComplete) {
                newPin.copyFrom(pin)
                step = Step.RepeatPin(current.card, current.identity)
                pin.clear()
            }
            is Step.RepeatPin -> if (pin.isSameAs(newPin)) {
                puk.clear()
                Puk.make(onCharacter = puk::add)
                step = Step.ShowPuk(current.card, current.identity)
                pin.clear()
            } else {
                startSetUp(current.card, current.identity, isDifferent = true)
            }
            is Step.ShowPuk -> {
                typedPuk.use(PukMaker.MIFTAH21)
                step = Step.RepeatPuk(current.card, current.identity)
            }
            is Step.RepeatPuk -> {
                step = if (typedPuk.isSameAs(puk)) {
                    Step.NameNewCard(current.card, current.identity)
                } else {
                    current.copy(isWrong = true)
                }
                typedPuk.clear()
            }
            is Step.NameNewCard -> if (name.isComplete) toSetUpTap(current)
            is Step.SetUpStillNew -> toSetUpTap(current)
            is Step.SetUpDone -> when (current.outcome) {
                SetUpOutcome.DONE -> step = Step.Overview(current.card, current.identity)
                SetUpOutcome.FOUND -> {
                    pin.clear()
                    step = Step.EnterPin(current.card, current.identity)
                }
                SetUpOutcome.REFUSED, SetUpOutcome.PIN_NOT_ACCEPTED ->
                    if (CardAction.FACTORY_RESET in menuFor(current.card)) {
                        step = confirmReset(current.card, current.identity)
                    }
            }
            else -> Unit
        }
    }

    private fun toSetUpTap(current: SetUpStep) {
        step = Step.SetUpTap(current.card, current.identity, name = name.name)
    }

    /** Also when something that cannot be used is typed. */
    fun skipName() = onButton {
        val current = step
        if (current is Step.NameNewCard) {
            name.clear()
            toSetUpTap(current)
        }
    }

    /** "Continue" on every screen of Change PIN. */
    fun continueChange() = onButton {
        when (val current = step) {
            is Step.TypeOldPin -> if (pin.isComplete) {
                oldPin.copyFrom(pin)
                pin.clear()
                if (current.hasNewPin) toChangeTap(current) else step = Step.TypeNewPin(current.card, current.identity)
            }
            is Step.TypeNewPin -> if (pin.isComplete) {
                if (!current.isUnblock && pin.isSameAs(oldPin)) {
                    step = current.copy(problem = NewPinProblem.SAME_AS_OLD)
                } else {
                    newPin.copyFrom(pin)
                    step = Step.RepeatNewPin(current.card, current.identity, current.isUnblock)
                }
                pin.clear()
            }
            is Step.RepeatNewPin -> {
                if (pin.isSameAs(newPin)) {
                    if (current.isUnblock) toUnblockTap(current) else toChangeTap(current)
                } else {
                    newPin.clear()
                    step = Step.TypeNewPin(current.card, current.identity, NewPinProblem.DIFFERENT, current.isUnblock)
                }
                pin.clear()
            }
            is Step.ConfirmLastChange -> step = Step.ChangeTap(current.card, current.identity, lastTryConfirmed = true)
            is Step.ChangeNotSure -> {
                pin.clear()
                step = Step.EnterPin(current.card, current.identity, task = PinTask.FindPin)
            }
            is Step.ChangeDone -> step = Step.Overview(current.card, current.identity)
            else -> Unit
        }
    }

    /** "Continue" on the screens that only Unblock PIN has. The new PIN is typed as in Change PIN. */
    fun continueUnblock() = onButton {
        when (val current = step) {
            is Step.ExplainUnblock -> {
                typedPuk.use(PukMaker.MIFTAH21)
                step = Step.TypePuk(current.card, current.identity)
            }
            is Step.TypePuk -> if (typedPuk.isComplete) {
                oldPin.copyFrom(typedPuk)
                typedPuk.clear()
                if (current.card.version.unblockWay == UnblockWay.NEW_PIN && !current.hasNewPin) {
                    step = Step.TypeNewPin(current.card, current.identity, isUnblock = true)
                } else {
                    toUnblockTap(current)
                }
            }
            is Step.ConfirmLastPuk -> step = Step.UnblockTap(current.card, current.identity, lastTryConfirmed = true)
            is Step.UnblockDone -> {
                pin.clear()
                step = when {
                    current.outcome == UnblockOutcome.OLD_PIN && current.card.canEnterPin ->
                        Step.EnterPin(current.card, current.identity)
                    current.outcome == UnblockOutcome.STILL_LOCKED && current.card.canUnblock ->
                        Step.TypePuk(current.card, current.identity)
                    else -> Step.Overview(current.card, current.identity)
                }
            }
            else -> Unit
        }
    }

    /** Only the user can choose this. It wipes what was typed. */
    fun choosePukMaker(maker: PukMaker) = onButton { if (step is Step.TypePuk) typedPuk.use(maker) }

    private fun toUnblockTap(current: ChangeStep) {
        step = if (current.card.pukTriesLeft == 1) {
            Step.ConfirmLastPuk(current.card, current.identity)
        } else {
            Step.UnblockTap(current.card, current.identity, lastTryConfirmed = false)
        }
    }

    private fun toChangeTap(current: ChangeStep) {
        val (card, identity) = current.card to current.identity
        step = when {
            oldPin.isSameAs(newPin) -> Step.TypeNewPin(card, identity, NewPinProblem.SAME_AS_OLD)
            card.pinTriesLeft == 1 -> Step.ConfirmLastChange(card, identity)
            else -> Step.ChangeTap(card, identity, lastTryConfirmed = false)
        }
    }

    fun chooseWordCount(count: Int) = onButton {
        val current = step
        if (current is Step.ChooseWordCount && count in SeedPhrase.LENGTHS) {
            words.clear()
            step = Step.TypeWord(current.card, current.identity, count, place = 0)
        }
    }

    /** Opens the scanner, or opens it again after another kind of QR code. */
    fun scanSeed() = onButton {
        val current = step
        if (current is Step.ChooseWordCount || current is Step.ScanSeed) {
            step = Step.ScanSeed(current.card, current.identity)
        }
    }

    /** How the last payment came. The signed one goes back in the same way. */
    private var scannedAs = QrType.UR

    /** The camera found a QR code. The words in [found] are always wiped here. */
    fun onScanned(found: QrFound) = synchronized(lock) {
        val current = step
        val numbers = (found as? QrFound.Seed)?.words
        if (work == null && current is Step.ScanSeed && !current.isOther) {
            step = if (numbers == null) {
                current.copy(isOther = true)
            } else {
                words.load(numbers)
                val isWrong = !SeedPhrase.hasRightChecksum(numbers)
                Step.CheckWords(current.card, current.identity, numbers.size, isWrong)
            }
        }
        if (work == null && current is AddressStep.Scan && current.isScanning && found is QrFound.Address) {
            useAddress(current, found.result, current.start) { step = current.copy(problem = it) }
        }
        if (work == null && current is AddressStep.ScanVault && current.isScanning && found is QrFound.OfVault) {
            step = when (val result = found.result) {
                is VaultResult.Valid -> {
                    val wallet = AddressWallet.Shared(result.vault, suggestedName = result.name)
                    AddressStep.Start(
                        current.card, current.identity, compared(wallet, current.card, savedVaults), current.address, from = current.from,
                        isAutomatic = current.from.isAutomatic,
                    )
                }
                is VaultResult.Invalid -> current.copy(problem = result.problem, parts = null)
            }
            compareVault()
        }
        if (work == null && current is AddressStep.ScanVault && current.isScanning && found is QrFound.Parts) {
            step = current.copy(parts = found)
        }
        if (work == null && current is SignStep.Scan && current.isScanning) {
            if (found is QrFound.Parts) step = current.copy(parts = found)
            if (found is QrFound.OfPayment) scannedAs = found.type
            if (found is QrFound.OfPayment) step = when (val result = found.result) {
                is PsbtResult.Valid -> afterPayment(current, result.psbt)
                is PsbtResult.Invalid -> SignStep.Scan(current.card, current.identity, result.problem)
            }
            startWork(step)
            // No question: the payment itself says which vault it needs.
            if (savedVaults == null) useSavedVault()
        }
        if (work == null && current is SignStep.ScanVault && current.isScanning) {
            if (found is QrFound.Parts) step = current.copy(parts = found)
            if (found is QrFound.OfVault) step = when (val result = found.result) {
                is VaultResult.Valid -> {
                    val wallet = AddressWallet.Shared(result.vault, suggestedName = result.name)
                    SignStep.ShowVault(current.card, current.identity, current.psbt, compared(wallet, current.card, savedVaults))
                }
                is VaultResult.Invalid -> current.copy(problem = result.problem, parts = null)
            }
            compareVault()
        }
        numbers?.fill(0)
        Unit
    }

    /** The camera starts again, so it has forgotten the parts of an animated QR code. */
    fun onCameraOpened() = synchronized(lock) {
        val current = step
        if (current is AddressStep.ScanVault) step = current.copy(parts = null)
        if (current is SignStep.Scan) step = current.copy(parts = null)
        if (current is SignStep.ScanVault) step = current.copy(parts = null)
    }

    /** What to ask next. The payment itself only says where to look. */
    private fun afterPayment(current: SignStep, psbt: Psbt): Step {
        val (card, identity) = current.card to current.identity
        return when (val claim = WalletClaim.of(psbt, card.masterFingerprint.orEmpty())) {
            is WalletClaim.Problem -> SignStep.Scan(card, identity, claim.problem)
            WalletClaim.Multisig -> when {
                savedVaults?.isNotEmpty() == true -> SignStep.FindVault(card, identity, psbt)
                // Locked: they are opened first, for every payment.
                areVaultsLocked || VaultSearch.hasChange(psbt) -> SignStep.AskVault(card, identity, psbt)
                // Nothing comes back, and nothing is saved that could be compared.
                else -> SignStep.Check(card, identity, psbt, SigningWallet.NO_VAULT)
            }
            is WalletClaim.Single -> {
                val path = claim.type.path(claim.account)
                val known = walletKeys.find { (owner, key) ->
                    owner.isSameCardAs(identity) && key.path == path && key.fingerprint.equals(card.masterFingerprint, ignoreCase = true)
                }
                val wallet = known?.let { SigningWallet.of(claim.type, it.second) }
                if (wallet == null) SignStep.ReadKey(card, identity, psbt, claim) else SignStep.Check(card, identity, psbt, wallet)
            }
        }
    }

    /** Also again, after something that cannot be signed. */
    fun scanPayment() = onButton {
        val current = step
        if (current is SignStep.Scan) step = SignStep.Scan(current.card, current.identity)
    }

    /** "Continue" and "Sign" on the screens before the card is needed. */
    fun continueSigning() = onButton {
        when (val current = step) {
            is SignStep.ReadKey -> {
                pin.clear()
                step = Step.EnterPin(current.card, current.identity, task = PinTask.ReadKey(current.psbt, current.claim))
            }
            is SignStep.ShowVault -> if (current.canContinue) {
                val (vault, name) = current.wallet
                val new = current.wallet.takeIf { name == null }
                step = SignStep.Check(current.card, current.identity, current.psbt, SigningWallet.of(vault), name, new)
                startWork(step)
            }
            is SignStep.Summary -> if (current.canSign) {
                pin.clear()
                step = Step.EnterPin(current.card, current.identity, task = PinTask.Sign(current.review))
            }
            is SignStep.Done -> step = SignStep.Leave(current)
            is SignStep.Leave -> step = current.done
            else -> Unit
        }
    }

    /** The user knows that change is then shown as money that leaves. Never while the saved vaults are locked. */
    fun continueWithoutVault() = onButton {
        val current = step
        if (current is SignStep.AskVault && current.canGoWithout && !areVaultsLocked) {
            step = SignStep.Check(current.card, current.identity, current.psbt, SigningWallet.NO_VAULT)
            startWork(step)
        }
    }

    fun toggleFee() = onButton {
        (step as? SignStep.Summary)?.let { step = it.copy(isFeeConfirmed = !it.isFeeConfirmed) }
    }

    fun toggleUnproven() = onButton {
        (step as? SignStep.Summary)?.let { step = it.copy(isUnprovenConfirmed = !it.isUnprovenConfirmed) }
    }

    /** Fewer squares are easier to scan, but there are more pictures. */
    fun changeQrSize(size: QrSize) = onButton {
        (step as? SignStep.Done)?.let { step = it.copy(size = size) }
    }

    /** The same type that was scanned. A signed payment is larger, so it may need more than one code. */
    private fun typeFor(signed: SignedPayment) = scannedAs.takeIf { it in signed.types } ?: QrType.TEXT_PARTS

    fun otherQrType() = onButton {
        (step as? SignStep.Done)?.let { step = it.copy(isChoosing = true) }
    }

    fun chooseQrType(type: QrType) = onButton {
        (step as? SignStep.Done)?.let { if (type in it.signed.types) step = it.copy(type = type, isChoosing = false) }
    }

    /** "Do not sign", or the wallet app has the signed one. The payment is forgotten. */
    fun stopSigning() = onButton {
        (step as? SignStep)?.let { step = Step.Overview(it.card, it.identity) }
    }

    fun chooseWord(word: String) = onButton {
        val current = step
        if (current is Step.TypeWord && words.choose(current.place, word)) {
            step = if (current.isFix || current.place == current.count - 1) {
                Step.CheckWords(current.card, current.identity, current.count)
            } else {
                words.edit(current.place + 1)
                current.copy(place = current.place + 1)
            }
        }
    }

    fun fixWord(place: Int) = onButton {
        val current = step
        if (current is Step.CheckWords && place < current.count) {
            words.edit(place)
            step = Step.TypeWord(current.card, current.identity, current.count, place, isFix = true)
        }
    }

    fun continueWords() = onButton {
        val current = step
        if (current is Step.CheckWords) {
            val numbers = words.copy(current.count)
            step = if (SeedPhrase.hasRightChecksum(numbers)) {
                Step.TypePassphrase(current.card, current.identity, current.count)
            } else {
                current.copy(isWrong = true)
            }
            numbers.fill(0)
        }
    }

    /** "I don't have a passphrase". Not while something is typed, because that would then be ignored. */
    fun noPassphrase() = onButton {
        val current = step
        if (current is Step.TypePassphrase && !current.isRepeat && passphrase.length == 0) {
            firstPassphrase.clear()
            makeSeed(current, current.count, hasPassphrase = false)
        }
    }

    fun continuePassphrase() = onButton {
        val current = step
        if (current is Step.TypePassphrase && passphrase.isComplete) {
            when {
                !current.isRepeat -> {
                    firstPassphrase.copyFrom(passphrase)
                    passphrase.clear()
                    step = current.copy(isRepeat = true, isDifferent = false)
                }
                passphrase.isSameAs(firstPassphrase) -> makeSeed(current, current.count, hasPassphrase = true)
                else -> {
                    passphrase.clear()
                    firstPassphrase.clear()
                    step = current.copy(isRepeat = false, isDifferent = true)
                }
            }
        }
    }

    private fun makeSeed(current: ImportStep, count: Int, hasPassphrase: Boolean) {
        val numbers = words.copy(count)
        val typed = passphrase.copy()
        seed.fill(0)
        seed = SeedPhrase.toSeed(numbers, typed)
        numbers.fill(0)
        typed.fill(0)
        passphrase.clear()
        firstPassphrase.clear()
        val fingerprint = SeedPhrase.fingerprint(seed)
        step = Step.ConfirmFingerprint(current.card, current.identity, count, fingerprint, hasPassphrase)
    }

    /** "Continue" on the fingerprint, on a card without a seed, or on the result. */
    fun continueImport() = onButton {
        when (val current = step) {
            is Step.ConfirmFingerprint -> {
                pin.clear()
                val task = PinTask.ImportSeed(current.fingerprint, current.count, current.hasPassphrase)
                step = Step.EnterPin(current.card, current.identity, task = task)
            }
            is Step.NotImported -> {
                pin.clear()
                step = Step.EnterPin(current.card, current.identity, task = current.task)
            }
            is Step.ImportResult -> step = when {
                current.identity == null -> Step.FirstTap()
                current.outcome == ImportOutcome.WRONG_SEED -> Step.ConfirmRemove(current.card, current.identity)
                else -> Step.Overview(current.card, current.identity)
            }
            else -> Unit
        }
    }

    fun choose(choice: ExportChoice) = onButton {
        val current = step
        if (current is Step.ChooseExport && !choice.path.isTaproot && choice.path.fitsCard) step = current.copy(choice = choice)
    }

    fun edit(field: ExportField) = onButton {
        val current = step
        if (current is Step.ChooseExport) {
            entry.start(field, current.choice)
            step = Step.EditExport(current.card, current.identity, current.choice, field)
        }
    }

    fun saveEntry() = onButton {
        val current = step
        if (current is Step.EditExport) {
            entry.result(current.choice)?.let { step = Step.ChooseExport(current.card, current.identity, it) }
        }
        if (current is AddressStep.EditAccount) {
            entry.result(ExportChoice())?.let {
                val wallet = AddressWallet.Single(it.account)
                when (val from = current.from) {
                    is AddressStep.Done -> askPin(current, from.check.copy(wallet = wallet))
                    is AddressStep.Nowhere ->
                        askPin(current, AddressCheck(from.address, wallet, isAutomatic = true, from = from))
                    is AddressStep.Start -> step = from.copy(wallet = wallet, problem = null)
                    else -> step = AddressStep.Start(current.card, current.identity, wallet)
                }
            }
        }
    }

    fun continueExport() = onButton {
        val current = step
        if (current is Step.ChooseExport) {
            pin.clear()
            step = Step.EnterPin(current.card, current.identity, task = PinTask.Export(current.choice))
        }
    }

    /** Before the check, or after an address was not found. */
    fun editAccount() = onButton {
        val current = step as? AddressStep
        val wallet = (current as? AddressStep.Nowhere)?.single ?: current?.wallet as? AddressWallet.Single
        if (current != null && wallet != null &&
            (current is AddressStep.Start || current is AddressStep.Done || current is AddressStep.Nowhere)
        ) {
            entry.start(ExportField.ACCOUNT, ExportChoice(account = wallet.account))
            step = AddressStep.EditAccount(current.card, current.identity, wallet, current)
        }
    }

    /** The user did not choose the wallet, so Miftah21 keeps choosing. */
    private val AddressStep?.isAutomatic get() = when (this) {
        is AddressStep.Start -> isAutomatic
        is AddressStep.NotInVault -> check?.isAutomatic == true
        is AddressStep.Done -> check.isAutomatic
        else -> this is AddressStep.Nowhere
    }

    /** Also for another vault, or again after a QR code that could not be used. The old vault is forgotten. */
    fun scanVault() = onButton {
        val current = step
        if (current is AddressStep.ScanVault) step = current.copy(problem = null, parts = null)
        if (current is AddressStep.Start && current.wallet != AddressWallet.Automatic || current is AddressStep.ChooseVault ||
            current is AddressStep.NotInVault || current is AddressStep.Nowhere
        ) {
            // Another vault than the one that was just scanned: the way back is still the screen before it.
            val from = if (current is AddressStep.Start && current.wallet is AddressWallet.Shared && current.from != null) current.from
            else current
            step = AddressStep.ScanVault(current.card, current.identity, from = from)
        }
        when (current) {
            is SignStep.AskVault -> step = SignStep.ScanVault(current.card, current.identity, current.psbt)
            is SignStep.ScanVault -> step = SignStep.ScanVault(current.card, current.identity, current.psbt)
            is SignStep.ShowVault -> step = SignStep.ScanVault(current.card, current.identity, current.psbt)
            is SignStep.ChooseVault -> step = SignStep.ScanVault(current.card, current.identity, current.psbt)
            else -> Unit
        }
    }

    /** Marks an exact copy of a saved vault, and finds the differences with those that only look like it. */
    private fun compared(wallet: AddressWallet.Shared, card: CardOverview, saved: List<SavedVault>?): AddressWallet.Shared {
        if (saved == null) return wallet.copy(isCompared = !hasSavedVaults)
        val same = saved.find { it.vault.isSame(wallet.vault) }
        val differences = if (same == null) VaultDifference.find(wallet.vault, wallet.suggestedName, saved) else emptyList()
        val second = if (same == null) secondVaults(wallet, card, differences, saved) else emptyList()
        return wallet.copy(name = same?.name, differences = differences, isCompared = true, second = second)
    }

    private fun secondVaults(
        wallet: AddressWallet.Shared, card: CardOverview, differences: List<VaultDifference>, saved: List<SavedVault>,
    ) = VaultDifference.findSecond(wallet.vault, card.masterFingerprint, differences, saved).map { it.name }

    /** "I compared all public keys with my backup". Never set by Miftah21 itself. */
    fun toggleKeysCompared() = onButton {
        when (val current = step) {
            is AddressStep.Start -> (current.wallet as? AddressWallet.Shared)?.let { step = current.copy(wallet = it.toggled()) }
            is AddressStep.Done -> step = current.toggled()
            is AddressStep.AskSave -> step = AddressStep.AskSave(current.done.toggled())
            is SignStep.ShowVault -> step = current.copy(wallet = current.wallet.toggled())
            else -> Unit
        }
    }

    /** Asks for the fingerprint or screen lock, when a scanned vault is not compared yet. */
    fun compareVault() = onButton {
        val current = step
        if (current is AddressStep.Start && (current.wallet as? AddressWallet.Shared)?.isCompared == false) {
            unlock(VaultTask.Compare(current))
        }
        if (current is SignStep.ShowVault && !current.wallet.isCompared) unlock(VaultTask.CompareForSigning(current))
    }

    fun useSavedVault() = onButton {
        val current = step
        if (current is AddressStep.Start && current.wallet is AddressWallet.Single && hasSavedVaults) {
            val open = savedVaults
            if (open == null) unlock(VaultTask.Choose(current)) else step = choose(current, open)
        }
        if (current is AddressStep.Nowhere && hasSavedVaults && savedVaults == null) unlock(VaultTask.Look(current))
        if (current is SignStep.AskVault && hasSavedVaults) {
            if (savedVaults == null) {
                unlock(VaultTask.ChooseForSigning(current))
            } else {
                step = SignStep.FindVault(current.card, current.identity, current.psbt)
                startWork(step)
            }
        }
    }

    /**
     * Takes a vault by itself only when it is the only one with this card's fingerprint. The user sees which one it is,
     * and the card must still prove with its key that it is part of it.
     */
    private fun choose(start: AddressStep.Start, saved: List<SavedVault>): Step {
        val matches = saved.filter { it.vault.hasFingerprint(start.card.masterFingerprint) }
        val only = matches.singleOrNull() ?: return AddressStep.ChooseVault(start.card, start.identity, start.wallet, start)
        return start.copy(wallet = AddressWallet.Shared(only.vault, only.name, isAutomatic = true), problem = null, from = start)
    }

    fun chooseVault(saved: SavedVault) = onButton {
        val current = step
        if (current is AddressStep.ChooseVault && savedVaults?.contains(saved) == true) {
            step = AddressStep.Start(
                current.card, current.identity, AddressWallet.Shared(saved.vault, saved.name), current.address, from = current,
            )
        }
        if (current is SignStep.ChooseVault && savedVaults?.contains(saved) == true) {
            step = SignStep.Check(current.card, current.identity, current.psbt, SigningWallet.of(saved.vault), saved.name)
            startWork(step)
        }
    }

    /** Offered only when the card proved that it is part of the vault, and the address was found. */
    fun saveVault() = onButton {
        val current = step
        if (current is ProvesVault && current.newVault != null) step = AddressStep.AskSave(current)
    }

    fun nameVault() = onButton {
        val current = step
        if (current is AddressStep.AskSave && current.wallet.isConfirmed && canSaveVaults) {
            vaultName.type(current.wallet.suggestedName.orEmpty())
            step = AddressStep.NameVault(current)
        }
    }

    /** After typing a name, or after the warning. A saved vault is never replaced. */
    fun continueVaultName() = onButton {
        val name = vaultName.name
        if (vaultName.isComplete) {
            when (val current = step) {
                is AddressStep.NameVault -> unlock(VaultTask.Save(current, name, isWarned = false))
                is AddressStep.SaveConflict ->
                    if (!current.isNameTaken) unlock(VaultTask.Save(current.naming, name, isWarned = true))
                is SavedStep.Rename -> unlock(VaultTask.Rename(current, name))
                else -> Unit
            }
        }
    }

    fun openSavedVaults() = onButton {
        val current = step
        if (current is Step.Settings) {
            if (savedVaults != null) {
                step = SavedStep.All(current)
            } else if (hasSavedVaults) {
                unlock(VaultTask.List(current))
            } else {
                step = SavedStep.All(current)
                savedVaults = emptyList()
            }
        }
    }

    fun openSavedVault(saved: SavedVault) = onButton {
        val current = step
        if (current is SavedStep.All) step = SavedStep.One(current.settings, saved)
    }

    fun renameVault() = onButton {
        val current = step
        if (current is SavedStep.One) {
            vaultName.type(current.saved.name)
            step = SavedStep.Rename(current.settings, current.saved)
        }
    }

    fun deleteVault() = onButton {
        val current = step
        if (current is SavedStep.One) step = SavedStep.Delete(current.settings, current.saved)
        if (current is VaultsFailed) step = DeleteAllVaults(current)
    }

    fun confirmDeleteVault() = onButton {
        val current = step
        if (current is SavedStep.Delete) unlock(VaultTask.Delete(current))
        if (current is DeleteAllVaults) {
            store?.deleteAll()
            when (val previous = current.failed.previous) {
                is SavedStep, is Step.Settings -> {
                    step = SavedStep.All(if (previous is SavedStep) previous.settings else previous as Step.Settings)
                    savedVaults = emptyList()
                }
                is AddressStep.Start -> {
                    val wallet = previous.wallet
                    step = if (wallet is AddressWallet.Shared) previous.copy(wallet = wallet.copy(isCompared = true)) else previous
                }
                is SignStep.ShowVault -> step = previous.copy(wallet = previous.wallet.copy(isCompared = true))
                else -> step = previous
            }
        }
    }

    private fun unlock(task: VaultTask) {
        if (!canSaveVaults) {
            step = VaultsFailed(StoreProblem.NO_SCREEN_LOCK, step)
            return
        }
        vaultTask = task
        askedAt = clock()
        work = Work.SAVED_VAULTS
        askUnlock()
    }

    /**
     * The app is covered or left. While Android asks for the unlock, the vault stays, because then no PIN or seed is in
     * memory. See [onUnlocked] for an answer that comes very late.
     */
    fun onHidden() {
        forgetWalletKeys()
        if (isAskingUnlock) pin.clear() else leave()
    }

    /** Android's answer. False: the user went back, so nothing changes. The key itself checks this answer again. */
    fun onUnlocked(isUnlocked: Boolean) {
        val task: VaultTask
        val currentVisit: Int
        val store = store ?: return
        synchronized(lock) {
            task = vaultTask ?: return
            vaultTask = null
            if (clock() - askedAt > MAX_UNLOCK_MS) {
                // The user was somewhere else in between, so it is the same as leaving the app.
                leave()
                return
            }
            currentVisit = visit
            if (!isUnlocked) {
                work = null
                return
            }
        }
        inBackground {
            val (next, vaults) = doTask(store, task)
            synchronized(lock) {
                if (visit == currentVisit) {
                    // First the vaults, because the next step can depend on them.
                    if (vaults != null) savedVaults = vaults
                    step = next
                    work = null
                    startWork(step)
                }
            }
        }
    }

    /** The next step, and the saved vaults as they are now. */
    private fun doTask(store: VaultStore, task: VaultTask): Pair<Step, List<SavedVault>?> {
        val previous = when (task) {
            is VaultTask.Choose -> task.start
            is VaultTask.Look -> task.step
            is VaultTask.Compare -> task.start
            is VaultTask.ChooseForSigning -> task.step
            is VaultTask.CompareForSigning -> task.step
            is VaultTask.Save -> task.step
            is VaultTask.List -> task.settings
            is VaultTask.Rename -> task.step
            is VaultTask.Delete -> task.step
        }
        // Always read first: this proves that nothing was changed, before anything is written.
        val saved = when (val result = store.open()) {
            is StoreResult.Opened -> result.vaults
            is StoreResult.Failed -> return VaultsFailed(result.problem, previous) to null
        }
        fun write(vaults: List<SavedVault>, next: Step) = when (val result = store.write(vaults)) {
            is StoreResult.Opened -> next to vaults
            is StoreResult.Failed -> VaultsFailed(result.problem, previous) to saved
        }
        return when (task) {
            is VaultTask.Choose -> choose(task.start, saved) to saved
            is VaultTask.Look -> lookEverywhere(task.step, saved) to saved
            is VaultTask.Compare ->
                task.start.copy(wallet = compared(task.start.wallet as AddressWallet.Shared, task.start.card, saved)) to saved
            is VaultTask.ChooseForSigning -> SignStep.FindVault(task.step.card, task.step.identity, task.step.psbt) to saved
            is VaultTask.CompareForSigning -> task.step.copy(wallet = compared(task.step.wallet, task.step.card, saved)) to saved
            is VaultTask.List -> SavedStep.All(task.settings) to saved
            is VaultTask.Save -> {
                val done = task.step.ask.done
                val wallet = checkNotNull(done.newVault)
                val same = saved.find { it.vault.isSame(wallet.vault) }
                val differences = VaultDifference.find(wallet.vault, task.name, saved)
                val second = if (same == null) secondVaults(wallet, task.step.card, differences, saved) else emptyList()
                fun savedAs(name: String) =
                    done.saved(wallet.copy(name = name, differences = emptyList(), isCompared = true, second = second))
                when {
                    same != null -> savedAs(same.name) to saved
                    differences.any { it.isSameName } || (differences.isNotEmpty() && !task.isWarned) ->
                        AddressStep.SaveConflict(task.step, differences) to saved
                    else -> write(saved + SavedVault(task.name, wallet.vault), savedAs(task.name))
                }
            }
            is VaultTask.Rename -> {
                val old = task.step.saved
                val renamed = old.copy(name = task.name)
                if (saved.any { it.hasName(task.name) && !it.isEntry(old) }) {
                    task.step.copy(isTaken = true) to saved
                } else {
                    write(saved.map { if (it.isEntry(old)) renamed else it }, SavedStep.One(task.step.settings, renamed))
                }
            }
            is VaultTask.Delete ->
                write(saved.filterNot { it.isEntry(task.step.saved) }, SavedStep.All(task.step.settings))
        }
    }

    /** Exactly this one, and not another one with a name that looks the same. */
    private fun SavedVault.isEntry(other: SavedVault) = name == other.name && vault.isSame(other.vault)

    private val AddressStep.startOrNull get() = when (this) {
        is AddressStep.Start -> copy(problem = null)
        is AddressStep.Scan -> start
        is AddressStep.Type -> start
        else -> null
    }

    /** Opens the scanner, or opens it again after a QR code that could not be used. */
    fun scanAddress() = onButton {
        val current = step
        if (current is AddressStep.Start || current is AddressStep.Scan) {
            step = AddressStep.Scan(current.card, current.identity, current.wallet, start = current.startOrNull)
        }
    }

    fun typeAddress() = onButton {
        val current = step
        if (current is AddressStep.Start || current is AddressStep.Scan) {
            step = AddressStep.Type(current.card, current.identity, current.wallet, start = current.startOrNull)
            typedAddress.toggleShown()
        }
    }

    fun continueAddress() = onButton {
        val current = step
        if (current is AddressStep.Type && typedAddress.isComplete) {
            val text = String(typedAddress.copy(), Charsets.US_ASCII)
            useAddress(current, BitcoinAddress.parse(text), current.start) { step = current.copy(problem = it) }
        }
    }

    private fun useAddress(
        current: AddressStep, result: AddressResult, start: AddressStep.Start?, onProblem: (AddressProblem) -> Unit,
    ) {
        val address = when (result) {
            is AddressResult.Invalid -> return onProblem(result.problem)
            is AddressResult.Valid -> result.address
        }
        val wallet = current.wallet
        wallet.problemWith(address)?.let { return onProblem(it) }
        val from = (start ?: AddressStep.Start(current.card, current.identity, wallet)).copy(address = address, problem = null)
        when {
            // Never a single wallet, so the card is not needed yet.
            wallet == AddressWallet.Automatic && address.kind == AddressKind.SEGWIT_SCRIPT ->
                lookInVaults(current.card, current.identity, address, emptyList())
            wallet == AddressWallet.Automatic ->
                askPin(current, AddressCheck(address, AddressWallet.Single(), isAutomatic = true, from = from))
            // Scanned because the address was nowhere else. The phone looks first, so a card is not tapped for nothing.
            wallet is AddressWallet.Shared && from.isAutomatic -> {
                val places = from.places.filterNot { it.isSameWallet(wallet) } + Place(wallet, VaultKeys(wallet.vault))
                step = lookEverywhere(AddressStep.Nowhere(current.card, current.identity, address, places), savedVaults.orEmpty())
                startWork(step)
            }
            else -> askPin(current, AddressCheck(address, wallet, from = from))
        }
    }

    private fun askPin(current: AddressStep, check: AddressCheck) {
        pin.clear()
        step = Step.EnterPin(current.card, current.identity, task = PinTask.VerifyAddress(check))
    }

    /** The key is still known, so this needs no card. */
    fun searchFurther() = onButton {
        val current = step
        if (current is AddressStep.Nowhere && current.places.isNotEmpty()) {
            step = AddressStep.Look(current.card, current.identity, current.address, current.places, current.next)
            startWork(step)
        }
        if (current is AddressStep.Done && current.outcome == AddressOutcome.NOT_FOUND) {
            val next = AddressStep.Search(
                current.card, current.identity, current.check, current.keys, current.cardPaths, current.next,
            )
            step = next
            search(next)
        }
    }

    fun checkAnotherAddress() = onButton {
        val current = step
        if (current is AddressStep.Done && !current.isAutomatic) {
            step = AddressStep.Start(current.card, current.identity, current.wallet)
        } else if (current is AddressStep.Done || current is AddressStep.Nowhere || current is AddressStep.InVault ||
            current is AddressStep.NotInVault
        ) {
            step = AddressStep.Start(current.card, current.identity)
        }
    }

    fun toggleBackup() = onButton {
        val current = step
        if (current is Step.ConfirmRemove) step = current.copy(hasBackup = !current.hasBackup)
        if (current is Step.ConfirmReset) step = current.copy(hasBackup = !current.hasBackup)
    }

    fun continueRemove() = onButton {
        val current = step
        if (current is Step.ConfirmRemove && current.hasBackup && !current.card.has2FA) {
            current.card.visibleFingerprint?.let {
                pin.clear()
                step = Step.EnterPin(current.card, current.identity, task = PinTask.RemoveSeed(it))
            }
        }
    }

    /** Back to the check, because the last card may have been another one. */
    fun checkAnotherCard() = onButton {
        when (val current = step) {
            is Step.RemoveNotSure -> step = current.check
            is Step.ResetNotSure -> step = current.check
            is Step.ImportNotSure -> step = current.check
            else -> Unit
        }
    }

    /** "I have no PUK": shows the risk, which must then be accepted separately. */
    fun haveNoPuk() = onButton {
        (step as? Step.ConfirmReset)?.let { if (it.card.resetIsRisky) step = it.copy(noPuk = true) }
    }

    fun toggleRisk() = onButton {
        (step as? Step.ConfirmReset)?.let { if (it.noPuk) step = it.copy(acceptsRisk = !it.acceptsRisk) }
    }

    fun continueReset() = onButton {
        val current = step
        if (current is Step.ConfirmReset && current.canContinue) {
            resetWord = ""
            step = Step.TypeReset(current)
        }
    }

    fun typeReset(letter: Char) = onButton {
        if (step is Step.TypeReset && resetWord.length < RESET_WORD.length) resetWord += letter
    }

    fun deleteResetLetter() = onButton { resetWord = resetWord.dropLast(1) }

    fun submitReset() = onButton {
        val current = step
        if (current is Step.TypeReset && resetWord == RESET_WORD) {
            resetWord = ""
            step = Step.ResetTap(current.confirmed)
        }
    }

    fun submitPin() = onButton {
        val current = step
        if (current is Step.EnterPin && pin.isComplete) {
            pin.hide()
            step = if (current.card.pinTriesLeft == 1) {
                Step.ConfirmLastTry(current.card, current.identity, current.task)
            } else {
                Step.PinTap(current.card, current.identity, lastTryConfirmed = false, task = current.task)
            }
        }
    }

    fun confirmLastTry() = onButton {
        val current = step
        if (current is Step.ConfirmLastTry) {
            step = Step.PinTap(current.card, current.identity, lastTryConfirmed = true, task = current.task)
        }
    }

    fun back() = onButton {
        step = when (val current = step) {
            is Step.Settings -> current.opening
            is Step.About -> current.settings
            is Step.Licenses -> current.about
            is Step.LicenseText -> if (current.work == null) current.about else Step.Licenses(current.about)
            is Step.EnterPin -> {
                pin.clear()
                when (val task = current.task) {
                    PinTask.ShowCard -> Step.Overview(current.card, current.identity)
                    is PinTask.Export -> Step.ChooseExport(current.card, current.identity, task.choice)
                    is PinTask.VerifyAddress -> task.check.from ?: AddressStep.Start(current.card, current.identity, task.check.wallet)
                    is PinTask.ReadKey -> SignStep.ReadKey(current.card, current.identity, task.psbt, task.claim)
                    // A high fee must be confirmed again.
                    is PinTask.Sign -> SignStep.Summary(current.card, current.identity, task.review)
                    is PinTask.RemoveSeed -> Step.ConfirmRemove(current.card, current.identity)
                    is PinTask.ImportSeed -> Step.ConfirmFingerprint(
                        current.card, current.identity, task.count, task.fingerprint, task.hasPassphrase,
                    )
                    is PinTask.SetName -> Step.TypeName(current.card, current.identity)
                    PinTask.FindPin -> Step.ChangeNotSure(current.card, current.identity)
                    is PinTask.CompareSeed -> openingAfter(current, null)
                }
            }
            // The PIN stays, so the user can look at it and correct it.
            is Step.ConfirmLastTry -> Step.EnterPin(current.card, current.identity, task = current.task)
            is Step.PinTap -> Step.EnterPin(current.card, current.identity, task = current.task)
            is Step.ChooseExport -> Step.Overview(current.card, current.identity)
            is Step.EditExport -> Step.ChooseExport(current.card, current.identity, current.choice)
            // From a vault, this forgets the vault.
            is AddressStep.Start -> current.from ?: when (current.wallet) {
                AddressWallet.Automatic -> Step.Overview(current.card, current.identity)
                is AddressWallet.Single -> AddressStep.Start(current.card, current.identity)
                is AddressWallet.Shared -> AddressStep.Start(current.card, current.identity, AddressWallet.Single())
            }
            is AddressStep.EditAccount -> current.from ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.Scan -> current.start ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.Type -> current.start ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.ScanVault -> current.from ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.ChooseVault -> current.from ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.NotInVault ->
                current.check?.from ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is AddressStep.Search ->
                current.check.from ?: AddressStep.Start(current.card, current.identity, current.wallet)
            is SignStep.Scan, is SignStep.Refused, is SignStep.Different -> Step.Overview(current.card, current.identity)
            is SignStep.ScanVault -> SignStep.AskVault(current.card, current.identity, current.psbt)
            is SignStep.ShowVault -> SignStep.AskVault(current.card, current.identity, current.psbt)
            is SignStep.CheckSigned -> SignStep.Summary(current.card, current.identity, current.review)
            is SignStep.Done -> if (current.isChoosing) current.copy(isChoosing = false) else SignStep.Leave(current)
            is SignStep.Leave -> current.done
            // The same step again, with its ticks and its QR code.
            is SignStep.Explain -> current.from
            // Also from the search in the saved vaults, and from the choice between them: a new scan starts it again.
            is SignStep -> SignStep.Scan(current.card, current.identity)
            is AddressStep.Done -> Step.Overview(current.card, current.identity)
            is AddressStep.AskSave -> current.done as Step
            is AddressStep.NameVault -> current.ask
            is AddressStep.SaveConflict -> current.naming
            is SavedStep.All -> current.settings
            is SavedStep.One -> SavedStep.All(current.settings)
            is SavedStep.Rename -> SavedStep.One(current.settings, current.saved)
            is SavedStep.Delete -> SavedStep.One(current.settings, current.saved)
            is VaultsFailed -> current.previous
            is DeleteAllVaults -> current.failed
            is AddressStep.Look, is AddressStep.InVault, is AddressStep.Nowhere ->
                AddressStep.Start(current.card, current.identity, address = current.address)
            is Step.ShowExport -> {
                forgetKey()
                Step.Overview(current.card, current.identity)
            }
            is Step.ConfirmRemove -> Step.Overview(current.card, current.identity)
            // The user must not forget that the seed may be gone.
            is Step.CheckRemoved, is Step.RemoveNotSure, is Step.CheckReset, is Step.ResetNotSure ->
                openingAfter(current, null)
            is Step.ConfirmReset -> Step.Overview(current.card, current.identity)
            is Step.TypeReset -> current.confirmed
            // After the first tap the card is counting, so its status must be read to cancel that.
            is Step.ResetTap ->
                if (current.done == 0) current.confirmed
                else Step.CheckReset(current.confirmed, ResetStop.CANCELLED, mayBeReset = false)
            is Step.ChoosePin -> {
                pin.clear()
                Step.Overview(current.card, current.identity)
            }
            is Step.RepeatPin, is Step.ShowPuk -> {
                pin.clear()
                Step.ChoosePin(current.card, current.identity)
            }
            is Step.SetUpTap -> Step.NameNewCard(current.card, current.identity)
            is Step.RepeatPuk, is Step.NameNewCard -> {
                pin.clear()
                // The same PUK again, so the user can compare it with what was written down.
                Step.ShowPuk(current.card, current.identity)
            }
            is Step.CheckSetUp, is Step.CheckChange, is Step.ChangeNotSure -> openingAfter(current, null)
            is Step.TypeName -> Step.Overview(current.card, current.identity)
            is Step.NameResult -> Step.Overview(current.card, current.identity)
            is Step.TypeOldPin -> {
                pin.clear()
                Step.Overview(current.card, current.identity)
            }
            is Step.TypeNewPin -> {
                pin.clear()
                if (current.isUnblock) Step.TypePuk(current.card, current.identity)
                else Step.TypeOldPin(current.card, current.identity)
            }
            is Step.RepeatNewPin -> {
                pin.clear()
                Step.TypeNewPin(current.card, current.identity, isUnblock = current.isUnblock)
            }
            is Step.ExplainUnblock -> Step.Overview(current.card, current.identity)
            is Step.TypePuk -> {
                typedPuk.clear()
                Step.ExplainUnblock(current.card, current.identity)
            }
            is Step.ConfirmLastPuk, is Step.UnblockTap -> {
                typedPuk.copyFrom(oldPin)
                Step.TypePuk(current.card, current.identity, hasNewPin = newPin.length > 0)
            }
            is Step.CheckUnblock -> openingAfter(current, null)
            is Step.UnblockDone -> Step.Overview(current.card, current.identity)
            is Step.ConfirmLastChange, is Step.ChangeTap -> {
                // The old PIN comes back, so the user can look at it and correct it.
                pin.copyFrom(oldPin)
                Step.TypeOldPin(current.card, current.identity, hasNewPin = true)
            }
            is Step.ChangeDone -> Step.Overview(current.card, current.identity)
            is Step.ExplainRed -> current.overview
            // "No": the words and the seed are wiped.
            is Step.AskMaker -> Step.Overview(current.card, current.identity)
            is Step.ChooseWordCount -> Step.Overview(current.card, current.identity)
            is Step.ScanSeed -> Step.ChooseWordCount(current.card, current.identity)
            is Step.TypeWord -> when {
                current.isFix -> Step.CheckWords(current.card, current.identity, current.count)
                current.place == 0 -> Step.ChooseWordCount(current.card, current.identity)
                else -> {
                    words.edit(current.place - 1)
                    current.copy(place = current.place - 1)
                }
            }
            is Step.CheckWords -> {
                words.edit(current.count - 1)
                Step.TypeWord(current.card, current.identity, current.count, current.count - 1)
            }
            is Step.TypePassphrase -> {
                passphrase.clear()
                firstPassphrase.clear()
                if (current.isRepeat) Step.TypePassphrase(current.card, current.identity, current.count)
                else Step.CheckWords(current.card, current.identity, current.count)
            }
            is Step.ConfirmFingerprint -> Step.TypePassphrase(current.card, current.identity, current.count)
            is Step.CheckImport, is Step.ImportNotSure -> openingAfter(current, null)
            is Step.NotImported -> Step.Overview(current.card, current.identity)
            is Step.ImportResult ->
                current.identity?.let { Step.Overview(current.card, it) } ?: Step.FirstTap()
            is Step.SetUpDone -> Step.Overview(current.card, current.identity)
            else -> Step.FirstTap()
        }
    }

    fun toggleKeyShown() = onButton { isKeyShown = !isKeyShown && exported != null }

    private fun forgetKey() {
        isKeyShown = false
        exported?.clear()
        exported = null
    }

    /** The app went to the background: forget the PIN, the exported key and the card. */
    fun leave() = synchronized(lock) {
        visit++
        pin.clear()
        typedPuk.clear()
        savedVaults = null
        refusals.clear()
        forgetKey()
        resetWord = ""
        vaultTask = null
        step = openingAfter(step, work)
        work = null
    }

    /** The opening screen, with a warning when something about the last card is not finished. */
    private fun openingAfter(current: Step, work: Work?): Step.FirstTap = when (current) {
        is Step.FirstTap -> current.copy(problem = null, pinCheckStopped = false)
        is Step.Settings -> openingAfter(current.opening, null)
        is Step.About -> openingAfter(current.settings.opening, null)
        is Step.Licenses -> openingAfter(current.about, null)
        is Step.LicenseText -> openingAfter(current.about, null)
        is SavedStep -> openingAfter(current.settings.opening, null)
        is VaultsFailed -> openingAfter(current.previous, null)
        is DeleteAllVaults -> openingAfter(current.failed, null)
        is Step.CheckRemoved, is Step.RemoveNotSure -> Step.FirstTap(notKnown = NotKnown.REMOVED)
        is Step.ResetNotSure -> Step.FirstTap(notKnown = NotKnown.RESET)
        is Step.CheckSetUp -> Step.FirstTap(notKnown = NotKnown.SET_UP)
        is Step.CheckImport, is Step.ImportNotSure -> Step.FirstTap(notKnown = NotKnown.IMPORTED)
        is Step.CheckReset ->
            if (current.mayBeReset) Step.FirstTap(notKnown = NotKnown.RESET) else Step.FirstTap(countStopped = true)
        is Step.ResetTap -> when {
            work == Work.RESETTING && current.done == current.confirmed.card.version.resetWay.taps - 1 ->
                Step.FirstTap(notKnown = NotKnown.RESET)
            else -> Step.FirstTap(countStopped = work == Work.RESETTING || current.done > 0)
        }
        else -> when {
            work == Work.SETTING_UP -> Step.FirstTap(notKnown = NotKnown.SET_UP)
            work == Work.IMPORTING || current.pinTask is PinTask.CompareSeed -> Step.FirstTap(notKnown = NotKnown.IMPORTED)
            work == Work.CHANGING_PIN || current is Step.CheckChange || current is Step.ChangeNotSure ||
                current.pinTask == PinTask.FindPin -> Step.FirstTap(notKnown = NotKnown.PIN_CHANGED)
            work == Work.UNBLOCKING || current is Step.CheckUnblock -> Step.FirstTap(notKnown = NotKnown.UNBLOCKED)
            work == Work.NAMING || (current as? Step.CheckAgain)?.reason == Reason.NAME_NOT_SURE ->
                Step.FirstTap(notKnown = NotKnown.NAMED)
            work == Work.REMOVING -> Step.FirstTap(notKnown = NotKnown.REMOVED)
            else -> Step.FirstTap(pinCheckStopped = work?.usesPin == true, isSignedGone = current.hasSigned)
        }
    }

    /** The signed payment was shown, and only this step has it. */
    private val Step.hasSigned: Boolean
        get() = when (this) {
            is SignStep.Done, is SignStep.Leave -> true
            is SignStep.Explain -> from.hasSigned
            is AddressStep.AskSave -> done is SignStep.Done
            is AddressStep.NameVault -> ask.hasSigned
            is AddressStep.SaveConflict -> naming.hasSigned
            else -> false
        }

    companion object {
        /** A card found again so soon after a finished tap is still the same tap. */
        private const val SAME_TAP_MS = 3_000L

        /** For the fingerprint or screen lock. */
        const val MAX_UNLOCK_MS = 120_000L

        const val RESET_WORD = "RESET"
        const val MAX_PASSPHRASE = 100

        /** The shortest and the longest text that can be an address. */
        private const val MIN_ADDRESS = 14
        private const val MAX_ADDRESS = 90
        /** A copied payment link can be longer than an address. */
        private const val MAX_PASTED = 1000
    }
}
