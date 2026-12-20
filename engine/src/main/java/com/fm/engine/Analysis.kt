package com.fm.engine

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.EnumMap
import kotlin.coroutines.coroutineContext

class Report(val total: Long, val free: Long, val cats: Map<Cat, Long>, val large: List<FItem>, val dups: List<List<FItem>>)
data class AppUse(val name: String, val pkg: String, val size: Long, val cache: Long)

suspend fun analyze(vol: Vol, onCount: (Long) -> Unit): Report = withContext(Dispatchers.IO) {
    val cats = EnumMap<Cat, Long>(Cat::class.java)
    val large = ArrayList<FItem>(); val bySize = HashMap<Long, MutableList<File>>()
    var n = 0L
    for (f in Fs.walk(File(vol.path))) {
        if (!f.isFile) continue
        if (++n % 200 == 0L) { coroutineContext.ensureActive(); onCount(n) }
        val s = f.length(); val c = catOf(f.name)
        cats[c] = (cats[c] ?: 0) + s
        if (s > 10L shl 20) large += FItem(f.path, f.name, false, s, f.lastModified())
        if (s >= 1L shl 20) bySize.getOrPut(s) { mutableListOf() } += f
    }
    val dups = bySize.values.filter { it.size > 1 }.flatMap { g ->
        coroutineContext.ensureActive()
        g.groupBy { quickHash(it) }.values.filter { it.size > 1 }
    }.map { g -> g.map { FItem(it.path, it.name, false, it.length(), it.lastModified()) } }
        .sortedByDescending { it[0].size * (it.size - 1) }.take(50)
    Report(vol.total(), vol.free(), cats, large.sortedByDescending { it.size }.take(100), dups)
}

private fun quickHash(f: File): String {
    val md = MessageDigest.getInstance("SHA-1"); val b = ByteArray(256 * 1024)
    RandomAccessFile(f, "r").use { r ->
        var n = r.read(b); if (n > 0) md.update(b, 0, n)
        if (r.length() > b.size * 2L) { r.seek(r.length() - b.size); n = r.read(b); if (n > 0) md.update(b, 0, n) }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

/** null = Usage Access permission missing */
fun loadApps(ctx: Context): List<AppUse>? = try {
    val ssm = ctx.getSystemService(StorageStatsManager::class.java); val pm = ctx.packageManager
    pm.getInstalledApplications(0).mapNotNull {
        try {
            val s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, it.packageName, android.os.Process.myUserHandle())
            AppUse(pm.getApplicationLabel(it).toString(), it.packageName, s.appBytes + s.dataBytes, s.cacheBytes)
        } catch (e: SecurityException) { throw e } catch (e: Exception) { null }
    }.sortedByDescending { it.size }
} catch (e: SecurityException) { null }
