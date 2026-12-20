package com.example.igtofb

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!UserConfig.isReady(this)) {
            Toast.makeText(this, "আগে Facebook ও Groq সেটআপ সম্পন্ন করুন", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }

        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val links = Regex(
            """https?://(?:www\.)?instagram\.com/(?:reel|reels|p|tv)/[A-Za-z0-9_-]+[^\s]*"""
        ).findAll(sharedText).map { it.value }.distinct().toList()

        if (links.isEmpty()) {
            Toast.makeText(this, "সঠিক Instagram ভিডিও লিংক পাওয়া যায়নি", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val netType = if (UserConfig.isWifiOnly(this)) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(netType)
            .build()

        val wm = WorkManager.getInstance(this)
        for (link in links) {
            val req = OneTimeWorkRequestBuilder<ReelUploadWorker>()
                .setInputData(workDataOf("mode" to "prepare", "ig_url" to link))
                .setConstraints(constraints)
                .build()
            wm.enqueueUniqueWork(
                "ig_serial_queue",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                req
            )
        }

        Toast.makeText(this, "${links.size}টি ভিডিও কিউতে যোগ হয়েছে", Toast.LENGTH_SHORT).show()
        finish()
    }
}
