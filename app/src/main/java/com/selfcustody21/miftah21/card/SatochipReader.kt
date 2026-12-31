// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import com.selfcustody21.miftah21.bitcoin.Approval
import com.selfcustody21.miftah21.bitcoin.KeyPath
import com.selfcustody21.miftah21.bitcoin.Vault
import com.selfcustody21.miftah21.bitcoin.WalletKey
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tells cards apart by the key a card signs its secure channel with.
 * v0.16 names its key. Older cards leave 2 to 4 possible keys, and only the real one comes back on
 * the next tap.
 */
class CardIdentity internal constructor(
    private val possibleKeys: Set<String>,
    private val fixedNfcNumber: String? = null,
) {
    fun isSameCardAs(other: CardIdentity) = possibleKeys.any { it in other.possibleKeys }

    internal fun has(key: String) = key in possibleKeys

    /** True only when both numbers are known and fixed. Works without sending anything to the card. */
    fun hasOtherNfcNumberThan(transport: CardTransport): Boolean {
        val other = transport.fixedNfcNumber
        return fixedNfcNumber != null && other != null && fixedNfcNumber != other
    }

    fun hasSameNfcNumberAs(transport: CardTransport) =
        fixedNfcNumber != null && fixedNfcNumber == transport.fixedNfcNumber

    override fun toString() = "CardIdentity"
}

sealed interface ReadResult {
    data class Card(val overview: CardOverview, val identity: CardIdentity) : ReadResult
    data class Failed(val error: CardError) : ReadResult
}

sealed interface PinResult {
    /** The PIN was right, and the overview has the name, fingerprint and authenticity. */
    data class Accepted(val overview: CardOverview) : PinResult

    /** The PIN was right, and [key] is the wallet key that was asked for. */
    data class Exported(val key: WalletKey, val pinTriesLeft: Int) : PinResult

    /** The card with this [fingerprint] was compared with a vault. [paths] of its keys, or null when it is not part of it. */
    data class VaultRead(val fingerprint: String, val paths: List<KeyPath>?, val pinTriesLeft: Int) : PinResult

    /** One signature for each hash. Every one was checked. */
    class Signed(val signatures: List<ByteArray>, val pinTriesLeft: Int) : PinResult

    /** Nothing of what the card gave may be used. */
    data class NotSigned(val reason: SignStop, val pinTriesLeft: Int) : PinResult

    /**
     * The card itself says that the seed is gone. [identityChanged]: it also has a new identity now,
     * so it will not be recognized as the card from the first tap.
     */
    data class Removed(val overview: CardOverview, val identityChanged: Boolean) : PinResult

    /** The remove command was sent, and the card says that the seed is still there. */
    data class NotRemoved(val overview: CardOverview) : PinResult

    /**
     * The remove command was sent, but the status could not be read. The seed may be gone.
     * Never send it again: call [SatochipReader.checkErased] on the next tap.
     */
    data object MayBeRemoved : PinResult

    /** The PIN was right, but two-factor confirmation is on. Nothing was removed. */
    data object TwoFactorOn : PinResult

    /** The PIN was right, but the seed is not the one the user confirmed. Nothing was removed. */
    data object OtherSeed : PinResult

    /**
     * The card has the seed, and gives the right fingerprint. [identity] is the card's identity from now on,
     * or null when it changed and could not be read.
     */
    data class Imported(val overview: CardOverview, val identity: CardIdentity?) : PinResult

    /** The card says that it has a seed now, but with another fingerprint. It must not be used. */
    data class WrongSeed(val overview: CardOverview, val identity: CardIdentity?) : PinResult

    /** The seed was sent, and the card says that it has no seed. */
    data class NotImported(val overview: CardOverview) : PinResult

    /**
     * The seed was sent, but it is not known what the card has now. Never send it again by itself: call
     * [SatochipReader.readAfterImport] on the next tap.
     */
    data object MayBeImported : PinResult

    /** The certificate belongs to another card. Nothing was done, and from v0.16 not even the PIN was sent. */
    data class FalseCertificate(val pinTriesLeft: Int) : PinResult

    /** Nobody asked the user about this [certificate] before the import. The seed was not sent. */
    data class AskMaker(val certificate: CertificateCheck, val pinTriesLeft: Int) : PinResult

    /** The PIN was right, but the card already has a seed. Nothing was sent. */
    data class AlreadySeeded(val overview: CardOverview) : PinResult

    /** The card gives back exactly the name that was sent, or no name if it was removed. */
    data class Named(val label: String?, val pinTriesLeft: Int) : PinResult

    /** The name was sent, but the card gives back [label]. */
    data class NotNamed(val label: String?, val pinTriesLeft: Int) : PinResult

    /** The name was sent, but could not be read back. */
    data object MayBeNamed : PinResult

    /** The PIN was wrong. With 0 tries left it is now locked. Null: tap again to read the tries. */
    data class Wrong(val triesLeft: Int?) : PinResult

    /** Not 4 to 16 valid characters. Not sent, or refused by the card without using a try. */
    data object Invalid : PinResult

    /** The PIN is locked. Not sent, unless it was locked at that very moment. */
    data object Locked : PinResult

    /** Only one try is left and the user did not confirm it. Not sent. */
    data object ConfirmLastTry : PinResult

    /**
     * The PIN was sent, but no clear answer came back. A try may have been used.
     * Never send it again: call [SatochipReader.read] on the next tap to see the tries left.
     */
    data object MayHaveUsedATry : PinResult

    /** The card said yes, but its details could not be read. The user must enter the PIN again. */
    data class NotRead(val error: CardError) : PinResult

    /** Stopped before the PIN was sent, or the card asked for the PIN again. */
    data class Failed(val error: CardError) : PinResult
}

/** The card after an import that was cut off. [isSameCard]: its identity or fixed NFC number proves it. */
sealed interface ImportCheck {
    data class Read(val overview: CardOverview, val identity: CardIdentity, val isSameCard: Boolean) : ImportCheck
    data class Failed(val error: CardError) : ImportCheck
}

