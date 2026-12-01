package com.liubai.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liubai.app.HomeState
import com.liubai.app.Permission
import com.liubai.app.PermissionItem
import com.liubai.app.Prefs
import com.liubai.app.ScreenMetrics
import kotlin.math.abs

interface HomeActions {
    fun toggleMaster()
    fun togglePortrait()
    fun setRatio(ratio: Float)
    fun setPosition(pos: Float)
    fun setOffset(value: Int)
    fun setStrong(strong: Boolean)
    fun setWhitelist(whitelist: Boolean)
    fun pickApps()
    fun setPlayOnly(playOnly: Boolean)
    fun grant(permission: Permission)
    fun setAutoUpdate(auto: Boolean)
    fun update()
    fun openSettings()
    fun closeSettings()
}

private val ROW_HEIGHT = 64.dp

/** 首页只放常用项：演示屏、画面设置、生效应用；右上角总开关，底部切换横屏 / 竖屏。 */
@Composable
fun HomeScreen(state: HomeState, nudge: Int, actions: HomeActions) {
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().padding(horizontal = 24.dp)
    ) {
        Header(state, actions)
        if (wide) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Preview(state, actions)
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Options(state, nudge, actions, Modifier.weight(1f))
                    OrientationButton(state.editPortrait, actions::togglePortrait)
                }
            }
        } else {
            Preview(state, actions)
            Options(state, nudge, actions, Modifier.weight(1f))
            OrientationButton(state.editPortrait, actions::togglePortrait)
        }
    }
}

@Composable
private fun Header(state: HomeState, actions: HomeActions) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("留白", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground)
        TextButton(actions::openSettings, Modifier.padding(end = 8.dp)) {
            Text("设置", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(state.master, { actions.toggleMaster() },
            Modifier.semantics { contentDescription = "总开关" })
    }
}

/**
 * 和旧版一样：切换横屏 / 竖屏时页面不跳。竖屏少一行微调，这一行的高度让给演示屏。
 */
@Composable
private fun Preview(state: HomeState, actions: HomeActions) {
    val context = LocalContext.current
    val screen = remember { ScreenMetrics.real(context) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        val landscapeHeight: Dp =
            maxWidth / (screen.longPx / screen.shortPx).coerceIn(16f / 9f, 2.4f)
        Box(Modifier.fillMaxWidth().height(
            if (state.editPortrait) landscapeHeight + ROW_HEIGHT else landscapeHeight),
            contentAlignment = Alignment.Center) {
            MaskPreview(
                PreviewSpec(
                    portrait = state.editPortrait,
                    ratio = state.ratio,
                    offsetDp = state.offset,
                    storedPos = state.pos,
                    active = state.master,
                    range = state.range,
                ),
                landscapeHeight + ROW_HEIGHT,
                actions::setOffset,
            )
        }
    }
}

@Composable
private fun Options(state: HomeState, nudge: Int, actions: HomeActions, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        if (state.editPortrait) {
            val positions = listOf(Prefs.POS_CENTER, Prefs.POS_TOP, Prefs.POS_STATUS)
            val selected = if (state.pos < 0f) 2 else if (state.pos < 0.4f) 1 else 0
            Line("视频位置") {
                Segmented(listOf("居中", "靠上", "状态栏下"), selected,
                    { actions.setPosition(positions[it]) }, Modifier.width(216.dp))
            }
        } else {
            val selected = if (abs(state.ratio - Prefs.RATIO_4_3) < 0.001f) 1 else 0
            Line("视频比例") {
                Segmented(listOf("16:9", "4:3"), selected,
                    { actions.setRatio(if (it == 1) Prefs.RATIO_4_3 else Prefs.DEFAULT_RATIO) },
                    Modifier.width(144.dp))
            }
            Divider()
            Line("宽度微调") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepButton("−", "减小") { actions.setOffset(state.offset - 1) }
                    // 点数字归零
                    Text(
                        if (state.offset > 0) "+${state.offset}" else "${state.offset}",
                        Modifier.widthIn(min = 56.dp).clip(RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = "归零") { actions.setOffset(0) }
                            .padding(vertical = 10.dp),
                        textAlign = TextAlign.Center, fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface)
                    StepButton("+", "增大") { actions.setOffset(state.offset + 1) }
                }
            }
        }
        Divider()
        Line("生效应用", if (state.whitelist) actions::pickApps else actions::openSettings) {
            val value = when {
                !state.whitelist -> "全部应用"
                state.appCount == 0 -> "未选择"
                else -> "${state.appCount} 个"
            }
            Value(value)
        }
        // 首页只提示缺了就用不了的权限，其余放在设置里
        val required = state.permissions.firstOrNull { it.permission.required }
        if (required != null) RequiredBanner(required, nudge, actions)
    }
}

@Composable
private fun RequiredBanner(item: PermissionItem, nudge: Int, actions: HomeActions) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(nudge) {
        if (nudge > 0) {
            shake.animateTo(0f, keyframes {
                durationMillis = 420
                -6f at 70
                6f at 140
                -4f at 220
                3f at 300
            })
        }
    }
    val title = if (item.action == "去重开") item.title else "需要${item.title}权限"
    Row(
        Modifier.offset(x = shake.value.dp).fillMaxWidth().padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable { actions.grant(item.permission) }
            .heightIn(min = 52.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text("${item.action} ›", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

/** 底部大按钮：横屏 ⇄ 竖屏。 */
@Composable
private fun OrientationButton(portrait: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp).height(56.dp),
        shape = RoundedCornerShape(28.dp),
        colors = if (portrait) ButtonDefaults.buttonColors()
        else ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
    ) {
        Text(if (portrait) "关闭竖屏遮罩" else "开启竖屏遮罩",
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 一行设置：左边名称，右边控件。 */
@Composable
fun Line(title: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(Modifier.fillMaxWidth().then(click).heightIn(min = ROW_HEIGHT),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(end = 12.dp), fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onSurface)
        trailing()
    }
}

@Composable
fun Value(text: String) {
    Text("$text ›", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Divider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
