package com.example.igtofb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.io.File

class BootReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingDir = File(context.filesDir, "pending")
        val videos = pendingDir.listFiles { f -> f.name.endsWith(".mp4") } ?: return
        if (videos.isEmpty()) return

        val channelId = "reel_approval"
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Reel Approval", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        for (video in videos) {
            val jobId = video.nameWithoutExtension
            val captionFile = File(pendingDir, "$jobId.txt")
            val preview = if (captionFile.exists()) {
                captionFile.readText(Charsets.UTF_8).lineSequence().firstOrNull().orEmpty()
            } else {
                "প্রিভিউ দেখতে ট্যাপ করুন"
            }
            val openIntent = Intent(context, PreviewActivity::class.java).apply {
                putExtra("job_id", jobId)
            }
            val notifId = jobId.hashCode() and 0x7fffffff
            val pi = PendingIntent.getActivity(
                context,
                notifId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setContentTitle("অপেক্ষমাণ ভিডিও পোস্ট করতে বাকি আছে")
                .setContentText(preview)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(notifId, notif)
        }
    }
}
