// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Fails the build if a finished release app contains a test certificate. */
@CacheableTask
public abstract class CheckCertificatesTask extends DefaultTask {
    /** The finished app: a bundle, or the folder with the APK. */
    @InputFiles
    @PathSensitive(PathSensitivity.NONE)
    public abstract ConfigurableFileCollection getApp();

    @OutputFile
    public abstract RegularFileProperty getReport();

    @TaskAction
    public void check() throws Exception {
        StringBuilder report = new StringBuilder();
        for (File file : getApp().getAsFileTree().filter(f -> f.getName().matches(".*\\.(apk|aab)"))) {
            CertificatePolicy.Result result;
            try (InputStream in = new FileInputStream(file)) {
                result = CertificatePolicy.check(in);
            }
            if (!result.violations().isEmpty()) {
                throw new GradleException("Certificate check FAILED for " + file.getName() + ":\n  "
                        + String.join("\n  ", result.violations()));
            }
            report.append("Certificate check passed for ").append(file.getName()).append(": ")
                    .append(result.certificates()).append(" found, none for tests\n");
        }
        if (report.isEmpty()) {
            throw new GradleException("Certificate check FAILED: there is no app to check");
        }
        Files.writeString(getReport().get().getAsFile().toPath(), report);
        getLogger().lifecycle(report.toString().trim());
    }
}
