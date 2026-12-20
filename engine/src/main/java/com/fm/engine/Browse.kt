package com.fm.engine

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.File

sealed interface Dlg {
    data class Rename(val f: FItem) : Dlg
    object NewDir : Dlg
    data class Delete(val paths: List<String>) : Dlg
    object Zip : Dlg
    data class Unzip(val f: FItem) : Dlg
}

@Composable
fun Thumb(f: FItem) {
    val c = if (f.isDir) null else catOf(f.name)
    if (c == Cat.IMAGE) {
        AsyncImage(ImageRequest.Builder(LocalContext.current).data(File(f.path)).size(128).build(), null,
            Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
    } else {
        val tint = if (f.isDir) Color(0xFFE0A050) else c!!.color
        val icon = if (f.isDir) Icons.Rounded.Folder else when (c) {
            Cat.VIDEO -> Icons.Rounded.Movie; Cat.AUDIO -> Icons.Rounded.MusicNote; Cat.DOC -> Icons.Rounded.Description
            Cat.ARCHIVE -> Icons.Rounded.FolderZip; else -> Icons.Rounded.InsertDriveFile
        }
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(.16f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
    }
}

@Composable
fun TextDialog(title: String, init: String, ok: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(init) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, singleLine = true) },
        confirmButton = { TextButton({ if (t.isNotBlank()) onOk(t.trim()) }) { Text(ok) } },
        dismissButton = { TextButton(onDismiss) { Text("Huỷ") } })
}

