package com.mediaaioffline.app

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import java.io.File

/** Download tracking for model files. A model is ready only after DownloadManager reports success
 * and the expected file is present with a plausible size. */
object ModelDownloads {
    const val WHISPER = "ggml-medium.bin"
    private const val HF = "https://huggingface.co"
    private const val WHISPER_REVISION = "0b364b566045a405be7225ee1e415a073e04da77"
    private const val NLLB_REVISION = "6498c389ba9584d776016e5322b6193eedcb300d"
    private const val PREFS = "model_downloads"
    private const val KEY_PREFIX = "download_"
    val nllbFiles = listOf(
        "config.json", "generation_config.json", "pytorch_model.bin",
        "sentencepiece.bpe.model", "special_tokens_map.json", "tokenizer.json", "tokenizer_config.json"
    )

    data class DownloadState(val name: String, val status: Int, val downloaded: Long, val total: Long, val reason: Int) {
        val percent: Int get() = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
        val label: String get() = when (status) {
            DownloadManager.STATUS_PENDING -> "Đang chờ"
            DownloadManager.STATUS_RUNNING -> "Đang tải"
            DownloadManager.STATUS_PAUSED -> "Tạm dừng"
            DownloadManager.STATUS_SUCCESSFUL -> "Đã tải xong"
            DownloadManager.STATUS_FAILED -> "Lỗi tải ($reason)"
            else -> "Chưa tải"
        }
    }

    fun dir(c: Context) = File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "models").apply { mkdirs() }
    fun file(c: Context, name: String) = File(dir(c), name)
    private fun manager(c: Context) = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun key(name: String) = KEY_PREFIX + name

    private fun enqueue(c: Context, name: String, url: String): Long {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Media AI Offline • $name")
            .setDescription("Đang tải model. Có thể tiếp tục ở nền.")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(c, Environment.DIRECTORY_DOWNLOADS, "models/$name")
        val id = manager(c).enqueue(request)
        prefs(c).edit().putLong(key(name), id).apply()
        return id
    }

    fun whisper(c: Context): Long = enqueue(c, WHISPER, "$HF/ggerganov/whisper.cpp/resolve/$WHISPER_REVISION/ggml-medium.bin")
    fun nllb(c: Context): List<Long> = nllbFiles.map { name ->
        enqueue(c, name, "$HF/facebook/nllb-200-distilled-1.3B/resolve/$NLLB_REVISION/$name")
    }

    fun states(c: Context, names: List<String>): List<DownloadState> = names.map { name ->
        val id = prefs(c).getLong(key(name), -1L)
        if (id < 0L) return@map DownloadState(name, 0, file(c, name).length(), 0, 0)
        var state = DownloadState(name, 0, file(c, name).length(), 0, 0)
        var cursor: Cursor? = null
        try {
            cursor = manager(c).query(DownloadManager.Query().setFilterById(id))
            if (cursor != null && cursor.moveToFirst()) {
                val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                state = DownloadState(name, status, downloaded, total, reason)
            }
        } catch (_: Exception) {
            // A missing DownloadManager record is not treated as a completed model.
        } finally { cursor?.close() }
        state
    }

    fun retryFailed(c: Context) {
        val names = listOf(WHISPER) + nllbFiles
        states(c, names).filter { it.status == DownloadManager.STATUS_FAILED }.forEach { old ->
            val id = prefs(c).getLong(key(old.name), -1L)
            if (id >= 0) manager(c).remove(id)
            file(c, old.name).delete()
            if (old.name == WHISPER) whisper(c)
            else enqueue(c, old.name, "$HF/facebook/nllb-200-distilled-1.3B/resolve/$NLLB_REVISION/${old.name}")
        }
    }

    fun deleteModels(c: Context) {
        val names = listOf(WHISPER) + nllbFiles
        names.forEach { name ->
            val id = prefs(c).getLong(key(name), -1L)
            if (id >= 0L) manager(c).remove(id)
            file(c, name).delete()
        }
        prefs(c).edit().clear().apply()
    }

    fun isWhisperReady(c: Context): Boolean {
        val state = states(c, listOf(WHISPER)).first()
        return state.status == DownloadManager.STATUS_SUCCESSFUL && file(c, WHISPER).length() > 1_000_000_000L
    }

    fun isNllbReady(c: Context): Boolean {
        val stateByName = states(c, nllbFiles).associateBy { it.name }
        val weights = file(c, "pytorch_model.bin")
        return nllbFiles.all { name ->
            val state = stateByName[name]
            state?.status == DownloadManager.STATUS_SUCCESSFUL && file(c, name).length() > 0L
        } && weights.length() == 5_482_882_236L
    }

    fun summary(c: Context): String {
        val all = states(c, listOf(WHISPER) + nllbFiles)
        return all.joinToString("\n") { s ->
            val size = if (s.total > 0) "${format(s.downloaded)} / ${format(s.total)}" else format(s.downloaded)
            "${s.name}: ${s.label} • ${s.percent}% • $size"
        } + "\n\nWhisper: ${if (isWhisperReady(c)) "đã kiểm tra sơ bộ" else "chưa sẵn sàng"}" +
            "\nNLLB: ${if (isNllbReady(c)) "đã kiểm tra sơ bộ" else "chưa đủ/không hợp lệ"}"
    }

    private fun format(bytes: Long): String = if (bytes <= 0L) "0 MB" else "%.1f MB".format(bytes / 1_048_576.0)
}
