// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

/** With the certificates of the card library: it has real ones and test ones. */
public class CertificatePolicyTest {
    private static final File FOLDER = new File("../third_party/satochip-lib/src/main/resources/cert");
    private static final List<String> TEST_NAME = List.of("a: a certificate with \"test\" in a name");

    private static byte[] file(String name) throws Exception {
        return Files.readAllBytes(new File(FOLDER, name).toPath());
    }

    /** Only the bytes, without the text around it. */
    private static byte[] bytes(String name) throws Exception {
        String text = new String(file(name), StandardCharsets.US_ASCII);
        return Base64.getMimeDecoder().decode(text.substring(text.indexOf("-----BEGIN CERTIFICATE-----") + 27, text.indexOf("-----END")));
    }

    /** As in program code: other bytes before and after it. */
    private static byte[] surrounded(byte[] content) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {0x30, (byte) 0x82, 0, 1, 2});
        out.write(content);
        out.write(new byte[] {0, (byte) 0x82, 0x30});
        return out.toByteArray();
    }

    private static CertificatePolicy.Result check(String name, byte[]... contents) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < contents.length; i++) {
                zip.putNextEntry(new ZipEntry(i == 0 ? name : name + i));
                zip.write(contents[i]);
            }
        }
        return CertificatePolicy.check(new ByteArrayInputStream(out.toByteArray()));
    }

    @Test
    public void realCertificatesAreFine() throws Exception {
        assertEquals(new CertificatePolicy.Result(2, List.of()),
                check("a", surrounded(file("subca-satochip.cert")), surrounded(bytes("ca.cert"))));
    }

    @Test
    public void testCertificatesAreRejectedAsTextAndAsBytes() throws Exception {
        assertEquals(TEST_NAME, check("a", surrounded(file("test-ca.cert"))).violations());
        assertEquals(TEST_NAME, check("a", surrounded(bytes("test-ca.cert"))).violations());
    }

    /** Next to a real one, and with spaces before each line, as in a Kotlin text. */
    @Test
    public void oneAmongRealOnesIsFound() throws Exception {
        String indented = new String(file("test-ca.cert"), StandardCharsets.US_ASCII).replace("\n", "\n            ");
        byte[] both = (new String(file("subca-satochip.cert"), StandardCharsets.US_ASCII) + "\0" + indented)
                .getBytes(StandardCharsets.US_ASCII);
        assertEquals(TEST_NAME, check("a", both).violations());
    }

    @Test
    public void aFileNameIsEnough() throws Exception {
        assertEquals(List.of("cert/test-x.cert: the file of a test certificate"),
                check("cert/test-x.cert", file("subca-satochip.cert")).violations());
    }

    @Test
    public void findingNothingIsAFailureToo() throws Exception {
        assertEquals(1, check("a", new byte[] {1, 2, 3}).violations().size());
    }
}
