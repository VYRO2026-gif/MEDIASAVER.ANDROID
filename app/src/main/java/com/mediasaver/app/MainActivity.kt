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
import com.yausername.ffmpeg.FFmpeg
import com.yausername.ffmpeg.FFmpegExecuteResponse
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
    private var isInitialized = false
    private var isDownloading = false
    private var cancelRequested = false
    private var libraryFiles: List<File> = emptyList()

    private val baseDir: File
        get() {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "MediaSaver"
            )
            if (publicDir.exists() || publicDir.mkdirs()) {
                return publicDir
            }
            val fallbackDir = File(
                getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir,
                "MediaSaver"
            )
            fallbackDir.mkdirs()
            return fallbackDir
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 64, 40, 48)
        }
        scroll.addView(root)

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

        root.addView(label("Section:"))
        sourceSpinner = Spinner(this)
        sourceSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            sourceOptions
        )
        root.addView(sourceSpinner)

        root.addView(label("Quality:"))
        qualitySpinner = Spinner(this)
        setQualityOptions(isInstagram = false)
        root.addView(qualitySpinner)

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

        root.addView(label("Downloaded Files (MediaSaver):"))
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

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                urlInput.setText(it)
                syncModeFromUrl()
            }
        }

        refreshLibrary()
        initEngines()
    }

    private fun initEngines() {
        thread {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                isInitialized = true
                runOnUiThread {
                    statusText.text = "Ready! Auto folders: Instagram_Reels | YouTube_Videos | YouTube_Audio"
                }
            } catch (e: Exception) {
                isInitialized = false
                runOnUiThread {
                    statusText.text = "Init Error: ${e.localizedMessage ?: e.message}"
                }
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
            qualitySpinner.setSelection(3)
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

    private fun prepareReadableCookiesFile(): File? {
        val candidates = listOf(
            File(baseDir, "cookies.txt"),
            File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir, "MediaSaver/cookies.txt"),
            File(cacheDir, "yt_cookies.txt")
        )
        val source = candidates.firstOrNull { it.exists() && it.canRead() && it.length() > 0L } ?: return null
        val staged = File(cacheDir, "yt_cookies.txt")
        return try {
            if (source.absolutePath != staged.absolutePath) {
                source.copyTo(staged, overwrite = true)
            }
            if (staged.exists() && staged.canRead() && staged.length() > 0L) staged else null
        } catch (_: Exception) {
            null
        }
    }

    private fun updateYtDlp() {
        updateBtn.isEnabled = false
        statusText.text = "yt-dlp update ho raha hai..."
        thread {
            try {
                if (!isInitialized) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    isInitialized = true
                }
                YoutubeDL.getInstance().updateYoutubeDL(applicationContext)
                runOnUiThread { statusText.text = "yt-dlp successfully updated!" }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Update Error: ${e.localizedMessage ?: e.message}" }
            } finally {
                runOnUiThread { updateBtn.isEnabled = true }
            }
        }
    }

    private fun formatSelector(quality: String, relaxedFormat: Boolean): String {
        if (relaxedFormat) {
            return when {
                quality.contains("Audio Only") -> "bestaudio/best"
                quality.contains("480p") -> "best[height<=480][ext=mp4]/best[height<=480]/best"
                quality.contains("720p") -> "best[height<=720][ext=mp4]/best[height<=720]/best"
                quality.contains("1080p") -> "best[height<=1080][ext=mp4]/best[height<=1080]/best"
                else -> "best[ext=mp4]/best"
            }
        }
        return when (quality) {
            "Audio Only - MP3 (320kbps)", "Audio Only - MP3 (192kbps)" ->
                "bestaudio[ext=m4a]/bestaudio/best"
            "Audio Only - Best Quality (M4A/Opus)" ->
                "bestaudio/best"
            "Edit-Ready 1080p (H.264 + AAC)", "Edit-Ready MP4 (H.264 + AAC)" ->
                "bestvideo[vcodec^=avc][height<=1080][protocol^=http]+bestaudio[acodec^=mp4a][protocol^=http]/bestvideo[vcodec^=avc][height<=1080]+bestaudio[acodec^=mp4a]/best[height<=1080]/best"
            "4K (2160p) MP4" ->
                "bestvideo[height<=2160][protocol^=http]+bestaudio[protocol^=http]/bestvideo[height<=2160]+bestaudio/best[height<=2160]/best"
            "2K (1440p) MP4" ->
                "bestvideo[height<=1440][protocol^=http]+bestaudio[protocol^=http]/bestvideo[height<=1440]+bestaudio/best[height<=1440]/best"
            "1080p (Full HD) MP4" ->
                "bestvideo[height<=1080][protocol^=http]+bestaudio[protocol^=http]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"
            "720p (HD) MP4" ->
                "bestvideo[height<=720][protocol^=http]+bestaudio[protocol^=http]/bestvideo[height<=720]+bestaudio/best[height<=720]/best"
            "480p MP4" ->
                "bestvideo[height<=480][protocol^=http]+bestaudio[protocol^=http]/bestvideo[height<=480]+bestaudio/best[height<=480]/best"
            else ->
                "bestvideo[protocol^=http]+bestaudio[protocol^=http]/bestvideo+bestaudio/best"
        }
    }

    private fun buildRequest(
        cleanUrl: String,
        targetDir: File,
        fileTemplate: String,
        quality: String,
        isIg: Boolean,
        cookiesFile: File?,
        playerClient: String?,
        relaxedFormat: Boolean,
        useTrimSections: Boolean,
        startStr: String,
        endStr: String
    ): YoutubeDLRequest {
        return YoutubeDLRequest(cleanUrl).apply {
            addOption("--no-playlist")
            addOption("--no-check-certificate")
            addOption("-o", "${targetDir.absolutePath}/$fileTemplate")

            if (cookiesFile != null && cookiesFile.exists() && cookiesFile.length() > 0L) {
                addOption("--cookies", cookiesFile.absolutePath)
            }

            if (!isIg && !playerClient.isNullOrBlank()) {
                val poTokenFile = File(baseDir, "po_token.txt")
                val poToken = if (poTokenFile.exists() && poTokenFile.canRead()) poTokenFile.readText().trim() else ""
                val arg = if (poToken.isNotEmpty()) {
                    "youtube:player_client=$playerClient;po_token=$poToken"
                } else {
                    "youtube:player_client=$playerClient"
                }
                addOption("--extractor-args", arg)
            }

            if (useTrimSections && startStr.isNotEmpty() && endStr.isNotEmpty()) {
                addOption("--download-sections", "*$startStr-$endStr")
            }

            addOption("-f", formatSelector(quality, relaxedFormat))

            when (quality) {
                "Audio Only - MP3 (320kbps)" -> {
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "320K")
                }
                "Audio Only - MP3 (192kbps)" -> {
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "192K")
                }
                "Audio Only - Best Quality (M4A/Opus)" -> Unit
                else -> addOption("--merge-output-format", "mp4")
            }
        }
    }

    private fun executeRequest(request: YoutubeDLRequest) {
        YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
            val pct = progress.toInt().coerceIn(0, 100)
            runOnUiThread {
                if (!cancelRequested) {
                    progressBar.progress = pct
                    statusText.text = "Downloading: $pct%"
                }
            }
        }
    }

    private fun trimWithFfmpegIfNeeded(
        targetDir: File,
        startedAtMs: Long,
        startStr: String,
        endStr: String
    ) {
        if (startStr.isEmpty() || endStr.isEmpty()) return
        val candidate = targetDir.listFiles()
            ?.filter { it.isFile && it.lastModified() >= startedAtMs - 3000L && !it.name.contains(".trimmed.") }
            ?.maxByOrNull { it.lastModified() }
            ?: return

        val outFile = File(targetDir, "${candidate.nameWithoutExtension}.trimmed.${candidate.extension}")
        val cmd = listOf(
            "-y",
            "-ss", startStr,
            "-to", endStr,
            "-i", candidate.absolutePath,
            "-c", "copy",
            outFile.absolutePath
        )
        val resp: FFmpegExecuteResponse = FFmpeg.getInstance().execute(
            com.yausername.ffmpeg.FFmpegRequest(cmd)
        )
        if (resp.exitCode == 0 && outFile.exists() && outFile.length() > 0L) {
            candidate.delete()
            outFile.renameTo(candidate)
        } else {
            outFile.delete()
        }
    }

    private data class Attempt(
        val useCookies: Boolean,
        val playerClient: String?,
        val relaxedFormat: Boolean,
        val useTrimSections: Boolean,
        val needsFfmpegTrim: Boolean,
        val statusLabel: String
    )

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
        val stagedCookies = prepareReadableCookiesFile()
        val cookieTag = if (stagedCookies != null) "Cookies: OK" else "Cookies: MISSING/UNREADABLE"

        cancelRequested = false
        isDownloading = true
        downloadBtn.isEnabled = false
        cancelBtn.isEnabled = true
        progressBar.progress = 0
        statusText.text = "Downloading -> ${targetDir.name} ($cookieTag)..."

        val startedAtMs = System.currentTimeMillis()

        thread {
            try {
                if (!isInitialized) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    isInitialized = true
                }

                val attempts = buildList {
                    if (isIg) {
                        add(Attempt(stagedCookies != null, null, relaxedFormat = false, useTrimSections = useTrim, needsFfmpegTrim = false, "Downloading -> ${targetDir.name} ($cookieTag)..."))
                        if (useTrim) {
                            add(Attempt(stagedCookies != null, null, relaxedFormat = false, useTrimSections = false, needsFfmpegTrim = true, "Trim fallback -> full + FFmpeg..."))
                        }
                    } else {
                        val clients = listOf<String?>(null, "web_safari,mweb", "tv_embedded", "android")
                        for (client in clients) {
                            add(Attempt(stagedCookies != null, client, relaxedFormat = false, useTrimSections = useTrim, needsFfmpegTrim = false, "Trying client: ${client ?: "default"} ($cookieTag)..."))
                        }
                        for (client in listOf<String?>(null, "web_safari,mweb", "android")) {
                            add(Attempt(stagedCookies != null, client, relaxedFormat = true, useTrimSections = false, needsFfmpegTrim = useTrim, "Fallback MP4/HTTPS (${client ?: "default"})..."))
                        }
                        if (stagedCookies != null) {
                            add(Attempt(useCookies = false, playerClient = null, relaxedFormat = true, useTrimSections = false, needsFfmpegTrim = useTrim, "Retry without cookies (stale cookie check)..."))
                        }
                    }
                }

                var lastError: Exception? = null
                var succeededAttempt: Attempt? = null

                for ((idx, attempt) in attempts.withIndex()) {
                    if (cancelRequested) break
                    if (idx > 0) {
                        runOnUiThread { statusText.text = attempt.statusLabel }
                    }
                    try {
                        val req = buildRequest(
                            cleanUrl = cleanUrl,
                            targetDir = targetDir,
                            fileTemplate = fileTemplate,
                            quality = quality,
                            isIg = isIg,
                            cookiesFile = if (attempt.useCookies) stagedCookies else null,
                            playerClient = attempt.playerClient,
                            relaxedFormat = attempt.relaxedFormat,
                            useTrimSections = attempt.useTrimSections,
                            startStr = startStr,
                            endStr = endStr
                        )
                        executeRequest(req)
                        succeededAttempt = attempt
                        break
                    } catch (ex: Exception) {
                        lastError = ex
                        if (cancelRequested) break
                    }
                }

                if (succeededAttempt == null) {
                    if (lastError != null && !cancelRequested) throw lastError
                } else if (succeededAttempt.needsFfmpegTrim && useTrim && !cancelRequested) {
                    runOnUiThread { statusText.text = "FFmpeg trim kar raha hai..." }
                    try {
                        trimWithFfmpegIfNeeded(targetDir, startedAtMs, startStr, endStr)
                    } catch (_: Exception) {
                    }
                }

                runOnUiThread {
                    if (cancelRequested) {
                        statusText.text = "Download Cancelled."
                    } else {
                        progressBar.progress = 100
                        statusText.text = "Done -> ${targetDir.absolutePath}"
                        urlInput.text.clear()
                        customNameInput.text.clear()
                        refreshLibrary()
                    }
                }
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
                runOnUiThread {
                    statusText.text = if (cancelRequested) "Download Cancelled." else "Error: $msg ($cookieTag)"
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
        cancelRequested = true
        isDownloading = false
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Exception) {
        }
        statusText.text = "Cancelling download..."
        cancelBtn.isEnabled = false
    }

    private fun refreshLibrary() {
        val exts = setOf("mp4", "mp3", "m4a", "opus", "webm", "mkv", "wav", "aac")
        val root = baseDir
        libraryFiles = if (root.exists()) {
            root.walkTopDown()
                .filter { it.isFile && it.extension.lowercase() in exts }
                .sortedByDescending { it.lastModified() }
                .take(100)
                .toList()
        } else {
            emptyList()
        }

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
