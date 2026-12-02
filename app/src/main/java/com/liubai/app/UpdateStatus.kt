package com.liubai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/** 主页和“更多设置”共用的更新状态。 */
object UpdateStatus {
    private var shownError = ""

    fun text(c: Context): String = when (Updater.state) {
        Updater.State.CHECKING -> "检查中…"
        Updater.State.UP_TO_DATE -> "已是最新 " + Updater.currentName(c)
        Updater.State.AVAILABLE -> "发现 ${Updater.latestName}，点击更新 ›"
        Updater.State.DOWNLOADING ->
            if (Updater.percent >= 0) "下载中 ${Updater.percent}%" else "下载中…"
        Updater.State.INSTALLING -> "安装中…"
        Updater.State.NEED_PERM -> "允许安装未知应用 ›"
        Updater.State.ERROR -> "失败，点击重试 ›"
        Updater.State.IDLE -> Updater.currentName(c) + " · 检查更新 ›"
    }

    fun kind(): HintKind = when (Updater.state) {
        Updater.State.AVAILABLE, Updater.State.DOWNLOADING, Updater.State.INSTALLING ->
            HintKind.THEME
        Updater.State.NEED_PERM, Updater.State.ERROR -> HintKind.ALERT
        else -> HintKind.NORMAL
    }

    val busy: Boolean
        get() = Updater.state == Updater.State.CHECKING || Updater.state == Updater.State.DOWNLOADING

    /** 出错时把原因弹一下，同一条只弹一次。 */
    fun toastError(c: Context) {
        if (Updater.state != Updater.State.ERROR) {
            shownError = ""
        } else if (Updater.message.isNotEmpty() && Updater.message != shownError) {
            shownError = Updater.message
            Toast.makeText(c, Updater.message, Toast.LENGTH_LONG).show()
        }
    }

    fun click(c: Context) {
        when (Updater.state) {
            Updater.State.CHECKING, Updater.State.DOWNLOADING -> Unit
            // 安装包已经下好，只差“安装未知应用”这一项
            Updater.State.NEED_PERM -> c.startActivity(Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + c.packageName)))
            else -> Updater.run(c, true)
        }
    }

    /** 刚在系统设置里允许了“安装未知应用”就接着装。返回是否已经接手。 */
    fun resumeInstall(c: Context): Boolean {
        if (Updater.state != Updater.State.NEED_PERM ||
            !c.packageManager.canRequestPackageInstalls()) return false
        Updater.run(c, true)
        return true
    }
}
