package com.fm.engine

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.fm.shared.IShell
import rikka.shizuku.Shizuku

/** Shizuku bridge: a tiny shell service (uid shell) that can read Android/data. */
object Sh {
    @Volatile var svc: IShell? = null
    var tick by mutableIntStateOf(0)

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName?, b: IBinder?) { svc = IShell.Stub.asInterface(b); tick++ }
        override fun onServiceDisconnected(n: ComponentName?) { svc = null; tick++ }
    }
    fun available() = try { Shizuku.pingBinder() } catch (e: Throwable) { false }
    fun granted() = try { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED } catch (e: Throwable) { false }
    fun request() { try { Shizuku.requestPermission(1) } catch (_: Throwable) {} }
    fun bind(ctx: Context) {
        if (svc != null || !available() || !granted()) return
        val a = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, "com.fm.shared.ShellService"))
            .processNameSuffix("sh").version(1).daemon(false)
        try { Shizuku.bindUserService(a, conn) } catch (_: Throwable) {}
    }
    private var asked = false
    /** Request permission once per session (shows Shizuku dialog), otherwise bind the service. */
    fun connect(ctx: Context) {
        if (!available()) return
        if (!granted()) { if (!asked) { asked = true; request() } } else bind(ctx)
    }
    fun ready() = svc != null
    fun exec(c: String): String = try { svc?.exec(c) ?: "" } catch (e: Throwable) { "" }
    fun q(p: String) = "'" + p.replace("'", "'\\''") + "'"

    fun list(p: String): List<FItem> =
        exec("cd ${q(p)} && stat -c '%F|%s|%Y|%n' .[!.]* * 2>/dev/null").lines().mapNotNull {
            val a = it.split("|", limit = 4)
            if (a.size < 4) null else {
                val d = a[0] == "directory"
                FItem("$p/${a[3]}", a[3], d, if (d) 0 else a[1].toLongOrNull() ?: 0, (a[2].toLongOrNull() ?: 0) * 1000)
            }
        }
}
