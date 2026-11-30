package com.liubai.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 分段选择器。 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    thumb: Color = MaterialTheme.colorScheme.onSurface,
    thumbText: Color = MaterialTheme.colorScheme.surface,
    idleText: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp)
            .clip(RoundedCornerShape(14.dp)).background(track).padding(4.dp)
    ) {
        val cell = maxWidth / options.size
        val x by animateDpAsState(cell * selected, label = "segment")
        Box(
            Modifier.offset(x = x).width(cell).fillMaxHeight()
                .clip(RoundedCornerShape(11.dp)).background(thumb)
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { index, label ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp))
                        .selectable(index == selected, role = Role.Tab) {
                            if (index != selected) onSelect(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (index == selected) thumbText else idleText,
                        fontSize = 14.sp,
                        fontWeight = if (index == selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 一组设置：小标题 + 白色卡片。 */
@Composable
fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            Modifier.padding(start = 6.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            content = content,
        )
    }
}

/** 一行设置：左边标题和说明，右边控件或文字链接。 */
@Composable
fun SettingRow(
    title: String,
    note: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val click = if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier
    Row(
        Modifier.fillMaxWidth().then(click).alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface)
            if (note != null) {
                Text(note, fontSize = 12.sp, lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

/** 步进按钮：点一下动一格，按住由慢到快连续调。 */
@Composable
fun StepButton(label: String, description: String, onStep: () -> Unit) {
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Stage.chip)
            .semantics {
                contentDescription = description
                onClick { step(); true }
            }
            .pointerInput(Unit) {
                coroutineScope {
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        step()
                        val repeating = launch {
                            delay(380)
                            var n = 0
                            while (true) {
                                step()
                                n++
                                delay(repeatDelay(n))
                            }
                        }
                        waitForUpOrCancellation()
                        repeating.cancel()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Stage.text, fontSize = 22.sp, textAlign = TextAlign.Center)
    }
}

fun repeatDelay(n: Int): Long = if (n < 6) 130L else if (n < 16) 75L else 40L
