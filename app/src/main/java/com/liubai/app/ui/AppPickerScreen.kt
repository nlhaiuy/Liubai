package com.liubai.app.ui

import android.content.pm.ResolveInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.liubai.app.R
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 白名单页里的一个应用。 */
class AppEntry(val pkg: String, val label: String, val recommended: Boolean, val info: ResolveInfo) {
    val key = "$label $pkg".lowercase(Locale.ROOT)
}

private val iconCache = HashMap<String, ImageBitmap>()
private val Overshoot = Easing { t -> val k = t - 1f; k * k * (3.4f * k + 2.4f) + 1f }

/**
 * 白名单：选择在哪些软件里显示，支持搜索、多选；
 * 顶部有“勾选推荐应用”和“取消全部勾选”（可撤销）。apps 为 null 表示还在加载。
 */
@Composable
fun AppPickerScreen(
    title: String,
    apps: List<AppEntry>?,
    initial: Set<String>,
    onChange: (Set<String>) -> Unit,
    onBack: () -> Unit,
) {
    val all = apps.orEmpty()
    var checked by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val collator = remember { Collator.getInstance(Locale.CHINA) }

    // 已勾选的排前面，其次是推荐的，其余按名称排；单个点选时不重排，避免列表乱跳
    fun sorted(sel: Set<String>, q: String): List<AppEntry> {
        val needle = q.trim().lowercase(Locale.ROOT)
        return all.filter { needle.isEmpty() || needle in it.key }.sortedWith { a, b ->
            val ca = a.pkg in sel
            val cb = b.pkg in sel
            when {
                ca != cb -> if (ca) -1 else 1
                a.recommended != b.recommended -> if (a.recommended) -1 else 1
                else -> collator.compare(a.label, b.label)
            }
        }
    }

    var order by remember(apps, query) { mutableStateOf(sorted(checked, query)) }
    val listState = rememberLazyListState()
    var snack by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<Set<String>?>(null) }
    var snackKey by remember { mutableIntStateOf(0) }

    fun commit(new: Set<String>) {
        checked = new
        onChange(new)
    }
    fun bulk(message: String, new: Set<String>) {
        undo = checked
        commit(new)
        order = sorted(new, query)
        snack = message
        snackKey++
    }
    LaunchedEffect(snackKey) {
        if (snackKey > 0) {
            listState.scrollToItem(0)
            delay(4200)
            snack = null
        }
    }

    val recommended = all.filter { it.recommended }.map { it.pkg }.toSet()
    val recommendLeft = recommended.any { it !in checked }

    Box(Modifier.fillMaxSize().background(Palette.BG).safeDrawingPadding().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack)
                    Txt(title, 28f, Palette.TITLE, Modifier.weight(1f).padding(start = 12.dp),
                        bold = true, spacing = 0.04f)
                    val count = buildAnnotatedString {
                        withStyle(SpanStyle(color = Palette.DIM)) { append("已选 ") }
                        withStyle(SpanStyle(color = Palette.PRI, fontWeight = FontWeight.Bold)) {
                            append(checked.size.toString())
                        }
                        withStyle(SpanStyle(color = Palette.DIM)) { append(" 个") }
                    }
                    Txt(count, 13f, Palette.DIM, Modifier.softShadow(3.dp, 20.dp)
                        .background(Palette.CARD, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp))
                }
                Row(
                    Modifier.padding(top = 14.dp).fillMaxWidth().height(46.dp)
                        .softShadow(3.dp, 16.dp)
                        .background(Palette.CARD, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp))
                    Box(Modifier.weight(1f).padding(start = 10.dp)) {
                        if (query.isEmpty()) Txt("搜索应用", 15f, Color(0xFF8A94AA))
                        BasicTextField(
                            query, { query = it }, Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = TextStyle(color = Palette.INK, fontSize = 15.sp),
                            cursorBrush = SolidColor(Palette.PRI),
                        )
                    }
                }
                Row(Modifier.padding(top = 12.dp)) {
                    ActionButton("勾选推荐应用", true, recommendLeft, Modifier.weight(1f)) {
                        bulk("已勾选推荐的视频应用", checked + recommended)
                    }
                    Spacer(Modifier.width(10.dp))
                    ActionButton("取消全部勾选", false, checked.isNotEmpty(), Modifier.weight(1f)) {
                        bulk("已取消全部勾选", emptySet())
                    }
                }
            }
            CardBox(Modifier.weight(1f).fillMaxWidth()
                .padding(start = 20.dp, top = 2.dp, end = 20.dp, bottom = 20.dp), 24.dp) {
                LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)), listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    items(order, key = { it.pkg }) { app ->
                        AppRow(app, app.pkg in checked, order.firstOrNull() === app) {
                            commit(if (app.pkg in checked) checked - app.pkg else checked + app.pkg)
                        }
                    }
                }
            }
        }
        AnimatedVisibility(snack != null,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp),
            enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            Row(
                Modifier.softShadow(8.dp, 22.dp)
                    .background(Color(0xEB1F2638), RoundedCornerShape(22.dp))
                    .padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt(snack.orEmpty(), 13f, Color.White)
                Txt("撤销", 13f, Color(0xFFA9BEFF), Modifier.padding(start = 16.dp)
                    .tap(scale = 0.94f) {
                        undo?.let {
                            commit(it)
                            order = sorted(it, query)
                        }
                        snack = null
                    }.padding(vertical = 4.dp), bold = true)
            }
        }
    }
}

