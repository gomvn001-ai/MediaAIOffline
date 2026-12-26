package com.mediaaioffline.app

import android.app.Activity
import android.app.DownloadManager
import android.content.*
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.*
import java.io.File
import java.security.MessageDigest

/** Download manager for verified, single-file model assets. */
class ModelManagerActivity : Activity() {
    private lateinit var dm: DownloadManager
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var action: Button
    private val handler = Handler(Looper.getMainLooper())
    private var downloadId = -1L
    private val prefs by lazy { getSharedPreferences("model_downloads", MODE_PRIVATE) }
    private val modelFile by lazy { File(getExternalFilesDir("models"), "ggml-medium.bin") }
    private val expectedBytes = 1_533_768_000L
    private val url = "https://huggingface.co/ggerganov/whisper.cpp/resolve/0b364b566045a405be7225ee1e415a073e04da77/ggml-medium.bin"
    private val sha256 = "6c14d5adee5f86394037b4e4e8b59f1673b6cee10e3cf0b11bbdbee79c156208"
    private val poll = object : Runnable { override fun run() { refresh(); handler.postDelayed(this, 1000) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        downloadId = prefs.getLong("whisper_id", -1L)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 24, 22, 20); setBackgroundColor(Color.rgb(246,248,247)) }
        root.addView(TextView(this).apply { text = "QUẢN LÝ MODEL AI"; textSize = 22f; setTextColor(Color.rgb(18,63,53)); setPadding(0,0,0,14) })
        root.addView(TextView(this).apply { text = "Whisper Medium (ggml)\nKích thước tải: khoảng 1,53 GB\nLưu tại vùng riêng của ứng dụng; không mất khi đóng app hoặc khởi động lại điện thoại."; textSize = 15f; setTextColor(Color.DKGRAY) })
        statusText = TextView(this).apply { textSize = 14f; setPadding(0,18,0,8) }; root.addView(statusText)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        root.addView(progress, LinearLayout.LayoutParams(-1, -2))
        action = Button(this).apply { isAllCaps = false; setOnClickListener { startDownload() } }; root.addView(action)
        root.addView(Button(this).apply { text = "Kiểm tra model đã tải"; isAllCaps = false; setOnClickListener { verifyLocal() } })
        root.addView(Button(this).apply { text = "Xóa model Whisper"; isAllCaps = false; setOnClickListener { deleteModel() } })
        root.addView(TextView(this).apply { text = "NLLB-200 1.3B INT8\nChưa tích hợp tải và chạy. Phần này cần gói model đầy đủ (weights, tokenizer, config) cùng runtime Android ARM64 đã kiểm thử. Không tải file rời để tránh báo model sẵn sàng sai."; textSize = 14f; setTextColor(Color.DKGRAY); setPadding(0,24,0,8) })
        root.addView(Button(this).apply { text = "Đóng"; isAllCaps = false; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(root) })
        refresh()
    }

    private fun startDownload() {
        if (modelFile.exists() && modelFile.length() > 1_400_000_000L) { verifyLocal(); return }
        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Whisper Medium")
                .setDescription("Đang tải model nhận dạng giọng nói")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(this, "models", "ggml-medium.bin.part")
            downloadId = dm.enqueue(request)
            prefs.edit().putLong("whisper_id", downloadId).apply()
            statusText.text = "Đã đưa vào hàng đợi tải. Android sẽ hiển thị thông báo tải xuống."
            refresh()
        } catch (e: Exception) { statusText.text = "Không thể bắt đầu tải: ${e.message}" }
    }

    private fun refresh() {
        if (!::statusText.isInitialized) return
        if (modelFile.exists() && modelFile.length() > 1_400_000_000L) {
            statusText.text = "Đã có file model: ${format(modelFile.length())}. Nên kiểm tra SHA-256 trước khi sử dụng."
            progress.progress = 100; action.text = "Model đã tải"; action.isEnabled = false; return
        }
        if (downloadId < 0) { statusText.text = "Chưa tải model."; action.text = "Tải Whisper Medium"; return }
        var c: Cursor? = null
        try {
            c = dm.query(DownloadManager.Query().setFilterById(downloadId))
            if (c != null && c.moveToFirst()) {
                val sofar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                val state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val pct = if (total > 0) (sofar * 100 / total).toInt() else 0
                progress.progress = pct
                val label = when(state) { DownloadManager.STATUS_RUNNING -> "Đang tải"; DownloadManager.STATUS_PENDING -> "Đang chờ"; DownloadManager.STATUS_PAUSED -> "Tạm dừng bởi hệ thống"; DownloadManager.STATUS_SUCCESSFUL -> "Tải xong, đang xác minh"; DownloadManager.STATUS_FAILED -> "Tải thất bại"; else -> "Đang kiểm tra" }
                statusText.text = "$label • $pct% • ${format(sofar)} / ${if(total > 0) format(total) else "đang xác định"}"
                if (state == DownloadManager.STATUS_SUCCESSFUL) finalizeDownload()
                if (state == DownloadManager.STATUS_FAILED) action.text = "Thử tải lại"
                else action.text = "Tải đang được quản lý bởi Android"
            } else { statusText.text = "Không tìm thấy phiên tải. Có thể thử tải lại."; action.text = "Tải lại" }
        } catch (_: Exception) { statusText.text = "Không đọc được trạng thái tải." } finally { c?.close() }
    }

    private fun finalizeDownload() {
        val part = File(getExternalFilesDir("models"), "ggml-medium.bin.part")
        if (!part.exists() || part.length() < 1_400_000_000L) { statusText.text = "File tải về không đủ kích thước; hãy tải lại."; return }
        val digest = sha256(part)
        if (digest != sha256) { statusText.text = "Đã tải file nhưng SHA-256 không khớp cấu hình. Không đánh dấu model hợp lệ."; return }
        if (!part.renameTo(modelFile)) { statusText.text = "Tải xong nhưng không thể chuyển file vào thư mục model."; return }
        statusText.text = "Whisper Medium đã tải và xác minh SHA-256 thành công."; progress.progress = 100; action.text = "Model đã sẵn sàng"; action.isEnabled = false
    }

    private fun verifyLocal() {
        if (!modelFile.exists()) { statusText.text = "Chưa tìm thấy model đã tải."; return }
        statusText.text = "Đang kiểm tra SHA-256…"
        Thread {
            val digest = sha256(modelFile)
            runOnUiThread {
                statusText.text = if (digest == sha256) "SHA-256 hợp lệ: $digest" else "SHA-256 không khớp: $digest. Không nên dùng file này."
            }
        }.start()
    }

    private fun deleteModel() {
        if (downloadId >= 0) dm.remove(downloadId)
        modelFile.delete(); File(getExternalFilesDir("models"), "ggml-medium.bin.part").delete()
        prefs.edit().remove("whisper_id").apply(); downloadId = -1L
        progress.progress = 0; action.isEnabled = true; action.text = "Tải Whisper Medium"; statusText.text = "Đã xóa file model và trạng thái tải."
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input -> val buf = ByteArray(1024 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
    private fun format(bytes: Long): String = String.format("%.2f GB", bytes / 1_000_000_000.0)
    override fun onResume() { super.onResume(); handler.post(poll) }
    override fun onPause() { handler.removeCallbacks(poll); super.onPause() }
}
