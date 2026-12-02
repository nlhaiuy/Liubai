package com.liubai.app.ui

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.liubai.app.HintKind
import com.liubai.app.HomeState
import com.liubai.app.Permission
import com.liubai.app.PermissionItem
import com.liubai.app.Prefs
import com.liubai.app.ScreenMetrics
import kotlinx.coroutines.withTimeoutOrNull

/** 主页能触发的操作，由 MainActivity 实现。 */
interface HomeActions {
    fun toggleMaster()
    fun togglePortrait()
    fun setRatio(ratio: Float)
    fun setPosition(pos: Float)
    fun setOffset(value: Int)
    fun setWhitelist(whitelist: Boolean)
    fun pickApps()
    fun openSettings()
    fun grant(permission: Permission)
}

/**
 * 留白主页。竖屏：顶部固定标题 + 演示屏，下面单独滚动设置，底部是竖屏遮罩大开关；
 * 横屏：左边是演示屏，右边是设置。
 */
@Composable
fun HomeScreen(state: HomeState, nudge: Int, actions: HomeActions) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Box(Modifier.fillMaxSize().background(Palette.BG).safeDrawingPadding()) {
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(0.46f).fillMaxHeight().verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, top = 14.dp, end = 8.dp, bottom = 14.dp),
                ) {
                    Header(state, actions, 28f)
                    Spacer(Modifier.height(12.dp))
                    StageCard(state, actions)
                }
                Column(
                    Modifier.weight(0.54f).fillMaxHeight().verticalScroll(rememberScrollState())
                        .padding(start = 8.dp, top = 14.dp, end = 20.dp, bottom = 84.dp),
                ) {
                    Spacer(Modifier.height(8.dp))
                    Settings(state, nudge, actions, 10.dp)
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 8.dp)) {
                    Header(state, actions, 34f)
                    Spacer(Modifier.height(18.dp))
                    StageCard(state, actions)
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, bottom = 100.dp),
                    ) {
                        Spacer(Modifier.height(3.dp))
                        Settings(state, nudge, actions,
                            if (state.permissions.isEmpty()) 16.dp else 12.dp)
                    }
                    // 内容滚到演示卡下面时，边缘淡出，不要硬切
                    Box(Modifier.fillMaxWidth().height(14.dp).align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Palette.BG, Palette.BG_CLEAR))))
                }
            }
        }
        // 底部渐隐，让大开关浮在内容上面
        Box(Modifier.align(Alignment.BottomEnd).fillMaxWidth(if (landscape) 0.54f else 1f)
            .height(120.dp)
            .background(Brush.verticalGradient(listOf(Palette.BG_CLEAR, Palette.BG))))
        PowerButton(
            on = state.editPortrait,
            offText = "开启竖屏遮罩",
            onText = "关闭竖屏遮罩",
            onClick = actions::togglePortrait,
            modifier = if (landscape) {
                Modifier.align(Alignment.BottomEnd).fillMaxWidth(0.54f)
                    .padding(start = 8.dp, end = 20.dp, bottom = 14.dp).height(54.dp)
            } else {
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 22.dp).height(62.dp)
            },
        )
    }
}

// ---------------- 顶部 ----------------

@Composable
private fun Header(state: HomeState, actions: HomeActions, titleSize: Float) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt("留白", titleSize, Palette.TITLE, Modifier.weight(1f), bold = true, spacing = 0.04f)
        val on = state.master
        val knobX by animateDpAsState(if (on) 16.dp else 0.dp, tween(180), label = "knob")
        val trackColor by animateColorAsState(if (on) Palette.PRI else Palette.SWITCH_OFF)
        Row(
            Modifier.tap(scale = 0.95f, onClick = actions::toggleMaster)
                .softShadow(3.dp, 20.dp)
                .background(Palette.CARD, RoundedCornerShape(20.dp))
                .semantics { contentDescription = "总开关" }
                .padding(start = 14.dp, top = 7.dp, end = 9.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(if (on) "已开启" else "已关闭", 13f, if (on) Palette.PRI else Palette.DIM)
            Spacer(Modifier.width(9.dp))
            Box(Modifier.size(38.dp, 22.dp).background(trackColor, RoundedCornerShape(11.dp))) {
                Box(Modifier.offset(x = 3.dp + knobX, y = 3.dp).size(16.dp)
                    .softShadow(2.dp, 8.dp)
                    .background(Color.White, CircleShape))
            }
        }
    }
}

@Composable
private fun animateColorAsState(target: Color): androidx.compose.runtime.State<Color> =
    androidx.compose.animation.animateColorAsState(target, tween(180), label = "color")

// ---------------- 演示卡 ----------------