@Composable
private fun ActionButton(text: String, primary: Boolean, enabled: Boolean, modifier: Modifier,
                         onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(42.dp).alpha(if (enabled) 1f else 0.42f)
            .tap(enabled = enabled, scale = 0.96f, onClick = onClick)
            .then(if (primary) Modifier else Modifier.softShadow(3.dp, 14.dp))
            .background(if (primary) Palette.PRI_SOFT else Palette.CARD, shape)
            .then(if (primary) Modifier.border(1.dp, Color(0x333566D6), shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Txt(text, 14f, if (primary) Palette.PRI else Palette.DIM, bold = true) }
}

@Composable
private fun AppRow(app: AppEntry, checked: Boolean, first: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().tap(scale = 1f, onClick = onClick)) {
        if (!first) Hairline()
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app)
            Row(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Txt(app.label, 15f, Palette.INK, Modifier.weight(1f, fill = false), maxLines = 1)
                if (app.recommended) {
                    Txt("推荐", 11f, Palette.PRI, Modifier.padding(start = 8.dp)
                        .background(Palette.PRI_SOFT, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 1.dp), bold = true)
                }
            }
            CheckDot(checked)
        }
    }
}

/** 图标慢慢补：先给浅色占位，后台加载好再换上。 */
@Composable
private fun AppIcon(app: AppEntry) {
    val pm = LocalContext.current.packageManager
    val icon by produceState(iconCache[app.pkg], app.pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                val d = try { app.info.loadIcon(pm) } catch (e: Exception) { pm.defaultActivityIcon }
                d.toBitmap(96, 96).asImageBitmap().also { iconCache[app.pkg] = it }
            }
        }
    }
    val bitmap = icon
    if (bitmap != null) Image(bitmap, null, Modifier.size(42.dp))
    else Box(Modifier.size(42.dp).background(Palette.CHIP, RoundedCornerShape(11.dp)))
}

/** 勾选圈：没选是一圈浅灰细线，选中是主题蓝渐变 + 白色对勾，带系统真阴影。 */
@Composable
private fun CheckDot(on: Boolean) {
    val p by animateFloatAsState(if (on) 1f else 0f,
        tween(if (on) 280 else 160, easing = if (on) Overshoot else FastOutSlowInEasing),
        label = "dot")
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val f = p.coerceIn(0f, 1f)
            if (f < 0.999f) {
                drawCircle(Color(0xFFC5D0E6).copy(alpha = 1f - f), size.minDimension / 2f,
                    style = Stroke(1.5.dp.toPx()))
            }
        }
        if (p > 0.01f) {
            val f = p.coerceIn(0f, 1f)
            val s = 0.7f + 0.3f * p
            Box(
                Modifier.size(24.dp).graphicsLayer { alpha = f; scaleX = s; scaleY = s }
                    .shadow(4.dp, CircleShape, false, Color(0x553566D6), Color(0x883566D6))
                    .background(Brush.linearGradient(listOf(Palette.PRI2, Palette.PRI)), CircleShape),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = center
                    val u = size.minDimension / 2f / 12f
                    val tick = Path().apply {
                        moveTo(c.x - 5.2f * u, c.y + 0.2f * u)
                        lineTo(c.x - 1.4f * u, c.y + 4.0f * u)
                        lineTo(c.x + 5.6f * u, c.y - 3.8f * u)
                    }
                    val measure = PathMeasure().apply { setPath(tick, false) }
                    val part = Path()
                    measure.getSegment(0f, ((p - 0.2f) / 0.8f).coerceIn(0f, 1f) * measure.length,
                        part, true)
                    drawPath(part, Color.White,
                        style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
