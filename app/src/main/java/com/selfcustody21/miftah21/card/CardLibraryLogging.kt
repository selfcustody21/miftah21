// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.util.logging.Level
import java.util.logging.Logger

/** The card library can log the commands sent to a card. Miftah21 keeps it silent. */
object CardLibraryLogging {
    // Java keeps only a weak reference to loggers. Without this one, "off" could be forgotten.
    private val logger: Logger = Logger.getLogger("org.satochip.client")

    fun turnOff() {
        logger.level = Level.OFF
    }
}
