package com.liubai.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.liubai.app.Updater
import kotlin.math.abs
import kotlin.math.roundToInt

interface HomeActions {
    fun toggleMaster()
    fun selectTab(portrait: Boolean)
    fun setPortraitEnabled(on: Boolean)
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
}

/** 竖屏时演示屏固定在上面，设置单独滚动；横屏时左右两栏。总开关固定在底部。 */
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
                Header(state)
                StagePanel(state, 200, actions)
            }
            Column(Modifier.weight(0.52f).fillMaxHeight()) {
                Settings(state, nudge, actions, Modifier.weight(1f))
                MasterButton(state.master, actions::toggleMaster)
            }
        }
    } else {
        val portraitHeight = (config.screenHeightDp * 0.3f).toInt().coerceIn(180, 280)
        Column(root.padding(horizontal = 20.dp)) {
            Header(state, Modifier.padding(top = 12.dp, bottom = 12.dp))
            StagePanel(state, portraitHeight, actions)
            Settings(state, nudge, actions, Modifier.weight(1f))
            MasterButton(state.master, actions::toggleMaster)
        }
    }
}

@Composable
private fun Header(state: HomeState, modifier: Modifier = Modifier) {
    val blocked = state.permissions.any { it.permission.required }
    val status = when {
        !state.master -> "已关闭"
        blocked -> "已开启，但缺少必要权限"
        state.whitelist -> "已开启 · 打开白名单软件时生效"
        else -> "已开启 · 全局生效"
    }
    val dot = when {
        !state.master -> MaterialTheme.colorScheme.outline
        blocked -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF2E9E6B)
    }
    Column(modifier.fillMaxWidth()) {
        Text("留白", fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp,
            color = MaterialTheme.colorScheme.onBackground)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Text(status, Modifier.padding(start = 7.dp), fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 放映台：横屏 / 竖屏切换、演示屏、微调。 */
@Composable
private fun StagePanel(state: HomeState, portraitHeight: Int, actions: HomeActions) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Stage.back).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Segmented(
            listOf("横屏", "竖屏"), if (state.editPortrait) 1 else 0,
            { actions.selectTab(it == 1) },
            track = Stage.chip, thumb = Stage.text, thumbText = Stage.back, idleText = Stage.dim,
        )
        MaskPreview(
            PreviewSpec(
                portrait = state.editPortrait,
                ratio = state.ratio,
                offsetDp = state.offset,
                storedPos = state.pos,
                active = state.master && (!state.editPortrait || state.portraitEnabled),
                range = state.range,
            ),
            portraitHeight.dp,
            actions::setOffset,
        )
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically) {
            val label = if (state.editPortrait) "视频移动" else "宽度微调"
            val sign = if (state.offset > 0) "+" else ""
            Text("$label  $sign${state.offset} dp", Modifier.weight(1f).padding(start = 4.dp),
                color = Stage.text, fontSize = 13.sp)
            if (state.offset != 0) {
                TextButton({ actions.setOffset(0) }, Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("归零", color = Color(0xFFFF8A75), fontSize = 13.sp)
                }
            }
        }
        if (state.editPortrait) {
            Text("在小屏幕上滑动，或点上、下半部分逐格调整", color = Stage.dim, fontSize = 12.sp)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepButton("−", "减小") { actions.setOffset(state.offset - 1) }
                // 按住连续调时回调会更新，这里读到的总是最新值
                Slider(
                    value = state.offset.toFloat(),
                    onValueChange = { actions.setOffset(it.roundToInt()) },
                    valueRange = state.range.first.toFloat()..state.range.last.toFloat(),
                    modifier = Modifier.weight(1f).semantics { contentDescription = "宽度微调" },
                    colors = SliderDefaults.colors(
                        thumbColor = Stage.text,
                        activeTrackColor = Stage.text,
                        inactiveTrackColor = Stage.chip),
                )
                StepButton("+", "增大") { actions.setOffset(state.offset + 1) }
            }
        }
    }
}

