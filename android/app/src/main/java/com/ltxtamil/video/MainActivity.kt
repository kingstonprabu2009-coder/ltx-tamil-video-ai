package com.ltxtamil.video

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.ScrollView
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
    private lateinit var status: TextView
    private lateinit var imageLabel: TextView
    private lateinit var preview: ImageView
    private lateinit var emptyPreview: View
    private lateinit var createButton: Button
    private lateinit var videoView: VideoView
    private lateinit var durationButtons: List<TextView>
    private var durationSeconds = 10
    private var selectedImage: Uri? = null

    private val ink = Color.rgb(10, 13, 18)
    private val panel = Color.rgb(19, 24, 32)
    private val panelRaised = Color.rgb(25, 31, 41)
    private val muted = Color.rgb(143, 155, 171)
    private val cyan = Color.rgb(93, 220, 238)
    private val white = Color.rgb(239, 245, 250)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        window.decorView.systemUiVisibility = 0
        buildScreen()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(30))
            setBackgroundColor(ink)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "LTX  /  MOTION LAB"
            textSize = 12f
            letterSpacing = 0.16f
            setTextColor(cyan)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("SELF-HOSTED", cyan))
        content.addView(top)

        val headline = TextView(this).apply {
            text = "Make stills\nmove."
            textSize = 34f
            setLineSpacing(0f, 0.98f)
            setTextColor(white)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setPadding(0, dp(28), 0, dp(5))
        }
        content.addView(headline)
        content.addView(bodyText("Image-to-video studio  ·  Powered by LTX-2.5", 13f))

        sectionTitle(content, "01", "SOURCE IMAGE")
        val previewCard = FrameLayout(this).apply {
            background = rounded(panel, 20)
            clipToOutline = true
        }
        preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        previewCard.addView(preview, FrameLayout.LayoutParams(-1, dp(210)))
        val emptyState = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        emptyState.addView(TextView(this).apply {
            text = "＋"
            textSize = 38f
            setTextColor(cyan)
            gravity = Gravity.CENTER
        })
        emptyState.addView(TextView(this).apply {
            text = "Drop your first frame"
            textSize = 16f
            setTextColor(white)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
        })
        emptyState.addView(TextView(this).apply {
            text = "JPG · PNG · WEBP"
            textSize = 11f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, 0)
        })
        previewCard.addView(emptyState, FrameLayout.LayoutParams(-1, dp(210)))
        emptyPreview = emptyState
        imageLabel = TextView(this).apply {
            text = "No image selected"
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(2), dp(9), 0, dp(8))
        }
        content.addView(previewCard, LinearLayout.LayoutParams(-1, dp(210)))
        content.addView(imageLabel)
        val choose = actionButton("Choose image", false)
        choose.setOnClickListener { chooseImage() }
        content.addView(choose, LinearLayout.LayoutParams(-1, dp(48)))

        sectionTitle(content, "02", "MOTION DIRECTION")
        motionPrompt = EditText(this).apply {
            hint = "Describe the camera movement, subject motion and atmosphere…"
            setHintTextColor(Color.rgb(105, 118, 135))
            setTextColor(white)
            textSize = 14f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 4
            maxLines = 6
            gravity = Gravity.TOP
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = rounded(panelRaised, 14, Color.rgb(43, 53, 67), dp(1))
        }
        content.addView(motionPrompt, LinearLayout.LayoutParams(-1, dp(126)))

        sectionTitle(content, "03", "CLIP LENGTH")
        val durationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        durationButtons = listOf(10, 15, 20).map { seconds ->
            val chip = TextView(this).apply {
                text = "$seconds sec"
                gravity = Gravity.CENTER
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(13), dp(12), dp(13))
                setOnClickListener {
                    durationSeconds = seconds
                    refreshDurationButtons()
                }
            }
            durationRow.addView(chip, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                if (seconds != 10) marginStart = dp(8)
            })
            chip
        }
        content.addView(durationRow)
        refreshDurationButtons()

        sectionTitle(content, "04", "RENDER")
        createButton = actionButton("Generate video  →", true).apply {
            setOnClickListener { submitJob() }
        }
        content.addView(createButton, LinearLayout.LayoutParams(-1, dp(54)))
        status = TextView(this).apply {
            text = "READY  ·  Connect your Worker and GPU host to render."
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(2), dp(13), dp(2), dp(13))
        }
        content.addView(status)

        val outputLabel = TextView(this).apply {
            text = "OUTPUT PREVIEW"
            textSize = 10f
            letterSpacing = 0.14f
            setTextColor(cyan)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(12), 0, dp(10))
        }
        content.addView(outputLabel)
        videoView = VideoView(this).apply { setBackgroundColor(Color.BLACK) }
        content.addView(videoView, LinearLayout.LayoutParams(-1, dp(220)))

        sectionTitle(content, "ADVANCED", "CONNECTION")
        endpoint = connectionField("Cloudflare Worker URL", "https://your-worker.workers.dev")
        content.addView(endpoint, LinearLayout.LayoutParams(-1, dp(52)))
        apiToken = connectionField("API token · not saved", "")
        apiToken.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        content.addView(apiToken, LinearLayout.LayoutParams(-1, dp(52)))

        val footer = TextView(this).apply {
            text = "LTX-2.5  /  IMAGE-TO-VIDEO ONLY"
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(Color.rgb(83, 96, 113))
            gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, 0)
        }
        content.addView(footer)

        val scroll = ScrollView(this).apply {
            setBackgroundColor(ink)
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        setContentView(scroll)
    }

    private fun sectionTitle(parent: LinearLayout, number: String, title: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(25), 0, dp(11))
        }
        row.addView(TextView(this).apply {
            text = number
            textSize = 10f
            setTextColor(cyan)
            typeface = Typeface.DEFAULT_BOLD
        })
        row.addView(TextView(this).apply {
            text = title
            textSize = 11f
            letterSpacing = 0.12f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(10), 0, 0, 0)
        })
        parent.addView(row)
    }

    private fun bodyText(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(muted)
    }

    private fun pill(value: String, color: Int) = TextView(this).apply {
        text = value
        textSize = 9f
        letterSpacing = 0.1f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(color)
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(Color.rgb(23, 42, 49), 20, Color.rgb(43, 89, 99), dp(1))
    }

    private fun actionButton(label: String, primary: Boolean) = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (primary) ink else white)
        background = rounded(if (primary) cyan else panelRaised, 13, if (primary) cyan else Color.rgb(54, 66, 82), dp(1))
        stateListAnimator = null
    }

    private fun connectionField(hintText: String, value: String) = EditText(this).apply {
        hint = hintText
        setText(value)
        textSize = 12f
        setTextColor(white)
        setHintTextColor(muted)
        setSingleLine(true)
        setPadding(dp(13), 0, dp(13), 0)
        background = rounded(panel, 11, Color.rgb(43, 53, 67), dp(1))
    }

    private fun rounded(color: Int, radius: Int, strokeColor: Int? = null, strokeWidth: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (strokeColor != null && strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }

    private fun refreshDurationButtons() {
        durationButtons.forEachIndexed { index, chip ->
            val seconds = listOf(10, 15, 20)[index]
            val selected = seconds == durationSeconds
            chip.setTextColor(if (selected) ink else muted)
            chip.background = rounded(
                if (selected) cyan else panel,
                12,
                if (selected) cyan else Color.rgb(43, 53, 67),
                dp(1)
            )
        }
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
                // Temporary picker grant remains usable for this session.
            }
            imageLabel.text = uri.lastPathSegment ?: "Image selected"
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                    preview.setImageBitmap(BitmapFactory.decodeStream(input, null, options))
                }
                preview.visibility = View.VISIBLE
                emptyPreview.visibility = View.GONE
            } catch (_: Exception) {
                preview.visibility = View.GONE
                emptyPreview.visibility = View.VISIBLE
            }
        }
    }

    private fun submitJob() {
        val image = selectedImage
        val base = endpoint.text.toString().trim().trimEnd('/')
        val token = apiToken.text.toString().trim()
        val prompt = motionPrompt.text.toString().trim()
        val seconds = durationSeconds

        if (image == null) { showStatus("Choose an image first."); return }
        if (!base.startsWith("https://") || base.contains("your-worker")) { showStatus("Enter your deployed HTTPS Worker URL."); return }
        if (token.isBlank()) { showStatus("Enter the API token."); return }
        if (prompt.isBlank()) { showStatus("Enter a motion prompt."); return }

        createButton.isEnabled = false
        showStatus("UPLOADING  ·  Sending source image…")
        executor.execute {
            try {
                val job = uploadImage(base, token, image, prompt, seconds)
                val jobId = job.optString("job_id")
                if (jobId.isBlank()) throw IOException("API response did not include job_id.")
                pollUntilComplete(base, token, jobId)
                val resultFile = downloadResult(base, token, jobId)
                runOnUiThread {
                    status.text = "COMPLETE  ·  Video ready."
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
                    status.text = "RENDER FAILED  ·  ${error.message ?: "Unknown error"}"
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
            showStatus(if (progress >= 0) "RENDERING  ·  $state  ·  $progress%" else "RENDERING  ·  $state")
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
