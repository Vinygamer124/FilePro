package com.fm.engine

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File

private class Tile(val label: String, val icon: ImageVector, val color: Color, val go: Screen)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val vols = remember { Fs.volumes(ctx) }
    val sb = exitUntilCollapsedScrollBehavior()
    val root = Fs.root.path
    val tiles = listOf(
        Tile("Tải xuống", Icons.Rounded.Download, Color(0xFF4A8BEA), Screen.Dir("$root/Download")),
        Tile("Ảnh", Icons.Rounded.Image, Cat.IMAGE.color, Screen.Filter("Ảnh", Cat.IMAGE)),
        Tile("Video", Icons.Rounded.Movie, Cat.VIDEO.color, Screen.Filter("Video", Cat.VIDEO)),
        Tile("Âm thanh", Icons.Rounded.MusicNote, Cat.AUDIO.color, Screen.Filter("Âm thanh", Cat.AUDIO)),
        Tile("Tài liệu", Icons.Rounded.Description, Cat.DOC.color, Screen.Filter("Tài liệu", Cat.DOC)),
        Tile("Lưu trữ", Icons.Rounded.FolderZip, Cat.ARCHIVE.color, Screen.Filter("Lưu trữ", Cat.ARCHIVE)),
        Tile("Tệp mới", Icons.Rounded.Schedule, Color(0xFF6D9F71), Screen.Filter("Tệp mới (3 ngày)", null)),
        Tile("Android/data", Icons.Rounded.Android, Color(0xFF7CB342), Screen.Dir("$root/Android/data")),
        Tile("Phân tích", Icons.Rounded.PieChart, Color(0xFFEF6C9C), Screen.Analysis),
    )
    Scaffold(
        modifier = Modifier.nestedScroll(sb.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(title = { Text("File Pro") }, scrollBehavior = sb, actions = {
                val st = Sh.tick
                IconButton(onClick = {
                    when {
                        Sh.ready() -> Toast.makeText(ctx, "Shizuku đã kết nối", Toast.LENGTH_SHORT).show()
                        !Sh.available() -> {
                            Toast.makeText(ctx, "Hãy mở Shizuku và khởi động dịch vụ", Toast.LENGTH_LONG).show()
                            ctx.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { ctx.startActivity(it) }
                        }
                        !Sh.granted() -> Sh.request()
                        else -> Sh.bind(ctx)
                    }
                }) { Icon(Icons.Rounded.Shield, "Shizuku", tint = if (Sh.ready()) Color(0xFF4CAF50) else LocalContentColor.current) }
            })
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(vols) { v ->
                val total = v.total(); val used = total - v.free()
                ElevatedCard(Modifier.fillMaxWidth().clickable { nav.push(Screen.Dir(v.path)) }) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (v.name == "Thẻ SD") Icons.Rounded.SdCard else Icons.Rounded.Storage, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(v.name, style = MaterialTheme.typography.titleMedium)
                            Text("${fmtSize(used)} / ${fmtSize(total)}", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(progress = { used.toFloat() / total.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 8.dp).height(8.dp).clip(CircleShape))
                        }
                    }
                }
            }
            items(tiles.chunked(3)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { t ->
                        Card(Modifier.weight(1f).clickable { nav.push(t.go) }, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(t.color.copy(.18f)), contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = t.color) }
                                Spacer(Modifier.height(8.dp)); Text(t.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
