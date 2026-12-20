package com.example.igtofb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class ReelUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result {
        val mode = inputData.getString("mode") ?: "prepare"
        return if (mode == "publish") {
            val jobId = inputData.getString("job_id") ?: return Result.failure()
            runPublishStage(jobId)
        } else {
            val igUrl = inputData.getString("ig_url") ?: return Result.failure()
            runPrepareStage(igUrl)
        }
    }

    private suspend fun runPrepareStage(igUrl: String): Result {
        val igKey = LocalHistoryStore.normalizeInstagramKey(igUrl)
        if (LocalHistoryStore.isDuplicate(applicationContext, igKey)) {
            LocalHistoryStore.record(applicationContext, igKey, "ডুপ্লিকেট স্কিপ হয়েছে", "SKIPPED", igUrl)
            return Result.success()
        }
        if (!MediaGuard.hasEnoughStorage(applicationContext)) {
            LocalHistoryStore.record(applicationContext, igKey, "ফোনে ৫০০ MB-এর কম জায়গা", "FAILED", igUrl)
            return Result.failure()
        }

        setForeground(createForegroundInfo("ভিডিও ও ক্যাপশন তৈরি হচ্ছে..."))
        val pendingDir = File(applicationContext.filesDir, "pending").apply { mkdirs() }
        val jobId = System.currentTimeMillis().toString()
        val videoFile = File(pendingDir, "$jobId.mp4")
        val captionFile = File(pendingDir, "$jobId.txt")
        val metaFile = File(pendingDir, "$jobId.meta")
        val audioFile = File(applicationContext.cacheDir, "$jobId.mp3")

        return try {
            YoutubeDL.getInstance().init(applicationContext)
            FFmpeg.getInstance().init(applicationContext)

            val dlReq = YoutubeDLRequest(igUrl).apply {
                addOption("-f", "bv*+ba/b")
                addOption("--merge-output-format", "mp4")
                addOption("-o", videoFile.absolutePath)
                val cookieFile = File(applicationContext.filesDir, "cookies.txt")
                if (cookieFile.exists()) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
            }
            YoutubeDL.getInstance().execute(dlReq)

            val ffmpegBin = File(applicationContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            ProcessBuilder(
                ffmpegBin.absolutePath, "-y",
                "-i", videoFile.absolutePath,
                "-vn", "-ar", "16000", "-ac", "1", "-b:a", "32k",
                audioFile.absolutePath
            ).start().waitFor()

            val durationSec = MediaGuard.getDurationSeconds(videoFile)
            val transcript = if (audioFile.exists()) transcribeAudio(audioFile) else ""
            val sourceContext = if (transcript.isNotBlank()) {
                "ভিডিওর কথার ট্রান্সক্রিপ্ট:\n$transcript"
            } else {
                "এই ভিডিওতে কোনো কথাবার্তা নেই (দৈর্ঘ্য প্রায় $durationSec সেকেন্ড)। একটি আকর্ষণীয় শর্ট ভিডিও।"
            }
            metaFile.writeText("$igKey\n$igUrl\n$sourceContext", Charsets.UTF_8)

            val aiCaption = generateCaption(sourceContext)
            val footer = UserConfig.getCustomFooter(applicationContext)
            val finalCaption = if (footer.isNotBlank()) "$aiCaption\n\n$footer" else aiCaption
            captionFile.writeText(finalCaption, Charsets.UTF_8)

            if (UserConfig.shouldAskBeforePost(applicationContext)) {
                showApprovalNotification(jobId, finalCaption)
                Result.success()
            } else {
                runPublishStage(jobId)
            }
        } catch (e: Exception) {
            videoFile.delete()
            captionFile.delete()
            metaFile.delete()
            if (runAttemptCount < 2) {
                Result.retry()
            } else {
                LocalHistoryStore.record(applicationContext, igKey, "প্রসেস ব্যর্থ: ${e.message}", "FAILED", igUrl)
                Result.failure()
            }
        } finally {
            if (audioFile.exists()) audioFile.delete()
        }
    }

    private suspend fun runPublishStage(jobId: String): Result {
        setForeground(createForegroundInfo("Facebook পেজে আপলোড হচ্ছে..."))
        val pendingDir = File(applicationContext.filesDir, "pending")
        val videoFile = File(pendingDir, "$jobId.mp4")
        val captionFile = File(pendingDir, "$jobId.txt")
        val metaFile = File(pendingDir, "$jobId.meta")
        if (!videoFile.exists()) return Result.failure()

        val caption = if (captionFile.exists()) captionFile.readText(Charsets.UTF_8) else ""
        val metaLines = if (metaFile.exists()) metaFile.readLines(Charsets.UTF_8) else emptyList()
        val igKey = metaLines.getOrNull(0).orEmpty().ifBlank { jobId }
        val igUrl = metaLines.getOrNull(1).orEmpty()

        return try {
            val videoId = uploadAuto(videoFile, caption)
            postFirstCommentIfConfigured(videoId)
            LocalHistoryStore.record(applicationContext, igKey, caption, "POSTED", igUrl)
            PostResultNotifier.showPublished(applicationContext, videoId, caption)
            videoFile.delete()
            captionFile.delete()
            metaFile.delete()
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 2) {
                Result.retry()
            } else {
                LocalHistoryStore.record(applicationContext, igKey, caption.ifBlank { "আপলোড ব্যর্থ" }, "FAILED", igUrl)
                Result.failure()
            }
        }
    }
    private fun showApprovalNotification(jobId: String, caption: String) {
        val channelId = "reel_approval"
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Reel Approval", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val notifId = jobId.hashCode() and 0x7fffffff
        val immutableFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val mutableFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE

        val previewIntent = Intent(applicationContext, PreviewActivity::class.java).apply {
            putExtra("job_id", jobId)
        }
        val previewPi = PendingIntent.getActivity(applicationContext, notifId + 3, previewIntent, immutableFlags)

        val postIntent = Intent(applicationContext, PostActionReceiver::class.java).apply {
            action = PostActionReceiver.ACTION_POST
            putExtra("job_id", jobId)
            putExtra("notif_id", notifId)
        }
        val cancelIntent = Intent(applicationContext, PostActionReceiver::class.java).apply {
            action = PostActionReceiver.ACTION_CANCEL
            putExtra("job_id", jobId)
            putExtra("notif_id", notifId)
        }
        val editIntent = Intent(applicationContext, PostActionReceiver::class.java).apply {
            action = PostActionReceiver.ACTION_EDIT_AND_POST
            putExtra("job_id", jobId)
            putExtra("notif_id", notifId)
        }

        val remoteInput = RemoteInput.Builder("key_edited_caption")
            .setLabel("নতুন টাইটেল বা ক্যাপশন লিখুন")
            .build()
        val editPi = PendingIntent.getBroadcast(applicationContext, notifId + 2, editIntent, mutableFlags)
        val editAction = NotificationCompat.Action.Builder(0, "Edit", editPi)
            .addRemoteInput(remoteInput)
            .build()

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("পোস্ট করার জন্য প্রস্তুত (প্রিভিউ দেখতে ট্যাপ করুন)")
            .setContentText(caption.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(caption))
            .setContentIntent(previewPi)
            .setAutoCancel(true)
            .addAction(0, "Post", PendingIntent.getBroadcast(applicationContext, notifId, postIntent, immutableFlags))
            .addAction(editAction)
            .addAction(0, "Cancel", PendingIntent.getBroadcast(applicationContext, notifId + 1, cancelIntent, immutableFlags))
            .build()

        nm.notify(notifId, notification)
    }

    private fun transcribeAudio(audioFile: File): String {
        val groqKey = UserConfig.getGroqKey(applicationContext)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart(
                "file",
                audioFile.name,
                audioFile.asRequestBody("audio/mpeg".toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("https://groq.com")
            .header("Authorization", "Bearer $groqKey")
            .post(body)
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return ""
            return JSONObject(res.body?.string().orEmpty()).optString("text").trim()
        }
    }

    private fun generateCaption(sourceContext: String): String {
        val groqKey = UserConfig.getGroqKey(applicationContext)
        val langText = when (UserConfig.getCaptionLang(applicationContext)) {
            "en" -> "ইংরেজিতে"
            "banglish" -> "Banglish-এ"
            else -> "বাংলায়"
        }
        val prompt = "নিচের তথ্যের সাথে মিলিয়ে ফেসবুক Reel-এর জন্য $langText একটি আকর্ষণীয় টাইটেল " +
            "ও ছোট ক্যাপশন লিখে দাও। শুধু চূড়ান্ত টেক্সট দাও:\n\n$sourceContext"

        val json = JSONObject()
            .put("model", "llama-3.3-70b-versatile")
            .put(
                "messages",
                JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
            )
            .put("temperature", 0.7)

        val req = Request.Builder()
            .url("https://groq.com")
            .header("Authorization", "Bearer $groqKey")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return "নতুন রিল ভিডিও"
            return JSONObject(res.body?.string().orEmpty())
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
        }
    }

    private fun uploadAuto(videoFile: File, caption: String): String {
        val version = "v26.0"
        val pageId = UserConfig.getPageId(applicationContext)
        val token = UserConfig.getPageToken(applicationContext)

        if (MediaGuard.getDurationSeconds(videoFile) > 90L) {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("description", caption)
                .addFormDataPart("published", "true")
                .addFormDataPart("access_token", token)
                .addFormDataPart(
                    "source",
                    videoFile.name,
                    videoFile.asRequestBody("video/mp4".toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("https://facebook.com")
                .post(body)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Video upload failed: ${res.code}")
                return JSONObject(res.body?.string().orEmpty()).getString("id")
            }
        }

        val reelsUrl = "https://facebook.com"
        val startBody = FormBody.Builder()
            .add("upload_phase", "start")
            .add("access_token", token)
            .build()
        val videoId = client.newCall(
            Request.Builder().url(reelsUrl).post(startBody).build()
        ).execute().use { res ->
            if (!res.isSuccessful) error("Start failed: ${res.code}")
            JSONObject(res.body?.string().orEmpty()).getString("video_id")
        }

        val uploadReq = Request.Builder()
            .url("https://facebook.com")
            .header("Authorization", "OAuth $token")
            .header("offset", "0")
            .header("file_size", videoFile.length().toString())
            .post(videoFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()
        client.newCall(uploadReq).execute().use { res ->
            if (!res.isSuccessful) error("Upload failed: ${res.code}")
        }

        val finishBody = FormBody.Builder()
            .add("upload_phase", "finish")
            .add("video_id", videoId)
            .add("video_state", "PUBLISHED")
            .add("description", caption)
            .add("access_token", token)
            .build()
        client.newCall(
            Request.Builder().url(reelsUrl).post(finishBody).build()
        ).execute().use { res ->
            if (!res.isSuccessful) error("Finish failed: ${res.code}")
        }
        return videoId
    }

    private fun postFirstCommentIfConfigured(videoId: String) {
        val comment = UserConfig.getFirstComment(applicationContext)
        val token = UserConfig.getPageToken(applicationContext)
        if (comment.isBlank() || token.isBlank()) return

        val body = FormBody.Builder()
            .add("message", comment)
            .add("access_token", token)
            .build()
        val req = Request.Builder()
            .url("https://facebook.com")
            .post(body)
            .build()
        try {
            client.newCall(req).execute().close()
        } catch (_: Exception) {
        }
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val channelId = "reel_uploader"
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Reel Uploader", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle("IG to FB Auto Poster")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .build()
        return ForegroundInfo(101, notif)
    }
}
