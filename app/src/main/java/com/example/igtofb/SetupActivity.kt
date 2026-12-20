package com.example.igtofb

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.yausername.youtubedl_android.YoutubeDL
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SetupActivity : Activity() {
    private val client = OkHttpClient()
    private val cookiePickerCode = 401
    private val fetchedPages = mutableListOf<Triple<String, String, String>>()
    private lateinit var pageIdInput: EditText
    private lateinit var pageTokenInput: EditText
    private lateinit var groqKeyInput: EditText
    private lateinit var pageSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var clipboardBtn: Button
    private var detectedClipboardUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
        CacheCleanupWorker.schedule(applicationContext)
        AppUpdateChecker.check(this, "esroman299", "ig-to-fb-auto-poster")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 56, 44, 56)
        }
        val heading = TextView(this).apply { text = "IG to FB Auto Poster"; textSize = 20f }
        statusText = TextView(this).apply { text = "নিজের Facebook Token ও Groq API Key বসান" }
        clipboardBtn = Button(this).apply {
            visibility = View.GONE
            setOnClickListener {
                val url = detectedClipboardUrl ?: return@setOnClickListener
                if (!UserConfig.isReady(this@SetupActivity)) {
                    statusText.text = "আগে সেটিংস সেভ করুন"
                    return@setOnClickListener
                }
                val net = if (UserConfig.isWifiOnly(this@SetupActivity)) NetworkType.UNMETERED else NetworkType.CONNECTED
                val req = OneTimeWorkRequestBuilder<ReelUploadWorker>()
                    .setInputData(workDataOf("mode" to "prepare", "ig_url" to url))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(net).build())
                    .build()
                WorkManager.getInstance(this@SetupActivity)
                    .enqueueUniqueWork("ig_serial_queue", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
                statusText.text = "ক্লিপবোর্ড লিংক কিউতে পাঠানো হয়েছে"
                visibility = View.GONE
            }
        }
        pageTokenInput = EditText(this).apply {
            hint = "Facebook User বা Page Access Token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(UserConfig.getPageToken(this@SetupActivity))
        }
        val loadPagesBtn = Button(this).apply {
            text = "টোকেন থেকে পেজগুলো লোড করুন"
            setOnClickListener { fetchFacebookPages(pageTokenInput.text.toString().trim()) }
        }
        pageSpinner = Spinner(this).apply {
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val chosen = fetchedPages.getOrNull(pos) ?: return
                    pageIdInput.setText(chosen.second)
                    if (chosen.third.isNotBlank()) pageTokenInput.setText(chosen.third)
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }
        pageIdInput = EditText(this).apply {
            hint = "Facebook Page ID"
            setText(UserConfig.getPageId(this@SetupActivity))
        }
        groqKeyInput = EditText(this).apply {
            hint = "Groq AI API Key (gsk_...)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(UserConfig.getGroqKey(this@SetupActivity))
        }here
