// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.ui

import androidx.compose.ui.unit.sp
import com.selfcustody21.miftah21.R
import com.selfcustody21.miftah21.bitcoin.AddressProblem
import com.selfcustody21.miftah21.bitcoin.PaymentProblem
import com.selfcustody21.miftah21.bitcoin.VaultProblem
import com.selfcustody21.miftah21.card.Authenticity
import com.selfcustody21.miftah21.card.CardError
import com.selfcustody21.miftah21.card.SetUpName
import com.selfcustody21.miftah21.card.SignStop
import com.selfcustody21.miftah21.flow.AddressOutcome
import com.selfcustody21.miftah21.flow.AddressStep
import com.selfcustody21.miftah21.flow.ImportOutcome
import com.selfcustody21.miftah21.flow.NameOutcome
import com.selfcustody21.miftah21.flow.RemoveOutcome
import com.selfcustody21.miftah21.flow.ResetOutcome
import com.selfcustody21.miftah21.flow.SetUpOutcome
import com.selfcustody21.miftah21.flow.SignStep
import com.selfcustody21.miftah21.flow.Step
import com.selfcustody21.miftah21.flow.UnblockOutcome
import com.selfcustody21.miftah21.preview.SampleSteps
import com.selfcustody21.miftah21.ui.theme.DarkPalette
import com.selfcustody21.miftah21.ui.theme.LightPalette
import com.selfcustody21.miftah21.ui.theme.MiftahTextStyles
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Green means "confirmed by the card", and never appears when Miftah21 is not certain. */
class ConfirmedTest {
    private val steps = SampleSteps.all

    private fun greenOutcomes(outcomeOf: (Step) -> Any?) =
        steps.values.filter { it.confirmedTexts() != null }.mapNotNull(outcomeOf).toSet()

    private fun allOutcomes(outcomeOf: (Step) -> Any?) = steps.values.mapNotNull(outcomeOf).toSet()

    @Test
    fun onlyConfirmedOutcomesAreGreen() {
        val expected: List<Triple<Set<Any>, Set<Any>, (Step) -> Any?>> = listOf(
            Triple(SetUpOutcome.entries.toSet(), setOf(SetUpOutcome.DONE, SetUpOutcome.FOUND)) { (it as? Step.SetUpDone)?.outcome },
            Triple(ImportOutcome.entries.toSet(), setOf(ImportOutcome.DONE)) { (it as? Step.ImportResult)?.outcome },
            Triple(RemoveOutcome.entries.toSet(), setOf(RemoveOutcome.REMOVED, RemoveOutcome.REMOVED_NEW_IDENTITY)) {
                (it as? Step.RemoveResult)?.outcome
            },
            Triple(ResetOutcome.entries.toSet(), setOf(ResetOutcome.RESET, ResetOutcome.RESET_NEW_IDENTITY)) {
                (it as? Step.ResetResult)?.outcome
            },
            Triple(UnblockOutcome.entries.toSet(), setOf(UnblockOutcome.OLD_PIN, UnblockOutcome.NEW_PIN)) {
                (it as? Step.UnblockDone)?.outcome
            },
            Triple(NameOutcome.entries.toSet(), setOf(NameOutcome.SAVED, NameOutcome.REMOVED)) {
                (it as? Step.NameResult)?.outcome
            },
            Triple(AddressOutcome.entries.toSet(), setOf(AddressOutcome.FOUND)) { (it as? AddressStep.Done)?.outcome },
        )
        for ((all, green, outcomeOf) in expected) {
            assertEquals("every outcome has a sample", all, allOutcomes(outcomeOf))
            assertEquals(green, greenOutcomes(outcomeOf))
        }
    }

