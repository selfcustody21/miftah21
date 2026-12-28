// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Fails the build if the final merged manifest contains a permission that is not allowed. */
@CacheableTask
public abstract class CheckPermissionsTask extends DefaultTask {
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getMergedManifest();

    @Input
    public abstract Property<String> getVariantName();

    @OutputFile
    public abstract RegularFileProperty getReport();

    @TaskAction
    public void check() throws Exception {
        List<String> violations;
        File manifest = getMergedManifest().get().getAsFile();
        try (InputStream in = new FileInputStream(manifest)) {
            violations = PermissionPolicy.violations(in);
        }
        String variant = getVariantName().get();
        if (!violations.isEmpty()) {
            throw new GradleException(
                    "Permission check FAILED for " + variant + ". Only NFC, CAMERA and HIDE_OVERLAY_WINDOWS are allowed. Found:\n  "
                            + String.join("\n  ", violations));
        }
        String message = "Permission check passed for " + variant;
        Files.writeString(getReport().get().getAsFile().toPath(), message + "\n");
        getLogger().lifecycle(message);
    }
}
