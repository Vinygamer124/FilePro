package com.fm.engine

import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.*

fun fmtSize(b: Long): String {
    if (b < 1024) return "$b B"
    val u = arrayOf("kB", "MB", "GB", "TB"); var v = b / 1024.0; var i = 0
    while (v >= 1024 && i < u.size - 1) { v /= 1024; i++ }
    return String.format(Locale.getDefault(), if (v >= 100) "%.0f %s" else if (v >= 10) "%.1f %s" else "%.2f %s", v, u[i])
}
fun fmtDate(t: Long): String = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(t))

enum class Cat(val label: String, val color: Color, val exts: Set<String>) {
    IMAGE("Ảnh", Color(0xFF9C6ADE), setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "svg")),
    VIDEO("Video", Color(0xFFE0524D), setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "ts", "m4v", "wmv", "mpg", "mpeg", "hevc")),
    AUDIO("Âm thanh", Color(0xFF2BB0B5), setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr", "mka")),
    DOC("Tài liệu", Color(0xFF4A8BEA), setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "json", "csv", "html", "xml", "epub", "rtf")),
    ARCHIVE("Lưu trữ", Color(0xFFE0A050), setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk", "apks", "xapk", "mcpack", "mcaddon")),
    OTHER("Khác", Color(0xFF8A8F98), emptySet())
}
fun catOf(name: String): Cat {
    val e = name.substringAfterLast('.', "").lowercase()
    return Cat.values().firstOrNull { e in it.exts } ?: Cat.OTHER
}