val langCodes = arrayOf("bn", "en", "banglish")
        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@SetupActivity, android.R.layout.simple_spinner_dropdown_item, arrayOf("বাংলা", "English", "Banglish"))
            val idx = langCodes.indexOf(UserConfig.getCaptionLang(this@SetupActivity))
            if (idx >= 0) setSelection(idx)
        }
        val footerInput = EditText(this).apply {
            hint = "স্থায়ী হ্যাশট্যাগ ও ক্রেডিট (যেমন: #reels @YourPage)"
            setText(UserConfig.getCustomFooter(this@SetupActivity))
        }
        val firstCommentInput = EditText(this).apply {
            hint = "পোস্টের পর অটো প্রথম কমেন্ট (ঐচ্ছিক)"
            setText(UserConfig.getFirstComment(this@SetupActivity))
        }
        val wifiCheck = CheckBox(this).apply {
            text = "শুধু Wi-Fi থাকলে আপলোড করবে"
            isChecked = UserConfig.isWifiOnly(this@SetupActivity)
        }
        val askCheck = CheckBox(this).apply {
            text = "পোস্ট করার আগে নোটিফিকেশনে অনুমোদন চাইবে"
            isChecked = UserConfig.shouldAskBeforePost(this@SetupActivity)
        }
        val saveBtn = Button(this).apply {
            text = "সেভ করুন"
            setOnClickListener {
                val pid = pageIdInput.text.toString().trim()
                val token = pageTokenInput.text.toString().trim()
                val groq = groqKeyInput.text.toString().trim()
                if (pid.isBlank() || token.isBlank() || groq.isBlank()) {
                    Toast.makeText(this@SetupActivity, "Page ID, Token ও Groq Key দিন", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                UserConfig.save(this@SetupActivity, pid, token, groq, wifiCheck.isChecked, langCodes[langSpinner.selectedItemPosition])
                UserConfig.saveFooterSettings(this@SetupActivity, footerInput.text.toString(), askCheck.isChecked)
                UserConfig.saveFirstComment(this@SetupActivity, firstCommentInput.text.toString())
                statusText.text = "সেভ হয়েছে! এখন Instagram থেকে ভিডিও শেয়ার করুন।"
            }
        }
        val testBtn = Button(this).apply {
            text = "API ও টোকেন মেয়াদ টেস্ট করুন"
            setOnClickListener {
                testConnections(pageIdInput.text.toString().trim(), pageTokenInput.text.toString().trim(), groqKeyInput.text.toString().trim())
            }
        }
        val cookieBtn = Button(this).apply {
            text = "Instagram cookies.txt ইমপোর্ট করুন"
            setOnClickListener {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "text/*"
                }, cookiePickerCode)
            }
        }
        val ytdlpBtn = Button(this).apply {
            text = "yt-dlp ইঞ্জিন আপডেট করুন"
            setOnClickListener {
                statusText.text = "yt-dlp আপডেট হচ্ছে..."
                Thread {
                    val msg = try {
                        YoutubeDL.getInstance().init(applicationContext)
                        "yt-dlp আপডেট: ${YoutubeDL.getInstance().updateYoutubeDL(applicationContext)}"
                    } catch (e: Exception) {
                        "ব্যর্থ: ${e.message}"
                    }
                    runOnUiThread { statusText.text = msg }
                }.start()
            }
        }
        val batteryBtn = Button(this).apply {
            text = "ব্যাটারি অপটিমাইজেশন বন্ধ করুন"
            setOnClickListener {
                val pm = getSystemService(PowerManager::class.java)
                val i = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !pm.isIgnoringBatteryOptimizations(packageName)) {
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                } else {
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                }
                startActivity(i)
            }
        }
        val historyBtn = Button(this).apply {
            text = "লোকাল পোস্ট হিস্ট্রি দেখুন"
            setOnClickListener { startActivity(Intent(this@SetupActivity, HistoryActivity::class.java)) }
        }
        listOf(
            heading, statusText, clipboardBtn, pageTokenInput, loadPagesBtn, pageSpinner,
            pageIdInput, groqKeyInput, langSpinner, footerInput, firstCommentInput,
            wifiCheck, askCheck, saveBtn, testBtn, cookieBtn, ytdlpBtn, batteryBtn, historyBtn
        ).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        val copied = getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        val match = Regex("""https?://(?:www\.)?instagram\.com/(?:reel|reels|p|tv)/[A-Za-z0-9_-]+[^\s]*""").find(copied)?.value
        detectedClipboardUrl = match
        clipboardBtn.visibility = if (match != null) View.VISIBLE else View.GONE
        if (match != null) clipboardBtn.text = "কপি করা Instagram লিংক পোস্ট করুন"
    }

    private fun fetchFacebookPages(token: String) {
        if (token.isBlank()) { statusText.text = "আগে Facebook Token বসান"; return }
        statusText.text = "পেজের তালিকা আনা হচ্ছে..."
        Thread {
            val enc = Uri.encode(token)
            val url = "https://facebook.com"
            val list = try {
                client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val arr = JSONObject(res.body?.string().orEmpty()).getJSONArray("data")
                    List(arr.length()) { i ->
                        val o = arr.getJSONObject(i)
                        Triple(o.getString("name"), o.getString("id"), o.optString("access_token"))
                    }
                }
            } catch (_: Exception) { null }
            runOnUiThread {
                if (list.isNullOrEmpty()) { statusText.text = "পেজ পাওয়া যায়নি"; return@runOnUiThread }
                fetchedPages.clear()
                fetchedPages.addAll(list)
                pageSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, list.map { "${it.first} (${it.second})" })
                statusText.text = "${list.size}টি পেজ লোড হয়েছে"
            }
        }.start()
    }

    private fun testConnections(pageId: String, token: String, groqKey: String) {
        statusText.text = "সংযোগ পরীক্ষা হচ্ছে..."
        Thread {
            val enc = Uri.encode(token)
            val fbOk = runCatching {
                val url = "https://facebook.com"
                client.newCall(Request.Builder().url(url).build()).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            val groqOk = runCatching {
                val req = Request.Builder()
                    .url("https://groq.com")
                    .header("Authorization", "Bearer $groqKey")
                    .build()
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            val expiry = runCatching {
                val url = "https://facebook.com"
                client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    val exp = JSONObject(res.body?.string().orEmpty()).optJSONObject("data")?.optLong("expires_at", -1L) ?: -1L
                    if (exp == 0L) "নেভার এক্সপায়ার" else if (exp > 0L) SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exp * 1000L)) else "অজানা"
                }
            }.getOrDefault("অজানা")
            runOnUiThread {
                statusText.text = "FB: ${if (fbOk) "সঠিক" else "ব্যর্থ"} (মেয়াদ: $expiry) | Groq: ${if (groqOk) "সঠিক" else "ব্যর্থ"}"
            }
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == cookiePickerCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val target = File(filesDir, "cookies.txt")
            contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
            statusText.text = "cookies.txt সেভ হয়েছে (${target.length()} bytes)"
        }
    }
}
