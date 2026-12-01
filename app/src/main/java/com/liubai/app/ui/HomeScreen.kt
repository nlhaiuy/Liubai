package com.liubai.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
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
import kotlin.math.abs
import kotlin.math.roundToInt

interface HomeActions {
    fun toggleMaster()
    fun selectOrientation(portrait: Boolean)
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

/** 首页只留视频比例和生效范围，其余在“更多设置”。总开关固定在底部。 */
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
                Header()
                StagePanel(state, 190, actions)
            }
            Column(Modifier.weight(0.52f).fillMaxHeight()) {
                Settings(state, nudge, actions, Modifier.weight(1f))
                MasterButton(state.master, actions::toggleMaster)
            }
        }
    } else {
        val previewHeight = (config.screenHeightDp * 0.28f).toInt().coerceIn(180, 260)
        Column(root.padding(horizontal = 20.dp)) {
            Header(Modifier.padding(top = 12.dp, bottom = 12.dp))
            StagePanel(state, previewHeight, actions)
            Settings(state, nudge, actions, Modifier.weight(1f))
            MasterButton(state.master, actions::toggleMaster)
        }
    }
}

@Composable
private fun Header(modifier: Modifier = Modifier) {
    Text("留白", modifier.fillMaxWidth(), fontSize = 28.sp, fontWeight = FontWeight.Black,
        letterSpacing = 4.sp, color = MaterialTheme.colorScheme.onBackground)
}

/** 演示台：横屏 / 竖屏切换、演示屏、微调。两种朝向高度一致。 */
@Composable
private fun StagePanel(state: HomeState, previewHeight: Int, actions: HomeActions) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Stage.back).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Segmented(
            listOf("横屏", "竖屏"), if (state.editPortrait) 1 else 0,
            { actions.selectOrientation(it == 1) }, track = Stage.track,
        )
        MaskPreview(
            PreviewSpec(
                portrait = state.editPortrait,
                ratio = state.ratio,
                offsetDp = state.offset,
                storedPos = state.pos,
                active = state.master,
                range = state.range,
            ),
            previewHeight.dp,
            actions::setOffset,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val portrait = state.editPortrait
            StepButton(if (portrait) "↓" else "−", if (portrait) "视频下移" else "减小") {
                actions.setOffset(state.offset - 1)
            }
            Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                if (portrait) {
                    OffsetLabel(state.offset) { actions.setOffset(0) }
                } else {
                    Slider(
                        value = state.offset.toFloat(),
                        onValueChange = { actions.setOffset(it.roundToInt()) },
                        valueRange = state.range.first.toFloat()..state.range.last.toFloat(),
                        modifier = Modifier.semantics { contentDescription = "宽度微调" },
                        colors = SliderDefaults.colors(inactiveTrackColor = Stage.chip),
                    )
                }
            }
            StepButton(if (portrait) "↑" else "+", if (portrait) "视频上移" else "增大") {
                actions.setOffset(state.offset + 1)
            }
            if (!portrait) OffsetLabel(state.offset) { actions.setOffset(0) }
        }
    }
}

/** 当前微调值，点一下归零。 */
@Composable
private fun OffsetLabel(offset: Int, reset: () -> Unit) {
    Box(
        Modifier.widthIn(min = 52.dp).height(44.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "归零", onClick = reset),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (offset > 0) "+$offset" else "$offset", color = Stage.text, fontSize = 15.sp,
            fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Settings(state: HomeState, nudge: Int, actions: HomeActions, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 首页只提示缺了就用不了的权限
        val required = state.permissions.filter { it.permission.required }
        if (required.isNotEmpty()) Permissions(required, nudge, actions)
        Card {
            AnimatedContent(state.editPortrait, label = "picture",
                transitionSpec = { fadeIn(tween(220, 120)) togetherWith fadeOut(tween(120)) }) {
                portrait -> Picture(portrait, state, actions)
            }
        }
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

@Composable
fun Permissions(
    items: List<PermissionItem>, nudge: Int, actions: HomeActions,
) {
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
        Card {
            items.sortedByDescending { it.permission.required }.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val optional = if (item.permission.required) "" else "（可选）"
                SettingRow(item.title + optional) {
                    Button({ actions.grant(item.permission) },
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        colors = ButtonDefaults.buttonColors(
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
private fun MasterButton(on: Boolean, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp).height(56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = if (on) ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        else ButtonDefaults.buttonColors(),
    ) {
        Text(if (on) "关闭留白" else "开启留白", fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}