/** 演示卡。横屏：屏幕在上，下面一行 − 滑条 +；竖屏：只有居中的小手机，在手机上直接操作。 */
@Composable
private fun StageCard(state: HomeState, actions: HomeActions) {
    val context = LocalContext.current
    val aspect = remember { previewAspect(context) }
    val real = remember { ScreenMetrics.real(context) }
    CardBox(Modifier.fillMaxWidth(), 28.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(12.dp)) {
            val inner = maxWidth
            val landH = inner / aspect
            if (!state.editPortrait) {
                Column {
                    MaskPreview(state.master, false, state.ratio, state.pos, state.offset,
                        state.min, state.max, inner, landH, actions::setOffset)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                        StepButton("−", "减小", -1, state, actions)
                        OffsetSlider(state.offset, state.min, state.max, actions::setOffset,
                            Modifier.weight(1f).padding(horizontal = 2.dp))
                        StepButton("+", "增大", 1, state, actions)
                    }
                }
            } else {
                // 整张卡和横屏那张一样高：手机的高度 = 横屏屏幕高度 + 一行微调
                val h = landH + 66.dp
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MaskPreview(state.master, true, state.ratio, state.pos, state.offset,
                        state.min, state.max, h * (real.shortPx / real.longPx), h, actions::setOffset)
                }
            }
            val showReset = state.offset != 0
            val a by animateFloatAsState(if (showReset) 1f else 0f, tween(180), label = "reset")
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-4).dp, y = 4.dp).size(44.dp)
                    .alpha(a).scale(0.8f + 0.2f * a)
                    .tap(enabled = showReset, scale = 0.9f) { actions.setOffset(0) }
                    .semantics { contentDescription = "归零" }
                    .padding(4.dp)
                    .softShadow(4.dp, 18.dp)
                    .background(Brush.linearGradient(listOf(Palette.PRI2, Palette.PRI)), CircleShape),
                contentAlignment = Alignment.Center,
            ) { MarkIcon(Mark.RESET, Color.White, Modifier.size(18.dp)) }
        }
    }
}

/** −/+：点一下 ±1dp，按住不放则先慢后快地连续调。 */
@Composable
private fun StepButton(label: String, description: String, delta: Int, state: HomeState,
                       actions: HomeActions) {
    val current by rememberUpdatedState(state.offset)
    val set by rememberUpdatedState(actions::setOffset)
    var pressed by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (pressed) 0.92f else 1f, tween(100), label = "step")
    Box(
        Modifier.size(44.dp).graphicsLayer { scaleX = s; scaleY = s }
            .semantics { contentDescription = description }
            .background(Palette.CHIP, CircleShape)
            .pointerInput(delta) {
                awaitEachGesture {
                    awaitFirstDown()
                    pressed = true
                    var value = current + delta
                    set(value)
                    var n = 0
                    val released = withTimeoutOrNull(380L) {
                        while (awaitPointerEvent().changes.any { it.pressed }) { }
                        true
                    }
                    if (released == null) {
                        while (true) {
                            value += delta
                            set(value)
                            val wait = if (n < 6) 130L else if (n < 16) 75L else 40L
                            n++
                            val up = withTimeoutOrNull(wait) {
                                while (awaitPointerEvent().changes.any { it.pressed }) { }
                                true
                            }
                            if (up != null) break
                        }
                    }
                    pressed = false
                }
            },
        contentAlignment = Alignment.Center,
    ) { MarkIcon(if (delta < 0) Mark.MINUS else Mark.PLUS, Palette.PRI, Modifier.size(16.dp)) }
}

// ---------------- 设置 ----------------

@Composable
private fun Settings(state: HomeState, nudge: Int, actions: HomeActions, gapAfterPermissions: androidx.compose.ui.unit.Dp) {
    PermissionBox(state.permissions, nudge, actions)
    Spacer(Modifier.height(gapAfterPermissions))
    CardBox(Modifier.fillMaxWidth(), 24.dp) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
            ModeSection(state, actions)
            Hairline()
            RatioSection(state, actions)
            Hairline()
            MoreRow(state, actions)
        }
    }
}

@Composable
private fun SectionRow(label: String, modifier: Modifier = Modifier, right: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, 14f, Palette.INK, Modifier.weight(1f), bold = true)
        right()
    }
}

@Composable
private fun ModeSection(state: HomeState, actions: HomeActions) {
    Column(Modifier.padding(top = 6.dp, bottom = 12.dp)) {
        SectionRow(if (state.editPortrait) "生效范围 · 竖屏" else "生效范围 · 横屏") {
            val a by animateFloatAsState(if (state.whitelist) 1f else 0f, tween(180), label = "apps")
            val text = buildAnnotatedString {
                if (state.appCount == 0) {
                    withStyle(SpanStyle(color = Palette.ALERT)) { append("未选择应用 ›") }
                } else {
                    withStyle(SpanStyle(color = Palette.DIM)) { append("已选 ") }
                    withStyle(SpanStyle(color = Palette.PRI, fontWeight = FontWeight.Bold)) {
                        append(state.appCount.toString())
                    }
                    withStyle(SpanStyle(color = Palette.DIM)) { append(" 个应用 ") }
                    withStyle(SpanStyle(color = Palette.PRI)) { append("›") }
                }
            }
            Txt(text, 13f, Palette.DIM, Modifier.alpha(a)
                .tap(enabled = state.whitelist, scale = 0.94f, onClick = actions::pickApps)
                .padding(start = 16.dp, top = 12.dp, end = 2.dp, bottom = 12.dp))
        }
        Spacer(Modifier.height(14.dp - 10.dp))
        Segmented(listOf("白名单", "全局"), if (state.whitelist) 0 else 1,
            { actions.setWhitelist(it == 0) })
    }
}

