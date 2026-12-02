package com.liubai.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import com.liubai.app.ui.SettingsActions
import com.liubai.app.ui.SettingsScreen
import com.liubai.app.ui.SettingsState

/** 二级菜单：遮盖强度、显示时机、软件更新。 */
class SettingsActivity : ComponentActivity(), SettingsActions {
    private lateinit var state: MutableState<SettingsState>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        state = mutableStateOf(read())
        setContent { SettingsScreen(state.value, this) }
    }

    private fun read() = SettingsState(
        strong = prefs.getInt(Prefs.LAYERS, Prefs.DEFAULT_LAYERS) >= 2,
        playOnly = AutoMode.isPlayOnly(this),
        whitelist = AutoMode.isWhitelist(this),
        detector = when (PlaybackDetector.level()) {
            3 -> "Shizuku"
            2 -> "媒体会话"
            else -> "系统音频"
        },
        autoUpdate = Updater.auto(this),
        updateText = UpdateStatus.text(this),
        updateKind = UpdateStatus.kind(),
        updateBusy = UpdateStatus.busy,
    )

    private fun refresh() {
        state.value = read()
    }

    override fun onResume() {
        super.onResume()
        PlaybackDetector.onStateChanged = { runOnUiThread { refresh() } }
        Updater.appVisible = true
        Updater.onChanged = {
            runOnUiThread {
                UpdateStatus.toastError(this)
                refresh()
            }
        }
        refresh()
        UpdateStatus.resumeInstall(this)
    }

    override fun onPause() {
        super.onPause()
        PlaybackDetector.onStateChanged = null
        Updater.onChanged = null
        Updater.appVisible = false
    }

    override fun back() = finish()

    override fun setStrong(strong: Boolean) {
        prefs.edit().putInt(Prefs.LAYERS, if (strong) 3 else 1).apply()
        applyToMask()
        refresh()
    }

    /** 显示时机：默认“仅播放时”。 */
    override fun setPlayOnly(playOnly: Boolean) {
        prefs.edit().putBoolean(Prefs.PLAY_ONLY, playOnly).apply()
        AutoMode.evaluate(this)   // 立刻开启 / 关闭播放检测并重新判断
        refresh()
    }

    override fun setAutoUpdate(auto: Boolean) {
        prefs.edit().putBoolean(Prefs.UPDATE_AUTO, auto).apply()
        UpdateJobService.schedule(this, auto)
        if (auto) Updater.run(this, false)
        refresh()
    }

    override fun update() = UpdateStatus.click(this)
}
