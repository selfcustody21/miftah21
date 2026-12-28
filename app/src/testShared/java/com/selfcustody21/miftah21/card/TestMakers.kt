// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.util.Base64

/** Makers whose keys exist only in the tests, because only Satochip can sign real certificates. */
object TestMakers {
    val satochip = CardMaker("Satochip", asText(TestCertificates.sub()))

    /** Shows that a second maker needs only a new entry. There is no real SelfCustody21 key yet. */
    val selfCustody21 = CardMaker("SelfCustody21", asText(TestCertificates.ofSelfCustody21()))
    val all = listOf(satochip, selfCustody21)

    fun asText(certificate: ByteArray) =
        "-----BEGIN CERTIFICATE-----\n${Base64.getMimeEncoder().encodeToString(certificate)}\n-----END CERTIFICATE-----"
}

/** The real reader, with made-up makers. */
fun testReader() = SatochipReader(TestMakers.all)
