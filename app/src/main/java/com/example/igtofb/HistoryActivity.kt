package com.example.igtofb

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Toast
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val listView = ListView(this)
        setContentView(listView)

        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        val items = LocalHistoryStore.readAll(this)
        val rows = mutableListOf<String>()

        for (i in 0 until items.length()) {
            val obj = items.getJSONObject(i)
            val status = obj.optString("status")
            val title = obj.optString("title")
            val timeStr = fmt.format(Date(obj.optLong("timestamp")))
            val hint = if (status == "FAILED") " (পুনরায় চেষ্টা করতে ট্যাপ করুন)" else ""
            rows.add("[$status] $title$hint\n$timeStr")
        }

        listView.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            rows.ifEmpty { listOf("এখনো কোনো পোস্ট হিস্ট্রি নেই") }
        )

        listView.setOnItemClickListener { _, _, position, _ ->
            val obj = items.optJSONObject(position) ?: return@setOnItemClickListener
            val originalUrl = obj.optString("note")
            if (obj.optString("status") == "FAILED" && originalUrl.startsWith("http")) {
                val retryWork = OneTimeWorkRequestBuilder<ReelUploadWorker>()
                    .setInputData(workDataOf("mode" to "prepare", "ig_url" to originalUrl))
                    .build()
                WorkManager.getInstance(this).enqueue(retryWork)
                Toast.makeText(this, "আবার চেষ্টা করা হচ্ছে...", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
