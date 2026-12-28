// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/** The only permissions Miftah21 may ever contain. Everything else is a violation. */
final class PermissionPolicy {
    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private static final Set<String> ALLOWED = Set.of(
            "android.permission.NFC",
            "android.permission.CAMERA",
            // Protects the screen from other apps. It gives access to nothing.
            "android.permission.HIDE_OVERLAY_WINDOWS");

    /** AndroidX declares this for the app itself. No other app can hold it. */
    private static final String APP_PRIVATE_SUFFIX = ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";

    private PermissionPolicy() {}

    /** Returns one message per permission that is not allowed. Empty means the manifest is fine. */
    static List<String> violations(InputStream mergedManifest)
            throws IOException, SAXException, ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element manifest = factory.newDocumentBuilder().parse(mergedManifest).getDocumentElement();
        String appPrivate = manifest.getAttribute("package") + APP_PRIVATE_SUFFIX;

        List<String> found = new ArrayList<>();
        NodeList children = manifest.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (!(node instanceof Element)) {
                continue;
            }
            Element element = (Element) node;
            String tag = element.getTagName();
            String name = element.getAttributeNS(ANDROID_NS, "name");
            // Prefix match, so uses-permission-sdk-23 and any later variant are covered too.
            if (tag.startsWith("uses-permission")) {
                if (!ALLOWED.contains(name) && !name.equals(appPrivate)) {
                    found.add("<" + tag + "> " + name);
                }
            } else if (tag.startsWith("permission")) {
                if (!name.equals(appPrivate) || !isSignatureOnly(element)) {
                    found.add("<" + tag + "> " + name);
                }
            }
        }
        return found;
    }

    private static boolean isSignatureOnly(Element permission) {
        String level = permission.getAttributeNS(ANDROID_NS, "protectionLevel");
        return level.equals("signature") || level.equals("0x2");
    }
}
