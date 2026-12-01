package com.liubai.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** 顺序不能改：ordinal 就是 ShellService.grant 的编号。 */
enum class Permission(val title: String, val required: Boolean, val note: String = "") {
    OVERLAY("悬浮窗", true, "在视频上方显示遮罩"),
    NOTIFICATION("通知", false),
    BATTERY("后台运行", false),
    ACCESSIBILITY("无障碍", true, "白名单模式下，识别当前打开的视频软件"),
    LISTENER("通知使用权", false),
    SHIZUKU("Shizuku", false);

    private fun applicable(c: Context): Boolean {
        val playOnly = AutoMode.isWhitelist(c) && AutoMode.isPlayOnly(c)
        return when (this) {
            NOTIFICATION -> Build.VERSION.SDK_INT >= 33
            ACCESSIBILITY -> AutoMode.isWhitelist(c)
            LISTENER -> playOnly
            // 只要还有基础权限没开也提示它：授权后可以一键开启其余权限
            SHIZUKU -> playOnly ||
                listOf(OVERLAY, NOTIFICATION, BATTERY, ACCESSIBILITY).any { it.isMissing(c) }
            else -> true
        }
    }

    fun missing(c: Context): Boolean = when (this) {
        OVERLAY -> !Settings.canDrawOverlays(c)
        NOTIFICATION -> Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        BATTERY -> !c.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(c.packageName)
        // 开关开着但服务没连上也算没开好
        ACCESSIBILITY -> !AutoMode.isAccessibilityEnabled(c) || !AutoAccessibilityService.connected
        LISTENER -> !PlaybackDetector.listenerEnabled(c) && PlaybackDetector.shizukuState(c) != 3
        SHIZUKU -> PlaybackDetector.shizukuState(c) != 3
    }

    fun isMissing(c: Context): Boolean = applicable(c) && missing(c)
}
