// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.preview

import com.selfcustody21.miftah21.card.AppletVersion
import com.selfcustody21.miftah21.card.CardOverview
import com.selfcustody21.miftah21.card.CertificateCheck

/** Made-up cards for the preview. Not in release builds. */
object SampleCards {
    private val v15 = AppletVersion(0, 15, 0, 1)
    private val v16 = AppletVersion(0, 16, 0, 2)

    private val new = CardOverview(v16, isSetUp = false, hasSeed = false, pinTriesLeft = 0, pukTriesLeft = 0)
    private val noSeedNoPin = new.copy(isSetUp = true, pinTriesLeft = 5, pukTriesLeft = 5, certificate = CertificateCheck.Verified("Satochip"))
    private val pinNeeded = noSeedNoPin.copy(hasSeed = true)
    private val ready = pinNeeded.copy(pinEntered = true, label = "Sample card", masterFingerprint = "0A1B2C3D")
    private val locked = pinNeeded.copy(pinTriesLeft = 0)

    val all = mapOf(
        "new" to new,
        "noseed" to noSeedNoPin.copy(pinEntered = true, label = "Sample card"),
        "noseed_nopin" to noSeedNoPin,
        "pinneeded" to pinNeeded,
        "pinneeded_v15" to pinNeeded.copy(version = v15, certificate = null),
        "ready" to ready,
        "maker_unknown" to ready.copy(certificate = CertificateCheck.UnknownMaker),
        "maker_none" to ready.copy(certificate = CertificateCheck.None),
        "maker_mismatch" to ready.copy(certificate = CertificateCheck.Mismatch),
        "maker_not_checked" to ready.copy(certificate = null),
        "pin_none" to pinNeeded.copy(certificate = CertificateCheck.None),
        "pin_unknown" to pinNeeded.copy(certificate = CertificateCheck.UnknownMaker),
        "pin_verified" to pinNeeded,
        "red_pin" to pinNeeded.copy(certificate = CertificateCheck.Mismatch),
        "red_noseed" to noSeedNoPin.copy(pinEntered = true, certificate = CertificateCheck.Mismatch),
        "red_locked" to locked.copy(certificate = CertificateCheck.Mismatch),
        "red_new" to new.copy(certificate = CertificateCheck.Mismatch),
        "pin_two_left" to pinNeeded.copy(pinTriesLeft = 2),
        "pin_one_left" to pinNeeded.copy(pinTriesLeft = 1),
        "too_old" to pinNeeded.copy(version = AppletVersion(0, 11, 0, 5), certificate = null),
        "too_old_new" to new.copy(version = AppletVersion(0, 11, 0, 5)),
        "too_old_locked" to locked.copy(version = AppletVersion(0, 11, 0, 5), certificate = null),
        "locked" to locked,
        "locked_v15" to locked.copy(version = v15, certificate = null),
    )
}
