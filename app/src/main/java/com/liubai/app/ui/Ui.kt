package com.liubai.app.ui

import android.animation.ArgbEvaluator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.AbsListView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.liubai.app.R
import kotlin.math.roundToInt

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density
fun Context.dp(v: Int): Int = dpf(v.toFloat()).roundToInt()
fun Context.sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

/** 留白的视觉常量和通用小部件：浅蓝白底、白色卡片、一抹蓝色。 */
object Ui {
    val BG = 0xFFF3F6FC.toInt()        // 页面底色
    val BG_CLEAR = 0x00F3F6FC          // 同色全透明，做渐隐
    val CARD = 0xFFFFFFFF.toInt()      // 卡片
    val WHITE = 0xFFFFFFFF.toInt()
    val INK = 0xFF1F2638.toInt()       // 主文字
    val TITLE = 0xFF2A3A72.toInt()     // 页面大标题：深靛蓝
    val DIM = 0xFF5F6A83.toInt()       // 次要文字
    val LINE = 0xFFE9EEF7.toInt()      // 细分隔线
    val CHIP = 0xFFEAF0FB.toInt()      // 控件底槽
    val TRACK = 0xFFDDE5F3.toInt()     // 滑条未走过的部分
    val PRI = 0xFF4F7CFF.toInt()       // 主题蓝
    val PRI2 = 0xFF7C9BFF.toInt()      // 浅一点的蓝（渐变起点）
    val PRI_SOFT = 0xFFE6EDFF.toInt()  // 蓝色浅底
    val SWITCH_OFF = 0xFFC9D1E3.toInt()
    val EDGE = 0xFF2B3042.toInt()      // 演示屏里的黑边
    val OUTLINE = 0xFFC3D0EC.toInt()   // 演示屏外的细描边
    val NOTE_BG = 0xFFE9F0FF.toInt()   // 授权提示卡
    val NOTE_LINE = 0x244F7CFF
    val ALERT = 0xFFD97706.toInt()     // 需要注意（未选应用 / 更新失败）

    private val evaluator = ArgbEvaluator()

    fun blend(a: Int, b: Int, t: Float): Int =
        evaluator.evaluate(t.coerceIn(0f, 1f), a, b) as Int

    fun round(color: Int, radiusPx: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx
    }

    fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    /** 蓝色渐变（左上浅、右下深）的圆角底。 */
    fun gradient(radiusPx: Float) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, intArrayOf(PRI2, PRI)
    ).apply { cornerRadius = radiusPx }

    /** 淡蓝阴影的悬浮感（Android 9+ 阴影带颜色，更柔和）。 */
    fun lift(v: View, elevDp: Float, ambient: Int = 0x264F7CFF, spot: Int = 0x404F7CFF) {
        v.elevation = v.context.dpf(elevDp)
        if (Build.VERSION.SDK_INT >= 28) {
            v.outlineAmbientShadowColor = ambient
            v.outlineSpotShadowColor = spot
        }
    }

    /** 白色圆角卡片 + 淡蓝阴影。 */
    fun card(v: View, radiusDp: Float) {
        v.background = round(CARD, v.context.dpf(radiusDp))
        lift(v, 6f, 0x294F7CFF, 0x544F7CFF)
    }

    /** 按下时轻轻缩一下、松手弹回：只做动画，不吃掉点击。 */
    @SuppressLint("ClickableViewAccessibility")
    fun press(v: View, scale: Float) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(scale).scaleY(scale).setDuration(80).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160)
                        .setInterpolator(OvershootInterpolator(2.2f)).start()
            }
            false
        }
    }

    /** 让阴影不被父布局切掉；滚动容器 / 列表要保留裁剪，其余全部放开。 */
    fun noClip(v: View) {
        if (v !is ViewGroup) return
        val children = (0 until v.childCount).map { v.getChildAt(it) }
        val holdsScroller = children.any { it is ScrollView || it is AbsListView }
        if (!holdsScroller && v !is ScrollView && v !is AbsListView) {
            v.clipChildren = false
            v.clipToPadding = false
        }
        children.forEach { noClip(it) }
    }

    /** 浅色页面：状态栏、导航栏跟随底色，图标用深色。 */
    @Suppress("DEPRECATION")
    fun lightWindow(a: Activity) {
        a.window.statusBarColor = BG
        a.window.navigationBarColor = BG
        a.window.setBackgroundDrawable(ColorDrawable(BG))
        a.window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    fun text(c: Context, value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(c).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    /** 大标题。 */
    fun title(c: Context, value: String, size: Float) = text(c, value, size, TITLE, true).apply {
        letterSpacing = 0.04f
        includeFontPadding = false
    }

    /** 二级页面左上角的圆形返回按钮。 */
    fun backButton(a: Activity) = ImageView(a).apply {
        setImageResource(R.drawable.ic_back)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = "返回"
        background = oval(CARD)
        lift(this, 3f)
        setOnClickListener { a.finish() }
        press(this, 0.9f)
    }

    /** 标题行右侧的小链接。 */
    fun link(c: Context) = text(c, "", 13f, DIM).apply {
        setPadding(c.dp(16), c.dp(4), c.dp(2), c.dp(4))
    }

    /** 一行：左边加粗标题，右边可放一个小链接。 */
    fun labelRow(c: Context, label: String, right: View? = null) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(text(c, label, 14f, INK, true), lp(0, WRAP, 1f))
        if (right != null) addView(right)
    }

    /** 带右侧链接的标题行：至少 44dp 高方便点，用负边距抵消，版面不变。 */
    fun addTouchRow(parent: LinearLayout, row: LinearLayout) {
        val c = parent.context
        row.minimumHeight = c.dp(44)
        parent.addView(row, lp(MATCH, WRAP).apply {
            topMargin = -c.dp(10)
            bottomMargin = -c.dp(10)
        })
    }

    fun divider(c: Context, parent: LinearLayout, color: Int = LINE) {
        parent.addView(View(c).apply { setBackgroundColor(color) },
            lp(MATCH, maxOf(1, c.dpf(0.7f).roundToInt())))
    }

    /** 卡片里的一行设置：除第一行外，上方有一条细线。 */
    fun section(card: LinearLayout, first: Boolean): LinearLayout {
        val c = card.context
        if (!first) divider(c, card)
        val s = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            // 分段选择器自带 4dp 上下留白，下面少 4dp 才看着对称
            setPadding(0, c.dp(16), 0, c.dp(12))
        }
        card.addView(s, lp(MATCH, WRAP))
        return s
    }

    /** 装设置行的白色卡片。 */
    fun settingsCard(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(c.dp(18), c.dp(4), c.dp(18), c.dp(4))
        card(this, 24f)
    }

    /** 分段选择器和上面标题的间距。 */
    fun addChoice(section: LinearLayout, seg: Segmented) {
        press(seg, 0.985f)
        section.addView(seg, lp(MATCH, WRAP).apply { topMargin = section.context.dp(14) })
    }
}
