package com.mediasaver.app

import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val title = TextView(this).apply {
            text = "MediaSaver (Android)"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }

        urlInput = EditText(this).apply {
            hint = "YouTube ya Instagram link paste karo..."
        }

        val downloadVideoBtn = Button(this).apply {
            text = "Download Video (MP4)"
            setOnClickListener { startDownload(audioOnly = false) }
        }

        val downloadAudioBtn = Button(this).apply {
            text = "Download Audio (MP3)"
            setOnClickListener { startDownload(audioOnly = true) }
        }

        statusText = TextView(this).apply {
            text = "Initializing yt-dlp & ffmpeg..."
            setPadding(0, 24, 0, 0)
        }

        layout.addView(title)
        layout.addView(urlInput)
        layout.addView(downloadVideoBtn)
        layout.addView(downloadAudioBtn)
        layout.addView(statusText)
        setContentView(layout)

        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { urlInput.setText(it) }
        }

        thread {
            try {
                YoutubeDL.getInstance().init(this)
                FFmpeg.getInstance().init(this)
                runOnUiThread { statusText.text = "Ready! Link daalo aur Download dabao." }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Init Error: ${e.message}" }
            }
        }
    }

    private fun startDownload(audioOnly: Boolean) {
        val url = urlInput.text.toString().trim()
        if (url.isEmpty()) {
            statusText.text = "Pehle link paste karo!"
            return
        }

        statusText.text = "Downloading..."
        val downloadsDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "MediaSaver"
        )
        downloadsDir.mkdirs()

        thread {
            try {
                val request = YoutubeDLRequest(url)
                request.addOption("-o", "${downloadsDir.absolutePath}/%(title)s.%(ext)s")
                if (audioOnly) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                    request.addOption("--audio-quality", "0")
                } else {
                    request.addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best")
                    request.addOption("--merge-output-format", "mp4")
                }

                YoutubeDL.getInstance().execute(request) { progress, _, _ ->
                    runOnUiThread { statusText.text = "Downloading: ${progress.toInt()}%" }
                }
                runOnUiThread { statusText.text = "Done! Saved in Downloads/MediaSaver" }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Error: ${e.message}" }
            }
        }
    }
}
