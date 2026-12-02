package com.liubai.app

import android.content.Context

/** 授权卡里的一项。 */
data class PermissionItem(
    val permission: Permission,
    val title: String,
    val note: String,
    val action: String,
)

/** “更多设置”那一行右边提示的颜色。 */
enum class HintKind { NORMAL, THEME, ALERT }

/** 主页要显示的全部状态；每次设置变化后整份重读。 */
data class HomeState(
    val master: Boolean,
    val editPortrait: Boolean,
    val ratio: Float,
    val pos: Float,
    val offset: Int,
    val min: Int,
    val max: Int,
    val whitelist: Boolean,
    val appCount: Int,
    val permissions: List<PermissionItem>,
    val moreHint: String,
    val moreHintKind: HintKind,
) {
    companion object {
        fun read(c: Context, editPortrait: Boolean): HomeState {
            val sp = c.prefs
            val ratio = if (editPortrait) Prefs.DEFAULT_RATIO
            else sp.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
            val pos = sp.getFloat(Prefs.POS_P, Prefs.POS_CENTER)
            val range = ScreenMetrics.offsetRange(c, editPortrait, ratio, pos)
            val offset = sp.getInt(if (editPortrait) Prefs.SHIFT_P else Prefs.OFFSET, 0)
            val attention = when (Updater.state) {
                Updater.State.AVAILABLE, Updater.State.DOWNLOADING, Updater.State.INSTALLING ->
                    HintKind.THEME
                Updater.State.NEED_PERM, Updater.State.ERROR -> HintKind.ALERT
                else -> HintKind.NORMAL
            }
            return HomeState(
                master = AutoMode.isMaster(c),
                editPortrait = editPortrait,
                ratio = ratio,
                pos = pos,
                offset = offset.coerceIn(range.first, range.last),
                min = range.first,
                max = range.last,
                whitelist = AutoMode.isWhitelist(c),
                appCount = AutoMode.selectedApps(c, editPortrait)
                    .count { c.packageManager.getLaunchIntentForPackage(it) != null },
                permissions = permissions(c),
                moreHint = if (attention == HintKind.NORMAL) "强度 · 时机 · 更新 ›"
                else UpdateStatus.text(c),
                moreHintKind = attention,
            )
        }

        /** 只列出还没开的权限：Shizuku 排最前，然后是必需项，最后是可选项。 */
        private fun permissions(c: Context): List<PermissionItem> {
            val missing = Permission.entries.filter { it.isMissing(c) }
            val ordered = missing.filter { it == Permission.SHIZUKU } +
                missing.filter { it.required } +
                missing.filter { !it.required && it != Permission.SHIZUKU }
            return ordered.map { item(c, it) }
        }

        private fun item(c: Context, p: Permission): PermissionItem = when {
            p == Permission.SHIZUKU -> PermissionItem(p, "Shizuku（推荐先开）",
                "授权后其他权限会自动开启，播放识别也更准",
                when (PlaybackDetector.shizukuState(c)) {
                    0 -> "安装"
                    1 -> "去启动"
                    else -> "授权"
                })
            p == Permission.ACCESSIBILITY && AutoMode.isAccessibilityEnabled(c) ->
                PermissionItem(p, "无障碍服务未连接",
                    "在设置里关闭再打开即可；经常断开请允许留白自启动并锁定后台任务", "去重开")
            else -> PermissionItem(p, p.title, p.note, "开启")
        }
    }
}
