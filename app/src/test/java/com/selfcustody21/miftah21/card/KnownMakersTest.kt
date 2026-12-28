// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.card

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.satochip.client.BouncyCastle

class KnownMakersTest {
    private fun fromLibrary(name: String) =
        readCertificate(File("../third_party/satochip-lib/src/main/resources/cert/$name").readBytes())

    @Test
    fun satochipIsTheOnlyMakerNow() {
        assertEquals(listOf("Satochip"), KnownMakers.all.map { it.name })
    }

    /** The certificate in the app is the one from the card library, and Satochip's root signed it. */
    @Test
    fun theSatochipCertificateIsTheRealOne() {
        val certificate = KnownMakers.all.single().certificate
        assertArrayEquals(fromLibrary("subca-satochip.cert").encoded, certificate.encoded)
        certificate.verify(fromLibrary("ca.cert").publicKey, BouncyCastle.PROVIDER)
    }

    /** The release build finds test certificates by this word. */
    @Test
    fun everyTestCertificateSaysTest() {
        val key = FakeCard.publicKey(FakeCard.privateKey("card A"))
        val all = listOf(
            TestCertificates.sub(), TestCertificates.ofSelfCustody21(), TestCertificates.trusted(key), TestCertificates.fromStranger(key),
            TestCertificates.fromSelfCustody21(key), TestCertificates.falseClaim(key), TestCertificates.boasting(key),
        )
        for (certificate in all.map(::readCertificate)) {
            for (name in listOf(certificate.subjectX500Principal, certificate.issuerX500Principal)) assertTrue("$name", "Test" in name.name)
        }
        for (maker in KnownMakers.all) assertFalse("test" in maker.certificate.toString().lowercase())
    }

    /** The test certificates of the library carry the same names as the real ones. */
    @Test
    fun testCertificatesOfTheLibraryAreNotAccepted() {
        val fake = fromLibrary("test-subca-satochip.cert")
        val real = KnownMakers.all.single().certificate
        assertEquals(real.subjectX500Principal, fake.subjectX500Principal)
        assertEquals(CertificateCheck.UnknownMaker, judge(fake, KnownMakers.all) { true })
    }
}
