package com.liubai.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liubai.app.HomeState
import com.liubai.app.Permission
import com.liubai.app.PermissionItem
import com.liubai.app.Prefs
import com.liubai.app.ScreenMetrics
import kotlin.math.abs
import kotlin.math.roundToInt

private val CONTROL_GAP = 8.dp
private val CONTROL_HEIGHT = 44.dp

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

/** 右上角是总开关，底部大按钮是竖屏开关；常用设置在首页，其余在“更多设置”。 */
@Composable
fun HomeScreen(state: HomeState, nudge: Int, actions: HomeActions) {
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp
    val root = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
        .safeDrawingPadding()
    if (wide) {
        Row(root.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(0.48f).fillMaxHeight().verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Header(state, actions)
                StagePanel(state, actions)
            }
            Column(Modifier.weight(0.52f).fillMaxHeight()) {
                Settings(state, nudge, actions, Modifier.weight(1f))
                PortraitButton(state.editPortrait, actions::togglePortrait)
            }
        }
    } else {
        Column(root.padding(horizontal = 20.dp)) {
            Header(state, actions, Modifier.padding(top = 8.dp, bottom = 10.dp))
            StagePanel(state, actions)
            Settings(state, nudge, actions, Modifier.weight(1f))
            PortraitButton(state.editPortrait, actions::togglePortrait)
        }
    }
}

/** 标题 + 右上角总开关。 */
@Composable
private fun Header(state: HomeState, actions: HomeActions, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("留白", Modifier.weight(1f), fontSize = 28.sp, fontWeight = FontWeight.Black,
            letterSpacing = 4.sp, color = MaterialTheme.colorScheme.onBackground)
        Row(
            Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface)
                .toggleable(state.master, role = Role.Switch) { actions.toggleMaster() }
                .semantics { contentDescription = "总开关" }
                .padding(start = 14.dp, end = 8.dp).height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(if (state.master) "已开启" else "已关闭", fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (state.master) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(state.master, null)
        }
    }
}

/**
 * 演示卡：上面是微调值和重置，下面是演示屏。竖屏没有滑条，这一行的高度让给小手机，
 * 所以切换时卡片高度不变，直接换。
 */
@Composable
private fun StagePanel(state: HomeState, actions: HomeActions) {
    val context = LocalContext.current
    val screen = remember { ScreenMetrics.real(context) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val label = if (state.editPortrait) "视频移动" else "宽度微调"
            val sign = if (state.offset > 0) "+" else ""
            Text("$label  $sign${state.offset} dp", Modifier.weight(1f).padding(start = 2.dp),
                color = Stage.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            TextButton({ actions.setOffset(0) }, enabled = state.offset != 0) {
                Text("重置", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
            val landscape: Dp =
                maxWidth / (screen.longPx / screen.shortPx).coerceIn(16f / 9f, 2.4f)
            val spec = PreviewSpec(
                portrait = state.editPortrait,
                ratio = state.ratio,
                offsetDp = state.offset,
                storedPos = state.pos,
                active = state.master,
                range = state.range,
            )
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.editPortrait) {
                    MaskPreview(spec, landscape + CONTROL_GAP + CONTROL_HEIGHT, actions::setOffset)
                } else {
                    MaskPreview(spec, landscape, actions::setOffset)
                    Row(
                        Modifier.fillMaxWidth().padding(top = CONTROL_GAP).height(CONTROL_HEIGHT),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StepButton("−", "减小") { actions.setOffset(state.offset - 1) }
                        Slider(
                            value = state.offset.toFloat(),
                            onValueChange = { actions.setOffset(it.roundToInt()) },
                            valueRange = state.range.first.toFloat()..state.range.last.toFloat(),
                            modifier = Modifier.weight(1f)
                                .semantics { contentDescription = "宽度微调" },
                            colors = SliderDefaults.colors(inactiveTrackColor = Stage.chip),
                        )
                        StepButton("+", "增大") { actions.setOffset(state.offset + 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Settings(state: HomeState, nudge: Int, actions: HomeActions, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.permissions.isNotEmpty()) Permissions(state.permissions, nudge, actions)
        Card { Picture(state.editPortrait, state, actions) }
        Card { Scope(state, actions) }
        Card { SettingRow("更多设置", onClick = actions::openSettings) { Arrow() } }
    }
}

@Composable
private fun Picture(portrait: Boolean, state: HomeState, actions: HomeActions) {
    Column {
        if (portrait) {
            val positions = listOf(Prefs.POS_CENTER, Prefs.POS_TOP, Prefs.POS_STATUS)
            val selected = if (state.pos < 0f) 2 else if (state.pos < 0.4f) 1 else 0
            SettingRow("视频位置")
            Segmented(listOf("居中", "靠上", "状态栏下"), selected,
                { actions.setPosition(positions[it]) }, Modifier.padding(bottom = 10.dp))
        } else {
            val selected = if (abs(state.ratio - Prefs.RATIO_4_3) < 0.001f) 1 else 0
            SettingRow("视频比例")
            Segmented(listOf("16:9", "4:3"), selected,
                { actions.setRatio(if (it == 1) Prefs.RATIO_4_3 else Prefs.DEFAULT_RATIO) },
                Modifier.padding(bottom = 10.dp))
        }
    }
}

@Composable
private fun Scope(state: HomeState, actions: HomeActions) {
    SettingRow("生效范围")
    Segmented(listOf("白名单", "全局"), if (state.whitelist) 0 else 1,
        { actions.setWhitelist(it == 0) })
    if (state.whitelist) {
        val side = if (state.editPortrait) "竖屏" else "横屏"
        SettingRow("${side}白名单", onClick = actions::pickApps) {
            Arrow(if (state.appCount == 0) "未选择" else "${state.appCount} 个")
        }
    } else {
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun Arrow(value: String = "") {
    Text(if (value.isEmpty()) "›" else "$value ›", fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** 只列出还没开的权限：必需的一项一行，可选的排成小标签；开齐后整块收起。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Permissions(items: List<PermissionItem>, nudge: Int, actions: HomeActions) {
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
    val (required, optional) = items.partition { it.permission.required }
    Column(
        Modifier.offset(x = shake.value.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Notice.back)
    ) {
        required.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = Notice.line)
            Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        color = Notice.title)
                    Text(item.note, Modifier.padding(top = 3.dp), fontSize = 12.sp,
                        lineHeight = 17.sp, color = Notice.note)
                }
                Button({ actions.grant(item.permission) },
                    contentPadding = PaddingValues(horizontal = 18.dp)) {
                    Text(item.action, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (optional.isNotEmpty()) {
            if (required.isNotEmpty()) HorizontalDivider(color = Notice.line)
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("可选", Modifier.align(Alignment.CenterVertically), fontSize = 12.sp,
                    color = Notice.note)
                optional.forEach { item ->
                    AssistChip(
                        onClick = { actions.grant(item.permission) },
                        label = {
                            Text("＋ ${item.title}", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = Notice.title)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surface),
                        border = null,
                    )
                }
            }
        }
    }
}

/** 底部大按钮：横屏 ⇄ 竖屏。 */
@Composable
private fun PortraitButton(portrait: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp).height(56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = if (portrait) ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        else ButtonDefaults.buttonColors(),
    ) {
        Text(if (portrait) "关闭竖屏遮罩" else "开启竖屏遮罩",
            fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
