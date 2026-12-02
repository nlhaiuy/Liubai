package com.liubai.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liubai.app.HintKind
import com.liubai.app.R

/** 二级菜单的状态。 */
data class SettingsState(
    val strong: Boolean,
    val playOnly: Boolean,
    val whitelist: Boolean,
    val detector: String,
    val autoUpdate: Boolean,
    val updateText: String,
    val updateKind: HintKind,
    val updateBusy: Boolean,
)

interface SettingsActions {
    fun back()
    fun setStrong(strong: Boolean)
    fun setPlayOnly(playOnly: Boolean)
    fun setAutoUpdate(auto: Boolean)
    fun update()
}

/** 左上角的圆形返回按钮。 */
@Composable
fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).tap(scale = 0.9f, onClick = onClick)
            .softShadow(3.dp, 20.dp)
            .background(Palette.CARD, CircleShape)
            .semantics { contentDescription = "返回" },
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_back), null, Modifier.size(24.dp))
    }
}

/** 二级菜单：遮盖强度、显示时机、软件更新。 */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    Column(Modifier.fillMaxSize().background(Palette.BG).safeDrawingPadding()) {
        Row(Modifier.padding(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BackButton(actions::back)
            Txt("更多设置", 28f, Palette.TITLE, Modifier.padding(start = 12.dp), bold = true,
                spacing = 0.04f)
        }
        Column(Modifier.verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 24.dp)) {
            CardBox(Modifier.fillMaxWidth(), 24.dp) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Section(top = 16.dp) {
                        Txt("遮盖强度", 14f, Palette.INK, bold = true)
                        Spacer(Modifier.height(14.dp))
                        Segmented(listOf("标准", "加强"), if (state.strong) 1 else 0,
                            { actions.setStrong(it == 1) })
                    }
                    Hairline()
                    Section {
                        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Txt("显示时机", 14f, Palette.INK, Modifier.weight(1f), bold = true)
                            if (state.playOnly && state.whitelist) {
                                Txt(state.detector, 13f, Palette.PRI)   // 当前的识别方式
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Segmented(listOf("仅播放时", "始终显示"), if (state.playOnly) 0 else 1,
                            { actions.setPlayOnly(it == 0) },
                            Modifier.alpha(if (state.whitelist) 1f else 0.4f))
                        if (!state.whitelist) {
                            Txt("仅在“白名单”模式下生效", 12f, Palette.DIM,
                                Modifier.padding(top = 6.dp))
                        }
                    }
                    Hairline()
                    Section {
                        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Txt("软件更新", 14f, Palette.INK, Modifier.weight(1f), bold = true)
                            Txt(state.updateText, 13f, when (state.updateKind) {
                                HintKind.THEME -> Palette.PRI
                                HintKind.ALERT -> Palette.ALERT
                                HintKind.NORMAL -> Palette.DIM
                            }, Modifier.tap(enabled = !state.updateBusy, scale = 0.94f,
                                onClick = actions::update)
                                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp))
                        }
                        Segmented(listOf("自动更新", "手动"), if (state.autoUpdate) 0 else 1,
                            { actions.setAutoUpdate(it == 0) })
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(top: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = top, bottom = 12.dp)) { content() }
}