@Composable
fun FolderPicker(start: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var p by remember { mutableStateOf(start) }
    val subs = remember(p) { File(p).listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Chọn thư mục") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ File(p).parent?.let { if (it.length >= Fs.root.path.length) p = it } }) { Icon(Icons.Rounded.ArrowUpward, null) }
                    Text(p.removePrefix(Fs.root.path).ifEmpty { "/" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(subs, key = { it.path }) { d -> ListItem({ Text(d.name) }, Modifier.clickable { p = d.path }, leadingContent = { Icon(Icons.Rounded.Folder, null, tint = Color(0xFFE0A050)) }) }
                }
            }
        },
        confirmButton = { TextButton({ onPick(p) }) { Text("Chọn thư mục này") } },
        dismissButton = { TextButton(onDismiss) { Text("Huỷ") } })
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowseScreen(s: Screen, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dirPath = (s as? Screen.Dir)?.path
    var items by remember(s) { mutableStateOf<List<FItem>?>(null) }
    var failed by remember(s) { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf(setOf<String>()) }
    var sort by remember { mutableIntStateOf(0) }
    var hidden by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf<String?>(null) }
    val meas = remember(s, tick) { mutableStateMapOf<String, Meas>() }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var prog by remember { mutableFloatStateOf(-1f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var menu by remember { mutableStateOf(false) }
    val shizTick = Sh.tick

    LaunchedEffect(s, tick, shizTick) {
        val r = withContext(Dispatchers.IO) { when (s) { is Screen.Dir -> Fs.list(s.path); is Screen.Filter -> Fs.byCat(s.cat); else -> emptyList() } }
        failed = r == null; items = r ?: emptyList(); sel = emptySet()
    }
    LaunchedEffect(items) {
        val l = items ?: return@LaunchedEffect
        if (s !is Screen.Dir) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            l.filter { !it.isDir }.forEach { meas[it.path] = Meas(it.size, -1) }
            for (d in l.filter { it.isDir && (hidden || !it.name.startsWith(".")) }) { meas[d.path] = Fs.measure(d.path) }
        }
    }
    val shown = remember(items, sort, hidden, query, meas.size) {
        val qq = query
        val base = items.orEmpty().filter { hidden || !it.name.startsWith(".") }.filter { qq == null || it.name.contains(qq, true) }
        if (s is Screen.Dir) {
            val c: Comparator<FItem> = when (sort) { 1 -> compareByDescending { meas[it.path]?.size ?: it.size }; 2 -> compareByDescending { it.mod }; else -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name } }
            base.sortedWith(compareByDescending<FItem> { it.isDir }.then(c))
        } else base.sortedByDescending { it.mod }
    }
    val selItems = shown.filter { it.path in sel }
    val title = when (s) { is Screen.Filter -> s.title; is Screen.Dir -> if (s.path == Fs.root.path) "Bộ nhớ trong" else File(s.path).name; else -> "" }

    fun run(label: String, block: suspend (setP: (Float) -> Unit) -> String?) {
        job = scope.launch {
            busy = label; prog = -1f
            try {
                val msg = withContext(Dispatchers.IO) { block { prog = it } }
                if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            } catch (e: CancellationException) { Toast.makeText(ctx, "Đã huỷ", Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { Toast.makeText(ctx, "Lỗi: ${e.message}", Toast.LENGTH_LONG).show() }
            finally { busy = null; tick++ }
        }
    }

    fun open(f: FItem) {
        if (f.isDir) { nav.push(Screen.Dir(f.path)); return }
        if (Fs.isShell(f.path)) {
            run("Đang mở…") { val c = Fs.stage(ctx, f.path); withContext(Dispatchers.Main) { Fs.openExternal(ctx, c.path) }; null }; return
        }
        when (catOf(f.name)) {
            Cat.IMAGE -> { val l = shown.filter { !it.isDir && catOf(it.name) == Cat.IMAGE }.map { it.path }; nav.push(Screen.Images(l, l.indexOf(f.path).coerceAtLeast(0))) }
            Cat.VIDEO, Cat.AUDIO -> nav.push(Screen.Video(f.path))
            else -> if (f.name.endsWith(".zip", true)) dlg = Dlg.Unzip(f) else Fs.openExternal(ctx, f.path)
        }
    }

    fun share(paths: List<String>) {
        val uris = ArrayList(paths.filter { File(it).isFile }.map { Fs.uri(ctx, it) })
        if (uris.isEmpty()) return
        val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size == 1) i.putExtra(Intent.EXTRA_STREAM, uris[0]) else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        ctx.startActivity(Intent.createChooser(i, null))
    }

    fun doZip(name: String, outDir: File) {
        val paths = selItems.map { it.path }
        run("Đang nén…") { p ->
            val j = currentCoroutineContext().job
            val files = paths.map { Fs.stage(ctx, it) }
            val total = files.sumOf { Fs.sizeOf(it) }.coerceAtLeast(1)
            val out = Fs.unique(outDir, name.removeSuffix(".zip") + ".zip")
            try { Fs.zip(files, out, { p(it.toFloat() / total) }, { j.ensureActive() }) } catch (e: Throwable) { out.delete(); throw e }
            File(ctx.cacheDir, "stage").deleteRecursively()
            "Đã tạo ${out.name} (${fmtSize(out.length())})"
        }
    }

    BackHandler(sel.isNotEmpty()) { sel = emptySet() }
    BackHandler(query != null) { query = null }

    Scaffold(
        topBar = {
            if (sel.isNotEmpty()) TopAppBar(
                navigationIcon = { IconButton({ sel = emptySet() }) { Icon(Icons.Rounded.Close, null) } },
                title = { Text("${sel.size} đã chọn") },
                actions = {
                    IconButton({ sel = shown.map { it.path }.toSet() }) { Icon(Icons.Rounded.SelectAll, null) }
                    IconButton({ share(sel.toList()) }) { Icon(Icons.Rounded.Share, null) }
                    IconButton({ Clip.items = sel.toList(); Clip.move = false; sel = emptySet() }) { Icon(Icons.Rounded.ContentCopy, null) }
                    IconButton({ Clip.items = sel.toList(); Clip.move = true; sel = emptySet() }) { Icon(Icons.Rounded.ContentCut, null) }
                    IconButton({ dlg = Dlg.Zip }) { Icon(Icons.Rounded.FolderZip, null) }
                    IconButton({ dlg = Dlg.Delete(sel.toList()) }) { Icon(Icons.Rounded.Delete, null) }
                    if (sel.size == 1) IconButton({ dlg = Dlg.Rename(selItems.first()) }) { Icon(Icons.Rounded.Edit, null) }
                })
            else TopAppBar(
                navigationIcon = { IconButton({ nav.pop() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } },
                title = {
                    val q = query
                    if (q != null) TextField(q, { query = it }, singleLine = true, placeholder = { Text("Tìm…") },
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
                    else Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                actions = {
                    IconButton({ query = if (query == null) "" else null }) { Icon(Icons.Rounded.Search, null) }
                    IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
                    DropdownMenu(menu, { menu = false }) {
                        listOf("Sắp xếp: Tên", "Sắp xếp: Dung lượng", "Sắp xếp: Ngày").forEachIndexed { i, t -> DropdownMenuItem({ Text(t) }, { sort = i; menu = false }, trailingIcon = { if (sort == i) Icon(Icons.Rounded.Check, null) }) }
                        DropdownMenuItem({ Text(if (hidden) "Ẩn tệp ẩn" else "Hiện tệp ẩn") }, { hidden = !hidden; menu = false })
                        if (dirPath != null) {
                            DropdownMenuItem({ Text("Thư mục mới") }, { menu = false; dlg = Dlg.NewDir })
                        }
                    }
                })
        },
        bottomBar = {
            if (Clip.items.isNotEmpty() && dirPath != null) BottomAppBar {
                Text("${Clip.items.size} mục · ${if (Clip.move) "Di chuyển" else "Sao chép"}", Modifier.padding(start = 16.dp))
                Spacer(Modifier.weight(1f))
                TextButton({ Clip.items = emptyList() }) { Text("Huỷ") }
                Button({
                    val list = Clip.items; val mv = Clip.move
                    run("Đang dán…") { p -> val j = currentCoroutineContext().job; list.forEachIndexed { i, src -> j.ensureActive(); Fs.copy(src, dirPath, mv); p((i + 1f) / list.size) }; null }
                    if (mv) Clip.items = emptyList()
                }, Modifier.padding(horizontal = 12.dp)) { Text("Dán") }
            }
        },
        floatingActionButton = { if (dirPath != null && sel.isEmpty() && !failed) FloatingActionButton({ dlg = Dlg.NewDir }) { Icon(Icons.Rounded.CreateNewFolder, null) } }
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (dirPath != null) {
                val rel = dirPath.removePrefix(Fs.root.path).split('/').filter { it.isNotEmpty() }
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { AssistChip({ nav.stack.add(Screen.Dir(Fs.root.path)) }, { Text("Bộ nhớ") }) }
                    items(rel.size) { i -> AssistChip({ nav.push(Screen.Dir(Fs.root.path + "/" + rel.take(i + 1).joinToString("/"))) }, { Text(rel[i]) }) }
                }
            }
            when {
                items == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                failed -> Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text(if (dirPath != null && Fs.isShell(dirPath)) "Cần Shizuku để xem Android/data" else "Không đọc được thư mục", style = MaterialTheme.typography.titleMedium)
                    if (dirPath != null && Fs.isShell(dirPath)) {
                        Text("Mở Shizuku, khởi động dịch vụ, rồi bấm biểu tượng khiên ở màn hình chính để cấp quyền.", Modifier.padding(top = 8.dp))
                        Button({ if (Sh.available() && !Sh.granted()) Sh.request() else Sh.bind(ctx) }, Modifier.padding(top = 12.dp)) { Text("Kết nối Shizuku") }
                    }
                }
                shown.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Trống") }
                else -> {
                    val maxS = (meas.values.maxOfOrNull { it.size } ?: 1L).coerceAtLeast(1)
                    val disk = remember { Vol("", Fs.root.path).total() }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it.path }) { f ->
                            val checked = f.path in sel
                            ListItem(
                                modifier = Modifier.combinedClickable(
                                    onClick = { if (sel.isNotEmpty()) sel = if (checked) sel - f.path else sel + f.path else open(f) },
                                    onLongClick = { sel = sel + f.path }),
                                colors = ListItemDefaults.colors(containerColor = if (checked) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                                leadingContent = { Thumb(f) },
                                headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Column {
                                        val m = meas[f.path]
                                        Text(
                                            if (f.isDir) (m?.let { (if (it.count >= 0) "${it.count} mục · " else "") + fmtSize(it.size) } ?: "Đang tính…")
                                            else fmtSize(f.size) + " · " + fmtDate(f.mod),
                                            style = MaterialTheme.typography.bodySmall)
                                        if (m != null && s is Screen.Dir) LinearProgressIndicator(progress = { m.size.toFloat() / maxS }, Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)))
                                    }
                                },
                                trailingContent = {
                                    if (sel.isNotEmpty()) Checkbox(checked, null)
                                    else meas[f.path]?.let { Text(String.format("%.2f%%", it.size * 100.0 / disk), style = MaterialTheme.typography.labelMedium) }
                                })
                        }
                    }
                }
            }
        }
    }

    // ---- dialogs ----
    when (val d = dlg) {
        is Dlg.Rename -> TextDialog("Đổi tên", d.f.name, "Đổi", { dlg = null }) { n ->
            dlg = null; val ok = File(d.f.path).renameTo(File(File(d.f.path).parentFile, n)); if (!ok) Toast.makeText(ctx, "Không đổi tên được", Toast.LENGTH_SHORT).show(); tick++
        }
        Dlg.NewDir -> TextDialog("Thư mục mới", "", "Tạo", { dlg = null }) { n -> dlg = null; File(dirPath!!, n).mkdirs(); tick++ }
        is Dlg.Delete -> AlertDialog(onDismissRequest = { dlg = null }, title = { Text("Xoá ${d.paths.size} mục?") }, text = { Text("Không thể hoàn tác.") },
            confirmButton = { TextButton({ dlg = null; run("Đang xoá…") { p -> d.paths.forEachIndexed { i, x -> Fs.delete(x); p((i + 1f) / d.paths.size) }; null } }) { Text("Xoá") } },
            dismissButton = { TextButton({ dlg = null }) { Text("Huỷ") } })
        Dlg.Zip -> {
            var name by remember { mutableStateOf(if (selItems.size == 1) selItems[0].name.substringBeforeLast('.') else "Archive") }
            var mode by remember { mutableIntStateOf(0) }
            var pick by remember { mutableStateOf<String?>(null) }
            var picking by remember { mutableStateOf(false) }
            AlertDialog(onDismissRequest = { dlg = null }, title = { Text("Nén thành ZIP") },
                text = {
                    Column {
                        OutlinedTextField(name, { name = it }, label = { Text("Tên file") }, singleLine = true)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = 0 }) { RadioButton(mode == 0, { mode = 0 }); Text("Xuất tại thư mục hiện tại") }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { mode = 1; picking = true }) { RadioButton(mode == 1, { mode = 1; picking = true }); Text(if (pick != null) "→ ${pick!!.removePrefix(Fs.root.path)}" else "Xuất ra thư mục khác…") }
                    }
                },
                confirmButton = { TextButton({
                    val out = if (mode == 0) File(dirPath ?: File(selItems.first().path).parent!!) else File(pick!!)
                    dlg = null; doZip(name, out)
                }, enabled = mode == 0 || pick != null) { Text("Nén") } },
                dismissButton = { TextButton({ dlg = null }) { Text("Huỷ") } })
            if (picking) FolderPicker(dirPath ?: Fs.root.path, { picking = false; if (pick == null) mode = 0 }) { pick = it; picking = false }
        }
        is Dlg.Unzip -> AlertDialog(onDismissRequest = { dlg = null }, title = { Text(d.f.name) }, text = { Text("Giải nén vào thư mục cùng tên?") },
            confirmButton = { TextButton({
                dlg = null
                run("Đang giải nén…") { p -> val j = currentCoroutineContext().job; val z = File(d.f.path)
                    val dest = Fs.unique(z.parentFile!!, z.nameWithoutExtension); Fs.unzip(z, dest, p) { j.ensureActive() }; "Đã giải nén → ${dest.name}" }
            }) { Text("Giải nén") } },
            dismissButton = { TextButton({ dlg = null; Fs.openExternal(ctx, d.f.path) }) { Text("Mở bằng app khác") } })
        null -> {}
    }
    busy?.let {
        AlertDialog(onDismissRequest = {}, title = { Text(it) },
            text = { if (prog < 0) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator(progress = { prog }, Modifier.fillMaxWidth()) },
            confirmButton = { TextButton({ job?.cancel() }) { Text("Huỷ") } })
    }
}