@Composable
private fun Settings(state: HomeState, nudge: Int, actions: HomeActions, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (state.permissions.isNotEmpty()) Permissions(state.permissions, nudge, actions)
        Picture(state, actions)
        Scope(state, actions)
        UpdateGroup(state, actions)
    }
}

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
    Box(Modifier.offset(x = shake.value.dp)) {
        Group("待开启的权限") {
            items.sortedByDescending { it.permission.required }.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val tag = if (item.permission.required) "必需" else "可选"
                SettingRow("${item.title} · $tag", item.note) {
                    Button({ actions.grant(item.permission) },
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        colors = if (item.permission.required) ButtonDefaults.buttonColors()
                        else ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer)) {
                        Text(item.action)
                    }
                }
            }
        }
    }
}

@Composable
private fun Picture(state: HomeState, actions: HomeActions) {
    Group(if (state.editPortrait) "竖屏画面" else "横屏画面") {
        if (state.editPortrait) {
            SettingRow("竖屏遮罩", "盖住 16:9 视频上方和下方") {
                Switch(state.portraitEnabled, actions::setPortraitEnabled)
            }
            val positions = listOf(Prefs.POS_CENTER, Prefs.POS_TOP, Prefs.POS_STATUS)
            val selected = if (state.pos < 0f) 2 else if (state.pos < 0.4f) 1 else 0
            SettingRow("视频位置")
            Segmented(listOf("居中", "靠上", "状态栏下"), selected,
                { actions.setPosition(positions[it]) })
        } else {
            val selected = if (abs(state.ratio - Prefs.RATIO_4_3) < 0.001f) 1 else 0
            SettingRow("视频比例")
            Segmented(listOf("16:9", "4:3"), selected,
                { actions.setRatio(if (it == 1) Prefs.RATIO_4_3 else Prefs.DEFAULT_RATIO) })
        }
        SettingRow("遮盖强度", "横屏、竖屏共用")
        Segmented(listOf("标准", "加强"), if (state.strong) 1 else 0,
            { actions.setStrong(it == 1) }, Modifier.padding(bottom = 10.dp))
    }
}

@Composable
private fun Scope(state: HomeState, actions: HomeActions) {
    Group("什么时候显示") {
        SettingRow("生效范围")
        Segmented(listOf("白名单", "全局"), if (state.whitelist) 0 else 1,
            { actions.setWhitelist(it == 0) })
        if (state.whitelist) {
            val side = if (state.editPortrait) "竖屏" else "横屏"
            SettingRow("${side}白名单", onClick = actions::pickApps) {
                Text(
                    if (state.appCount == 0) "未选择应用 ›" else "已选 ${state.appCount} 个 ›",
                    color = if (state.appCount == 0) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val method = when (state.playLevel) {
                3 -> "Shizuku"
                2 -> "媒体会话"
                else -> "系统音频"
            }
            SettingRow("显示时机",
                if (state.playOnly) "识别方式：$method。无声视频识别不到" else null)
            Segmented(listOf("始终显示", "仅播放时"), if (state.playOnly) 1 else 0,
                { actions.setPlayOnly(it == 1) }, Modifier.padding(bottom = 10.dp))
        } else {
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun UpdateGroup(state: HomeState, actions: HomeActions) {
    Group("软件更新") {
        val busy = state.updateState == Updater.State.CHECKING ||
            state.updateState == Updater.State.DOWNLOADING
        SettingRow("版本状态", enabled = !busy, onClick = actions::update) {
            Text("${state.updateText} ›", fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Segmented(listOf("自动更新", "手动"), if (state.autoUpdate) 0 else 1,
            { actions.setAutoUpdate(it == 0) }, Modifier.padding(bottom = 10.dp))
    }
}

@Composable
private fun MasterButton(on: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp).height(58.dp),
        shape = RoundedCornerShape(18.dp),
        colors = if (on) ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface)
        else ButtonDefaults.buttonColors(),
        border = if (on) BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface) else null,
    ) {
        Text(if (on) "关闭留白" else "开启留白", fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