    /** Also the five reset taps, every "Not sure" screen, and every other screen that waits for a card. */
    @Test
    fun noOtherScreenIsGreen() {
        val results = setOf(
            Step.SetUpDone::class, Step.ImportResult::class, Step.RemoveResult::class, Step.ResetResult::class,
            Step.ChangeDone::class, Step.UnblockDone::class, Step.NameResult::class,
            AddressStep.Done::class, SignStep.Done::class,
        )
        for ((name, step) in steps) if (step::class !in results) assertNull(name, step.confirmedTexts())
    }

    @Test
    fun onlyVerifiedIsGreen() {
        val cards = steps.values.filterIsInstance<Step.Overview>().map { it.card }
        assertEquals(Authenticity.entries.toSet(), cards.map { it.authenticity }.toSet())
        assertEquals(setOf(Authenticity.VERIFIED), cards.filter { it.isMakerGreen }.map { it.authenticity }.toSet())
    }

    /** A card without a known maker is normal, so it gets an explanation and no warning. */
    @Test
    fun onlyTheTwoNormalResultsAreExplained() {
        val texts = Authenticity.entries.associateWith { it.explanation() }.filterValues { it != null }
        val expected = mapOf(
            Authenticity.UNKNOWN_MAKER to R.string.overview_unknown_maker_info,
            Authenticity.NO_CERTIFICATE to R.string.overview_no_certificate_info,
        )
        assertEquals(expected, texts)
        for (name in listOf("maker_unknown", "maker_none")) assertFalse(name, (steps.getValue(name) as Step.Overview).card.hasRedWarning)
    }

    /** The explanation must look like a quiet note: small, with an "i", in no warning color, and the icon is not read aloud. */
    @Test
    fun theExplanationLooksLikeANote() {
        val files = File("src/main/java/com/selfcustody21/miftah21/ui")
        assertTrue("card.authenticity.explanation()?.let { Note(stringResource(it)" in File(files, "OverviewScreen.kt").readText())
        val note = File(files, "Components.kt").readText().substringAfter("fun Note(").substringBefore("\n}")
        assertTrue(note, "Icon(painterResource(R.drawable.ic_info), null, tint = style.color" in note)
        for (word in listOf("Orange", "Danger", "ic_warning", "border(")) assertFalse(word, word in note)
        for (colors in listOf(LightPalette, DarkPalette)) {
            val style = MiftahTextStyles(colors).Note
            assertEquals(12.sp, style.fontSize)
            assertEquals(colors.Muted, style.color)
        }
    }

    /** The emulator checks the same for what is really drawn on every screen, see LayoutAudit. */
    @Test
    fun greenIsNeverNextToARedWarning() {
        val red = steps.filterValues { (it as? Step.Overview)?.card?.hasRedWarning == true }
        for (name in listOf("maker_mismatch", "locked", "too_old")) assertTrue(name, name in red)
        for ((name, step) in red) {
            val card = (step as Step.Overview).card
            assertFalse(name, card.isReadyGreen || card.isMakerGreen)
        }
        assertTrue((steps.getValue("ready") as Step.Overview).card.run { isReadyGreen && isMakerGreen })
    }

    /** The address matches, but the vault, the card or the comparison is not right. */
    @Test
    fun aMatchingAddressWithADoubtIsNotGreen() {
        val doubts = mapOf(
            "vault_found_different" to Doubt.DIFFERENT_VAULT, "vault_found_different_change" to Doubt.DIFFERENT_VAULT,
            "vault_found_long_path" to Doubt.LONG_PATH, "vault_found_not_compared" to Doubt.NOT_COMPARED, "vault_found_mismatch" to Doubt.FAKE_CARD,
            "address_found_mismatch" to Doubt.FAKE_CARD,
            "vault_found_not_confirmed" to Doubt.NOT_CONFIRMED, "vault_found_not_confirmed_change" to Doubt.NOT_CONFIRMED,
        )
        for ((name, step) in steps) {
            val done = step as? AddressStep.Done ?: continue
            assertEquals(name, doubts[name], done.doubt)
            assertEquals(name, done.outcome == AddressOutcome.FOUND && name !in doubts, done.confirmedTexts() != null)
        }
        for (name in doubts.keys) assertTrue(name, name in steps)
    }

