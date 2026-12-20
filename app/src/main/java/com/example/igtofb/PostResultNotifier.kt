package com.example.igtofb

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat

object PostResultNotifier {
    fun showPublished(context: Context, videoId: String, caption: String) {
        val channelId = "reel_published"
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Published Reels",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }

        val reelUrl = "https://facebook.com"
        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(reelUrl))
        val notifId = videoId.hashCode() and 0x7fffffff
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Facebook পেজে পোস্ট হয়েছে")
            .setContentText(caption.lineSequence().firstOrNull().orEmpty())
            .setContentIntent(openPi)
            .addAction(0, "ফেসবুকে দেখুন", openPi)
            .setAutoCancel(true)
            .build()

        nm.notify(notifId, notification)
    }
}
