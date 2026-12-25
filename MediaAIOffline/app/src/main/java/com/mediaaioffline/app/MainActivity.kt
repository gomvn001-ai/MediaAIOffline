package com.mediaaioffline.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Typeface
import android.graphics.Color
import java.io.File

class MainActivity : Activity() {
    private val tabs = listOf("Audio/Video → SRT", "Dịch SRT", "Media → Video", "Cắt media", "Video → Media", "Model AI")
    private var selectedUri: Uri? = null
    private lateinit var status: TextView
    private lateinit var content: LinearLayout
    private var currentTab = 0
    private val modelHandler = Handler(Looper.getMainLooper())
    private var modelStatusView: TextView? = null
    private val modelRefresh = object : Runnable { override fun run() { if (currentTab == 5 && modelStatusView != null) { refreshModelStatus(); modelHandler.postDelayed(this, 1000) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(246,248,247)) }
        val header = TextView(this).apply {
            text = "MEDIA AI OFFLINE\nWhisper Medium • NLLB-200"
            setTextColor(Color.WHITE); textSize = 20f; setTypeface(null, Typeface.BOLD)
            setPadding(20, 24, 20, 22); setBackgroundColor(Color.rgb(18,63,53))
        }
        root.addView(header)
        val nav = HorizontalScrollView(this)
        val navRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(6,8,6,8) }
        tabs.forEachIndexed { index, title ->
            val b = Button(this).apply { text = title; textSize = 11f; isAllCaps = false; setOnClickListener { currentTab = index; renderTab() } }
            navRow.addView(b)
        }
        nav.addView(navRow); root.addView(nav)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(18,12,18,12) }
        val scroll = ScrollView(this); scroll.addView(content); root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        status = TextView(this).apply { text = "Sẵn sàng • Chưa có tác vụ chạy"; textSize = 12f; setPadding(16,12,16,12); setBackgroundColor(Color.rgb(230,237,233)) }
        root.addView(status)
        setContentView(root)
        renderTab()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 20)
    }

    private fun renderTab() {
        content.removeAllViews()
        val title = TextView(this).apply { text = tabs[currentTab]; textSize = 21f; setTypeface(null, Typeface.BOLD); setTextColor(Color.rgb(24,55,45)); setPadding(0,8,0,14) }
        content.addView(title)
        val description = when(currentTab) {
            0 -> "Chọn audio/video, chọn ngôn ngữ nguồn và tạo phụ đề SRT. WAV 16 kHz sẽ được nhận diện để bỏ qua bước chuẩn hóa nếu đúng định dạng." 
            1 -> "Dịch SRT sang một ngôn ngữ hoặc tạo phụ đề song ngữ ngôn ngữ gốc – tiếng Việt. Giữ nguyên timestamp." 
            2 -> "Tạo video từ audio/hình ảnh. Chọn độ phân giải đầu ra từ 144p đến 8K." 
            3 -> "Chia audio/video thành số phần bằng nhau hoặc chia theo khoảng thời gian." 
            else -> "Trích xuất audio từ video, bao gồm WAV 16 kHz." 
        }
        addText(description)
        addButton(if(currentTab==1) "Chọn file SRT" else "Chọn file media") { pickFile(if(currentTab==1) arrayOf("text/*", "application/x-subrip") else arrayOf("video/*", "audio/*", "image/*")) }
        addText("Nguồn: ${selectedUri?.lastPathSegment ?: "Chưa chọn file"}")
        when(currentTab) {
            0 -> { addSpinner("Ngôn ngữ gốc", listOf("Tự nhận diện", "Tiếng Việt", "English", "中文", "日本語", "한국어", "Français", "Deutsch", "Español")); addSpinner("Kiểu phụ đề", listOf("Nguyên ngữ", "Một ngôn ngữ dịch", "5 ngôn ngữ dịch", "Song ngữ gốc – tiếng Việt")) }
            5 -> {
                addText("Whisper Medium • khoảng 1,5 GB")
                addButton("Tải Whisper Medium") { val id=ModelDownloads.whisper(this); status.text="Đã gửi yêu cầu tải Whisper • ID $id"; refreshModelStatus() }
                addText("NLLB-200 distilled 1.3B bản gốc • khoảng 5,51 GB")
                addButton("Tải đầy đủ NLLB bản gốc") { val ids=ModelDownloads.nllb(this); status.text="Đã gửi ${ids.size} tệp NLLB vào Download Manager"; refreshModelStatus() }
                addButton("Thử tải lại các tệp bị lỗi") { ModelDownloads.retryFailed(this); refreshModelStatus() }
                addButton("Kiểm tra trạng thái model") { refreshModelStatus() }
                addButton("Xóa model đã tải") { ModelDownloads.deleteModels(this); status.text="Đã yêu cầu xóa các model và tác vụ tải"; refreshModelStatus() }
                modelStatusView = TextView(this).apply { textSize=13f; setTextColor(Color.DKGRAY); setPadding(0,10,0,10) }
                content.addView(modelStatusView)
                addText("Lưu ý: NLLB bản gốc mới được tải về; runtime suy luận NLLB trên Android chưa tích hợp. Whisper JNI hiện chỉ nhận WAV PCM 16-bit 16 kHz; giải mã MP3/MP4 chưa tích hợp.")
            }

            1 -> { addSpinner("Ngôn ngữ đích", listOf("Tiếng Việt", "English", "中文", "日本語", "한국어", "Français", "Deutsch", "Español")); addSpinner("Định dạng", listOf("Một ngôn ngữ", "Song ngữ gốc – tiếng Việt")) }
            2 -> { addSpinner("Độ phân giải", listOf("144p","240p","360p","480p","640p","720p","1080p","2K","4K","8K")); addSpinner("Nguồn media", listOf("Ảnh + audio", "Audio với nền tĩnh", "Video + audio")) }
            3 -> { addSpinner("Cách chia", listOf("Theo số phần bằng nhau", "Theo khoảng thời gian")); addEdit("Số phần / số giây", "3") }
            4 -> addSpinner("Định dạng audio", listOf("WAV 16 kHz mono", "WAV giữ nguyên thông số", "MP3", "M4A/AAC", "FLAC"))
        }
        addButton(if(currentTab==0) "Nhận dạng bằng Whisper (WAV 16 kHz)" else "Bắt đầu xử lý") {
            if(currentTab==5) { status.text="Chọn tác vụ tải model ở phía trên." }
            else if(selectedUri == null) { status.text = "Vui lòng chọn file trước." }
            else if(currentTab==0) { runWhisper() }
            else { status.text = "Pipeline tác vụ này chưa được tích hợp." }
        }
        addText("Tiến trình")
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max=100; progress=0 }
        content.addView(progress, LinearLayout.LayoutParams(-1, -2))
        if(currentTab!=5) addText("Whisper JNI hiện chỉ nhận WAV PCM 16-bit 16 kHz; giải mã MP3/MP4 và các pipeline media khác đang chờ tích hợp.")
        if (currentTab == 5) { refreshModelStatus(); modelHandler.removeCallbacks(modelRefresh); modelHandler.postDelayed(modelRefresh, 1000) }
        else { modelHandler.removeCallbacks(modelRefresh); modelStatusView = null }
    }

    private fun refreshModelStatus() {
        modelStatusView?.text = ModelDownloads.summary(this)
    }

    override fun onDestroy() { modelHandler.removeCallbacks(modelRefresh); super.onDestroy() }

    private fun runWhisper() {
        val model = ModelDownloads.file(this, ModelDownloads.WHISPER)
        if (!model.exists() || model.length() < 1_000_000_000L) {
            status.text = "Chưa có Whisper Medium. Hãy tải model trong tab Model AI trước."; return
        }
        val uri = selectedUri ?: return
        val displayName = uri.lastPathSegment?.substringAfterLast('/')?.lowercase() ?: ""
        if (!displayName.endsWith(".wav")) {
            status.text = "Bản hiện tại chỉ nhận WAV PCM 16-bit, 16 kHz. MP3/MP4 cần bước giải mã FFmpeg chưa được tích hợp."
            return
        }
        status.text = "Đang kiểm tra WAV và nạp Whisper…"
        Thread {
            try {
                val input = File(cacheDir, "whisper_input.wav")
                contentResolver.openInputStream(uri).use { stream ->
                    requireNotNull(stream) { "Không đọc được file đã chọn" }
                    input.outputStream().use { out -> stream.copyTo(out) }
                }
                val result = WhisperNative.transcribeWav(model.absolutePath, input.absolutePath, "auto")
                if (result.startsWith("ERROR:")) throw IllegalStateException(result)
                val outDir = File(getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS), "SRT").apply { mkdirs() }
                val output = File(outDir, "${System.currentTimeMillis()}_whisper.srt")
                output.writeText(result, Charsets.UTF_8)
                runOnUiThread { status.text = "Hoàn tất Whisper. SRT đã lưu tại: ${output.absolutePath}" }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Whisper lỗi: ${e.message ?: "không xác định"}" }
            }
        }.start()
    }

    private fun addText(value: String) { content.addView(TextView(this).apply { text=value; textSize=14f; setTextColor(Color.DKGRAY); setPadding(0,8,0,10) }) }
    private fun addButton(label: String, action: () -> Unit) { content.addView(Button(this).apply { text=label; isAllCaps=false; setOnClickListener { action() } }) }
    private fun addSpinner(label: String, values: List<String>) {
        addText(label)
        content.addView(Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values) })
    }
    private fun addEdit(label: String, value: String) { addText(label); content.addView(EditText(this).apply { setText(value); inputType=android.text.InputType.TYPE_CLASS_NUMBER }) }
    private fun pickFile(mimes: Array<String>) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type="*/*"; putExtra(Intent.EXTRA_MIME_TYPES,mimes); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
        startActivityForResult(intent, 100)
    }
    @Deprecated("Deprecated by platform; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) { super.onActivityResult(requestCode,resultCode,data); if(requestCode==100 && resultCode==RESULT_OK) { selectedUri=data?.data; data?.data?.let { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; renderTab() } }
}
