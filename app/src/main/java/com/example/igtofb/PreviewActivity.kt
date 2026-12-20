package com.example.igtofb

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import android.widget.VideoView
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class PreviewActivity : Activity() {
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val jobId = intent.getStringExtra("job_id") ?: run {
            finish()
            return
        }

        val pendingDir = File(filesDir, "pending")
        val videoFile = File(pendingDir, "$jobId.mp4")
        val captionFile = File(pendingDir, "$jobId.txt")
        val metaFile = File(pendingDir, "$jobId.meta")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 40, 36, 40)
        }

        val videoView = VideoView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                720
            )
            if (videoFile.exists()) {
                setVideoURI(Uri.fromFile(videoFile))
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    start()
                }
            }
        }

        val captionInput = EditText(this).apply {
            minLines = 4
            setText(
                if (captionFile.exists()) captionFile.readText(Charsets.UTF_8) else ""
            )
        }

        val regenBtn = Button(this).apply {
            text = "নতুন ক্যাপশন বানান (Regenerate)"
            setOnClickListener {
                val contextHint = if (metaFile.exists()) {
                    metaFile.readText(Charsets.UTF_8)
                } else {
                    captionInput.text.toString()
                }
                isEnabled = false
                text = "তৈরি হচ্ছে..."
                regenerateCaption(contextHint) { fresh ->
                    runOnUiThread {
                        isEnabled = true
                        text = "নতুন ক্যাপশন বানান (Regenerate)"
                        if (fresh != null) {
                            val footer = UserConfig.getCustomFooter(this@PreviewActivity)
                            val merged = if (footer.isNotBlank()) "$fresh\n\n$footer" else fresh
                            captionInput.setText(merged)
                            captionFile.writeText(merged, Charsets.UTF_8)
                        } else {
                            Toast.makeText(
                                this@PreviewActivity,
                                "ক্যাপশন তৈরি করা যায়নি",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
        }

        val postBtn = Button(this).apply {
            text = "Facebook পেজে Post করুন"
            setOnClickListener {
                captionFile.parentFile?.mkdirs()
                captionFile.writeText(captionInput.text.toString().trim(), Charsets.UTF_8)
                val netType = if (UserConfig.isWifiOnly(this@PreviewActivity)) {
                    NetworkType.UNMETERED
                } else {
                    NetworkType.CONNECTED
                }
                val work = OneTimeWorkRequestBuilder<ReelUploadWorker>()
                    .setInputData(workDataOf("mode" to "publish", "job_id" to jobId))
                    .setConstraints(
                        Constraints.Builder().setRequiredNetworkType(netType).build()
                    )
                    .build()
                WorkManager.getInstance(this@PreviewActivity).enqueue(work)
                Toast.makeText(this@PreviewActivity, "আপলোড শুরু হয়েছে", Toast.LENGTH_SHORT).show()
                finish()
            }
        }

        val cancelBtn = Button(this).apply {
            text = "বাতিল ও ফাইল মুছুন (Cancel)"
            setOnClickListener {
                videoFile.delete()
                captionFile.delete()
                metaFile.delete()
                finish()
            }
        }

        listOf(videoView, captionInput, regenBtn, postBtn, cancelBtn)
            .forEach { root.addView(it) }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun regenerateCaption(sourceContext: String, onDone: (String?) -> Unit) {
        Thread {
            val groqKey = UserConfig.getGroqKey(this)
            val prompt = "আগের চেয়ে ভিন্ন, আকর্ষণীয় ও স্বাভাবিক ভঙ্গিতে ফেসবুক Reel-এর জন্য " +
                "একটি নতুন বাংলা টাইটেল ও ছোট ক্যাপশন লিখে দাও। শুধু চূড়ান্ত টেক্সট দাও:\n\n$sourceContext"
            val payload = JSONObject()
                .put("model", "llama-3.3-70b-versatile")
                .put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
                )
                .put("temperature", 0.9)

            val result = try {
                val req = Request.Builder()
                    .url("https://groq.com")
                    .header("Authorization", "Bearer $groqKey")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    JSONObject(res.body?.string().orEmpty())
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                        .trim()
                }
            } catch (_: Exception) {
                null
            }
            onDone(result)
        }.start()
    }
}