    @Test
    fun aNextStepHasItsOwnBox() {
        val done = steps.getValue("set_up_done").confirmedTexts()
        assertEquals(ResultTexts(R.string.set_up_done, R.string.next_import), done)
        // The name is only called saved when the card gave it back.
        val names = steps.values.filterIsInstance<Step.SetUpDone>().groupBy { it.name }
        assertEquals(SetUpName.entries.toSet(), names.keys)
        for ((name, all) in names) for (step in all) {
            assertEquals(name == SetUpName.SAVED, step.confirmedTexts()?.confirmed == R.string.set_up_done_named)
        }
        assertEquals(R.string.import_keep, steps.getValue("import_done").confirmedTexts()?.next)
    }

    /** The warning and its tick have a sample in both states, so LayoutAudit sees them. */
    @Test
    fun unprovenAmountsHaveSamples() {
        val summaries = steps.values.filterIsInstance<SignStep.Summary>().filter { it.review.payment.hasUnprovenAmounts }
        assertEquals(setOf(true, false), summaries.map { it.canSign }.toSet())
    }

    /** The words that the owner of a wallet reads. A change address never looks as good as a receive address. */
    @Test
    fun aChangeAddressHasAWarning() {
        assertEquals(ResultTexts(R.string.address_yours), steps.getValue("address_found").confirmedTexts())
        val change = ResultTexts(R.string.address_yours, R.string.address_change_warning, isUnusual = true)
        assertEquals(change, steps.getValue("address_found_change").confirmedTexts())
        // A vault never belongs to the card alone.
        assertEquals(ResultTexts(R.string.address_in_vault), steps.getValue("vault_found").confirmedTexts())
        val vaultChange = ResultTexts(R.string.address_in_vault, R.string.address_change_warning, isUnusual = true)
        assertEquals(vaultChange, steps.getValue("vault_found_change").confirmedTexts())
    }

    /** Red only for danger. A normal situation is refused in neutral colors. */
    @Test
    fun onlyDangerIsRed() {
        assertEquals(
            setOf(
                PaymentProblem.SECRET, PaymentProblem.CHANGED_VAULT, PaymentProblem.DIFFERENT_VAULT, PaymentProblem.OTHER_KEYS,
                PaymentProblem.HASH_TYPE, PaymentProblem.WRONG_PREVIOUS_PAYMENT, PaymentProblem.WRONG_AMOUNTS, PaymentProblem.CHANGED_AMOUNT,
                PaymentProblem.UNKNOWN_OUTPUT, PaymentProblem.MONEY_IN_DATA, PaymentProblem.FALSE_CHANGE,
                PaymentProblem.FALSE_SIGNATURE,
            ),
            PaymentProblem.entries.filter { it.isDanger }.toSet(),
        )
        assertEquals(setOf(SignStop.FAKE_CARD, SignStop.FALSE_SIGNATURE), SignStop.entries.filter { it.isDanger }.toSet())
        assertEquals(
            setOf(VaultProblem.WRONG_CHECKSUM, VaultProblem.PRIVATE_KEY, VaultProblem.KEY_COUNT, VaultProblem.REPEATED_KEY),
            VaultProblem.entries.filter { it.isDanger }.toSet(),
        )
        assertEquals(listOf(AddressProblem.OTHER_VAULT_TYPE), AddressProblem.entries.filter { it.isDanger })
        assertEquals(listOf(CardError.NOT_ENCRYPTED), CardError.entries.filter { it.isDanger })
    }

    /** Green is drawn only by the shared parts, so no screen can add its own. */
    @Test
    fun noScreenUsesGreenItself() {
        val files = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "MiftahTheme.kt" }
        val users = files.filter { it.readText().contains("MiftahColors.Green") }.map { it.name }.toSet()
        assertEquals(setOf("Components.kt", "OverviewScreen.kt"), users)
    }
}
