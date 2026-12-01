package com.liubai.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.Editable
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.animation.ValueAnimator
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import com.liubai.app.ui.MATCH
import com.liubai.app.ui.Ui
import com.liubai.app.ui.WRAP
import com.liubai.app.ui.dp
import com.liubai.app.ui.dpf
import com.liubai.app.ui.lp
import java.text.Collator
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** 白名单：选择在哪些软件里显示，支持搜索、多选；可一键勾选推荐、取消全部（可撤销）。 */
class AppPickerActivity : Activity() {
    private class Item(
        val pkg: String,
        val label: String,
        val key: String,
        val info: ResolveInfo,
        var checked: Boolean,
        val recommended: Boolean,
    ) {
        var icon: Drawable? = null
        var loading = false
    }

    private var portrait = false
    private val all = mutableListOf<Item>()
    private val shown = mutableListOf<Item>()
    private lateinit var list: ListView
    private lateinit var adapter: Adapter
    private lateinit var search: EditText
    private lateinit var countText: TextView
    private lateinit var recommendButton: TextView
    private lateinit var clearButton: TextView
    private lateinit var snack: LinearLayout
    private lateinit var snackMessage: TextView
    private lateinit var snackUndo: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var hideSnack: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        portrait = intent.getBooleanExtra(EXTRA_PORTRAIT, false)
        Ui.lightWindow(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val page = FrameLayout(this).apply { setBackgroundColor(Ui.BG) }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(12))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(Ui.backButton(this), lp(dp(40), dp(40)))
        bar.addView(Ui.title(this, if (portrait) "竖屏白名单" else "横屏白名单", 28f),
            lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        countText = Ui.text(this, "", 13f, Ui.DIM).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = Ui.round(Ui.CARD, dpf(20f))
        }
        Ui.lift(countText, 3f)
        bar.addView(countText)
        head.addView(bar, lp(MATCH, WRAP))

        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            background = Ui.round(Ui.CARD, dpf(16f))
        }
        Ui.lift(searchBox, 3f)
        searchBox.addView(ImageView(this).apply { setImageResource(R.drawable.ic_search) },
            lp(dp(20), dp(20)))
        search = EditText(this).apply {
            hint = "搜索应用"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Ui.INK)
            setHintTextColor(0xFF8A94AA.toInt())
            background = null
            setPadding(dp(10), 0, 0, 0)
        }
        searchBox.addView(search, lp(0, MATCH, 1f))
        head.addView(searchBox, lp(MATCH, dp(46)).apply { topMargin = dp(14) })

        recommendButton = actionButton("勾选推荐应用", true)
        clearButton = actionButton("取消全部勾选", false)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(recommendButton, lp(0, dp(42), 1f).apply { rightMargin = dp(5) })
        actions.addView(clearButton, lp(0, dp(42), 1f).apply { leftMargin = dp(5) })
        head.addView(actions, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        column.addView(head)

        val card = FrameLayout(this)
        Ui.card(card, 24f)
        card.clipToOutline = true
        list = ListView(this).apply {
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
            setPadding(dp(16), dp(4), dp(16), dp(4))
            clipToPadding = true
            selector = android.graphics.drawable.ColorDrawable(0)
        }
        card.addView(list, FrameLayout.LayoutParams(MATCH, MATCH))
        column.addView(card, lp(MATCH, 0, 1f).apply { setMargins(dp(20), dp(2), dp(20), dp(20)) })

        snack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = Ui.round(0xEB1F2638.toInt(), dpf(22f))
            visibility = View.GONE
        }
        Ui.lift(snack, 8f, 0x551F2638, 0x881F2638.toInt())
        snackMessage = Ui.text(this, "", 13f, Ui.WHITE)
        snackUndo = Ui.text(this, "撤销", 13f, 0xFFA9BEFF.toInt(), true)
            .apply { setPadding(dp(16), dp(4), 0, dp(4)) }
        snack.addView(snackMessage)
        snack.addView(snackUndo)
        page.addView(snack, FrameLayout.LayoutParams(WRAP, WRAP,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(40) })

        setContentView(page)
        Ui.noClip(page)
        updateCount()

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = refilter()
        })
        Ui.press(recommendButton, 0.96f)
        Ui.press(clearButton, 0.96f)
        recommendButton.setOnClickListener {
            if (!it.isEnabled) return@setOnClickListener
            val before = snapshot()
            all.filter { item -> item.recommended }.forEach { item -> item.checked = true }
            changedAll("已勾选推荐的视频应用", before)
        }
        clearButton.setOnClickListener {
            if (!it.isEnabled) return@setOnClickListener
            val before = snapshot()
            all.forEach { item -> item.checked = false }
            changedAll("已取消全部勾选", before)
        }
        Thread(::load).start()
    }

    private fun actionButton(text: String, primary: Boolean) =
        Ui.text(this, text, 14f, if (primary) Ui.PRI else Ui.DIM, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            background = Ui.round(if (primary) Ui.PRI_SOFT else Ui.CARD, dpf(14f)).apply {
                if (primary) setStroke(maxOf(1, dp(1)), 0x334F7CFF)
            }
            if (!primary) Ui.lift(this, 3f)
        }

    private fun setActive(view: TextView, on: Boolean) {
        view.isEnabled = on
        view.alpha = if (on) 1f else 0.42f
    }

    private fun load() {
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val selected = AutoMode.selectedApps(this, portrait)
        val items = LinkedHashMap<String, Item>()
        for (ri in pm.queryIntentActivities(main, 0)) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName || pkg in items) continue
            val label = ri.loadLabel(pm).toString()
            items[pkg] = Item(pkg, label, "$label $pkg".lowercase(Locale.ROOT), ri,
                pkg in selected, pkg in DefaultApps.all)
        }
        runOnUiThread {
            all.clear()
            all.addAll(items.values)
            adapter = Adapter()
            list.adapter = adapter
            list.setOnItemClickListener { _, view, position, _ ->
                val item = shown[position]
                item.checked = !item.checked   // 只改状态，不重排，避免列表乱跳
                (view.tag as? Holder)?.dot?.setOn(item.checked, true)
                save()
            }
            refilter()
        }
    }

    /** 已勾选的排前面，其次是推荐的，其余按名称排序。 */
    private fun refilter() {
        val q = search.text.toString().trim().lowercase(Locale.ROOT)
        val collator = Collator.getInstance(Locale.CHINA)
        shown.clear()
        shown.addAll(all.filter { q.isEmpty() || q in it.key })
        shown.sortWith { a, b ->
            when {
                a.checked != b.checked -> if (a.checked) -1 else 1
                a.recommended != b.recommended -> if (a.recommended) -1 else 1
                else -> collator.compare(a.label, b.label)
            }
        }
        if (::adapter.isInitialized) adapter.notifyDataSetChanged()
        updateCount()
    }

    private fun snapshot() = BooleanArray(all.size) { all[it].checked }

    private fun changedAll(message: String, before: BooleanArray) {
        save()
        refilter()
        list.setSelection(0)
        list.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        showSnack(message) {
            before.forEachIndexed { i, v -> all.getOrNull(i)?.checked = v }
            save()
            refilter()
        }
    }

    private fun showSnack(message: String, undo: () -> Unit) {
        snackMessage.text = message
        snackUndo.setOnClickListener {
            undo()
            hideSnackNow()
        }
        hideSnack?.let { handler.removeCallbacks(it) }
        snack.animate().cancel()
        snack.alpha = 0f
        snack.translationY = dpf(10f)
        snack.visibility = View.VISIBLE
        snack.animate().alpha(1f).translationY(0f).setDuration(220).start()
        hideSnack = Runnable { hideSnackNow() }.also { handler.postDelayed(it, 4200) }
    }

    private fun hideSnackNow() {
        hideSnack?.let { handler.removeCallbacks(it) }
        snack.animate().cancel()
        snack.animate().alpha(0f).translationY(dpf(10f)).setDuration(200)
            .withEndAction { snack.visibility = View.GONE }.start()
    }

    private fun save() {
        val set = all.filter { it.checked }.map { it.pkg }.toHashSet()
        prefs.edit().putStringSet(if (portrait) Prefs.APPS_P else Prefs.APPS, set).apply()
        updateCount()
    }

    private fun updateCount() {
        val n = all.count { it.checked }
        val recommendLeft = all.any { it.recommended && !it.checked }
        val num = n.toString()
        val s = SpannableString("已选 $num 个")
        s.setSpan(ForegroundColorSpan(Ui.PRI), 3, 3 + num.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(StyleSpan(Typeface.BOLD), 3, 3 + num.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        countText.text = s
        setActive(recommendButton, recommendLeft)
        setActive(clearButton, n > 0)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /** 勾选圈：没选是一圈浅灰细线，选中是主题蓝渐变 + 白色对勾。 */
    private class CheckDot(c: Context) : View(c) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val tick = Path()
        private val part = Path()
        private var p = 0f                    // 0 = 没选，1 = 选中（带一点回弹）
        private var anim: ValueAnimator? = null

        init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

        fun setOn(on: Boolean, animate: Boolean) {
            val to = if (on) 1f else 0f
            anim?.cancel()
            if (!animate || !isLaidOut) {
                p = to
                invalidate()
                return
            }
            anim = ValueAnimator.ofFloat(p, to).apply {
                duration = if (on) 280 else 160
                interpolator = if (on) OvershootInterpolator(2.4f) else DecelerateInterpolator()
                addUpdateListener { p = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val r = min(w, h) / 2f - context.dpf(6f)   // 四周留出画阴影的空间
            val cx = w / 2f
            val cy = h / 2f
            val f = p.coerceIn(0f, 1f)
            if (f < 0.999f) {
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dpf(1.5f)
                paint.color = 0xFFC5D0E6.toInt()
                paint.alpha = Math.round(255 * (1f - f))
                canvas.drawCircle(cx, cy, r, paint)
                paint.alpha = 255
            }
            if (p <= 0.01f) return

            val s = 0.7f + 0.3f * p
            canvas.save()
            canvas.scale(s, s, cx, cy)
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, 0f, w, h, Ui.PRI2, Ui.PRI, Shader.TileMode.CLAMP)
            paint.alpha = Math.round(255 * f)
            paint.setShadowLayer(context.dpf(4f), 0f, context.dpf(2f),
                (((0x88 * f).toInt()) shl 24) or 0x4F7CFF)
            canvas.drawCircle(cx, cy, r, paint)
            paint.clearShadowLayer()
            paint.shader = null
            paint.alpha = 255

            val u = r / 12f
            tick.reset()
            tick.moveTo(cx - 5.2f * u, cy + 0.2f * u)
            tick.lineTo(cx - 1.4f * u, cy + 4.0f * u)
            tick.lineTo(cx + 5.6f * u, cy - 3.8f * u)
            val measure = PathMeasure(tick, false)
            val draw = max(0f, min(1f, (p - 0.2f) / 0.8f)) * measure.length
            part.reset()
            measure.getSegment(0f, draw, part, true)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = context.dpf(2.2f)
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = Ui.WHITE
            canvas.drawPath(part, paint)
            canvas.restore()
        }
    }

    private class Holder {
        lateinit var line: View
        lateinit var icon: ImageView
        lateinit var name: TextView
        lateinit var tag: TextView
        lateinit var dot: CheckDot
    }

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()

        private fun create(h: Holder): View {
            val ctx = this@AppPickerActivity
            val wrap = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            h.line = View(ctx).apply { setBackgroundColor(Ui.LINE) }
            wrap.addView(h.line, lp(MATCH, maxOf(1, dp(1) / 2)))

            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
            }
            h.icon = ImageView(ctx)
            row.addView(h.icon, lp(dp(42), dp(42)))

            val nameBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(8), 0)
            }
            h.name = Ui.text(ctx, "", 15f, Ui.INK).apply {
                setSingleLine(true)
                ellipsize = TextUtils.TruncateAt.END
            }
            nameBox.addView(h.name, lp(WRAP, WRAP))
            h.tag = Ui.text(ctx, "推荐", 11f, Ui.PRI, true).apply {
                setPadding(dp(7), dp(1), dp(7), dp(1))
                background = Ui.round(Ui.PRI_SOFT, dpf(6f))
            }
            nameBox.addView(h.tag, lp(WRAP, WRAP).apply { leftMargin = dp(8) })
            row.addView(nameBox, lp(0, WRAP, 1f))

            h.dot = CheckDot(ctx)
            row.addView(h.dot, lp(dp(36), dp(36)))
            wrap.addView(row, lp(MATCH, WRAP))
            wrap.tag = h
            return wrap
        }

        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            val item = shown[i]
            val view = convert ?: create(Holder())
            val h = view.tag as Holder
            h.line.visibility = if (i > 0) View.VISIBLE else View.GONE
            h.name.text = item.label
            h.tag.visibility = if (item.recommended) View.VISIBLE else View.GONE
            h.dot.setOn(item.checked, false)
            bindIcon(h.icon, item)
            return view
        }
    }

    /** 图标慢慢补：先给浅色占位，后台加载好再换上。 */
    private fun bindIcon(view: ImageView, item: Item) {
        view.tag = item.pkg
        item.icon?.let {
            view.background = null
            view.setImageDrawable(it)
            return
        }
        view.setImageDrawable(null)
        view.background = Ui.round(Ui.CHIP, dpf(11f))
        if (item.loading) return
        item.loading = true
        val pm = packageManager
        ICONS.execute {
            val icon = try { item.info.loadIcon(pm) } catch (e: Exception) { pm.defaultActivityIcon }
            item.icon = icon
            runOnUiThread {
                if (item.pkg == view.tag) {
                    view.background = null
                    view.setImageDrawable(icon)
                } else {
                    adapter.notifyDataSetChanged()
                }
            }
        }
    }

    companion object {
        /** true = 编辑竖屏白名单，缺省 / false = 横屏白名单。 */
        const val EXTRA_PORTRAIT = "portrait"
        private val ICONS = Executors.newFixedThreadPool(3)
    }
}
