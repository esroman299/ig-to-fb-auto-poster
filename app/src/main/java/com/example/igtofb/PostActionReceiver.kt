package com.example.igtofb

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File

class PostActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val jobId = intent.getStringExtra("job_id") ?: return
        val notifId = intent.getIntExtra("notif_id", 200)
        context.getSystemService(NotificationManager::class.java).cancel(notifId)

        val pendingDir = File(context.filesDir, "pending")
        val videoFile = File(pendingDir, "$jobId.mp4")
        val captionFile = File(pendingDir, "$jobId.txt")
        val metaFile = File(pendingDir, "$jobId.meta")

        when (intent.action) {
            ACTION_EDIT_AND_POST -> {
                val reply = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence("key_edited_caption")
                    ?.toString()
                    ?.trim()
                    .orEmpty()
                if (reply.isNotBlank()) {
                    val footer = UserConfig.getCustomFooter(context)
                    val merged = if (footer.isNotBlank()) "$reply\n\n$footer" else reply
                    captionFile.parentFile?.mkdirs()
                    captionFile.writeText(merged, Charsets.UTF_8)
                }
                enqueuePublish(context, jobId)
            }

            ACTION_POST -> enqueuePublish(context, jobId)

            ACTION_CANCEL -> {
                videoFile.delete()
                captionFile.delete()
                metaFile.delete()
            }
        }
    }

    private fun enqueuePublish(context: Context, jobId: String) {
        val netType = if (UserConfig.isWifiOnly(context)) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }
        val publishWork = OneTimeWorkRequestBuilder<ReelUploadWorker>()
            .setInputData(workDataOf("mode" to "publish", "job_id" to jobId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(netType).build())
            .build()
        WorkManager.getInstance(context).enqueue(publishWork)
    }

    companion object {
        const val ACTION_POST = "com.example.igtofb.ACTION_POST"
        const val ACTION_CANCEL = "com.example.igtofb.ACTION_CANCEL"
        const val ACTION_EDIT_AND_POST = "com.example.igtofb.ACTION_EDIT_AND_POST"
    }
}
