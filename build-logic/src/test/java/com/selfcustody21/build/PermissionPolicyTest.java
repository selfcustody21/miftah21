// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class PermissionPolicyTest {
    private static final String APP_PRIVATE = "com.example.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION";

    private static List<String> check(String body) throws Exception {
        String xml = "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\""
                + " package=\"com.example.app\">" + body + "<application/></manifest>";
        return PermissionPolicy.violations(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String uses(String name) {
        return "<uses-permission android:name=\"" + name + "\"/>";
    }

    @Test
    public void noPermissionsIsFine() throws Exception {
        assertEquals(List.of(), check(""));
    }

    @Test
    public void nfcCameraAndHidingOverlaysAreAllowed() throws Exception {
        assertEquals(List.of(), check(uses("android.permission.NFC") + uses("android.permission.CAMERA")
                + uses("android.permission.HIDE_OVERLAY_WINDOWS")));
    }

    /** The opposite: drawing over other apps. */
    @Test
    public void drawingOverOtherAppsIsRejected() throws Exception {
        assertEquals(List.of("<uses-permission> android.permission.SYSTEM_ALERT_WINDOW"),
                check(uses("android.permission.SYSTEM_ALERT_WINDOW")));
    }

    @Test
    public void internetIsRejected() throws Exception {
        assertEquals(List.of("<uses-permission> android.permission.INTERNET"),
                check(uses("android.permission.NFC") + uses("android.permission.INTERNET")));
    }

    @Test
    public void everyForbiddenPermissionIsListed() throws Exception {
        assertEquals(3, check(uses("android.permission.BLUETOOTH_CONNECT")
                + uses("android.permission.ACCESS_FINE_LOCATION")
                + uses("android.permission.READ_EXTERNAL_STORAGE")).size());
    }

    @Test
    public void sdk23VariantIsRejected() throws Exception {
        assertEquals(List.of("<uses-permission-sdk-23> android.permission.INTERNET"),
                check("<uses-permission-sdk-23 android:name=\"android.permission.INTERNET\"/>"));
    }

    @Test
    public void similarNamesAreRejected() throws Exception {
        assertEquals(2, check(uses("android.permission.NFC_TRANSACTION_EVENT") + uses("evil.NFC")).size());
    }

    @Test
    public void androidxPrivatePermissionIsAllowed() throws Exception {
        assertEquals(List.of(), check("<permission android:name=\"" + APP_PRIVATE
                + "\" android:protectionLevel=\"signature\"/>" + uses(APP_PRIVATE)));
    }

    @Test
    public void privatePermissionOfAnotherAppIsRejected() throws Exception {
        assertEquals(1, check(uses("other.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")).size());
    }

    @Test
    public void privatePermissionOpenToOtherAppsIsRejected() throws Exception {
        assertEquals(1, check("<permission android:name=\"" + APP_PRIVATE
                + "\" android:protectionLevel=\"normal\"/>").size());
    }

    @Test
    public void newPermissionDeclarationIsRejected() throws Exception {
        assertEquals(1, check("<permission android:name=\"com.example.app.OTHER\"/>").size());
    }
}
