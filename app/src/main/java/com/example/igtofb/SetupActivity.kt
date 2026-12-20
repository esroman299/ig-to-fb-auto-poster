package com.example.igtofb

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File

class SetupActivity : Activity() {
    private val client = OkHttpClient()
    private val cookiePickerCode = 401
    private val metaAppId = "29784804094520273"
    private val fetchedPages = mutableListOf<Triple<String, String, String>>()
    private lateinit var pageIdInput: EditText
    private lateinit var pageTokenInput: EditText
    private lateinit var groqKeyInput: EditText
    private lateinit var pageSpinner: Spinner
    private lateinit var statusText: TextView

    private fun roundedBg(fillHex: String, strokeHex: String? = null, radiusDp: Float = 16f) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * resources.displayMetrics.density
            setColor(Color.parseColor(fillHex))
            if (strokeHex != null) {
                setStroke((1 * resources.displayMetrics.density).toInt(), Color.parseColor(strokeHex))
            }
        }

    private fun styledInput(hintText: String, secret: Boolean = false): EditText =
        EditText(this).apply {
            hint = hintText
            setHintTextColor(Color.parseColor("#8A94A6"))
            setTextColor(Color.WHITE)
            textSize = 14f
            background = roundedBg("#0F172A", "#334155", 12f)
            setPadding(36, 28, 36, 28)
            if (secret) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 20 }
        }

    private fun styledButton(label: String, bgHex: String, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgHex, null, 12f)
            setPadding(24, 24, 24, 24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
            setOnClickListener { onClick() }
        }

    private fun makeCard(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg("#1E293B", "#334155", 18f)
            setPadding(36, 36, 36, 24)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 28 }
        }

    private fun cardTitle(label: String): TextView =
        TextView(this).apply {
            text = label
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 18)
        }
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
            setBackgroundColor(Color.parseColor("#0B1120"))
            setPadding(36, 48, 36, 64)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 0, 8, 28)
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(128, 128).apply { rightMargin = 24 }
        }
        val titleWrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleWrap.addView(TextView(this).apply {
            text = "AI Automation"
            setTextColor(Color.WHITE)
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
        })
        titleWrap.addView(TextView(this).apply {
            text = "Instagram থেকে Facebook পেজ অটো পোস্টার"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
        })
        header.addView(logo)
        header.addView(titleWrap)
        root.addView(header)

        statusText = TextView(this).apply {
            text = "Facebook লগইন ও Groq API Key সেট করে শুরু করুন"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 13f
            background = roundedBg("#172554", "#2563EB", 12f)
            setPadding(28, 22, 28, 22)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 26 }
        }
        root.addView(statusText)

        val fbCard = makeCard()
        fbCard.addView(cardTitle("১. Facebook অ্যাকাউন্ট ও পেজ সংযোগ"))
        fbCard.addView(styledButton("ব্রাউজারে Facebook লগইন করুন (OAuth)", "#1877F2") {
            val redirect = Uri.Builder()
                .scheme("https")
                .authority("esroman299.github.io")
                .appendEncodedPath("ig-to-fb-auto-poster/oauth.html")
                .build()
                .toString()
            val scope = "pages_show_list,pages_read_engagement,pages_manage_posts"
            val oauthUrl = Uri.Builder()
                .scheme("https")
                .authority("www." + "facebook.com")
                .appendEncodedPath("v26.0/dialog/oauth")
                .appendQueryParameter("client_id", metaAppId)
                .appendQueryParameter("redirect_uri", redirect)
                .appendQueryParameter("scope", scope)
                .appendQueryParameter("response_type", "token")
                .build()
                .toString()
            val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)).apply {
                setPackage("com.android.chrome")
            }
            try {
                startActivity(chromeIntent)
            } catch (_: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(oauthUrl)))
            }
        })
        pageTokenInput = styledInput("", true).apply {
            visibility = View.GONE
            setText(UserConfig.getPageToken(this@SetupActivity))
        }
        pageIdInput = styledInput("Facebook Page ID").apply {
            setText(UserConfig.getPageId(this@SetupActivity))
        }
        pageSpinner = Spinner(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val chosen = fetchedPages.getOrNull(pos) ?: return
                    pageIdInput.setText(chosen.second)
                    if (chosen.third.isNotBlank()) pageTokenInput.setText(chosen.third)
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }
        fbCard.addView(pageTokenInput)
        fbCard.addView(styledButton("আমার Facebook পেজগুলো লোড করুন", "#2563EB") {
            fetchFacebookPages(pageTokenInput.text.toString().trim())
        })
        fbCard.addView(pageSpinner)
        fbCard.addView(pageIdInput)
        root.addView(fbCard)
        val aiCard = makeCard()
        aiCard.addView(cardTitle("২. AI ক্যাপশন ও পোস্ট সেটিংস"))
        groqKeyInput = styledInput("Groq AI API Key (gsk_...)", true).apply {
            setText(UserConfig.getGroqKey(this@SetupActivity))
        }
        val langCodes = arrayOf("bn", "en", "banglish")
        val langSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@SetupActivity,
                android.R.layout.simple_spinner_dropdown_item,
                arrayOf("বাংলা", "English", "Banglish")
            )
            val idx = langCodes.indexOf(UserConfig.getCaptionLang(this@SetupActivity))
            if (idx >= 0) setSelection(idx)
        }
        val footerInput = styledInput("স্থায়ী হ্যাশট্যাগ ও ক্রেডিট (#reels @Page)").apply {
            setText(UserConfig.getCustomFooter(this@SetupActivity))
        }
        val firstCommentInput = styledInput("পোস্টের পর অটো প্রথম কমেন্ট (ঐচ্ছিক)").apply {
            setText(UserConfig.getFirstComment(this@SetupActivity))
        }
        val wifiCheck = CheckBox(this).apply {
            text = "শুধু Wi-Fi থাকলে আপলোড করবে"
            setTextColor(Color.WHITE)
            isChecked = UserConfig.isWifiOnly(this@SetupActivity)
        }
        val askCheck = CheckBox(this).apply {
            text = "পোস্ট করার আগে নোটিফিকেশনে অনুমোদন চাইবে"
            setTextColor(Color.WHITE)
            isChecked = UserConfig.shouldAskBeforePost(this@SetupActivity)
        }
        aiCard.addView(groqKeyInput)
        aiCard.addView(langSpinner)
        aiCard.addView(footerInput)
        aiCard.addView(firstCommentInput)
        aiCard.addView(wifiCheck)
        aiCard.addView(askCheck)
        aiCard.addView(styledButton("সব সেটিংস সেভ করুন", "#7C3AED") {
            val pid = pageIdInput.text.toString().trim()
            val token = pageTokenInput.text.toString().trim()
            val groq = groqKeyInput.text.toString().trim()
            if (pid.isBlank() || token.isBlank() || groq.isBlank()) {
                Toast.makeText(this@SetupActivity, "Facebook লগইন, Page ID ও Groq Key দিন", Toast.LENGTH_SHORT).show()
                return@styledButton
            }
            UserConfig.save(
                this@SetupActivity,
                pid,
                token,
                groq,
                wifiCheck.isChecked,
                langCodes[langSpinner.selectedItemPosition]
            )
            UserConfig.saveFooterSettings(
                this@SetupActivity,
                footerInput.text.toString(),
                askCheck.isChecked
            )
            UserConfig.saveFirstComment(
                this@SetupActivity,
                firstCommentInput.text.toString()
            )
            statusText.text = "সেভ হয়েছে! এখন Instagram থেকে ভিডিও শেয়ার করুন।"
        })
        root.addView(aiCard)

        val toolsCard = makeCard()
        toolsCard.addView(cardTitle("৩. ইঞ্জিন ও সিস্টেম টুলস"))
        toolsCard.addView(styledButton("Instagram cookies.txt ইমপোর্ট করুন", "#334155") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/*"
            }, cookiePickerCode)
        })
        toolsCard.addView(styledButton("yt-dlp ও FFmpeg ইঞ্জিন আপডেট করুন", "#0284C7") {
            statusText.text = "ইঞ্জিন চালু ও আপডেট হচ্ছে..."
            Thread {
                val msg = try {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    "ইঞ্জিন আপডেট: ${YoutubeDL.getInstance().updateYoutubeDL(applicationContext)}"
                } catch (e: Exception) {
                    "ব্যর্থ: ${e.message}"
                }
                runOnUiThread { statusText.text = msg }
            }.start()
        })
        toolsCard.addView(styledButton("ব্যাটারি অপটিমাইজেশন বন্ধ করুন", "#334155") {
            val pm = getSystemService(PowerManager::class.java)
            val i = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !pm.isIgnoringBatteryOptimizations(packageName)
            ) {
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            } else {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
            startActivity(i)
        })
        toolsCard.addView(styledButton("লোকাল পোস্ট হিস্ট্রি দেখুন", "#334155") {
            startActivity(Intent(this@SetupActivity, HistoryActivity::class.java))
        })
        root.addView(toolsCard)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent?.dataString?.let { extractAndApplyToken(it) }
    }

    override fun onResume() {
        super.onResume()
        intent?.dataString?.let { extractAndApplyToken(it) }
        val cm = getSystemService(ClipboardManager::class.java)
        val copied = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        if (copied.contains("access_token=")) {
            extractAndApplyToken(copied)
        }
    }

    private fun extractAndApplyToken(rawText: String) {
        val token = Regex("""access_token=([^&\s#]+)""")
            .find(rawText)
            ?.groupValues
            ?.get(1)
            ?.let { Uri.decode(it) }
            .orEmpty()
        if (token.isBlank() || token == pageTokenInput.text.toString().trim()) return
        pageTokenInput.setText(token)
        statusText.text = "Facebook লগইন সফল! পেজগুলো লোড হচ্ছে..."
        fetchFacebookPages(token)
    }

    private fun fetchFacebookPages(token: String) {
        if (token.isBlank()) {
            statusText.text = "আগে Facebook লগইন করুন"
            return
        }
        statusText.text = "পেজের তালিকা আনা হচ্ছে..."
        Thread {
            val url = Uri.Builder()
                .scheme("https")
                .authority("graph." + "facebook.com")
                .appendEncodedPath("v26.0/me/accounts")
                .appendQueryParameter("fields", "id,name,access_token")
                .appendQueryParameter("access_token", token)
                .build()
                .toString()
            val list = runCatching {
                client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val arr = JSONObject(res.body?.string().orEmpty()).getJSONArray("data")
                    List(arr.length()) { i ->
                        val o = arr.getJSONObject(i)
                        Triple(o.getString("name"), o.getString("id"), o.optString("access_token"))
                    }
                }
            }.getOrNull()
            runOnUiThread {
                if (list.isNullOrEmpty()) {
                    statusText.text = "পেজ পাওয়া যায়নি"
                    return@runOnUiThread
                }
                fetchedPages.clear()
                fetchedPages.addAll(list)
                pageSpinner.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    list.map { "${it.first} (${it.second})" }
                )
                statusText.text = "${list.size}টি পেজ লোড হয়েছে"
            }
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == cookiePickerCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val target = File(filesDir, "cookies.txt")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            statusText.text = "cookies.txt সেভ হয়েছে (${target.length()} bytes)"
        }
    }
}
