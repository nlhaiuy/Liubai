package com.liubai.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liubai.app.HomeState
import com.liubai.app.Updater

/** 不常改的设置。 */
@Composable
fun SettingsScreen(state: HomeState, actions: HomeActions) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().padding(horizontal = 24.dp)
    ) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(actions::closeSettings, Modifier.offset(x = (-12).dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回",
                    tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("设置", fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val choice = Modifier.width(168.dp)
            Line("生效范围") {
                Segmented(listOf("白名单", "全局"), if (state.whitelist) 0 else 1,
                    { actions.setWhitelist(it == 0) }, choice)
            }
            Divider()
            if (state.whitelist) {
                Line("显示时机") {
                    Segmented(listOf("始终", "播放时"), if (state.playOnly) 1 else 0,
                        { actions.setPlayOnly(it == 1) }, choice)
                }
                Divider()
            }
            Line("遮盖强度") {
                Segmented(listOf("标准", "加强"), if (state.strong) 1 else 0,
                    { actions.setStrong(it == 1) }, choice)
            }
            Divider()
            Line("自动更新") {
                Switch(state.autoUpdate, actions::setAutoUpdate)
            }
            Divider()
            val busy = state.updateState == Updater.State.CHECKING ||
                state.updateState == Updater.State.DOWNLOADING
            Line("版本", if (busy) null else actions::update) { Value(state.updateText) }
            if (state.permissions.isNotEmpty()) {
                Text("待开启的权限", Modifier.padding(top = 24.dp, bottom = 4.dp), fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                state.permissions.forEachIndexed { index, item ->
                    if (index > 0) Divider()
                    val optional = if (item.permission.required) "" else "（可选）"
                    Line(item.title + optional, { actions.grant(item.permission) }) {
                        Value(item.action)
                    }
                }
            }
        }
    }
}
