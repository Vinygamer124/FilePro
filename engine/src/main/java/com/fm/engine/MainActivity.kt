package com.fm.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import rikka.shizuku.Shizuku
import java.io.File

sealed interface Screen {
    object Home : Screen
    data class Dir(val path: String) : Screen
    data class Filter(val title: String, val cat: Cat?) : Screen
    object Analysis : Screen
    data class Images(val list: List<String>, val index: Int) : Screen
    data class Video(val uri: String) : Screen
}
class Nav(val stack: SnapshotStateList<Screen>) {
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

class MainActivity : ComponentActivity() {
    private var res: Resources? = null
    override fun getResources(): Resources = res ?: super.getResources()

    // XML inflation (PlayerView layouts...) must find engine classes, not only stub classes
    override fun getClassLoader(): ClassLoader = MainActivity::class.java.classLoader!!

    // Engine resources live in the downloaded engine.apk, not in the stub APK.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        try {
            val apk = File(base.filesDir, "engine").listFiles()?.map { File(it, "engine.apk") }?.firstOrNull { it.exists() }
            if (apk != null) {
                val pm = base.packageManager
                val ai = pm.getPackageArchiveInfo(apk.path, 0)!!.applicationInfo!!
                ai.sourceDir = apk.path; ai.publicSourceDir = apk.path
                res = pm.getResourcesForApplication(ai)
            }
        } catch (_: Throwable) {}
    }

    private val binderL = Shizuku.OnBinderReceivedListener { Sh.connect(this) }
    private val permL = Shizuku.OnRequestPermissionResultListener { _, r -> if (r == PackageManager.PERMISSION_GRANTED) Sh.bind(this) }

    override fun onCreate(b: Bundle?) {
        // Framework fragments (ReportFragment) can't be restored: stub ClassLoader doesn't know engine classes
        b?.remove("android:fragments")
        super.onCreate(b)
        enableEdgeToEdge()
        try { Shizuku.addBinderReceivedListenerSticky(binderL); Shizuku.addRequestPermissionResultListener(permL) } catch (_: Throwable) {}
        val initial: Screen? = intent?.data?.let { u ->
            val t = intent.type ?: ""
            val s = if (u.scheme == "file") u.path!! else u.toString()
            when { t.startsWith("image/") && u.scheme == "file" -> Screen.Images(listOf(s), 0); t.startsWith("video/") || t.startsWith("audio/") -> Screen.Video(s); else -> null }
        }
        setContent { FmTheme { Root(initial) } }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out); out.remove("android:fragments")
    }

    override fun onDestroy() {
        try { Shizuku.removeBinderReceivedListener(binderL); Shizuku.removeRequestPermissionResultListener(permL) } catch (_: Throwable) {}
        super.onDestroy()
    }
}

private fun hasAll() = Environment.isExternalStorageManager()

@Composable
fun Root(initial: Screen?) {
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(hasAll()) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { allowed = hasAll(); Sh.connect(ctx) } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    if (!allowed) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.FolderOpen, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Cần quyền quản lý toàn bộ tệp", style = MaterialTheme.typography.titleLarge)
            Text("File Pro cần quyền này để duyệt, nén, chép và phân tích bộ nhớ.", Modifier.padding(vertical = 12.dp))
            Button(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            }) { Text("Cấp quyền") }
        }
        return
    }
    LaunchedEffect(Unit) { Sh.connect(ctx) }
    val nav = remember { Nav(mutableStateListOf<Screen>(Screen.Home).also { if (initial != null) it.add(initial) }) }
    BackHandler(nav.stack.size > 1) { nav.pop() }
    when (val s = nav.stack.last()) {
        Screen.Home -> HomeScreen(nav)
        is Screen.Dir, is Screen.Filter -> BrowseScreen(s, nav)
        Screen.Analysis -> AnalysisScreen(nav)
        is Screen.Images -> ImageScreen(s, nav)
        is Screen.Video -> PlayerScreen(s, nav)
    }
}
