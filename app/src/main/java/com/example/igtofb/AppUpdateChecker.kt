package com.example.igtofb

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

object AppUpdateChecker {
    private val client = OkHttpClient()

    fun check(activity: Activity, githubOwner: String, githubRepo: String) {
        Thread {
            try {
                val apiUrl = Uri.Builder()
                    .scheme("https")
                    .authority("api." + "github.com")
                    .appendEncodedPath("repos/$githubOwner/$githubRepo/releases/latest")
                    .build()
                    .toString()

                val req = Request.Builder()
                    .url(apiUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "ai-automation-android")
                    .build()

                val release = client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@Thread
                    JSONObject(res.body?.string().orEmpty())
                }

                val latestTag = release.optString("tag_name").removePrefix("v").trim()
                val installed = activity.packageManager
                    .getPackageInfo(activity.packageName, 0)
                    .versionName
                    .orEmpty()
                    .removePrefix("v")
                    .trim()

                if (latestTag.isBlank() || !isNewer(latestTag, installed)) return@Thread

                val fallbackPage = Uri.Builder()
                    .scheme("https")
                    .authority("github.com")
                    .appendEncodedPath("$githubOwner/$githubRepo/releases/latest")
                    .build()
                    .toString()

                var downloadUrl = release.optString("html_url").ifBlank { fallbackPage }
                val assets = release.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk")) {
                            downloadUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }

                val notes = release.optString("body").trim().take(300)
                val bodyText = buildString {
                    if (notes.isNotBlank()) append("$notes\n\n")
                    append("ডাউনলোড লিংক:\n$downloadUrl")
                }

                showUpdateNotification(activity, latestTag, downloadUrl)

                activity.runOnUiThread {
                    if (activity.isFinishing) return@runOnUiThread
                    AlertDialog.Builder(activity)
                        .setTitle("নতুন আপডেট এসেছে (v$latestTag)")
                        .setMessage(bodyText)
                        .setCancelable(false)
                        .setPositiveButton("ডাউনলোড করুন") { _, _ ->
                            activity.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                            )
                        }
                        .setNegativeButton("পরে", null)
                        .show()
                }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun showUpdateNotification(activity: Activity, version: String, url: String) {
        val channelId = "app_updates"
        val nm = activity.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "App Updates",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val pi = PendingIntent.getActivity(
            activity,
            909,
            Intent(Intent.ACTION_VIEW, Uri.parse(url)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(activity, channelId)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("নতুন আপডেট এসেছে (v$version)")
            .setContentText("সরাসরি APK ডাউনলোড করতে ট্যাপ করুন")
            .setContentIntent(pi)
            .addAction(0, "ডাউনলোড", pi)
            .setAutoCancel(true)
            .build()
        nm.notify(909, notif)
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }
}
