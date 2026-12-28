// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.satochip.client.SatochipCommandSet
import org.satochip.io.APDUCommand
import org.satochip.io.APDUResponse
import org.satochip.io.CardChannel

class CardLibraryTest {
    private val logger = Logger.getLogger("org.satochip.client")
    private val oldLevel = logger.level
    private val records = mutableListOf<LogRecord>()
    private val handler = object : Handler() {
        override fun publish(record: LogRecord) {
            records += record
        }
        override fun flush() = Unit
        override fun close() = Unit
    }.apply { level = Level.ALL }

    /** Answers like a v0.16-0.2 card with a seed. */
    private val channel = object : CardChannel {
        override fun send(cmd: APDUCommand) =
            APDUResponse(byteArrayOf(0, 16, 0, 2, 5, 4, 0, 0, 0, 1, 1, 1), 0x90.toByte(), 0)
        override fun isConnected() = true
    }

    @Before
    fun listen() = logger.addHandler(handler)

    @After
    fun stopListening() {
        logger.removeHandler(handler)
        logger.level = oldLevel
    }

    private fun readStatus() = SatochipCommandSet(channel).run {
        cardSelect("satochip")
        cardGetStatus()
        applicationStatus
    }

    @Test
    fun libraryIsSilentAfterTurnOff() {
        logger.level = Level.ALL
        readStatus()
        assertTrue("the test must be able to see log lines", records.isNotEmpty())

        records.clear()
        CardLibraryLogging.turnOff()
        readStatus()
        assertEquals(0, records.size)
    }

    @Test
    fun libraryReadsTheStatus() {
        val status = readStatus()
        assertEquals("0.16-0.2", status.cardVersionString)
        assertEquals(5, status.pin0RemainingCounter.toInt())
        assertEquals(4, status.puk0RemainingCounter.toInt())
        assertTrue(status.isSetupDone && status.isSeeded)
    }
}
