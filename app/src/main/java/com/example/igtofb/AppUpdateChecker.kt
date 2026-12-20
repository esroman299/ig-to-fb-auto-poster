package com.example.igtofb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

object AppUpdateChecker {
    private val client = OkHttpClient()

    fun check(activity: Activity, githubOwner: String, githubRepo: String) {
        Thread {
            try {
                val url = "https://github.com"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "ig-to-fb-android")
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

                val assets = release.optJSONArray("assets")
                var downloadUrl = release.optString("html_url")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk")) {
                            downloadUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }
                val notes = release.optString("body").take(350)

                activity.runOnUiThread {
                    if (activity.isFinishing) return@runOnUiThread
                    AlertDialog.Builder(activity)
                        .setTitle("নতুন আপডেট পাওয়া গেছে (v$latestTag)")
                        .setMessage(notes.ifBlank { "নতুন ভার্সন ডাউনলোড করতে নিচের বাটনে চাপুন।" })
                        .setPositiveButton("ডাউনলোড") { _, _ ->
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
