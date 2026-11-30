package com.liubai.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** 顺序不能改：ordinal 就是 ShellService.grant 的编号。 */
enum class Permission(val title: String, val note: String, val required: Boolean) {
    OVERLAY("悬浮窗", "在视频上方显示遮罩", true),
    NOTIFICATION("通知", "显示遮罩状态和更新提醒", false),
    BATTERY("后台运行", "减少被系统在后台关掉", false),
    ACCESSIBILITY("无障碍", "白名单模式下识别当前打开的视频软件", true),
    LISTENER("通知使用权", "只读取播放状态，不读通知内容", false),
    SHIZUKU("Shizuku", "播放识别更准，还能一键开启其他权限", false);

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
