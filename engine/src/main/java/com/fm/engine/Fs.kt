package com.fm.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.io.File
import java.util.zip.*
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

data class FItem(val path: String, val name: String, val isDir: Boolean, val size: Long, val mod: Long)
data class Vol(val name: String, val path: String) {
    fun total() = StatFs(path).let { it.blockSizeLong * it.blockCountLong }
    fun free() = StatFs(path).let { it.blockSizeLong * it.availableBlocksLong }
}

data class Meas(val size: Long, val count: Int)

object Clip { var items by androidx.compose.runtime.mutableStateOf<List<String>>(emptyList()); var move = false }

object Fs {
    val root: File get() = Environment.getExternalStorageDirectory()

    fun volumes(ctx: Context): List<Vol> {
        val l = mutableListOf(Vol("Bộ nhớ trong", root.path))
        ctx.getExternalFilesDirs(null).drop(1).filterNotNull().forEach {
            val r = it.path.substringBefore("/Android"); if (File(r).exists()) l += Vol("Thẻ SD", r)
        }
        return l
    }

    fun isShell(p: String) = Regex("^/(storage/emulated/\\d+|sdcard|storage/[^/]+)/Android/(data|obb)(/.*)?$").matches(p)

    fun list(p: String): List<FItem>? {
        if (isShell(p)) return if (Sh.ready()) Sh.list(p) else null
        val fs = File(p).listFiles() ?: return null
        return fs.map { FItem(it.path, it.name, it.isDirectory, if (it.isDirectory) 0 else it.length(), it.lastModified()) }
    }

    fun walk(r: File) = r.walkTopDown().onEnter { !(it.parentFile?.name == "Android" && (it.name == "data" || it.name == "obb")) }

    fun byCat(cat: Cat?): List<FItem> {
        val since = System.currentTimeMillis() - 3L * 86400_000
        return walk(root).filter { it.isFile && (if (cat == null) it.lastModified() > since && !it.name.startsWith(".") else catOf(it.name) == cat) }
            .map { FItem(it.path, it.name, false, it.length(), it.lastModified()) }
            .sortedByDescending { it.mod }.take(3000).toList()
    }

    suspend fun measure(p: String): Meas {
        if (isShell(p)) return Meas(sizeOfPath(p), -1)
        var size = 0L; var n = 0
        for (e in walk(File(p))) {
            if (e.path == p) continue
            n++; if (e.isFile) size += e.length()
            if (n % 256 == 0) coroutineContext.ensureActive()
        }
        return Meas(size, n)
    }

    fun sizeOf(f: File): Long = if (f.isFile) f.length() else walk(f).filter { it.isFile }.sumOf { it.length() }

    fun sizeOfPath(p: String): Long =
        if (isShell(p)) Sh.exec("du -sk ${Sh.q(p)} 2>/dev/null").substringBefore('\t').trim().toLongOrNull()?.times(1024) ?: 0
        else sizeOf(File(p))

    fun unique(dir: File, name: String): File {
        var f = File(dir, name); var i = 1
        val base = name.substringBeforeLast('.', name); val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        while (f.exists()) f = File(dir, "$base ($i)$ext").also { i++ }
        return f
    }

    fun copy(src: String, dstDir: String, move: Boolean) {
        val name = File(src).name
        if (isShell(src) || isShell(dstDir)) {
            Sh.exec("cp -r ${Sh.q(src)} ${Sh.q("$dstDir/$name")}")
            if (move) Sh.exec("rm -rf ${Sh.q(src)}")
            return
        }
        val s = File(src); val d = unique(File(dstDir), name)
        if (move && s.renameTo(d)) return
        s.copyRecursively(d, false)
        if (move) s.deleteRecursively()
    }

    fun delete(p: String) { if (isShell(p)) Sh.exec("rm -rf ${Sh.q(p)}") else File(p).deleteRecursively() }

    /** Android/data files can't be read by us directly: copy to cache first. */
    fun stage(ctx: Context, p: String): File {
        if (!isShell(p)) return File(p)
        val d = File(ctx.cacheDir, "stage").also { it.mkdirs() }
        val o = File(d, File(p).name); o.deleteRecursively()
        Sh.exec("cp -r ${Sh.q(p)} ${Sh.q(o.path)} && chmod -R 777 ${Sh.q(o.path)}")
        return o
    }

    fun uri(ctx: Context, path: String): Uri =
        Uri.Builder().scheme("content").authority(ctx.packageName + ".files").path(path).build()

    fun openExternal(ctx: Context, path: String) {
        val e = path.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, path), mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, null)) } catch (_: Exception) {}
    }

    fun zip(files: List<File>, out: File, prog: (Long) -> Unit, chk: () -> Unit) {
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            var done = 0L; val buf = ByteArray(64 * 1024)
            for (f in files) {
                val base = f.parentFile ?: f
                for (e in f.walkTopDown()) {
                    if (e == out) continue
                    val rel = e.relativeTo(base).path
                    if (e.isDirectory) { z.putNextEntry(ZipEntry("$rel/")); z.closeEntry() }
                    else {
                        z.putNextEntry(ZipEntry(rel).also { it.time = e.lastModified() })
                        e.inputStream().use { i ->
                            while (true) { val n = i.read(buf); if (n < 0) break; z.write(buf, 0, n); done += n; prog(done); chk() }
                        }
                        z.closeEntry()
                    }
                }
            }
        }
    }

    fun unzip(zip: File, dest: File, prog: (Float) -> Unit, chk: () -> Unit) {
        dest.mkdirs()
        ZipFile(zip).use { zf ->
            val total = zf.entries().asSequence().sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
            var done = 0L; val canon = dest.canonicalPath + File.separator
            for (e in zf.entries()) {
                val t = File(dest, e.name)
                if (!t.canonicalPath.startsWith(canon)) continue   // zip-slip guard
                if (e.isDirectory) { t.mkdirs(); continue }
                t.parentFile?.mkdirs()
                zf.getInputStream(e).use { i -> t.outputStream().use { o ->
                    val b = ByteArray(65536)
                    while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); done += n; prog(done.toFloat() / total); chk() }
                } }
            }
        }
    }
}
