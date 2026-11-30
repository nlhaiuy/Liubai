package com.liubai.app.ui

import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

class AppEntry(
    val pkg: String,
    val label: String,
    val searchKey: String,
    val recommended: Boolean,
    val info: ResolveInfo,
)

@Composable
fun AppPickerScreen(
    title: String,
    load: () -> List<AppEntry>,
    initial: () -> Set<String>,
    save: (Set<String>) -> Unit,
    back: () -> Unit,
) {
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) { load() }
    }
    var selected by remember { mutableStateOf(initial()) }
    var query by rememberSaveable { mutableStateOf("") }
    var sortVersion by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val icons = remember { HashMap<String, ImageBitmap>() }

    // 只在搜索和批量操作时重排：单个勾选不让列表乱跳
    val shown = remember(apps, query, sortVersion) {
        val q = query.trim().lowercase(Locale.ROOT)
        val collator = Collator.getInstance(Locale.CHINA)
        apps.orEmpty().filter { q.isEmpty() || q in it.searchKey }.sortedWith(
            compareByDescending<AppEntry> { it.pkg in selected }
                .thenByDescending { it.recommended }
                .thenComparator { a, b -> collator.compare(a.label, b.label) })
    }
    val installed = apps.orEmpty().map { it.pkg }.toSet()
    val count = installed.count { it in selected }

    // 只保存已安装的应用
    fun commit(next: Set<String>) {
        selected = next
        save(next.filter { it in installed }.toSet())
    }

    fun batch(message: String, next: Set<String>) {
        val before = selected
        commit(next)
        sortVersion++
        scope.launch {
            listState.scrollToItem(0)
        }
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, "撤销", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) {
                commit(before)
                sortVersion++
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回",
                        tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 22.sp,
                    fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onBackground)
                Text("已选 $count 个", fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(),
                placeholder = { Text("搜索应用") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
            Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val recommended = apps.orEmpty().filter { it.recommended }.map { it.pkg }
                FilledTonalButton(
                    { batch("已勾选推荐的视频应用", selected + recommended) },
                    Modifier.weight(1f),
                    enabled = recommended.any { it !in selected },
                ) { Text("勾选推荐应用") }
                OutlinedButton(
                    { batch("已取消全部勾选", emptySet()) },
                    Modifier.weight(1f),
                    enabled = count > 0,
                ) { Text("取消全部勾选") }
            }
            if (apps == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    items(shown, key = { it.pkg }) { app ->
                        AppRow(app, app.pkg in selected, icons) { checked ->
                            commit(if (checked) selected + app.pkg else selected - app.pkg)
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun AppRow(
    app: AppEntry,
    checked: Boolean,
    cache: HashMap<String, ImageBitmap>,
    onChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val icon by produceState(cache[app.pkg], app.pkg) {
        val bitmap = cache[app.pkg] ?: withContext(Dispatchers.IO) {
            runCatching {
                val drawable = app.info.loadIcon(context.packageManager)
                Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also {
                    drawable.setBounds(0, 0, 120, 120)
                    drawable.draw(Canvas(it))
                }.asImageBitmap()
            }.getOrNull()
        }
        if (bitmap != null) cache[app.pkg] = bitmap
        value = bitmap
    }
    Row(
        Modifier.fillMaxWidth()
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val image = icon
        if (image != null) {
            Image(image, null, Modifier.size(42.dp))
        } else {
            Box(Modifier.size(42.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground)
            if (app.recommended) {
                Text("推荐", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
        Checkbox(checked, null)
    }
}