/** The name that can be saved right after the set up, in the same tap. */
enum class SetUpName {
    NOT_ASKED,

    /** The card gives back exactly this name. */
    SAVED,
    NOT_SAVED,

    /** The card does not know the command for names. */
    NOT_SUPPORTED,
}

/** What one set up tap did. */
sealed interface SetUpResult {
    /**
     * The card says it is set up, and it accepted the new PIN. Nothing that happens to the [name] changes that.
     * If the name may or may not be on the card, [overview] waits for the PIN again.
     */
    data class Done(val overview: CardOverview, val name: SetUpName = SetUpName.NOT_ASKED) : SetUpResult

    /** The card says it is set up, but it did not accept the new PIN. */
    data class PinNotAccepted(val overview: CardOverview) : SetUpResult

    /** The card still says that it is new. Set up is never sent to it again, see [CardOverview.refusedSetUp]. */
    data class Refused(val overview: CardOverview) : SetUpResult

    /** This card was seen before, with a certificate of another card. Nothing was sent. */
    data class FalseCertificate(val overview: CardOverview) : SetUpResult

    /** It was set up between the first tap and this one. Nothing was sent. */
    data class AlreadySetUp(val overview: CardOverview) : SetUpResult

    /** The PIN and PUK were sent, but the result is not known. Read the status before anything else. */
    data object Unknown : SetUpResult

    /** Stopped before the PIN and PUK were sent. */
    data class NotSent(val error: CardError) : SetUpResult
}

/** What one tap to change the PIN did. */
sealed interface ChangeResult {
    /** The card accepted the new PIN, and then gave what it gives only after the right PIN. */
    data class Done(val overview: CardOverview) : ChangeResult

    /** The card said that the PIN is changed, but it did not accept the new one. The old one may still be right. */
    data class NewNotAccepted(val overview: CardOverview) : ChangeResult

    /** The old PIN was wrong, so nothing changed. With 0 tries left it is now locked. Null: not known. */
    data class WrongOld(val triesLeft: Int?) : ChangeResult

    /** The card refused the format. Nothing changed, and no try was used. */
    data object Refused : ChangeResult

    /** The PIN is locked. Nothing changed. */
    data object Locked : ChangeResult

    /** Only one try is left and the user did not confirm it. Not sent. */
    data object ConfirmLastTry : ChangeResult

    /** The certificate belongs to another card. Nothing changed. */
    data class FalseCertificate(val pinTriesLeft: Int) : ChangeResult

    /** The old PIN was sent alone, but no clear answer came back. Nothing changed. */
    data object MayHaveUsedATry : ChangeResult

    /** The PINs were sent, but it is not known which one is right now. Read the tries before anything else. */
    data object Unknown : ChangeResult

    /** Stopped before the change was sent. */
    data class NotSent(val error: CardError) : ChangeResult
}

/** What one tap to unblock the PIN did. */
sealed interface UnblockResult {
    /** The card says that the PIN has tries again. It is still the old PIN. */
    data class OldPinWorks(val overview: CardOverview) : UnblockResult

    /**
     * The card is unlocked, and [change] says if it has the new PIN: only [ChangeResult.Done],
     * [ChangeResult.NewNotAccepted] or [ChangeResult.Unknown].
     */
    data class NewPin(val change: ChangeResult) : UnblockResult

    /** With 0 tries left the PUK is now locked too. Null: not known. */
    data class WrongPuk(val triesLeft: Int?) : UnblockResult

    /** The PUK is locked. */
    data object PukLocked : UnblockResult

    /** Only one PUK try is left and the user did not confirm it. Not sent. */
    data object ConfirmLastTry : UnblockResult

    /** The PIN is not locked, so there is nothing to unblock. Not sent. */
    data class NotLocked(val overview: CardOverview) : UnblockResult

    /** The PUK was sent, but the result is not known. Read the status before anything else. */
    data object Unknown : UnblockResult

    /** Stopped before the PUK was sent. */
    data class NotSent(val error: CardError) : UnblockResult
}

/** What was erased, and how the card's status proves it. */
enum class Erase(val isDone: (CardOverview) -> Boolean) {
    SEED({ !it.hasSeed }),
    EVERYTHING({ it.isNew }),
}

/** What one tap of the factory reset did. */
sealed interface ResetTapResult {
    /** One of the first four taps worked: the card gave exactly the number that was expected. */
    data object Counted : ResetTapResult

    /** The card itself says that it is new. */
    data class Done(val overview: CardOverview, val whose: ResetCard) : ResetTapResult

    /** The reset command was sent, and the card says that it is not new. */
    data class NotReset(val overview: CardOverview) : ResetTapResult

    /**
     * Stop, and read the status before anything else. That also cancels the count.
     * [mayBeReset]: this was the tap that erases, so the card may already be new.
     */
    data class Stopped(val reason: ResetStop, val mayBeReset: Boolean) : ResetTapResult

    /** No reset command was sent, so the count did not change and the same tap can be done again. */
    data class NotSent(val error: CardError) : ResetTapResult
}

enum class ResetCard {
    SAME,

    /** Another identity, which this version may get from a reset. Its NFC number proves that it is the same card. */
    NEW_IDENTITY,

    /** Another identity on a version that may get one, and no fixed NFC number to prove which card it is. */
    NOT_CONFIRMED,

    /** Another identity, which this version cannot get: another card was reset. */
    ANOTHER,
}

enum class ResetStop {
    NO_ANSWER,
    WRONG_NUMBER,

    /** The NFC number is not the one from the first tap. Nothing was sent to that card. */
    OTHER_NFC_NUMBER,

    /** The user stopped after one or more taps. */
    CANCELLED,
}

/** What a new tap says after a card was lost during an erase. */
sealed interface EraseCheck {
    /** The same card, and it is erased. */
    data class Erased(val overview: CardOverview) : EraseCheck

