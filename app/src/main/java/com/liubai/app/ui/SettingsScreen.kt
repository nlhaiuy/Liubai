package com.liubai.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.HorizontalDivider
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

/** 二级菜单：不常改的设置。 */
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
            Text("更多设置", fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val choice = Modifier.width(168.dp)
            Card {
                SettingRow("遮盖强度") {
                    Segmented(listOf("标准", "加强"), if (state.strong) 1 else 0,
                        { actions.setStrong(it == 1) }, choice)
                }
                if (state.whitelist) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingRow("显示时机") {
                        Segmented(listOf("始终", "播放时"), if (state.playOnly) 1 else 0,
                            { actions.setPlayOnly(it == 1) }, choice)
                    }
                }
            }
            if (state.permissions.isNotEmpty()) Permissions(state.permissions, 0, actions)
            Card {
                SettingRow("自动更新") { Switch(state.autoUpdate, actions::setAutoUpdate) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val busy = state.updateState == Updater.State.CHECKING ||
                    state.updateState == Updater.State.DOWNLOADING
                SettingRow("版本", onClick = if (busy) null else actions::update) {
                    Arrow(state.updateText)
                }
            }
        }
    }
}
