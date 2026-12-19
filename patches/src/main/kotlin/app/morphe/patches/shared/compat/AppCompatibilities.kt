/*
 * Copyright © 2026 hxreborn
 * https://github.com/hxreborn/morphe-patches
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */
package app.morphe.patches.shared.compat

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
internal object AppCompatibilities {
    val ZARCHIVER = Compatibility(
        name = "ZArchiver",
        packageName = "ru.zdevs.zarchiver",
        apkFileType = ApkFileType.APK,
        signatures = setOf("7727f2807764c3499b9a2c3ff804505dd7468b117feb005804efc78659544db2"),
        targets = listOf(AppTarget(version = "1.0.10", versionCode = 101035, minSdk = 23)),
    )
}
