// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.satochip.client.SatochipCommandSet
import org.satochip.io.APDUCommand
import org.satochip.io.APDUResponse
import org.satochip.io.CardChannel

/** The library makes plain copies of every command. With a PIN, a PUK or a seed, they are wiped after sending. */
class SecretCommandTest {
    @Test
    fun theSameBytesAsTheLibrary() {
        for (size in listOf(0, 1, 16, 64, 137, 255)) {
            val data = ByteArray(size) { (it + 1).toByte() }
            assertArrayEquals(APDUCommand(0xB0, 0x42, 3, 0x1FE, data).serialize(), SecretCommand(0xB0, 0x42, 3, 0x1FE, data).serialize())
        }
    }

    @Test
    fun everyCopyIsWiped() {
        val card = FakeCard(FakeCard.V16).newTap()
        val library = SatochipCommandSet(object : CardChannel {
            override fun send(cmd: APDUCommand) = APDUResponse(card.transceive(cmd.serialize()))
            override fun isConnected() = true
        })
        library.cardSelect("satochip")
        library.cardGetStatus()
        library.cardInitiateSecureChannel()
        val pin = "1234".toByteArray()
        val copies = mutableListOf<ByteArray>()
        val command = object : SecretCommand(0xB0, 0x42, 0, 0, pin) {
            override fun serialize() = super.serialize().also { copies += it }
        }
        assertEquals(0x9000, library.cardTransmit(command).sw)
        assertEquals("one to look at it, and one to encrypt it", 2, copies.size)
        assertTrue(copies.all { copy -> copy.takeLast(4) == pin.toList() })
        command.wipe()
        assertTrue(copies.all { copy -> copy.all { it == 0.toByte() } })
        assertArrayEquals("The caller wipes its own", "1234".toByteArray(), pin)
    }

    /** Only the reset and the card name are sent as normal commands. */
    @Test
    fun everySecretIsSentLikeThis() {
        val code = File("src/main/java/com/selfcustody21/miftah21/card/CardSession.kt").readText()
        val normal = Regex("[^a-zA-Z.]APDUCommand\\(CLA, ([A-Za-z_]+)").findAll(code).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("INS_RESET", "INS_CARD_LABEL"), normal)
        val secret = Regex("sendSecret\\(([A-Za-z_]+),").findAll(code).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("ins", "INS_SETUP", "INS_IMPORT_SEED", "INS_REMOVE_SEED"), secret)
    }
}
