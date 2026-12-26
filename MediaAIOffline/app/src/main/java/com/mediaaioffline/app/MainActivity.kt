package com.mediaaioffline.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.*
import android.graphics.Typeface
import android.graphics.Color
import java.io.File
import java.security.MessageDigest

class MainActivity : Activity() {
    private val tabs = listOf("Audio/Video → SRT", "Dịch SRT", "Media → Video", "Cắt media", "Video → Media", "Model AI")
    private var selectedUri: Uri? = null
    private lateinit var status: TextView
    private lateinit var content: LinearLayout
    private var currentTab = 0
    private var selectedLanguage = "auto"
    private var pendingSrt = ""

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
        // Keep model management visible on narrow phone screens; the old horizontal tab
        // was easy to miss and was clipped by the initial scroll position.
        val modelButton = Button(this).apply {
            text = "QUẢN LÝ MODEL AI  •  TẢI WHISPER / NLLB"
            isAllCaps = false
            textSize = 13f
            setOnClickListener { startActivity(Intent(this@MainActivity, ModelManagerActivity::class.java)) }
        }
        root.addView(modelButton, LinearLayout.LayoutParams(-1, -2))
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
            1 -> { addSpinner("Ngôn ngữ đích", listOf("Tiếng Việt", "English", "中文", "日本語", "한국어", "Français", "Deutsch", "Español")); addSpinner("Định dạng", listOf("Một ngôn ngữ", "Song ngữ gốc – tiếng Việt")) }
            2 -> { addSpinner("Độ phân giải", listOf("144p","240p","360p","480p","640p","720p","1080p","2K","4K","8K")); addSpinner("Nguồn media", listOf("Ảnh + audio", "Audio với nền tĩnh", "Video + audio")) }
            3 -> { addSpinner("Cách chia", listOf("Theo số phần bằng nhau", "Theo khoảng thời gian")); addEdit("Số phần / số giây", "3") }
            4 -> addSpinner("Định dạng audio", listOf("WAV 16 kHz mono", "WAV giữ nguyên thông số", "MP3", "M4A/AAC", "FLAC"))
            5 -> {
                addText("Quản lý model tải về và lưu trong vùng dữ liệu riêng của ứng dụng. Model Whisper Medium dùng định dạng ggml của whisper.cpp.")
                addButton("Mở quản lý model") { startActivity(Intent(this, ModelManagerActivity::class.java)) }
                addText("Whisper Medium: 1,53 GB • nguồn Hugging Face • SHA-256 được kiểm tra sau tải.")
                addText("NLLB-200 1.3B INT8: chưa bật tải trong bản này. Model cần bộ tokenizer và runtime CTranslate2 Android tương thích; chỉ tải riêng model.bin là chưa đủ để dịch được.")
            }
        }
        if (currentTab == 5) return
        addButton("Bắt đầu xử lý") {
            if(selectedUri == null) { status.text = "Vui lòng chọn file trước." }
            else if (currentTab == 0) { startWhisper() }
            else { status.text = "Chức năng này chưa được tích hợp." }
        }
        addText("Tiến trình")
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max=100; progress=0 }
        content.addView(progress, LinearLayout.LayoutParams(-1, -2))
        addText("Nhật ký tác vụ sẽ hiển thị tại đây. Bản hiện tại là bộ khung dự án, chưa chạy xử lý media thực tế.")
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun startWhisper() {
        val uri = selectedUri ?: return
        val model = File(getExternalFilesDir("models"), "ggml-medium.bin")
        if (!model.isFile || model.length() < 1000000000L) {
            status.text = "Chưa có model Whisper Medium hợp lệ. Hãy tải model trong tab Model AI."
            return
        }

        status.text = "Đang chuẩn bị WAV và khởi chạy Whisper..."
        Thread {
            var wav: File? = null
            try {
                val digest = sha256(model)
                if (digest != "6c14d5adee5f86394037b4e4e8b59f1673b6cee10e3cf0b11bbdbee79c156208") {
                    throw Exception("SHA-256 model không hợp lệ. Hãy tải lại Whisper.")
                }

                val temp = File.createTempFile("mediaaioffline_", ".wav", cacheDir)
                wav = temp
                val input = contentResolver.openInputStream(uri)
                    ?: throw Exception("Không mở được file nguồn")
                input.use { source ->
                    temp.outputStream().use { output -> source.copyTo(output) }
                }

                val srt = WhisperNative.transcribeWav(
                    model.absolutePath, temp.absolutePath, selectedLanguage
                )
                if (srt.startsWith("ERROR:")) throw Exception(srt.removePrefix("ERROR:").trim())
                if (srt.isBlank()) throw Exception("Whisper không tạo được phụ đề")

                runOnUiThread {
                    pendingSrt = srt
                    status.text = "Nhận dạng hoàn tất. Chọn nơi lưu tệp SRT."
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/x-subrip"
                        putExtra(Intent.EXTRA_TITLE, "phude.srt")
                    }
                    startActivityForResult(intent, 101)
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    status.text = "Lỗi Whisper: ${e.message ?: e.javaClass.simpleName}"
                }
            } finally {
                wav?.delete()
            }
        }.start()
    }

    private fun addText(value: String) { content.addView(TextView(this).apply { text=value; textSize=14f; setTextColor(Color.DKGRAY); setPadding(0,8,0,10) }) }
    private fun addButton(label: String, action: () -> Unit) { content.addView(Button(this).apply { text=label; isAllCaps=false; setOnClickListener { action() } }) }
    private fun addSpinner(label: String, values: List<String>) {
        addText(label)
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, values)
        if (label == "Ngôn ngữ gốc") {
            spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    selectedLanguage = arrayOf("auto","vi","en","zh","ja","ko","fr","de","es").getOrElse(position) { "auto" }
                }
            }
        }
        content.addView(spinner)
    }
    private fun addEdit(label: String, value: String) { addText(label); content.addView(EditText(this).apply { setText(value); inputType=android.text.InputType.TYPE_CLASS_NUMBER }) }
    private fun pickFile(mimes: Array<String>) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type="*/*"; putExtra(Intent.EXTRA_MIME_TYPES,mimes); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) }
        startActivityForResult(intent, 100)
    }
    @Deprecated("Deprecated by platform; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        if (requestCode == 100) {
            selectedUri = data.data
            try { contentResolver.takePersistableUriPermission(data.data!!, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            renderTab()
        } else if (requestCode == 101) {
            try {
                contentResolver.openOutputStream(data.data!!)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(pendingSrt)
                } ?: throw Exception("Không mở được nơi lưu")
                status.text = "Đã lưu phụ đề SRT."
            } catch (e: Exception) {
                status.text = "Lỗi lưu SRT: ${e.message}"
            }
        }
    }
}
