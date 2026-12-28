// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Looks for certificates in a finished app. The keys of test certificates are public, so with one of them inside, anybody
 * could make a card that looks verified. Every test certificate has "test" in one of its names.
 */
final class CertificatePolicy {
    private static final Pattern TEXT = Pattern.compile(
            "-----BEGIN (?:TRUSTED |X509 )?CERTIFICATE-----([A-Za-z0-9+/=\\s]+)-----END", Pattern.CASE_INSENSITIVE);

    /** The five bytes before every "common name" in a certificate. */
    private static final String COMMON_NAME = "\6\3U\4\3";

    private CertificatePolicy() {}

    /** How many certificates were found, and what is wrong with them. */
    record Result(int certificates, List<String> violations) {}

    static Result check(InputStream app) throws IOException {
        int count = 0;
        List<String> found = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(app)) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName();
                byte[] content = zip.readAllBytes();
                if (name.toLowerCase(Locale.ROOT).matches("(.*/)?test[^/]*\\.(cert|crt|cer|pem|der)")) {
                    found.add(name + ": the file of a test certificate");
                }
                for (byte[] certificate : certificatesIn(content)) {
                    count++;
                    if (hasTestName(certificate)) {
                        found.add(name + ": a certificate with \"test\" in a name");
                    }
                }
            }
        }
        if (count == 0) {
            // Satochip's certificate is always inside. Without it, this check would be blind.
            found.add("no certificate was found at all, so this check does not work any more");
        }
        return new Result(count, found);
    }

    private static List<byte[]> certificatesIn(byte[] content) {
        List<byte[]> all = new ArrayList<>();
        // Text, also inside the program code.
        Matcher matcher = TEXT.matcher(new String(content, StandardCharsets.ISO_8859_1));
        while (matcher.find()) {
            all.add(Base64.getMimeDecoder().decode(matcher.group(1)));
        }
        // Bytes: a box with a two byte length, another such box right inside, and the mark of a "common name".
        for (int i = 0; i + 8 < content.length; i++) {
            if (isBox(content, i) && isBox(content, i + 4)) {
                int end = i + 4 + ((content[i + 2] & 0xFF) << 8) + (content[i + 3] & 0xFF);
                if (end <= content.length) {
                    byte[] box = Arrays.copyOfRange(content, i, end);
                    if (new String(box, StandardCharsets.ISO_8859_1).contains(COMMON_NAME)) {
                        all.add(box);
                    }
                }
            }
        }
        return all;
    }

    private static boolean isBox(byte[] content, int at) {
        return content[at] == 0x30 && content[at + 1] == (byte) 0x82;
    }

    private static boolean hasTestName(byte[] certificate) {
        return new String(certificate, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT).contains("test");
    }
}
