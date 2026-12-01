package com.liubai.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.liubai.app.ui.MATCH
import com.liubai.app.ui.Segmented
import com.liubai.app.ui.Ui
import com.liubai.app.ui.WRAP
import com.liubai.app.ui.dp
import com.liubai.app.ui.lp

/** 二级菜单：遮盖强度、显示时机、软件更新。 */
class SettingsActivity : Activity() {
    private lateinit var playHint: TextView
    private lateinit var updateText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.lightWindow(this)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(12))
        }
        bar.addView(Ui.backButton(this), lp(dp(40), dp(40)))
        bar.addView(Ui.title(this, "更多设置", 28f), lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        page.addView(bar, lp(MATCH, WRAP))

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(24))
        }
        val card = Ui.settingsCard(this)
        buildStrength(card)
        buildPlay(card)
        buildUpdate(card)
        column.addView(card, lp(MATCH, WRAP))
        scroll.addView(column)
        page.addView(scroll, lp(MATCH, 0, 1f))

        setContentView(page)
        Ui.noClip(page)
    }

    private fun buildStrength(card: LinearLayout) {
        val s = Ui.section(card, true)
        s.addView(Ui.labelRow(this, "遮盖强度"))
        val strong = prefs.getInt(Prefs.LAYERS, Prefs.DEFAULT_LAYERS) >= 2
        Ui.addChoice(s, Segmented(this, listOf("标准", "加强"), if (strong) 1 else 0) {
            prefs.edit().putInt(Prefs.LAYERS, if (it == 1) 3 else 1).apply()
            applyToMask()
        })
    }

    /** 显示时机：默认“仅播放时”。右边是当前的识别方式。 */
    private fun buildPlay(card: LinearLayout) {
        val s = Ui.section(card, false)
        playHint = Ui.link(this)
        Ui.addTouchRow(s, Ui.labelRow(this, "显示时机", playHint))
        val seg = Segmented(this, listOf("仅播放时", "始终显示"),
            if (AutoMode.isPlayOnly(this)) 0 else 1) {
            prefs.edit().putBoolean(Prefs.PLAY_ONLY, it == 0).apply()
            AutoMode.evaluate(this)   // 立刻开启 / 关闭播放检测并重新判断
            refreshPlayHint()
        }
        Ui.addChoice(s, seg)
        if (!AutoMode.isWhitelist(this)) {   // 全局模式下没有“哪个软件”可言
            seg.alpha = 0.4f
            s.addView(Ui.text(this, "仅在“白名单”模式下生效", 12f, Ui.DIM))
        }
    }

    private fun buildUpdate(card: LinearLayout) {
        val s = Ui.section(card, false)
        updateText = Ui.link(this)
        updateText.setOnClickListener { UpdateStatus.click(this) }
        Ui.press(updateText, 0.94f)
        Ui.addTouchRow(s, Ui.labelRow(this, "软件更新", updateText))
        Ui.addChoice(s, Segmented(this, listOf("自动更新", "手动"),
            if (Updater.auto(this)) 0 else 1) {
            val auto = it == 0
            prefs.edit().putBoolean(Prefs.UPDATE_AUTO, auto).apply()
            UpdateJobService.schedule(this, auto)
            if (auto) Updater.run(this, false)
        })
    }

    private fun refreshPlayHint() {
        if (!AutoMode.isPlayOnly(this) || !AutoMode.isWhitelist(this)) {
            playHint.text = ""
            return
        }
        playHint.text = when (PlaybackDetector.level()) {
            3 -> "Shizuku"
            2 -> "媒体会话"
            else -> "系统音频"
        }
        playHint.setTextColor(Ui.PRI)
    }

    private fun refreshUpdate() {
        UpdateStatus.bind(updateText)
        UpdateStatus.toastError(this)
    }

    override fun onResume() {
        super.onResume()
        PlaybackDetector.onStateChanged = { runOnUiThread { refreshPlayHint() } }
        Updater.appVisible = true
        Updater.onChanged = { runOnUiThread { refreshUpdate() } }
        refreshPlayHint()
        refreshUpdate()
        UpdateStatus.resumeInstall(this)
    }

    override fun onPause() {
        super.onPause()
        PlaybackDetector.onStateChanged = null
        Updater.onChanged = null
        Updater.appVisible = false
    }
}
