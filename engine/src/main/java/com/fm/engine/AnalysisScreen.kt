package com.fm.engine

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.File

@Composable
private fun Section(title: String, value: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(10.dp))
                Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp)); content()
        }
    }
}

@Composable
private fun Line(left: String, sub: String?, right: String, onClick: (() -> Unit)? = null, trail: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable { onClick() } else it }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(left, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(right, color = MaterialTheme.colorScheme.primary)
        trail?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(nav: Nav) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val vols = remember { Fs.volumes(ctx) }
    var vol by remember { mutableStateOf(vols.first()) }
    var rep by remember { mutableStateOf<Report?>(null) }
    var scanned by remember { mutableLongStateOf(0) }
    var apps by remember { mutableStateOf<List<AppUse>?>(null) }
    var appsDenied by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<FItem?>(null) }
    var allLarge by remember { mutableStateOf(false) }

    LaunchedEffect(vol, tick) {
        rep = null
        rep = analyze(vol) { scanned = it }
        val a = withContext(Dispatchers.IO) { loadApps(ctx) }
        apps = a ?: emptyList(); appsDenied = a == null
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Phân tích bộ nhớ") }, navigationIcon = { IconButton({ nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } })
    }) { pad ->
        Column(Modifier.padding(pad)) {
            if (vols.size > 1) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vols.forEach { v -> FilterChip(vol == v, { vol = v }, { Text(v.name) }) }
            }
            val r = rep
            if (r == null) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text("Đã quét $scanned tệp…")
            } else LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Section(vol.name, fmtSize(r.free) + " trống") {
                        val used = r.total - r.free
                        Text("${(used * 100 / r.total.coerceAtLeast(1))}%", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
                        LinearProgressIndicator(progress = { used.toFloat() / r.total.coerceAtLeast(1) }, Modifier.fillMaxWidth().height(8.dp).clip(CircleShape))
                        Spacer(Modifier.height(8.dp))
                        Cat.values().toList().chunked(2).forEach { row ->
                            Row { row.forEach { c -> Row(Modifier.weight(1f).padding(end = 8.dp)) { Text(c.label, Modifier.weight(1f)); Text(fmtSize(r.cats[c] ?: 0), color = c.color) } } }
                        }
                    }
                }
                item {
                    val a = apps
                    Section("Ứng dụng", fmtSize(a?.sumOf { it.size } ?: 0)) {
                        if (appsDenied) { Text("Cần quyền Truy cập dữ liệu sử dụng để thống kê app."); TextButton({ ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Cấp quyền") } }
                        else a?.take(5)?.forEach { Line(it.name, null, fmtSize(it.size)) }
                    }
                }
                item {
                    val shown = if (allLarge) r.large else r.large.take(5)
                    Section("Tệp lớn", fmtSize(r.large.sumOf { it.size })) {
                        Text("Tệp > 10 MB", style = MaterialTheme.typography.bodySmall)
                        shown.forEach { f -> Line(f.name, f.path.removePrefix(vol.path).substringBeforeLast('/'), fmtSize(f.size), { Fs.openExternal(ctx, f.path) }) { IconButton({ confirm = f }) { Icon(Icons.Rounded.Delete, null) } } }
                        TextButton({ allLarge = !allLarge }) { Text(if (allLarge) "THU GỌN" else "THÊM") }
                    }
                }
                item {
                    val cache = apps?.sumOf { it.cache } ?: 0
                    Section("Tệp cache", fmtSize(cache)) {
                        Text("Tệp tạm do ứng dụng lưu.", style = MaterialTheme.typography.bodySmall)
                        apps?.sortedByDescending { it.cache }?.take(2)?.forEach { Line(it.name, null, fmtSize(it.cache)) }
                        if (Sh.ready()) TextButton({ scope.launch(Dispatchers.IO) { Sh.exec("pm trim-caches 999999999999"); tick++ } }) { Text("XOÁ CACHE") }
                        else Text("Kết nối Shizuku để xoá cache mọi app.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                item {
                    val wasted = r.dups.sumOf { it[0].size * (it.size - 1) }
                    Section("Tệp trùng lặp", fmtSize(wasted)) {
                        r.dups.take(6).forEach { g -> g.forEachIndexed { i, f -> Line(f.name, f.path.removePrefix(vol.path).substringBeforeLast('/'), fmtSize(f.size), null) { if (i > 0) IconButton({ confirm = f }) { Icon(Icons.Rounded.Delete, null) } } } ; HorizontalDivider() }
                        if (r.dups.isEmpty()) Text("Không có tệp trùng.")
                    }
                }
            }
        }
    }
    confirm?.let { f ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Xoá ${f.name}?") }, text = { Text(f.path) },
            confirmButton = { TextButton({ confirm = null; scope.launch(Dispatchers.IO) { File(f.path).delete(); tick++ } }) { Text("Xoá") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Huỷ") } })
    }
}
