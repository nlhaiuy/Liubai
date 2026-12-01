package com.liubai.app

import android.Manifest
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.liubai.app.ui.MATCH
import com.liubai.app.ui.PowerButton
import com.liubai.app.ui.PreviewView
import com.liubai.app.ui.Segmented
import com.liubai.app.ui.Slider
import com.liubai.app.ui.Ui
import com.liubai.app.ui.WRAP
import com.liubai.app.ui.dp
import com.liubai.app.ui.dpf
import com.liubai.app.ui.lp
import rikka.shizuku.Shizuku
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 留白主页。
 * 顶部固定：标题 + 演示屏（下面是宽度微调）；下面单独滚动：授权提示、生效范围、
 * 视频比例（竖屏时是视频位置）、“更多设置”入口。右上角是总开关，底部大按钮切换竖屏遮罩。
 * 横屏时左边是演示屏，右边是设置。
 */
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var landscape = false
    private var editPortrait = false      // 当前在编辑竖屏还是横屏
    private var awaitingAccessibility = false

    private lateinit var switchTrack: View
    private lateinit var switchKnob: View
    private lateinit var statusText: TextView
    private lateinit var preview: PreviewView
    private lateinit var stage: LinearLayout
    private lateinit var shot: FrameLayout
    private lateinit var fine: LinearLayout
    private lateinit var minusButton: TextView
    private lateinit var plusButton: TextView
    private lateinit var resetButton: TextView
    private lateinit var slider: Slider
    private lateinit var permBox: LinearLayout
    private lateinit var settingsCard: LinearLayout
    private lateinit var modeTitle: TextView
    private lateinit var appsLink: TextView
    private lateinit var ratioTitle: TextView
    private lateinit var landscapeRatio: Segmented
    private lateinit var portraitPosition: Segmented
    private lateinit var moreHint: TextView
    private lateinit var power: PowerButton

    private val offsetKey get() = if (editPortrait) Prefs.SHIFT_P else Prefs.OFFSET

    private val shizukuArrived = Shizuku.OnBinderReceivedListener {
        runOnUiThread {
            refreshPerms()
            askShizukuFirst()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        editPortrait = prefs.getBoolean(Prefs.PORTRAIT, false)
        Ui.lightWindow(this)

        val screenW = resources.displayMetrics.widthPixels
        val rightW = if (landscape) (screenW * 0.54f).roundToInt() else screenW

        val page = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        val root = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        }
        page.addView(root, FrameLayout.LayoutParams(MATCH, MATCH))

        // ---- 固定在顶部（横屏时在左边）：标题 + 演示屏 + 微调 ----
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (landscape) setPadding(dp(20), dp(14), dp(8), dp(14))
            else setPadding(dp(20), dp(24), dp(20), dp(8))
        }
        buildHeader(top)
        buildStage(top)
        if (landscape) {
            val left = ScrollView(this).apply {
                isVerticalScrollBarEnabled = false
                isFillViewport = true
                addView(top, FrameLayout.LayoutParams(MATCH, WRAP))
            }
            root.addView(left, lp(0, MATCH, 0.46f))
        } else {
            root.addView(top, lp(MATCH, WRAP))
        }

        // ---- 下面（横屏时在右边）单独滚动 ----
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            if (landscape) setPadding(dp(8), dp(14), dp(20), dp(84))
            else setPadding(dp(20), 0, dp(20), dp(100))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        val scrollWrap = FrameLayout(this)
        scrollWrap.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        if (!landscape) scrollWrap.addView(fade(Ui.BG, Ui.BG_CLEAR),
            FrameLayout.LayoutParams(MATCH, dp(14), Gravity.TOP))
        root.addView(scrollWrap,
            if (landscape) lp(0, MATCH, 0.54f) else lp(MATCH, 0, 1f))

        buildPerms(column)
        settingsCard = Ui.settingsCard(this)
        column.addView(settingsCard, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        buildModeRow(settingsCard)
        buildRatioRow(settingsCard)
        buildMoreRow(settingsCard)

        // 底部渐隐，让大开关浮在内容上面
        page.addView(fade(Ui.BG_CLEAR, Ui.BG), FrameLayout.LayoutParams(rightW, dp(120),
            if (landscape) Gravity.BOTTOM or Gravity.END else Gravity.BOTTOM))

        power = PowerButton(this, "开启竖屏遮罩", "关闭竖屏遮罩")
        power.setOnClickListener { togglePortrait() }
        val powerParams = if (landscape) {
            FrameLayout.LayoutParams(rightW - dp(28), dp(54), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(0, 0, dp(20), dp(14)) }
        } else {
            FrameLayout.LayoutParams(MATCH, dp(62), Gravity.BOTTOM)
                .apply { setMargins(dp(20), 0, dp(20), dp(22)) }
        }
        page.addView(power, powerParams)

        setContentView(page)
        Ui.noClip(page)
        updateUi(false)
        refreshAuto()
    }

    private fun fade(from: Int, to: Int) = View(this).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(from, to))
    }

    // ---------------- 页面结构 ----------------

    private fun buildHeader(parent: LinearLayout) {
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(Ui.title(this, "留白", if (landscape) 28f else 34f), lp(0, WRAP, 1f))

        // 右上角：总开关
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(7), dp(9), dp(7))
            background = Ui.round(Ui.CARD, dpf(20f))
            contentDescription = "总开关"
            isClickable = true
            setOnClickListener { toggleMaster() }
        }
        Ui.press(chip, 0.95f)
        Ui.lift(chip, 3f)
        statusText = Ui.text(this, "", 13f, Ui.DIM).apply { setPadding(0, 0, dp(9), 0) }
        chip.addView(statusText)
        val toggle = FrameLayout(this)
        switchTrack = View(this)
        toggle.addView(switchTrack, FrameLayout.LayoutParams(dp(38), dp(22)))
        switchKnob = View(this).apply { background = Ui.oval(Ui.WHITE) }
        toggle.addView(switchKnob, FrameLayout.LayoutParams(dp(16), dp(16))
            .apply { setMargins(dp(3), dp(3), 0, 0) })
        chip.addView(toggle, lp(dp(38), dp(22)))
        head.addView(chip, lp(WRAP, WRAP))

        parent.addView(head, lp(MATCH, WRAP))
    }

    /** 演示卡。横屏：屏幕在上，下面一行 − 滑条 +；竖屏：只有居中的小手机。 */
    private fun buildStage(parent: LinearLayout) {
        val host = FrameLayout(this)
        Ui.card(host, 28f)
        stage = LinearLayout(this).apply { setPadding(dp(12), dp(12), dp(12), dp(12)) }
        host.addView(stage, FrameLayout.LayoutParams(MATCH, WRAP))

        shot = FrameLayout(this)
        preview = PreviewView(this)
        preview.portraitHeightPx = portraitPreviewHeight()
        // 预览控件四周留了画阴影的空间，用负边距抵消
        shot.addView(preview, FrameLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(-dp(PreviewView.PAD_X), -dp(PreviewView.PAD_T),
                -dp(PreviewView.PAD_X), -dp(PreviewView.PAD_B - 10))
        })

        resetButton = Ui.text(this, "↺", 19f, Ui.WHITE, true).apply {
            gravity = Gravity.CENTER
            contentDescription = "归零"
            // 视觉 36dp，点击范围 44dp
            val circle = Ui.gradient(dpf(18f)).apply { shape = GradientDrawable.OVAL }
            background = InsetDrawable(circle, dp(4))
            alpha = 0f
            setOnClickListener { setOffset(0) }
            isClickable = false
        }
        Ui.lift(resetButton, 4f, 0x554F7CFF, 0x884F7CFF.toInt())
        Ui.press(resetButton, 0.9f)
        host.addView(resetButton, FrameLayout.LayoutParams(dp(44), dp(44),
            Gravity.TOP or Gravity.END).apply { setMargins(0, dp(16), dp(16), 0) })

        fine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        minusButton = stepButton("−", "减小", -1)
        plusButton = stepButton("+", "增大", 1)
        slider = Slider(this)
        fine.addView(minusButton, lp(dp(44), dp(44)))
        fine.addView(slider, lp(0, WRAP, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        fine.addView(plusButton, lp(dp(44), dp(44)))

        loadOffset()
        slider.onUserChange = { v ->
            prefs.edit().putInt(offsetKey, v).apply()
            showReset(v, true)
            tick(v)
            changed()
        }
        // 竖屏没有滑条：直接在演示屏上操作
        preview.shiftListener = object : PreviewView.ShiftListener {
            override fun min() = slider.min
            override fun max() = slider.max
            override fun value() = slider.value
            override fun onShift(v: Int) = setOffset(v)
        }

        stage.addView(shot)
        stage.addView(fine)
        updateStageLayout()
        parent.addView(host, lp(MATCH, WRAP).apply { topMargin = dp(if (landscape) 12 else 18) })
    }

    /** 竖屏演示屏的高度：让整张卡和横屏那张一样高。 */
    private fun portraitPreviewHeight(): Float {
        val screenW = resources.displayMetrics.widthPixels
        val container = if (landscape) screenW * 0.46f else screenW.toFloat()
        val inner = container - dp(if (landscape) 28 else 40) - dp(24)
        return inner / PreviewView.aspect(this) + dp(Slider.THICK_DP)
    }

    private fun updateStageLayout() {
        stage.orientation = if (editPortrait) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        stage.gravity = if (editPortrait) Gravity.CENTER else Gravity.NO_GRAVITY
        fine.visibility = if (editPortrait) View.GONE else View.VISIBLE
        shot.layoutParams = lp(if (editPortrait) WRAP else MATCH, WRAP)
        fine.layoutParams = lp(MATCH, WRAP)
        slider.contentDescription = if (editPortrait) "上下移动视频位置" else "宽度微调"
    }

    /** −/+：点一下 ±1dp，按住不放先慢后快地连续调。 */
    @SuppressLint("ClickableViewAccessibility")
    private fun stepButton(label: String, description: String, delta: Int): TextView {
        val button = Ui.text(this, label, 22f, Ui.PRI).apply {
            gravity = Gravity.CENTER
            contentDescription = description
            background = Ui.oval(Ui.CHIP)
            isClickable = true
            setOnClickListener { setOffset(slider.value + delta) }   // 读屏 / 键盘
        }
        var count = 0
        val loop = object : Runnable {
            override fun run() {
                setOffset(slider.value + delta)
                count++
                handler.postDelayed(this, if (count < 6) 130L else if (count < 16) 75L else 40L)
            }
        }
        button.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                    count = 0
                    handler.removeCallbacks(loop)
                    setOffset(slider.value + delta)
                    handler.postDelayed(loop, 380)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    handler.removeCallbacks(loop)
                }
            }
            true
        }
        return button
    }

    private fun buildModeRow(card: LinearLayout) {
        val s = Ui.section(card, true)
        appsLink = Ui.link(this)
        // 横屏、竖屏各一份白名单
        appsLink.setOnClickListener {
            startActivity(Intent(this, AppPickerActivity::class.java)
                .putExtra(AppPickerActivity.EXTRA_PORTRAIT, editPortrait))
        }
        Ui.press(appsLink, 0.94f)
        val row = Ui.labelRow(this, "生效范围", appsLink)
        modeTitle = row.getChildAt(0) as TextView
        Ui.addTouchRow(s, row)
        Ui.addChoice(s, Segmented(this, listOf("白名单", "全局"),
            if (AutoMode.isWhitelist(this)) 0 else 1) {
            prefs.edit().putBoolean(Prefs.WHITELIST, it == 0).apply()
            AutoMode.evaluate(this)
            refreshAuto()
        })
    }

    private fun buildRatioRow(card: LinearLayout) {
        val s = Ui.section(card, false)
        val row = Ui.labelRow(this, "视频比例")
        ratioTitle = row.getChildAt(0) as TextView
        s.addView(row)

        val ratios = floatArrayOf(Prefs.DEFAULT_RATIO, Prefs.RATIO_4_3)
        val current = prefs.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
        val selected = if (abs(ratios[1] - current) < 0.001f) 1 else 0
        if (selected == 0) prefs.edit().putFloat(Prefs.RATIO, ratios[0]).apply()
        landscapeRatio = Segmented(this, listOf("16:9", "4:3"), selected, ratios) {
            prefs.edit().putFloat(Prefs.RATIO, ratios[it]).apply()
            afterRatioChanged()
        }
        Ui.addChoice(s, landscapeRatio)

        // 竖屏：视频 16:9 撑满宽度；居中 / 靠上（直播间）/ 状态栏下
        val positions = floatArrayOf(Prefs.POS_CENTER, Prefs.POS_TOP, Prefs.POS_STATUS)
        val stored = prefs.getFloat(Prefs.POS_P, Prefs.POS_CENTER)
        val position = if (stored < 0f) 2 else if (stored < 0.4f) 1 else 0
        portraitPosition = Segmented(this, listOf("16:9 居中", "视频靠上", "状态栏下"), position) {
            // 选一个预设位置，微调回到 0
            prefs.edit().putFloat(Prefs.POS_P, positions[it]).putInt(Prefs.SHIFT_P, 0).apply()
            applyRange()
            slider.value = 0
            showReset(0, true)
            changed()
        }
        Ui.addChoice(s, portraitPosition)
        updateModeUi()
    }

    /** 二级菜单入口：遮盖强度、显示时机、软件更新。 */
    private fun buildMoreRow(card: LinearLayout) {
        Ui.divider(this, card)
        moreHint = Ui.link(this)
        val row = Ui.labelRow(this, "更多设置", moreHint).apply {
            minimumHeight = dp(56)
            isClickable = true
            contentDescription = "更多设置：遮盖强度、显示时机、软件更新"
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        Ui.press(row, 0.98f)
        card.addView(row, lp(MATCH, WRAP))
        refreshMore()
    }

    /** 平时写明里面有什么；有更新要处理时换成更新状态。 */
    private fun refreshMore() {
        when (Updater.state) {
            Updater.State.AVAILABLE, Updater.State.DOWNLOADING, Updater.State.INSTALLING,
            Updater.State.NEED_PERM, Updater.State.ERROR -> {
                moreHint.text = UpdateStatus.text(this)
                moreHint.setTextColor(UpdateStatus.color())
            }
            else -> {
                moreHint.text = "强度 · 时机 · 更新 ›"
                moreHint.setTextColor(Ui.DIM)
            }
        }
    }

    private fun updateModeUi() {
        ratioTitle.text = if (editPortrait) "视频位置" else "视频比例"
        landscapeRatio.visibility = if (editPortrait) View.GONE else View.VISIBLE
        portraitPosition.visibility = if (editPortrait) View.VISIBLE else View.GONE
    }

    // ---------------- 微调 ----------------

    private fun applyRange() {
        val ratio = if (editPortrait) Prefs.DEFAULT_RATIO
        else prefs.getFloat(Prefs.RATIO, Prefs.DEFAULT_RATIO)
        slider.setRange(ScreenMetrics.offsetRange(this, editPortrait, ratio,
            prefs.getFloat(Prefs.POS_P, Prefs.POS_CENTER)))
    }

    private fun loadOffset() {
        applyRange()
        slider.value = prefs.getInt(offsetKey, 0)
        showReset(slider.value, false)
    }

    private fun showReset(value: Int, animate: Boolean) {
        val show = value != 0
        resetButton.isClickable = show
        resetButton.isEnabled = show
        val alpha = if (show) 1f else 0f
        val scale = if (show) 1f else 0.8f
        if (animate) {
            resetButton.animate().alpha(alpha).scaleX(scale).scaleY(scale).setDuration(180).start()
        } else {
            resetButton.alpha = alpha
            resetButton.scaleX = scale
            resetButton.scaleY = scale
        }
    }

    private fun setOffset(value: Int) {
        val v = value.coerceIn(slider.min, slider.max)
        if (v == slider.value && prefs.getInt(offsetKey, 0) == v) return
        prefs.edit().putInt(offsetKey, v).apply()
        slider.value = v
        showReset(v, true)
        tick(v)
        changed()
    }

    /** 换画幅后黑边可能变窄，微调跟着收回到新的下限。 */
    private fun afterRatioChanged() {
        preview.ratioChanged()
        applyRange()
        if (prefs.getInt(offsetKey, 0) < slider.min) {
            prefs.edit().putInt(offsetKey, slider.min).apply()
            slider.value = slider.min
            showReset(slider.min, false)
        }
        changed()
    }

    private fun changed() {
        preview.invalidate()
        applyToMask()
    }

    // ---------------- 生命周期 ----------------

    override fun onResume() {
        super.onResume()
        if (awaitingAccessibility) {
            awaitingAccessibility = false
            AutoAccessibilityService.clearReturn(prefs)
            // “允许受限制的设置”是 Android 13 才有的限制
            if (Build.VERSION.SDK_INT >= 33 && AutoMode.isWhitelist(this) &&
                !AutoMode.isAccessibilityEnabled(this)) {
                showRestrictedHelp()
            }
        }
        AutoAccessibilityService.onStateChanged = { runOnUiThread { refreshPerms() } }
        PlaybackDetector.onStateChanged = {
            runOnUiThread {
                refreshPerms()
                restoreAccessibility(0)
            }
        }
        AutoMode.evaluate(this)
        updateUi(false)
        refreshAuto()
        runCatching { Shizuku.addBinderReceivedListenerSticky(shizukuArrived) }
        askShizukuFirst()
        // 无障碍没连上、Shizuku 又已授权：等系统先有机会自己连上，再自动重开
        restoreAccessibility(1500)

        Updater.appVisible = true
        Updater.onChanged = {
            runOnUiThread {
                refreshMore()
                UpdateStatus.toastError(this)
            }
        }
        refreshMore()
        UpdateJobService.schedule(this, Updater.auto(this))
        if (!UpdateStatus.resumeInstall(this) && Updater.auto(this)) Updater.maybeCheck(this)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacksAndMessages(null)
        runCatching { Shizuku.removeBinderReceivedListener(shizukuArrived) }
        AutoAccessibilityService.onStateChanged = null
        PlaybackDetector.onStateChanged = null
        Updater.onChanged = null
        Updater.appVisible = false
    }

    private fun restoreAccessibility(delay: Long) {
        handler.postDelayed({
            ShizukuGrant.restoreAccessibility(this) { handler.postDelayed(::refreshPerms, 1500) }
        }, delay)
    }

    /** 优先拿 Shizuku：它在运行但还没授权给留白时，主动弹一次授权窗口。 */
    private fun askShizukuFirst() {
        if (askedShizuku || !Permission.SHIZUKU.isMissing(this)) return
        if (PlaybackDetector.shizukuState(this) != 2) return
        askedShizuku = true
        PlaybackDetector.requestShizukuPermission(this)
    }

    // ---------------- 状态刷新 ----------------

    private fun updateUi(animate: Boolean) {
        val on = AutoMode.isMaster(this)
        power.setOn(editPortrait, animate)
        preview.setOn(on)
        statusText.text = if (on) "已开启" else "已关闭"
        statusText.setTextColor(if (on) Ui.PRI else Ui.DIM)
        switchTrack.background = Ui.round(if (on) Ui.PRI else Ui.SWITCH_OFF, dpf(11f))
        val x = if (on) dpf(16f) else 0f
        if (animate) switchKnob.animate().translationX(x).setDuration(180).start()
        else switchKnob.translationX = x
        refreshPerms()
    }

    /** 白名单入口：只在白名单模式显示，位置不变所以界面不跳动。 */
    private fun refreshAuto() {
        val whitelist = AutoMode.isWhitelist(this)
        modeTitle.text = if (editPortrait) "生效范围 · 竖屏" else "生效范围 · 横屏"
        val count = AutoMode.selectedApps(this, editPortrait)
            .count { packageManager.getLaunchIntentForPackage(it) != null }
        val text = SpannableStringBuilder()
        if (count == 0) {   // 白名单模式下一个都没选 = 哪里都不显示
            text.append("未选择应用 ›")
            text.span(ForegroundColorSpan(Ui.ALERT), 0, text.length)
        } else {
            text.append("已选 ")
            val start = text.length
            val end = start + count.toString().length
            text.append("$count 个应用 ›")
            text.span(ForegroundColorSpan(Ui.PRI), start, end)
            text.span(StyleSpan(Typeface.BOLD), start, end)
            text.span(ForegroundColorSpan(Ui.PRI), text.length - 1, text.length)
        }
        appsLink.text = text
        appsLink.isEnabled = whitelist
        appsLink.isClickable = whitelist
        appsLink.animate().cancel()
        appsLink.animate().alpha(if (whitelist) 1f else 0f).setDuration(180).start()
        updateUi(false)
    }

    private fun SpannableStringBuilder.span(what: Any, start: Int, end: Int) =
        setSpan(what, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    // ---------------- 开关 ----------------

    private fun toggleMaster() {
        if (!AutoMode.isMaster(this) && !Settings.canDrawOverlays(this)) {
            nudgePerms("先开启悬浮窗权限")
            return
        }
        AutoMode.setMaster(this, !AutoMode.isMaster(this))
        updateUi(true)
    }

    /** 底部大按钮：竖屏遮罩开 / 关。开着时比例、微调、演示屏都是竖屏那一侧。 */
    private fun togglePortrait() {
        editPortrait = !editPortrait
        prefs.edit().putBoolean(Prefs.PORTRAIT, editPortrait).apply()
        power.setOn(editPortrait, true)
        updateStageLayout()
        updateModeUi()
        loadOffset()
        preview.tabChanged()
        refreshAuto()
        changed()
    }

    /** 提醒：授权卡抖一下 + 一句提示 + 短震。 */
    private fun nudgePerms(message: String) {
        toast(message)
        if (permBox.visibility == View.VISIBLE) {
            ObjectAnimator.ofFloat(permBox, "translationX", 0f, -dpf(6f), dpf(6f), -dpf(4f),
                dpf(3f), 0f).setDuration(420).start()
        }
        vibrator()?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 8, 40, 8), -1))
    }

    /** 每 1dp 一下轻震，每 10dp 稍实，到 0 或两端最明显。 */
    private fun tick(value: Int) {
        val edge = value == 0 || value == slider.min || value == slider.max
        val major = value % 10 == 0
        val v = vibrator()
        if (v != null && v.hasAmplitudeControl()) {
            v.vibrate(VibrationEffect.createOneShot(
                if (edge) 10L else if (major) 6L else 3L,
                if (edge) 70 else if (major) 36 else 14))
        } else if (v != null && Build.VERSION.SDK_INT >= 29 && (edge || major)) {
            v.vibrate(VibrationEffect.createPredefined(
                if (edge) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK))
        } else {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrator(): Vibrator? =
        (getSystemService(VIBRATOR_SERVICE) as Vibrator?)?.takeIf { it.hasVibrator() }

    // ---------------- 权限 ----------------

    private fun buildPerms(column: LinearLayout) {
        permBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.round(Ui.NOTE_BG, dpf(22f))
        }
        Ui.lift(permBox, 3f)
        column.addView(permBox, lp(MATCH, WRAP).apply { topMargin = dp(if (landscape) 8 else 3) })
    }

    /** 只列出还没开的权限：Shizuku 排最前面，然后是必需项，最后是可选项。 */
    private fun refreshPerms() {
        if (!::permBox.isInitialized) return
        permBox.removeAllViews()
        val missing = Permission.entries.filter { it.isMissing(this) }
        if (::settingsCard.isInitialized && !landscape) {
            val params = settingsCard.layoutParams as LinearLayout.LayoutParams
            val want = dp(if (missing.isEmpty()) 16 else 12)
            if (params.topMargin != want) {
                params.topMargin = want
                settingsCard.requestLayout()
            }
        }
        permBox.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
        val first = missing.filter { it == Permission.SHIZUKU }
        val required = missing.filter { it.required }
        for (p in first + required) {
            if (permBox.childCount > 0) Ui.divider(this, permBox, Ui.NOTE_LINE)
            permBox.addView(permRow(p), lp(MATCH, WRAP))
        }
        val optional = missing.filter { !it.required && it != Permission.SHIZUKU }
        if (optional.isNotEmpty()) {
            if (permBox.childCount > 0) Ui.divider(this, permBox, Ui.NOTE_LINE)
            permBox.addView(optionalRow(optional), lp(MATCH, WRAP))
        }
    }

    private fun permRow(p: Permission): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(14), dp(14))
        }
        var title = p.title
        var note = p.note
        var action = "开启"
        if (p == Permission.SHIZUKU) {
            title = "Shizuku（推荐先开）"
            note = "授权后其他权限点一下即开，播放识别也更准"
            action = when (PlaybackDetector.shizukuState(this)) {
                0 -> "安装"
                1 -> "去启动"
                else -> "授权"
            }
        } else if (p == Permission.ACCESSIBILITY && AutoMode.isAccessibilityEnabled(this)) {
            title = "无障碍服务未连接"
            note = "在设置里关闭再打开即可；经常断开请允许留白自启动并锁定后台任务"
            action = "去重开"
        }
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        text.addView(Ui.text(this, title, 14f, Ui.TITLE, true))
        text.addView(Ui.text(this, note, 12f, Ui.DIM).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(text, lp(0, WRAP, 1f))

        val go = Ui.text(this, action, 13f, Ui.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = Ui.gradient(dpf(20f))
            setOnClickListener { grant(p) }
        }
        Ui.lift(go, 3f, 0x404F7CFF, 0x884F7CFF.toInt())
        Ui.press(go, 0.94f)
        row.addView(go, lp(WRAP, WRAP).apply { leftMargin = dp(12) })
        return row
    }

    private fun optionalRow(items: List<Permission>): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(11), dp(16), dp(11))
        }
        row.addView(Ui.text(this, "可选", 12f, Ui.DIM))
        for (p in items) {
            val label = SpannableString("＋ ${p.title}")
            label.setSpan(ForegroundColorSpan(Ui.PRI), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val chip = Ui.text(this, "", 12f, Ui.TITLE, true).apply {
                text = label
                setPadding(dp(11), dp(6), dp(12), dp(6))
                background = Ui.round(Ui.WHITE, dpf(20f))
                    .apply { setStroke(maxOf(1, dp(1)), Ui.NOTE_LINE) }
                setOnClickListener { grant(p) }
            }
            Ui.lift(chip, 2f)
            Ui.press(chip, 0.94f)
            row.addView(chip, lp(WRAP, WRAP).apply { leftMargin = dp(8) })
        }
        return row
    }

    /** Shizuku 已授权时直接替留白开启；否则或没生效时走系统授权页。 */
    private fun grant(permission: Permission) {
        if (permission != Permission.SHIZUKU && PlaybackDetector.shizukuState(this) == 3) {
            ShizukuGrant.grant(this, permission.ordinal) { onShizukuGranted(permission, it) }
        } else {
            openSystemPage(permission)
        }
    }

    private fun onShizukuGranted(permission: Permission, error: String) {
        if (isFinishing || isDestroyed) return
        refreshPerms()
        if (error.isEmpty() && permission == Permission.ACCESSIBILITY) {
            toast("已通过 Shizuku 开启无障碍")   // 系统重新绑定要一两秒
            handler.postDelayed(::refreshPerms, 1200)
            handler.postDelayed(::refreshPerms, 3000)
            return
        }
        if (error.isEmpty() && !permission.missing(this)) {
            toast("已通过 Shizuku 开启${permission.title}")
            return
        }
        if (error.isNotEmpty()) toast("Shizuku 开启失败：$error", Toast.LENGTH_LONG)
        openSystemPage(permission)
    }

    private fun packageUri() = Uri.parse("package:$packageName")

    private fun openSystemPage(permission: Permission) {
        try {
            when (permission) {
                Permission.OVERLAY -> startActivity(Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri()))
                Permission.NOTIFICATION -> if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                }
                Permission.BATTERY -> try {
                    startActivity(Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                Permission.ACCESSIBILITY -> {
                    AutoAccessibilityService.markReturn(prefs)
                    awaitingAccessibility = true
                    openAccessibility()
                }
                Permission.LISTENER -> openListenerSettings()
                Permission.SHIZUKU -> openShizuku()
            }
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        refreshPerms()
    }

    /** Android 14+ 直达“留白”的无障碍详情页，更低版本打开列表并高亮那一项。 */
    private fun openAccessibility() {
        val flat = ComponentName(this, AutoAccessibilityService::class.java).flattenToString()
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startActivity(Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                    .putExtra("android.intent.extra.COMPONENT_NAME", flat))
                return
            } catch (ignored: Exception) {
            }
        }
        val args = Bundle().apply { putString(":settings:fragment_args_key", flat) }
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", flat)
            .putExtra(":settings:show_fragment_args", args))
    }

    private fun openListenerSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(this, PlaybackListenerService::class.java).flattenToString()))
                return
            } catch (ignored: Exception) {
            }
        }
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** 没装 → 打开官网；没运行 → 打开 Shizuku；没授权 → 弹授权窗口。 */
    private fun openShizuku() {
        when (PlaybackDetector.shizukuState(this)) {
            0 -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")))
            1 -> packageManager.getLaunchIntentForPackage(PlaybackDetector.SHIZUKU_PKG)
                ?.let { startActivity(it) }
            else -> PlaybackDetector.requestShizukuPermission(this)
        }
    }

    private fun showRestrictedHelp() {
        AlertDialog.Builder(this)
            .setTitle("无障碍选项是灰色的")
            .setMessage("如果刚才没能打开，且“留白”那一项是灰色的：\n" +
                "1. 先回到无障碍页面，点一下灰色的“留白”（系统会提示受限制）\n" +
                "2. 打开应用信息页，右上角 ⋮ → 允许受限制的设置\n" +
                "3. 回到留白，再点一次“开启”")
            .setPositiveButton("应用信息") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun toast(text: String, length: Int = Toast.LENGTH_SHORT) =
        Toast.makeText(this, text, length).show()

    private companion object {
        /** 每次进程只主动弹一次，旋转屏幕不重复打扰。 */
        var askedShizuku = false
    }
}
