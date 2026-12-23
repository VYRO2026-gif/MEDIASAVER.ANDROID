package com.mediasaver.app

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.net.URI
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var sourceSpinner: Spinner
    private lateinit var qualitySpinner: Spinner
    private lateinit var prefixInput: EditText
    private lateinit var customNameInput: EditText
    private lateinit var trimCheck: CheckBox
    private lateinit var trimStartInput: EditText
    private lateinit var trimEndInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView
    private lateinit var downloadBtn: Button
    private lateinit var cancelBtn: Button
    private lateinit var updateBtn: Button
    private lateinit var librarySpinner: Spinner

    private val youtubeQualityOptions = listOf(
        "Best Quality (Auto Max)",
        "4K (2160p) MP4",
        "2K (1440p) MP4",
        "1080p (Full HD) MP4",
        "720p (HD) MP4",
        "480p MP4",
        "Edit-Ready 1080p (H.264 + AAC)",
        "Audio Only - MP3 (320kbps)",
        "Audio Only - MP3 (192kbps)",
        "Audio Only - Best Quality (M4A/Opus)"
    )

    private val instagramOptions = listOf(
        "Reel / Post / Story - Best Media",
        "Reel / Post / Story - MP4 Video",
        "Edit-Ready MP4 (H.264 + AAC)",
        "Audio Only - MP3 (320kbps)"
    )

    private val sourceOptions = listOf(
        "Auto Detect",
        "YouTube",
        "Instagram (Reel/Post/Story)"
    )

    private var lastAutoMode: String? = null
    private val processId = "mediasaver_dl"
    private var isDownloading = false
    private var libraryFiles: List<File> = emptyList()

    private val baseDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "MediaSaver"
        ).apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 64, 40, 48)
        }
        scroll.addView(root)

        // Header
        val title = TextView(this).apply {
            text = "MediaSaver Pro (Android)"
            textSize = 22f
            setPadding(0, 0, 0, 12)
        }
        root.addView(title)

        updateBtn = Button(this).apply {
            text = "Update yt-dlp"
            setOnClickListener { updateYtDlp() }
        }
        root.addView(updateBtn)

        // URL + Paste
        urlInput = EditText(this).apply {
            hint = "YouTube ya Instagram link paste karo..."
            setSingleLine(true)
        }
        root.addView(urlInput)

        val pasteBtn = Button(this).apply {
            text = "Paste Link"
            setOnClickListener { pasteFromClipboard() }
        }
        root.addView(pasteBtn)

        // Section Spinner
        root.addView(label("Section:"))
        sourceSpinner = Spinner(this)
        sourceSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            sourceOptions
        )
        root.addView(sourceSpinner)

        // Quality Spinner
        root.addView(label("Quality:"))
        qualitySpinner = Spinner(this)
        setQualityOptions(isInstagram = false)
        root.addView(qualitySpinner)

        // Prefix + Custom Name
        root.addView(label("Prefix (optional, e.g. Reel_):"))
        prefixInput = EditText(this).apply {
            hint = "e.g. Reel_"
            setSingleLine(true)
        }
        root.addView(prefixInput)

        root.addView(label("Custom Name (optional):"))
        customNameInput = EditText(this).apply {
            hint = "Optional title"
            setSingleLine(true)
        }
        root.addView(customNameInput)

        // Trim Options
        trimCheck = CheckBox(this).apply {
            text = "Trim (Start / End)"
        }
        root.addView(trimCheck)

        val trimRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        trimStartInput = EditText(this).apply {
            hint = "Start 00:00:00"
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        trimEndInput = EditText(this).apply {
            hint = "End 00:05:00"
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        trimRow.addView(trimStartInput)
        trimRow.addView(trimEndInput)
        root.addView(trimRow)

        // Progress Bar + Status
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            setPadding(0, 24, 0, 8)
        }
        root.addView(progressBar)

        statusText = TextView(this).apply {
            text = "Initializing yt-dlp & ffmpeg..."
            setPadding(0, 8, 0, 16)
        }
        root.addView(statusText)

        // Download + Cancel Buttons
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        downloadBtn = Button(this).apply {
            text = "Download Now"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { startDownload() }
        }
        cancelBtn = Button(this).apply {
            text = "Cancel"
            isEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { cancelDownload() }
        }
        btnRow.addView(downloadBtn)
        btnRow.addView(cancelBtn)
        root.addView(btnRow)

        // Downloaded Files Library
        root.addView(label("Downloaded Files (Downloads/MediaSaver):"))
        librarySpinner = Spinner(this)
        root.addView(librarySpinner)

        val libBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val refreshBtn = Button(this).apply {
            text = "Refresh"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { refreshLibrary() }
        }
        val openBtn = Button(this).apply {
            text = "Open File"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { openSelectedFile() }
        }
        libBtnRow.addView(refreshBtn)
        libBtnRow.addView(openBtn)
        root.addView(libBtnRow)

        setContentView(scroll)

        // Listeners
        urlInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                syncModeFromUrl()
            }
        })

        sourceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                when (sourceOptions[position]) {
                    "Instagram (Reel/Post/Story)" -> setQualityOptions(isInstagram = true)
                    "YouTube" -> setQualityOptions(isInstagram = false)
                    else -> {
                        lastAutoMode = null
                        syncModeFromUrl()
                    }
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Share intent auto-fill
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                urlInput.setText(it)
                syncModeFromUrl()
            }
        }

        refreshLibrary()

        // Init yt-dlp & ffmpeg
        thread {
            try {
                YoutubeDL.getInstance().init(this)
                FFmpeg.getInstance().init(this)
                runOnUiThread {
                    statusText.text = "Ready! Auto folders: Instagram_Reels | YouTube_Videos | YouTube_Audio"
                }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Init Error: ${e.message}" }
            }
        }
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        setPadding(0, 18, 0, 4)
    }

    private fun isInstagramUrl(url: String): Boolean {
        val u = url.trim().lowercase()
        return u.contains("instagram.com") || u.contains("instagr.am")
    }

    private fun cleanSingleUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return try {
            val uri = URI(trimmed)
            val query = uri.query ?: return trimmed
            val dropKeys = setOf("list", "index", "start_radio", "rv", "t", "pp", "si", "igshid", "utm_source", "utm_medium")
            val filtered = query.split("&").filter { pair ->
                val k = pair.substringBefore("=")
                k.isNotEmpty() && k !in dropKeys
            }.joinToString("&")
            URI(uri.scheme, uri.authority, uri.path, if (filtered.isEmpty()) null else filtered, null).toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun sanitizePart(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]+"), "_").trim()
    }

    private fun setQualityOptions(isInstagram: Boolean) {
        val list = if (isInstagram) instagramOptions else youtubeQualityOptions
        qualitySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            list
        )
        if (!isInstagram) {
            qualitySpinner.setSelection(3) // 1080p default
        }
    }

    private fun syncModeFromUrl() {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) {
            lastAutoMode = null
            return
        }
        val ig = isInstagramUrl(url)
        val source = sourceSpinner.selectedItem?.toString() ?: "Auto Detect"
        if (source == "Auto Detect") {
            val tag = if (ig) "ig" else "yt"
            if (tag != lastAutoMode) {
                lastAutoMode = tag
                setQualityOptions(isInstagram = ig)
            }
        }
        val folderName = if (ig) {
            "Instagram_Reels"
        } else if ((qualitySpinner.selectedItem?.toString() ?: "").contains("Audio Only")) {
            "YouTube_Audio"
        } else {
            "YouTube_Videos"
        }
        statusText.text = "Detected -> $folderName folder mein save hoga"
    }

    private fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
        if (!clip.isNullOrEmpty()) {
            urlInput.setText(clip)
            syncModeFromUrl()
        }
    }

    private fun getTargetSubfolder(isIg: Boolean, quality: String): File {
        val subName = when {
            isIg -> "Instagram_Reels"
            quality.contains("Audio Only") -> "YouTube_Audio"
            else -> "YouTube_Videos"
        }
        return File(baseDir, subName).apply { mkdirs() }
    }

    private fun updateYtDlp() {
        updateBtn.isEnabled = false
        statusText.text = "yt-dlp update ho raha hai..."
        thread {
            try {
                YoutubeDL.getInstance().updateYoutubeDL(this)
                runOnUiThread { statusText.text = "yt-dlp successfully updated!" }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Update Error: ${e.message}" }
            } finally {
                runOnUiThread { updateBtn.isEnabled = true }
            }
        }
    }

    private fun startDownload() {
        val rawUrl = urlInput.text.toString().trim()
        if (rawUrl.isEmpty()) {
            statusText.text = "Pehle link paste karo!"
            return
        }

        val source = sourceSpinner.selectedItem?.toString() ?: "Auto Detect"
        val isIg = when (source) {
            "Instagram (Reel/Post/Story)" -> true
            "YouTube" -> false
            else -> isInstagramUrl(rawUrl)
        }
        val quality = qualitySpinner.selectedItem?.toString() ?: "Best Quality (Auto Max)"
        val cleanUrl = cleanSingleUrl(rawUrl)
        val targetDir = getTargetSubfolder(isIg, quality)
        val prefix = sanitizePart(prefixInput.text.toString())
        val customName = sanitizePart(customNameInput.text.toString())
        val coreTitle = if (customName.isNotEmpty()) customName else "%(title)s"
        val fileTemplate = if (prefix.isNotEmpty()) "$prefix$coreTitle.%(ext)s" else "$coreTitle.%(ext)s"

        val useTrim = trimCheck.isChecked
        val startStr = trimStartInput.text.toString().trim()
        val endStr = trimEndInput.text.toString().trim()

        isDownloading = true
        downloadBtn.isEnabled = false
        cancelBtn.isEnabled = true
        progressBar.progress = 0
        statusText.text = "Downloading -> ${targetDir.name}..."

        thread {
            try {
                val request = YoutubeDLRequest(cleanUrl)
                request.addOption("--no-playlist")
                request.addOption("-o", "${targetDir.absolutePath}/$fileTemplate")

                if (useTrim && startStr.isNotEmpty() && endStr.isNotEmpty()) {
                    request.addOption("--download-sections", "*$startStr-$endStr")
                }

                when (quality) {
                    "Audio Only - MP3 (320kbps)" -> {
                        request.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "320K")
                    }
                    "Audio Only - MP3 (192kbps)" -> {
                        request.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                        request.addOption("-x")
                        request.addOption("--audio-format", "mp3")
                        request.addOption("--audio-quality", "192K")
                    }
                    "Audio Only - Best Quality (M4A/Opus)" -> {
                        request.addOption("-f", "bestaudio/best")
                    }
                    "Edit-Ready 1080p (H.264 + AAC)", "Edit-Ready MP4 (H.264 + AAC)" -> {
                        request.addOption("-f", "bestvideo[vcodec^=avc][height<=1080]+bestaudio[acodec^=mp4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    "4K (2160p) MP4" -> {
                        request.addOption("-f", "bestvideo[height<=2160]+bestaudio/best[height<=2160]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    "2K (1440p) MP4" -> {
                        request.addOption("-f", "bestvideo[height<=1440]+bestaudio/best[height<=1440]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    "1080p (Full HD) MP4" -> {
                        request.addOption("-f", "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    "720p (HD) MP4" -> {
                        request.addOption("-f", "bestvideo[height<=720]+bestaudio/best[height<=720]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    "480p MP4" -> {
                        request.addOption("-f", "bestvideo[height<=480]+bestaudio/best[height<=480]/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                    else -> {
                        request.addOption("-f", "bestvideo+bestaudio/best")
                        request.addOption("--merge-output-format", "mp4")
                    }
                }

                YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                    val pct = progress.toInt().coerceIn(0, 100)
                    runOnUiThread {
                        if (isDownloading) {
                            progressBar.progress = pct
                            statusText.text = "Downloading: $pct%"
                        }
                    }
                }

                runOnUiThread {
                    progressBar.progress = 100
                    statusText.text = "Done -> Downloads/MediaSaver/${targetDir.name}"
                    urlInput.text.clear()
                    customNameInput.text.clear()
                    refreshLibrary()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = if (!isDownloading) "Download Cancelled." else "Error: ${e.message}"
                }
            } finally {
                isDownloading = false
                runOnUiThread {
                    downloadBtn.isEnabled = true
                    cancelBtn.isEnabled = false
                }
            }
        }
    }

    private fun cancelDownload() {
        isDownloading = false
        YoutubeDL.getInstance().destroyProcessById(processId)
        statusText.text = "Cancelling download..."
        cancelBtn.isEnabled = false
    }

    private fun refreshLibrary() {
        val exts = setOf("mp4", "mp3", "m4a", "opus", "webm", "mkv", "wav", "aac")
        libraryFiles = baseDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in exts }
            .sortedByDescending { it.lastModified() }
            .take(100)
            .toList()

        val labels = if (libraryFiles.isEmpty()) {
            listOf("Koi media file nahi mili")
        } else {
            libraryFiles.map { "${it.parentFile?.name}/${it.name}" }
        }
        librarySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )
    }

    private fun openSelectedFile() {
        val idx = librarySpinner.selectedItemPosition
        if (idx !in libraryFiles.indices) {
            statusText.text = "List se koi valid file chuno."
            return
        }
        val file = libraryFiles[idx]
        try {
            val uri: Uri = Uri.fromFile(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            statusText.text = "File saved at: ${file.absolutePath}"
        }
    }
}
