package com.liubai.app

import android.content.Context

data class PermissionItem(val permission: Permission, val title: String, val note: String, val action: String)

/** 主页要显示的全部内容；任何变化后整份重读。 */
data class HomeState(
    val master: Boolean,
    val editPortrait: Boolean,
    val portraitEnabled: Boolean,
    val ratio: Float,
    val pos: Float,
    val offset: Int,
    val range: IntRange,
    val strong: Boolean,
    val whitelist: Boolean,
    val appCount: Int,
    val playOnly: Boolean,
    val playLevel: Int,
    val permissions: List<PermissionItem>,
    val autoUpdate: Boolean,
    val updateState: Updater.State,
    val updateText: String,
) {
    companion object {
        fun read(c: Context, editPortrait: Boolean): HomeState {
            val sp = c.prefs
            val ratio = if (editPortrait) Prefs.DEFAULT_RATIO
            else sp.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
            val pos = sp.getFloat(Prefs.POS_P, Prefs.POS_CENTER)
            val range = ScreenMetrics.offsetRange(c, editPortrait, ratio, pos)
            val offset = sp.getInt(if (editPortrait) Prefs.SHIFT_P else Prefs.OFFSET, 0)
            return HomeState(
                master = AutoMode.isMaster(c),
                editPortrait = editPortrait,
                portraitEnabled = sp.getBoolean(Prefs.PORTRAIT, false),
                ratio = ratio,
                pos = pos,
                offset = offset.coerceIn(range.first, range.last),
                range = range,
                strong = sp.getInt(Prefs.LAYERS, Prefs.DEFAULT_LAYERS) >= 2,
                whitelist = AutoMode.isWhitelist(c),
                appCount = AutoMode.selectedApps(c, editPortrait)
                    .count { c.packageManager.getLaunchIntentForPackage(it) != null },
                playOnly = AutoMode.isPlayOnly(c),
                playLevel = PlaybackDetector.level(),
                permissions = Permission.entries.filter { it.isMissing(c) }.map { item(c, it) },
                autoUpdate = Updater.auto(c),
                updateState = Updater.state,
                updateText = updateText(c),
            )
        }

        private fun item(c: Context, p: Permission): PermissionItem {
            val stale = p == Permission.ACCESSIBILITY && AutoMode.isAccessibilityEnabled(c)
            return if (stale) {
                PermissionItem(p, "无障碍服务未连接",
                    "在设置里关闭再打开；经常断开请允许留白自启动并锁定后台任务", "去重开")
            } else {
                PermissionItem(p, p.title, p.note, "开启")
            }
        }

        private fun updateText(c: Context): String = when (Updater.state) {
            Updater.State.CHECKING -> "检查中…"
            Updater.State.UP_TO_DATE -> "已是最新 " + Updater.currentName(c)
            Updater.State.AVAILABLE -> "更新到 " + Updater.latestName
            Updater.State.DOWNLOADING ->
                if (Updater.percent >= 0) "下载中 ${Updater.percent}%" else "下载中…"
            Updater.State.INSTALLING -> "安装中…"
            Updater.State.NEED_PERM -> "允许安装未知应用"
            Updater.State.ERROR -> "失败，点击重试"
            Updater.State.IDLE -> "检查更新"
        }
    }
}