    /** The same card, and it is not erased. */
    data class NotErased(val overview: CardOverview) : EraseCheck

    /** Another identity. It may be the same card with a new identity, or another card. Never a success. */
    data class NotSure(val overview: CardOverview) : EraseCheck

    data class Failed(val error: CardError) : EraseCheck
}

/** Why a card did not sign. */
enum class SignStop {
    /** The card asks for a second code from another app before it signs. */
    TWO_FACTOR,

    /** It does not have the wallet's key. It got no hash. */
    OTHER_KEY,

    /** What it gave is not a signature for this payment. The card is broken or not genuine. */
    FALSE_SIGNATURE,
}

/** The answer to each of the five reset taps is this, plus the number of taps left. */
private const val SW_RESET_COUNT = 0xFF00

/**
 * Reads a card and checks its PIN. Call it off the main thread: a card can take seconds.
 * [makers] are the makers whose certificates count as known.
 */
class SatochipReader(
    private val makers: List<CardMaker> = KnownMakers.all,
    private val checked: CheckedCards = CheckedCards(),
) {
    private val busy = AtomicBoolean(false)

    /** Hears about every step of every tap. */
    @Volatile
    var watch: TapWatch = TapWatch.None

    /** Cards that refused set up. In memory only, until the app is closed or the card is reset. */
    private val refusedSetUp = CopyOnWriteArrayList<CardIdentity>()

    private fun hasRefused(card: CardIdentity) = refusedSetUp.any { it.isSameCardAs(card) }

    /** What an earlier tap found out about this card. Null when no check was finished yet. */
    fun knownCertificate(card: CardIdentity) = checked.find(card)

    /** Not checked again when this same card was checked before, except with [isAgain]. */
    private fun CardSession.certificate(card: CardIdentity, isAgain: Boolean = false): CertificateCheck? {
        val known = checked.find(card)
        if (known == CertificateCheck.Mismatch || (known != null && !isAgain)) return known
        return checkCertificate(makers)?.also { checked.remember(card, certificateKey, it) }
    }

    /** Everything that needs no PIN. With [expected], any other card is refused. */
    fun read(transport: CardTransport, expected: CardIdentity? = null): ReadResult =
        oneAtATime(ReadResult.Failed(CardError.BUSY)) {
            try {
                val session = CardSession(transport, watch)
                val (overview, identity) = session.open(expected)
                // From v0.16 the certificate check works without the PIN.
                val certificate = if (overview.isSetUp && overview.version.isAtLeast(0, 16)) {
                    session.certificate(identity)
                } else {
                    checked.find(identity).takeIf { it == CertificateCheck.Mismatch }
                }
                ReadResult.Card(
                    overview.copy(
                        certificate = certificate,
                        refusedSetUp = overview.isNew && hasRefused(identity),
                    ),
                    identity,
                )
            } catch (failure: CardFailure) {
                ReadResult.Failed(failure.error)
            }
        }

    /**
     * Gives a new card its [pin] and [puk], sent once and only to the card from the first tap, while it still
     * says that it is new. Then checks the new PIN and the certificate: no version allows that before. Both are always wiped here.
     * Only after that it sends the [name], also once, and never to a card with a false certificate. An empty one is not sent.
     */
    fun setUp(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        puk: ByteArray,
        name: String = "",
    ): SetUpResult = try {
        if (!PinRules.isValid(pin) || !PinRules.isValid(puk)) {
            SetUpResult.NotSent(CardError.BAD_REPLY)
        } else {
            oneAtATime(SetUpResult.NotSent(CardError.BUSY)) {
                setUpOnce(CardSession(transport, watch), expected, pin, puk, name)
            }
        }
    } finally {
        pin.fill(0)
        puk.fill(0)
    }

    private fun setUpOnce(
        session: CardSession,
        expected: CardIdentity,
        pin: ByteArray,
        puk: ByteArray,
        name: String,
    ): SetUpResult {
        val (before, identity) = try {
            session.open(expected)
        } catch (failure: CardFailure) {
            return SetUpResult.NotSent(failure.error)
        }
        when {
            before.isTooOld -> return SetUpResult.NotSent(CardError.TOO_OLD)
            before.isSetUp -> return SetUpResult.AlreadySetUp(before)
            !before.isNew -> return SetUpResult.NotSent(CardError.BAD_REPLY)
            checked.find(identity) == CertificateCheck.Mismatch ->
                return SetUpResult.FalseCertificate(before.copy(certificate = CertificateCheck.Mismatch))
            hasRefused(identity) -> return SetUpResult.Refused(before.copy(refusedSetUp = true))
        }
        session.sendSetUp(pin, puk) ?: return SetUpResult.Unknown
        return try {
            val now = session.readStatus()
            when {
                now.isSetUp -> checkNewPin(session, identity, now, pin, name)
                else -> {
                    refusedSetUp += identity
                    SetUpResult.Refused(now.copy(refusedSetUp = true))
                }
            }
        } catch (_: CardFailure) {
            SetUpResult.Unknown
        }
    }

    private fun checkNewPin(
        session: CardSession, identity: CardIdentity, now: CardOverview, pin: ByteArray, name: String,
    ): SetUpResult =
        when (session.sendPin(pin)) {
            PinReply.Ok -> finishSetUp(session, identity, now, name)
            PinReply.Unknown -> SetUpResult.Unknown
            else -> SetUpResult.PinNotAccepted(now)
        }

    /** The card is set up and accepted the PIN. Whatever goes wrong from here is not a failed set up. */
    private fun finishSetUp(session: CardSession, identity: CardIdentity, now: CardOverview, name: String): SetUpResult.Done {
        var result = if (name.isEmpty()) SetUpName.NOT_ASKED else SetUpName.NOT_SAVED
        // What is certain if the card is lost at this point.
        var known = now.copy(pinEntered = true)
        return try {
            if (session.certificate(identity) == CertificateCheck.Mismatch) {
                return SetUpResult.Done(known.copy(certificate = CertificateCheck.Mismatch), result)
            }
            val overview = if (name.isEmpty()) {
                readAfterPin(session, identity)
            } else {
                if (LabelRules.isValid(name)) {
                    val label = LabelRules.bytes(name)
                    // Until the card gives a name back, nobody knows which one it has.
                    known = now
                    if (session.sendLabel(label) == SW_NO_SUCH_COMMAND) {
                        result = SetUpName.NOT_SUPPORTED
                        known = now.copy(pinEntered = true)
                    } else {
                        val back = session.readRawLabel()
                        known = now.copy(pinEntered = true, label = session.shownLabel(back))
                        if (back.contentEquals(label)) result = SetUpName.SAVED
                    }
                }
                readAfterPin(session, identity, known.label)
            }
            SetUpResult.Done(overview, result)
        } catch (failure: CardFailure) {
            // Asking for the PIN now means that the card never accepted it.
            if (failure.error == CardError.PIN_NEEDED) throw failure
            SetUpResult.Done(known, result)
        }
    }

    /**
     * Changes the PIN from [old] to [new], sent once and only to the card from the first tap. Then checks the
     * new PIN, also once. Both are always wiped here.
     */
    fun changePin(
        transport: CardTransport,
        expected: CardIdentity,
        old: ByteArray,
        new: ByteArray,
        lastTryConfirmed: Boolean = false,
    ): ChangeResult = try {
        if (!PinRules.isValid(old) || !PinRules.isValid(new)) {
            ChangeResult.Refused
        } else {
            oneAtATime(ChangeResult.NotSent(CardError.BUSY)) {
                changeOnce(CardSession(transport, watch), transport, expected, old, new, lastTryConfirmed)
            }
        }
    } finally {
        old.fill(0)
        new.fill(0)
    }

    private fun changeOnce(
        session: CardSession,
        transport: CardTransport,
        expected: CardIdentity,
        old: ByteArray,
        new: ByteArray,
        lastTryConfirmed: Boolean,
    ): ChangeResult {
        val (before, identity) = try {
            session.open(expected)
        } catch (failure: CardFailure) {
            return ChangeResult.NotSent(failure.error)
        }
        when {
            before.isTooOld -> return ChangeResult.NotSent(CardError.TOO_OLD)
            !before.isSetUp -> return ChangeResult.NotSent(CardError.BAD_REPLY)
            before.pinTriesLeft == 0 -> return ChangeResult.Locked
            before.pinTriesLeft == 1 && !lastTryConfirmed -> return ChangeResult.ConfirmLastTry
        }
        // Before v0.16 the certificate needs the PIN. So the old one goes alone first, but only if no tap checked the card yet.
        if (before.version.hasCertificates && !before.version.isAtLeast(0, 16) && checked.find(identity) == null) {
            val reply = try {
                session.sendPin(old)
            } catch (_: CardFailure) {
                PinReply.Unknown
            }
            when (reply) {
                PinReply.Ok -> Unit
                is PinReply.Wrong -> return ChangeResult.WrongOld(session.triesLeft() ?: reply.triesLeft)
                PinReply.Locked -> return ChangeResult.Locked
                PinReply.Refused -> return ChangeResult.Refused
                PinReply.Unknown -> return ChangeResult.MayHaveUsedATry
            }
        }
        val usable = try {
            if (session.certificate(identity) == CertificateCheck.Mismatch) {
                return ChangeResult.FalseCertificate(session.triesLeft() ?: before.pinTriesLeft)
            }
            session.orNew(before, transport, expected)
        } catch (failure: CardFailure) {
            return ChangeResult.NotSent(failure.error)
        }
        return try {
            when (val reply = usable.sendChangePin(old, new)) {
                PinReply.Ok -> checkChangedPin(usable, identity, new)
                is PinReply.Wrong -> ChangeResult.WrongOld(usable.triesLeft() ?: reply.triesLeft)
                PinReply.Locked -> ChangeResult.Locked
                PinReply.Refused -> ChangeResult.Refused
                PinReply.Unknown -> ChangeResult.Unknown
            }
        } catch (_: CardFailure) {
            ChangeResult.Unknown
        }
    }

    /**
     * Unblocks the PIN with the [puk], sent once and only to the card from the first tap, while it says that its
     * PIN is locked. [newPin] is needed exactly when [AppletVersion.unblockWay] is [UnblockWay.NEW_PIN].
     * Both are always wiped here.
     */
    fun unblock(
        transport: CardTransport,
        expected: CardIdentity,
        puk: ByteArray,
        newPin: ByteArray?,
        lastTryConfirmed: Boolean = false,
    ): UnblockResult = try {
        if (!PinRules.isValid(puk) || (newPin != null && !PinRules.isValid(newPin))) {
            UnblockResult.NotSent(CardError.BAD_REPLY)
        } else {
            oneAtATime(UnblockResult.NotSent(CardError.BUSY)) {
                unblockOnce(CardSession(transport, watch), expected, puk, newPin, lastTryConfirmed)
            }
        }
    } finally {
        puk.fill(0)
        newPin?.fill(0)
    }

    private fun unblockOnce(
        session: CardSession,
        expected: CardIdentity,
        puk: ByteArray,
        newPin: ByteArray?,
        lastTryConfirmed: Boolean,
    ): UnblockResult {
        val (before, identity) = try {
            session.open(expected)
        } catch (failure: CardFailure) {
            return UnblockResult.NotSent(failure.error)
        }
        val way = if (newPin == null) UnblockWay.OLD_PIN else UnblockWay.NEW_PIN
        when {
            before.version.unblockWay == UnblockWay.NOT_SUPPORTED -> return UnblockResult.NotSent(CardError.TOO_OLD)
            // A wrong format could use a PUK try.
            !before.isSetUp || before.version.unblockWay != way -> return UnblockResult.NotSent(CardError.BAD_REPLY)
            before.pinTriesLeft > 0 -> return UnblockResult.NotLocked(before)
            before.pukTriesLeft == 0 -> return UnblockResult.PukLocked
            before.pukTriesLeft == 1 && !lastTryConfirmed -> return UnblockResult.ConfirmLastTry
        }
        return try {
            when (val reply = session.sendUnblock(puk, newPin)) {
                PinReply.Ok -> when {
                    newPin != null -> UnblockResult.NewPin(checkChangedPin(session, identity, newPin))
                    else -> session.readStatus().let {
                        if (it.isSetUp && it.pinTriesLeft > 0) UnblockResult.OldPinWorks(it) else UnblockResult.Unknown
                    }
                }
                is PinReply.Wrong -> UnblockResult.WrongPuk(session.pukTriesLeft() ?: reply.triesLeft)
                PinReply.Locked -> UnblockResult.PukLocked
                PinReply.Refused, PinReply.Unknown -> UnblockResult.Unknown
            }
        } catch (_: CardFailure) {
            UnblockResult.Unknown
        }
    }

    private fun CardSession.pukTriesLeft(): Int? = try {
        readStatus().pukTriesLeft
    } catch (_: CardFailure) {
        null
    }

    /** The card said "changed". That counts only when it accepts the [new] PIN. */
    private fun checkChangedPin(session: CardSession, identity: CardIdentity, new: ByteArray): ChangeResult {
        // A changed PIN has all its tries again. If not, something is wrong, and the check could lock the card.
        if (session.readStatus().pinTriesLeft < 2) return ChangeResult.Unknown
        return when (session.sendPin(new)) {
            PinReply.Ok -> try {
                ChangeResult.Done(readAfterPin(session, identity))
            } catch (failure: CardFailure) {
                // Asking for the PIN now means that the card never accepted it.
                if (failure.error == CardError.PIN_NEEDED) throw failure
                // "OK" alone is no proof.
                ChangeResult.Unknown
            }
            is PinReply.Wrong, PinReply.Locked -> ChangeResult.NewNotAccepted(session.readStatus())
            PinReply.Refused, PinReply.Unknown -> ChangeResult.Unknown
        }
    }

    /**
     * Sends [pin] at most once, to the card from the first tap only, then reads what needs the PIN.
     * [pin] is always wiped, whatever happens, so the same entry can never be sent again.
     * Also for a card with a false certificate: it can still be unlocked and emptied.
     */
    fun enterPin(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        lastTryConfirmed: Boolean = false,
    ): PinResult = withPin(transport, expected, pin, lastTryConfirmed, check = null) { session, card ->
        PinResult.Accepted(readAfterPin(session, card))
    }

    /**
     * Sends [pin] with the same rules as [enterPin], then reads the wallet key at [path].
     * Taproot is refused here too, before the card is contacted, so no screen can get around it.
     */
    fun exportWallet(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        path: KeyPath,
        lastTryConfirmed: Boolean = false,
    ): PinResult = readKey(transport, expected, pin, path, lastTryConfirmed) { it.readWalletKey(path, isForExport = true) }

    /**
     * Like [exportWallet], but only for use inside Miftah21: it asks the card for one key and not for three.
     * [fingerprint]: from the tap that showed the card. It is compared again before anything is signed.
     */
    fun readOwnKey(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        path: KeyPath,
        fingerprint: String?,
        lastTryConfirmed: Boolean = false,
    ): PinResult = readKey(transport, expected, pin, path, lastTryConfirmed) {
        it.readWalletKey(path, isForExport = false, fingerprint ?: it.readFingerprint())
    }

    private fun readKey(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        path: KeyPath,
        lastTryConfirmed: Boolean,
        read: (CardSession) -> WalletKey,
    ): PinResult {
        if (isNotAllowed(path)) {
            pin.fill(0)
            return PinResult.Failed(CardError.PATH_NOT_ALLOWED)
        }
        return withPin(transport, expected, pin, lastTryConfirmed) { session, _ ->
            val triesLeft = session.readStatus().pinTriesLeft
            if (triesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
            PinResult.Exported(read(session), triesLeft)
        }
    }

    /** Sends [pin] with the same rules as [enterPin], then the [name], once. An empty one removes the name. */
    fun setName(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        name: String,
        lastTryConfirmed: Boolean = false,
    ): PinResult {
        if (!LabelRules.isValid(name)) {
            pin.fill(0)
            return PinResult.Failed(CardError.BAD_REPLY)
        }
        return withPin(transport, expected, pin, lastTryConfirmed) { session, _ ->
            val label = LabelRules.bytes(name)
            session.sendLabel(label)
            try {
                val now = session.readRawLabel()
                val triesLeft = session.readStatus().pinTriesLeft
                val shown = session.shownLabel(now)
                if (now.contentEquals(label)) PinResult.Named(shown, triesLeft) else PinResult.NotNamed(shown, triesLeft)
            } catch (_: CardFailure) {
                PinResult.MayBeNamed
            }
        }
    }

    /**
     * Sends [pin] with the same rules as [enterPin], then compares the card's own keys with those of the [vault].
     * It reads with the same commands as [exportWallet]. Every key that the vault says is from this card must be
     * exactly the one that the card gives: one wrong key means that somebody changed the vault.
     */
    fun findInVault(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        vault: Vault,
        lastTryConfirmed: Boolean = false,
    ): PinResult = withPin(transport, expected, pin, lastTryConfirmed) { session, _ ->
        val triesLeft = session.readStatus().pinTriesLeft
        if (triesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
        val fingerprint = session.readFingerprint().lowercase()
        val claimed = vault.keys.filter { it.fingerprint == fingerprint }
        val isPart = claimed.isNotEmpty() && claimed.all { key ->
            val own = session.readWalletKey(key.path, isForExport = false)
            own.isSame(key).also { own.clear() }
        }
        PinResult.VaultRead(fingerprint, claimed.map { it.path }.takeIf { isPart }, triesLeft)
    }

    /**
     * Sends [pin] with the same rules as [enterPin], then lets the card sign what the user approved.
     *
     * The card must first prove every key that the wallet, or without the vault the payment, says is from this card. Only
     * then it gets the first hash. Every signature is checked at once, and the first false one stops everything. [onStart] is called before the first hash leaves the phone,
     * [onSigned] after every signature. A lost card is never asked again by itself: signing changes nothing on it.
     */
    fun sign(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        approval: Approval,
        lastTryConfirmed: Boolean = false,
        onStart: () -> Unit = {},
        onSigned: (Int) -> Unit = {},
    ): PinResult {
        // The payment was checked before. This is the last place before the card, with the same rule as for an export.
        if ((approval.ownOrigins.map { it.path } + approval.claimedKeys.keys).any(::isNotAllowed)) {
            pin.fill(0)
            return PinResult.Failed(CardError.PATH_NOT_ALLOWED)
        }
        return withPin(transport, expected, pin, lastTryConfirmed) { session, _ -> signWith(session, approval, onStart, onSigned) }
    }

    private fun isNotAllowed(path: KeyPath) = path.isTaproot || path.isForAnotherCoin

    private fun signWith(session: CardSession, approval: Approval, onStart: () -> Unit, onSigned: (Int) -> Unit): PinResult {
        val now = session.readStatus()
        if (now.pinTriesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
        fun stop(reason: SignStop) = PinResult.NotSigned(reason, now.pinTriesLeft)
        if (now.has2FA) return stop(SignStop.TWO_FACTOR)
        if (!now.hasSeed) return stop(SignStop.OTHER_KEY)
        fun has(path: KeyPath, isRight: (WalletKey) -> Boolean): Boolean {
            val own = session.readWalletKey(path, isForExport = false)
            return isRight(own).also { own.clear() }
        }
        val areRight = approval.ownOrigins.all { origin -> has(origin.path, origin::isSame) } &&
            approval.claimedKeys.all { (account, keys) ->
                has(account) { own -> own.node?.let { node -> keys.all { it.isBelow(node) } } == true }
            }
        if (!areRight) return stop(SignStop.OTHER_KEY)
        onStart()
        // Inputs with the same key come together, so the card makes each key only once.
        val signatures = arrayOfNulls<ByteArray>(approval.toSign.size)
        approval.toSign.withIndex().groupBy { it.value.path }.values.flatten().forEachIndexed { done, (at, one) ->
            signatures[at] = session.sign(one) ?: return stop(SignStop.FALSE_SIGNATURE)
            onSigned(done + 1)
        }
        return PinResult.Signed(signatures.map { it!! }, now.pinTriesLeft)
    }

    /**
     * Sends [pin] with the same rules as [enterPin], then removes the seed with this [fingerprint].
     * The remove command is sent at most once, and only after all checks in this same tap.
     * Also for a card with a false certificate.
     */
    fun removeSeed(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        fingerprint: String,
        lastTryConfirmed: Boolean = false,
    ): PinResult = withPin(transport, expected, pin, lastTryConfirmed, check = null) { session, _ ->
        val before = session.readStatus()
        if (!before.isSetUp || !before.hasSeed || before.pinTriesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
        when {
            before.has2FA -> PinResult.TwoFactorOn
            !session.readFingerprint().equals(fingerprint, ignoreCase = true) -> PinResult.OtherSeed
            else -> {
                session.sendRemoveSeed(pin)
                afterRemove(session, transport, expected, before)
            }
        }
    }

    /** From here on, any problem means that the seed may be gone. */
    private fun afterRemove(
        session: CardSession,
        transport: CardTransport,
        expected: CardIdentity,
        before: CardOverview,
    ): PinResult {
        val now = try {
            session.readStatus()
        } catch (_: CardFailure) {
            return PinResult.MayBeRemoved
        }
        if (!now.isSetUp || now.version != before.version) return PinResult.MayBeRemoved
        if (now.hasSeed) return PinResult.NotRemoved(now)
        // The card never left the phone, so it is the same card, even with a new identity.
        val changed = before.version.mayChangeIdentity && try {
            val identity = CardSession(transport, watch).open(null).second
            rememberFalse(expected, identity)
            !identity.isSameCardAs(expected)
        } catch (_: CardFailure) {
            false
        }
        return PinResult.Removed(now, changed)
    }

    /**
     * Sends [pin] with the same rules as [enterPin], then the [seed]: at most once, and only while the card
     * has none, and never to a card with a false certificate. The certificate is always checked in this tap. Without a
     * certificate, or with one of an unknown maker, the seed is sent only when the user said yes to exactly that: [agreedTo].
     * Then reads the [fingerprint] back from the card. The seed is always wiped here.
     */
    fun importSeed(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        seed: ByteArray,
        fingerprint: String,
        lastTryConfirmed: Boolean = false,
        agreedTo: CertificateCheck? = null,
    ): PinResult = try {
        withPin(transport, expected, pin, lastTryConfirmed, { session, card, now -> checkBeforeImport(session, card, now, agreedTo) }) { session, _ ->
            val before = session.readStatus()
            if (!before.isSetUp || before.pinTriesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
            if (before.hasSeed) {
                PinResult.AlreadySeeded(before)
            } else {
                session.sendImportSeed(seed)
                afterImport(session, transport, expected, before, fingerprint)
            }
        }
    } finally {
        seed.fill(0)
    }

    private fun checkBeforeImport(
        session: CardSession, card: CardIdentity, now: CardOverview, agreedTo: CertificateCheck?,
    ): PinResult? {
        // The first check may have been stopped. Without an answer it goes on, as the user was told before.
        val certificate = session.certificate(card, isAgain = true) ?: checked.find(card)
        session.error?.let { throw CardFailure(it) }
        return when (certificate) {
            CertificateCheck.Mismatch -> PinResult.FalseCertificate(now.pinTriesLeft)
            CertificateCheck.None, CertificateCheck.UnknownMaker ->
                PinResult.AskMaker(certificate, now.pinTriesLeft).takeIf { certificate != agreedTo && !now.hasSeed }
            is CertificateCheck.Verified, null -> null
        }
    }

    /** From here on, any problem means that the seed may be on the card. */
    private fun afterImport(
        session: CardSession,
        transport: CardTransport,
        expected: CardIdentity,
        before: CardOverview,
        fingerprint: String,
    ): PinResult {
        val now = try {
            session.readStatus().let { if (it.hasSeed) it.copy(masterFingerprint = session.readFingerprint()) else it }
        } catch (_: CardFailure) {
            return PinResult.MayBeImported
        }
        if (!now.isSetUp || now.version != before.version) return PinResult.MayBeImported
        if (!now.hasSeed) return PinResult.NotImported(now)
        // The card never left the phone, so it is the same card, even with a new identity.
        val identity = if (before.version.mayChangeIdentity) {
            try {
                CardSession(transport, watch).open(null).second
            } catch (_: CardFailure) {
                null
            }
        } else {
            expected
        }
        val overview = now.copy(pinEntered = true)
        return if (now.masterFingerprint.equals(fingerprint, ignoreCase = true)) {
            PinResult.Imported(overview, identity)
        } else {
            PinResult.WrongSeed(overview, identity)
        }
    }

    /** Reads the status after a card of this [version] was lost during an import. Nothing is sent again. */
    fun readAfterImport(transport: CardTransport, expected: CardIdentity, version: AppletVersion): ImportCheck =
        oneAtATime(ImportCheck.Failed(CardError.BUSY)) {
            try {
                val (now, identity) = CardSession(transport, watch).open(expected.takeUnless { version.mayChangeIdentity })
                val isSame = identity.isSameCardAs(expected) || expected.hasSameNfcNumberAs(transport)
                ImportCheck.Read(now, identity, isSame)
            } catch (failure: CardFailure) {
                ImportCheck.Failed(failure.error)
            }
        }

    /**
     * One of the five taps of the factory reset on v0.12-0.4 to v0.15. [left] is the number the card must
     * answer: 4, 3, 2, 1 and then 0, which means that it is erased. The card counts, not the app.
     * Which card this is cannot be checked with a command, because that would cancel the count.
     */
    fun countReset(transport: CardTransport, expected: CardIdentity, version: AppletVersion, left: Int): ResetTapResult =
        oneAtATime(ResetTapResult.NotSent(CardError.BUSY)) {
            if (version.resetWay != ResetWay.FIVE_TAPS) {
                return@oneAtATime ResetTapResult.NotSent(CardError.TOO_OLD)
            }
            if (expected.hasOtherNfcNumberThan(transport)) {
                return@oneAtATime ResetTapResult.Stopped(ResetStop.OTHER_NFC_NUMBER, mayBeReset = false)
            }
            val session = CardSession(transport, watch)
            try {
                session.select()
            } catch (failure: CardFailure) {
                return@oneAtATime ResetTapResult.NotSent(failure.error)
            }
            when (session.sendResetCount()) {
                null -> ResetTapResult.Stopped(ResetStop.NO_ANSWER, mayBeReset = left == 0)
                // The card says it is erased. Believe it, even if it comes too early.
                SW_RESET_COUNT -> afterCount(transport, expected, version)
                SW_RESET_COUNT + left -> ResetTapResult.Counted
                else -> ResetTapResult.Stopped(ResetStop.WRONG_NUMBER, mayBeReset = left == 0)
            }
        }

    /** The count is over, so now the status and the identity can be read in the same tap. */
    private fun afterCount(transport: CardTransport, expected: CardIdentity, version: AppletVersion): ResetTapResult {
        val (now, identity) = try {
            CardSession(transport, watch).open(null)
        } catch (_: CardFailure) {
            return ResetTapResult.Stopped(ResetStop.NO_ANSWER, mayBeReset = true)
        }
        // The card said "done", so it may be set up again.
        if (now.isNew) refusedSetUp.removeAll { it.isSameCardAs(expected) }
        // Its fixed NFC number proves that it is the same card.
        if (expected.hasSameNfcNumberAs(transport)) rememberFalse(expected, identity)
        return when {
            !now.isNew -> ResetTapResult.NotReset(now)
            identity.isSameCardAs(expected) -> ResetTapResult.Done(now, ResetCard.SAME)
            version.mayChangeIdentity -> ResetTapResult.Done(
                now,
                if (expected.hasSameNfcNumberAs(transport)) ResetCard.NEW_IDENTITY else ResetCard.NOT_CONFIRMED,
            )
            else -> ResetTapResult.Done(now, ResetCard.ANOTHER)
        }
    }

    /** The same card with a new identity. An erase does not change the certificate. */
    private fun rememberFalse(before: CardIdentity, now: CardIdentity) {
        if (checked.find(before) == CertificateCheck.Mismatch) checked.remember(now, null, CertificateCheck.Mismatch)
    }

    /** The factory reset of v0.16: one tap, only on the card from the first tap, one command. */
    fun reset(transport: CardTransport, expected: CardIdentity): ResetTapResult =
        oneAtATime(ResetTapResult.NotSent(CardError.BUSY)) {
            val session = CardSession(transport, watch)
            try {
                val (before, _) = session.open(expected)
                if (before.version.resetWay != ResetWay.ONE_TAP || before.isNew) throw CardFailure(CardError.BAD_REPLY)
            } catch (failure: CardFailure) {
                return@oneAtATime ResetTapResult.NotSent(failure.error)
            }
            session.sendReset()
            try {
                val now = session.readStatus()
                if (now.isNew) ResetTapResult.Done(now, ResetCard.SAME) else ResetTapResult.NotReset(now)
            } catch (_: CardFailure) {
                ResetTapResult.Stopped(ResetStop.NO_ANSWER, mayBeReset = true)
            }
        }

    /**
     * Reads the status after [erased] was lost during an erase. No PIN, and nothing is sent again.
     * Cards that always keep their identity are still recognized, so any other card is refused. The same
     * when nothing can be erased yet ([mayBeErased] is false): then the identity cannot have changed.
     */
    fun checkErased(
        transport: CardTransport,
        expected: CardIdentity,
        erased: AppletVersion,
        what: Erase = Erase.SEED,
        mayBeErased: Boolean = true,
    ): EraseCheck =
        oneAtATime(EraseCheck.Failed(CardError.BUSY)) {
            try {
                val (now, identity) = CardSession(transport, watch).open(
                    expected.takeUnless { mayBeErased && erased.mayChangeIdentity },
                )
                when {
                    !identity.isSameCardAs(expected) -> EraseCheck.NotSure(now)
                    what.isDone(now) -> EraseCheck.Erased(now)
                    else -> EraseCheck.NotErased(now)
                }
            } catch (failure: CardFailure) {
                EraseCheck.Failed(failure.error)
            }
        }

    /** A card with a false certificate gets nothing and is asked for nothing. */
    private fun stopFalse(session: CardSession, card: CardIdentity, now: CardOverview): PinResult? =
        PinResult.FalseCertificate(now.pinTriesLeft).takeIf { session.certificate(card) == CertificateCheck.Mismatch }

    /**
     * [check] looks at the certificate, and can stop everything. From v0.16 this is before the PIN. Older cards show the
     * certificate only after the PIN, so there it is right after it. Null: this is also for a card with a false certificate.
     */
    private fun withPin(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        lastTryConfirmed: Boolean,
        check: ((CardSession, CardIdentity, CardOverview) -> PinResult?)? = ::stopFalse,
        afterPin: (CardSession, CardIdentity) -> PinResult,
    ): PinResult = try {
        if (!PinRules.isValid(pin)) {
            PinResult.Invalid
        } else {
            oneAtATime(PinResult.Failed(CardError.BUSY)) {
                try {
                    checkPin(transport, expected, pin, lastTryConfirmed, check, afterPin)
                } catch (failure: CardFailure) {
                    PinResult.Failed(failure.error)
                }
            }
        }
    } finally {
        pin.fill(0)
    }

    private fun CardSession.open(expected: CardIdentity?): Pair<CardOverview, CardIdentity> {
        select()
        val overview = readStatus()
        val identity = openSecureChannel()
        if (expected != null && !identity.isSameCardAs(expected)) throw CardFailure(CardError.DIFFERENT_CARD)
        return overview to identity
    }

    /**
     * A check that got no clear answer can end the session. Then a new one is opened, because an unfinished check does not
     * block a card. Before v0.16 that would need the PIN again, so there the user must tap once more.
     */
    private fun CardSession.orNew(now: CardOverview, transport: CardTransport, expected: CardIdentity): CardSession {
        val reason = error ?: return this
        if (!now.version.isAtLeast(0, 16)) throw CardFailure(reason)
        return CardSession(transport, watch).also { it.open(expected) }
    }

    private fun checkPin(
        transport: CardTransport,
        expected: CardIdentity,
        pin: ByteArray,
        lastTryConfirmed: Boolean,
        check: ((CardSession, CardIdentity, CardOverview) -> PinResult?)?,
        afterPin: (CardSession, CardIdentity) -> PinResult,
    ): PinResult {
        var session = CardSession(transport, watch)
        val (before, identity) = session.open(expected)
        val isCheckedFirst = before.version.isAtLeast(0, 16)
        return when {
            before.isTooOld -> PinResult.Failed(CardError.TOO_OLD)
            // The card was reset after the first tap: there is no PIN to check.
            !before.isSetUp -> PinResult.Failed(CardError.BAD_REPLY)
            before.pinTriesLeft == 0 -> PinResult.Locked
            before.pinTriesLeft == 1 && !lastTryConfirmed -> PinResult.ConfirmLastTry
            else -> {
                if (isCheckedFirst && check != null) {
                    check(session, identity, before)?.let { return it }
                    session = session.orNew(before, transport, expected)
                }
                when (val reply = session.sendPin(pin)) {
                    // A right PIN gives all tries back.
                    PinReply.Ok -> afterRightPin {
                        check?.takeIf { !isCheckedFirst }?.invoke(session, identity, before.copy(pinTriesLeft = MAX_TRIES))
                            ?: afterPin(session, identity)
                    }
                    is PinReply.Wrong -> PinResult.Wrong(session.triesLeft() ?: reply.triesLeft)
                    PinReply.Locked -> PinResult.Locked
                    PinReply.Refused -> PinResult.Invalid
                    PinReply.Unknown -> PinResult.MayHaveUsedATry
                }
            }
        }
    }

    private fun CardSession.triesLeft(): Int? = try {
        readStatus().pinTriesLeft
    } catch (_: CardFailure) {
        null
    }

    private fun readAfterPin(session: CardSession, identity: CardIdentity, label: String? = session.readLabel()): CardOverview {
        val overview = session.readStatus()
        if (!overview.isSetUp || overview.pinTriesLeft == 0) throw CardFailure(CardError.BAD_REPLY)
        val fingerprint = if (overview.hasSeed) session.readFingerprint() else null
        return overview.copy(
            pinEntered = true,
            label = label,
            masterFingerprint = fingerprint,
            certificate = session.certificate(identity),
        )
    }

    private fun afterRightPin(read: () -> PinResult): PinResult = try {
        read()
    } catch (failure: CardFailure) {
        // Asking for the PIN now means that the card never accepted it.
        if (failure.error == CardError.PIN_NEEDED) throw failure
        PinResult.NotRead(failure.error)
    }

    private fun <T> oneAtATime(ifBusy: T, block: () -> T): T {
        if (!busy.compareAndSet(false, true)) return ifBusy
        return try {
            block()
        } finally {
            busy.set(false)
        }
    }
}
