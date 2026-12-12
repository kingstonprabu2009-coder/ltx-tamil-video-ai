package com.ltxtamil.video

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.VideoView
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var endpoint: EditText
    private lateinit var apiToken: EditText
    private lateinit var motionPrompt: EditText
    private lateinit var duration: Spinner
    private lateinit var status: TextView
    private lateinit var imageLabel: TextView
    private lateinit var createButton: Button
    private lateinit var videoView: VideoView
    private var selectedImage: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        fun label(value: String) {
            content.addView(TextView(this).apply {
                text = value
                textSize = 15f
                setPadding(0, dp(12), 0, dp(5))
            })
        }
        fun field(hintText: String, input: Int = InputType.TYPE_CLASS_TEXT): EditText {
            return EditText(this).apply {
                hint = hintText
                inputType = input
                textSize = 15f
                setSingleLine(input == InputType.TYPE_CLASS_TEXT)
                content.addView(this, LinearLayout.LayoutParams(-1, -2))
            }
        }

        content.addView(TextView(this).apply {
            text = "LTX Tamil Video AI"
            textSize = 25f
        })
        content.addView(TextView(this).apply {
            text = "Image-to-video only · LTX model"
            textSize = 13f
        })

        label("Cloudflare Worker URL")
        endpoint = field("https://your-worker.workers.dev").apply {
            setText("https://YOUR-WORKER.workers.dev")
        }

        label("API token (not saved)")
        apiToken = field("Paste your API token", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        label("Starting image")
        imageLabel = TextView(this).apply { text = "No image selected" }
        content.addView(imageLabel)
        content.addView(Button(this).apply {
            text = "Choose image"
            setOnClickListener { chooseImage() }
        })

        label("Motion prompt")
        motionPrompt = field("Describe how the image should move", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE).apply {
            minLines = 3
            maxLines = 5
            gravity = android.view.Gravity.TOP
            setSingleLine(false)
        }

        label("Clip duration")
        duration = Spinner(this)
        duration.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("10 seconds", "15 seconds", "20 seconds"))
        content.addView(duration, LinearLayout.LayoutParams(-1, -2))

        createButton = Button(this).apply {
            text = "Generate video"
            setOnClickListener { submitJob() }
        }
        content.addView(createButton, LinearLayout.LayoutParams(-1, -2))

        status = TextView(this).apply {
            text = "Ready. Connect a deployed Worker and GPU service to generate."
            textSize = 14f
            setPadding(0, dp(12), 0, dp(12))
        }
        content.addView(status)

        videoView = VideoView(this)
        content.addView(videoView, LinearLayout.LayoutParams(-1, dp(260)))

        val scroll = ScrollView(this)
        scroll.addView(content, ViewGroup.LayoutParams(-1, -2))
        setContentView(scroll)
    }

    private fun chooseImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, PICK_IMAGE)
    }

    @Deprecated("Deprecated by Android; retained for compatibility with the platform picker flow.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            selectedImage = uri
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // The temporary picker grant remains usable for this session.
            }
            imageLabel.text = uri.lastPathSegment ?: "Image selected"
        }
    }

    private fun submitJob() {
        val image = selectedImage
        val base = endpoint.text.toString().trim().trimEnd('/')
        val token = apiToken.text.toString().trim()
        val prompt = motionPrompt.text.toString().trim()
        val seconds = listOf(10, 15, 20)[duration.selectedItemPosition.coerceIn(0, 2)]

        if (image == null) { showStatus("Choose an image first."); return }
        if (!base.startsWith("https://")) { showStatus("Use a valid HTTPS Worker URL."); return }
        if (token.isBlank()) { showStatus("Enter the API token."); return }
        if (prompt.isBlank()) { showStatus("Enter a motion prompt."); return }

        createButton.isEnabled = false
        showStatus("Uploading image…")
        executor.execute {
            try {
                val job = uploadImage(base, token, image, prompt, seconds)
                val jobId = job.optString("job_id")
                if (jobId.isBlank()) throw IOException("API response did not include job_id.")
                pollUntilComplete(base, token, jobId)
                val resultFile = downloadResult(base, token, jobId)
                runOnUiThread {
                    status.text = "Video ready."
                    videoView.setVideoURI(Uri.fromFile(resultFile))
                    videoView.setMediaController(MediaController(this))
                    videoView.setOnPreparedListener { player ->
                        player.isLooping = true
                        videoView.start()
                    }
                    createButton.isEnabled = true
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Generation unavailable: ${error.message ?: "Unknown error"}"
                    createButton.isEnabled = true
                }
            }
        }
    }

    private fun uploadImage(base: String, token: String, uri: Uri, prompt: String, seconds: Int): JSONObject {
        val boundary = "----LTXBoundary${UUID.randomUUID()}"
        val connection = (URL("$base/v1/video/jobs").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 30_000
            readTimeout = 120_000
            useCaches = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
        }
        connection.outputStream.use { output ->
            writePart(output, boundary, "motion_prompt", prompt)
            writePart(output, boundary, "duration_seconds", seconds.toString())
            val mime = contentResolver.getType(uri) ?: "image/jpeg"
            output.write("--$boundary\r\n".toByteArray())
            output.write("Content-Disposition: form-data; name=\"image\"; filename=\"source-image\"\r\n".toByteArray())
            output.write("Content-Type: $mime\r\n\r\n".toByteArray())
            contentResolver.openInputStream(uri)?.use { input -> input.copyTo(output) }
                ?: throw IOException("Could not open the selected image.")
            output.write("\r\n--$boundary--\r\n".toByteArray())
        }
        val code = connection.responseCode
        val body = readResponse(connection, code)
        connection.disconnect()
        if (code !in 200..299) throw IOException("HTTP $code: $body")
        return JSONObject(body)
    }

    private fun writePart(output: java.io.OutputStream, boundary: String, name: String, value: String) {
        output.write("--$boundary\r\n".toByteArray())
        output.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
        output.write(value.toByteArray(Charsets.UTF_8))
        output.write("\r\n".toByteArray())
    }

    private fun pollUntilComplete(base: String, token: String, jobId: String) {
        repeat(360) {
            Thread.sleep(5_000)
            val connection = (URL("$base/v1/video/jobs/$jobId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val body = readResponse(connection, code)
            connection.disconnect()
            if (code !in 200..299) throw IOException("Status check HTTP $code: $body")
            val job = JSONObject(body)
            val state = job.optString("status", "unknown")
            val progress = job.optInt("progress", -1)
            showStatus(if (progress >= 0) "Job $state · $progress%" else "Job $state…")
            when (state) {
                "succeeded" -> return
                "failed" -> throw IOException(job.optString("error_code", "Generation failed"))
            }
        }
        throw IOException("Timed out waiting for the video job.")
    }

    private fun downloadResult(base: String, token: String, jobId: String): File {
        val connection = (URL("$base/v1/video/jobs/$jobId/result").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "video/mp4")
        }
        val code = connection.responseCode
        if (code !in 200..299) {
            val body = readResponse(connection, code)
            connection.disconnect()
            throw IOException("Video download HTTP $code: $body")
        }
        val file = File(cacheDir, "ltx-result-$jobId.mp4")
        connection.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
        connection.disconnect()
        if (!file.exists() || file.length() == 0L) throw IOException("The video result was empty.")
        return file
    }

    private fun readResponse(connection: HttpURLConnection, code: Int): String {
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader()?.use { it.readText() } ?: ""
    }

    private fun showStatus(message: String) {
        runOnUiThread { status.text = message }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    companion object { private const val PICK_IMAGE = 1001 }
}
