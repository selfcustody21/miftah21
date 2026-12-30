// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/**
 * Asks Android which apps have accessibility access. Needs no permission. Android's list of running services is not enough:
 * on older phones, a service that names no kind of feedback is missing there. Android's own setting has all of them,
 * but only their package names.
 */
class AppsWithAccess(private val context: Context) {
    private val manager = context.getSystemService(AccessibilityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var onChange: ((List<AppWithAccess>, Boolean) -> Unit)? = null
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = changed()
    }

    /** Null before Android 13. There the setting and the later looks are enough. */
    private val servicesListener =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else AccessibilityManager.AccessibilityServicesStateChangeListener { changed() }

    fun find(): List<AppWithAccess> {
        val running = orEmpty { manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) }.packages()
        val installed = orEmpty { manager.installedAccessibilityServiceList }.packages()
        val setting = orEmpty { Settings.Secure.getString(context.contentResolver, SETTING).orEmpty().split(':') }
            .mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
        return (running.keys + setting).map { name ->
            val app = running[name] ?: installed[name] ?: appInfo(name)
            AppWithAccess(
                name,
                label = app?.let { orNull { it.loadLabel(context.packageManager).toString() } },
                isFromPhone = app != null && app.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                isUnknown = app == null,
            )
        }
    }

    /** Tells each change, and at once. The second value: false while Android may not know everything yet. */
    fun start(onChange: (List<AppWithAccess>, Boolean) -> Unit) {
        this.onChange = onChange
        context.contentResolver.registerContentObserver(Settings.Secure.getUriFor(SETTING), false, observer)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            servicesListener?.let(manager::addAccessibilityServicesStateChangeListener)
        }
        look(isSettled = true)
    }

    fun stop() {
        onChange = null
        handler.removeCallbacksAndMessages(null)
        context.contentResolver.unregisterContentObserver(observer)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            servicesListener?.let(manager::removeAccessibilityServicesStateChangeListener)
        }
    }

    fun look(isSettled: Boolean) {
        onChange?.invoke(find(), isSettled)
    }

    private fun changed() {
        handler.removeCallbacksAndMessages(null)
        look(isSettled = false)
        // Android starts the service only after the setting has changed.
        LATER_MS.forEach { handler.postDelayed({ look(isSettled = true) }, it) }
    }

    private fun List<AccessibilityServiceInfo>.packages(): Map<String, ApplicationInfo> =
        mapNotNull { it.resolveInfo?.serviceInfo?.applicationInfo }.associateBy { it.packageName }

    private fun appInfo(name: String): ApplicationInfo? =
        try {
            context.packageManager.getApplicationInfo(name, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    /** One list that Android refuses must not hide the others. */
    private fun <T> orEmpty(ask: () -> List<T>?): List<T> = orNull(ask).orEmpty()

    private fun <T> orNull(ask: () -> T?): T? =
        try {
            ask()
        } catch (_: RuntimeException) {
            null
        }

    private companion object {
        const val SETTING = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val LATER_MS = listOf(1_000L, 3_000L)
    }
}
