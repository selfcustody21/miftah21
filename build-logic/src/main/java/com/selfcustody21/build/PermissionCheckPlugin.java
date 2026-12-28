// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.build;

import com.android.build.api.artifact.SingleArtifact;
import com.android.build.api.variant.AndroidComponentsExtension;
import com.android.build.api.variant.Variant;
import java.util.Set;
import org.gradle.api.Action;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.TaskProvider;

/** Adds a permission check to every variant, and a certificate check to the release app. No app is finished without them. */
public final class PermissionCheckPlugin implements Plugin<Project> {
    @Override
    public void apply(Project project) {
        project.getPluginManager().withPlugin("com.android.application", plugin -> {
            AndroidComponentsExtension<?, ?, ?> components =
                    project.getExtensions().getByType(AndroidComponentsExtension.class);
            Action<Variant> addCheck = variant -> {
                addCheck(project, variant);
                if (variant.getName().equals("release")) {
                    addCertificateCheck(project, variant, "Apk", "assembleRelease",
                            variant.getArtifacts().get(SingleArtifact.APK.INSTANCE));
                    addCertificateCheck(project, variant, "Bundle", "bundleRelease",
                            variant.getArtifacts().get(SingleArtifact.BUNDLE.INSTANCE));
                }
            };
            onEveryVariant(components, addCheck);
        });
    }

    @SuppressWarnings("unchecked")
    private static void onEveryVariant(AndroidComponentsExtension<?, ?, ?> components, Action<Variant> action) {
        AndroidComponentsExtension<?, ?, Variant> typed = (AndroidComponentsExtension<?, ?, Variant>) components;
        typed.onVariants(typed.selector().all(), action);
    }

    /** Looks into the finished app, so nothing that is added later can be missed. */
    private static void addCertificateCheck(Project project, Variant variant, String kind, String guarded, Provider<?> app) {
        TaskProvider<CheckCertificatesTask> check =
                project.getTasks().register("checkRelease" + kind + "Certificates", CheckCertificatesTask.class, task -> {
                    task.setGroup("verification");
                    task.setDescription("Fails if the finished release app contains a test certificate.");
                    task.getApp().from(app);
                    task.getReport().set(project.getLayout().getBuildDirectory()
                            .file("reports/certificates/release" + kind + ".txt"));
                });
        project.getTasks().configureEach(task -> {
            if (task.getName().equals(guarded)) {
                task.dependsOn(check);
            }
        });
    }

    private static void addCheck(Project project, Variant variant) {
        String name = variant.getName();
        String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        TaskProvider<CheckPermissionsTask> check =
                project.getTasks().register("check" + suffix + "Permissions", CheckPermissionsTask.class, task -> {
                    task.setGroup("verification");
                    task.setDescription("Fails if the merged " + name + " manifest has a forbidden permission.");
                    task.getMergedManifest()
                            .set(variant.getArtifacts().get(SingleArtifact.MERGED_MANIFEST.INSTANCE));
                    task.getVariantName().set(name);
                    task.getReport().set(
                            project.getLayout().getBuildDirectory().file("reports/permissions/" + name + ".txt"));
                });
        // No APK or bundle can be produced without passing the check.
        Set<String> guarded = Set.of("package" + suffix, "package" + suffix + "Bundle",
                "assemble" + suffix, "bundle" + suffix, "check");
        project.getTasks().configureEach(task -> {
            if (guarded.contains(task.getName())) {
                task.dependsOn(check);
            }
        });
    }
}