@Composable
private fun RatioSection(state: HomeState, actions: HomeActions) {
    Column(Modifier.padding(top = 16.dp, bottom = 12.dp)) {
        Txt(if (state.editPortrait) "视频位置" else "视频比例", 14f, Palette.INK, bold = true)
        Spacer(Modifier.height(14.dp))
        if (!state.editPortrait) {
            val is43 = kotlin.math.abs(state.ratio - Prefs.RATIO_4_3) < 0.001f
            Segmented(listOf("16:9", "4:3"), if (is43) 1 else 0,
                { actions.setRatio(if (it == 1) Prefs.RATIO_4_3 else Prefs.DEFAULT_RATIO) },
                glyphs = listOf(16f / 9f, 4f / 3f))
        } else {
            val selected = if (state.pos < 0f) 2 else if (state.pos < 0.4f) 1 else 0
            Segmented(listOf("16:9 居中", "视频靠上", "状态栏下"), selected, {
                actions.setPosition(floatArrayOf(Prefs.POS_CENTER, Prefs.POS_TOP, Prefs.POS_STATUS)[it])
            })
        }
    }
}

/** 二级菜单入口：遮盖强度、显示时机、软件更新。有更新要处理时，右边换成更新状态。 */
@Composable
private fun MoreRow(state: HomeState, actions: HomeActions) {
    val color = when (state.moreHintKind) {
        HintKind.THEME -> Palette.PRI
        HintKind.ALERT -> Palette.ALERT
        HintKind.NORMAL -> Palette.DIM
    }
    Row(
        Modifier.fillMaxWidth().tap(scale = 0.98f, onClick = actions::openSettings)
            .semantics { contentDescription = "更多设置：遮盖强度、显示时机、软件更新" }
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt("更多设置", 14f, Palette.INK, Modifier.weight(1f), bold = true)
        Txt(state.moreHint, 13f, color)
    }
}

// ---------------- 授权卡 ----------------

@Composable
private fun PermissionBox(items: List<PermissionItem>, nudge: Int, actions: HomeActions) {
    if (items.isEmpty()) return
    val shake = remember { Animatable(0f) }
    LaunchedEffect(nudge) {
        if (nudge > 0) for (v in listOf(-6f, 6f, -4f, 3f, 0f)) shake.animateTo(v, tween(70))
    }
    val full = items.filter { it.permission == Permission.SHIZUKU || it.permission.required }
    val optional = items.filter { it !in full }
    val density = LocalContext.current.resources.displayMetrics.density
    Column(
        Modifier.fillMaxWidth().offset { IntOffset((shake.value * density).toInt(), 0) }
            .softShadow(3.dp, 22.dp)
            .background(Palette.NOTE_BG, RoundedCornerShape(22.dp)),
    ) {
        full.forEachIndexed { i, item ->
            if (i > 0) Hairline(Palette.NOTE_LINE)
            PermissionRow(item, actions)
        }
        if (optional.isNotEmpty()) {
            if (full.isNotEmpty()) Hairline(Palette.NOTE_LINE)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Txt("可选", 12f, Palette.DIM)
                optional.forEach { item ->
                    Row(
                        Modifier.padding(start = 8.dp).tap(scale = 0.94f) { actions.grant(item.permission) }
                            .softShadow(2.dp, 20.dp)
                            .background(Color.White, RoundedCornerShape(20.dp))
                            .border(1.dp, Palette.NOTE_LINE, RoundedCornerShape(20.dp))
                            .padding(start = 11.dp, top = 6.dp, end = 12.dp, bottom = 6.dp),
                    ) {
                        MarkIcon(Mark.PLUS, Palette.PRI, Modifier.size(9.dp).align(Alignment.CenterVertically))
                        Spacer(Modifier.width(6.dp))
                        Txt(item.permission.title, 12f, Palette.TITLE, bold = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(item: PermissionItem, actions: HomeActions) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, top = 14.dp, end = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(item.title, 14f, Palette.TITLE, bold = true)
            Txt(item.note, 12f, Palette.DIM, Modifier.padding(top = 3.dp))
        }
        Box(
            Modifier.padding(start = 12.dp).tap(scale = 0.94f) { actions.grant(item.permission) }
                .softShadow(3.dp, 20.dp)
                .background(Brush.linearGradient(listOf(Palette.PRI2, Palette.PRI)), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) { Txt(item.action, 13f, Color.White, bold = true) }
    }
}
