package com.abdownloadmanager.android.pages.browser

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.*
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import kotlin.concurrent.thread

/** Video pages (YouTube and others) through yt-dlp. */
class YoutubeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        val link = EditText(this).apply {
            hint = "YouTube link"
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            setText(Regex("https?://\\S+").find(shared)?.value ?: shared)
        }
        val status = TextView(this)
        box.addView(link)
        val buttons = mutableListOf<Button>()
        listOf("1080p" to 1080, "720p" to 720, "480p" to 480, "MP3" to 0).forEach { (title, height) ->
            val button = Button(this).apply { text = title }
            button.setOnClickListener {
                val url = link.text.toString().trim()
                if (!url.startsWith("http")) return@setOnClickListener
                buttons.forEach { it.isEnabled = false }
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                download(url, height, status) { buttons.forEach { it.isEnabled = true } }
            }
            buttons.add(button)
            box.addView(button)
        }
        box.addView(status)
        setContentView(box)
    }

    private fun download(url: String, height: Int, status: TextView, done: () -> Unit) {
        fun say(text: String) = runOnUiThread { status.text = text }
        val app = applicationContext
        thread {
            val dir = File(app.cacheDir, "yt-${System.currentTimeMillis()}").apply { mkdirs() }
            try {
                say("در حال آماده‌سازی…")
                YoutubeDL.getInstance().init(app)
                FFmpeg.getInstance().init(app)
                runCatching { YoutubeDL.getInstance().updateYoutubeDL(app) }
                val request = YoutubeDLRequest(url)
                request.addOption("--no-playlist")
                request.addOption("-o", dir.absolutePath + "/%(title).80s.%(ext)s")
                if (height == 0) {
                    request.addOption("-x")
                    request.addOption("--audio-format", "mp3")
                } else {
                    request.addOption("-f", "bv*[height<=$height]+ba/b[height<=$height]")
                    request.addOption("--merge-output-format", "mp4")
                }
                YoutubeDL.getInstance().execute(request, dir.name) { progress, eta, _ ->
                    say("${progress.coerceAtLeast(0f).toInt()}%  •  ${eta}s")
                }
                dir.listFiles().orEmpty().forEach { save(it) }
                say("✓ در پوشه‌ی Download ذخیره شد")
            } catch (e: Exception) {
                say("خطا: ${e.message}")
            } finally {
                dir.deleteRecursively()
                runOnUiThread(done)
            }
        }
    }

    private fun save(file: File) {
        if (Build.VERSION.SDK_INT < 29) {
            file.copyTo(File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), file.name), overwrite = true)
            return
        }
        val values = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, file.name) }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
        contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
    }
}
