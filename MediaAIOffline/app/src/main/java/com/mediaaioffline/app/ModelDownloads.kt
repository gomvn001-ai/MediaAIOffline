package com.mediaaioffline.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

object ModelDownloads {
    const val WHISPER = "ggml-medium.bin"
    private const val HF = "https://huggingface.co"
    val nllbFiles = listOf("config.json", "generation_config.json", "pytorch_model.bin", "sentencepiece.bpe.model", "special_tokens_map.json", "tokenizer.json", "tokenizer_config.json")
    fun dir(c: Context) = File(c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "models").apply { mkdirs() }
    fun file(c: Context, name: String) = File(dir(c), name)
    fun enqueue(c: Context, name: String, url: String): Long {
        val req = DownloadManager.Request(Uri.parse(url)).setTitle("Media AI Offline • $name")
            .setDescription("Đang tải model. Có thể tiếp tục ở nền.")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true).setAllowedOverRoaming(false)
            .setDestinationUri(Uri.fromFile(file(c,name)))
        return (c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
    }
    fun whisper(c: Context) = enqueue(c, WHISPER, "$HF/ggerganov/whisper.cpp/resolve/main/ggml-medium.bin")
    fun nllb(c: Context): List<Long> = nllbFiles.map { name -> enqueue(c,name,"$HF/facebook/nllb-200-distilled-1.3B/resolve/main/$name") }
    fun isWhisperReady(c: Context) = file(c,WHISPER).let { it.exists() && it.length() > 1_000_000_000L }
    fun isNllbReady(c: Context) = nllbFiles.all { file(c,it).exists() && file(c,it).length() > 0 }
}
