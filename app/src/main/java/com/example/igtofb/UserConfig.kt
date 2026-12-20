package com.example.igtofb

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object UserConfig {
    private const val PREF_NAME = "secure_user_config"

    private fun prefs(context: Context) = EncryptedSharedPreferences.create(
        context,
        PREF_NAME,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun save(
        context: Context,
        pageId: String,
        pageToken: String,
        groqKey: String,
        wifiOnly: Boolean,
        captionLang: String
    ) {
        prefs(context).edit()
            .putString("fb_page_id", pageId.trim())
            .putString("fb_page_token", pageToken.trim())
            .putString("groq_api_key", groqKey.trim())
            .putBoolean("wifi_only", wifiOnly)
            .putString("caption_lang", captionLang)
            .apply()
    }

    fun saveFooterSettings(context: Context, footerText: String, askBeforePost: Boolean) {
        prefs(context).edit()
            .putString("custom_footer", footerText.trim())
            .putBoolean("ask_before_post", askBeforePost)
            .apply()
    }

    fun saveFirstComment(context: Context, commentText: String) {
        prefs(context).edit()
            .putString("first_comment", commentText.trim())
            .apply()
    }

    fun getPageId(context: Context): String =
        prefs(context).getString("fb_page_id", "").orEmpty()

    fun getPageToken(context: Context): String =
        prefs(context).getString("fb_page_token", "").orEmpty()

    fun getGroqKey(context: Context): String =
        prefs(context).getString("groq_api_key", "").orEmpty()

    fun isWifiOnly(context: Context): Boolean =
        prefs(context).getBoolean("wifi_only", false)

    fun getCaptionLang(context: Context): String =
        prefs(context).getString("caption_lang", "bn").orEmpty()

    fun getCustomFooter(context: Context): String =
        prefs(context).getString("custom_footer", "").orEmpty()

    fun shouldAskBeforePost(context: Context): Boolean =
        prefs(context).getBoolean("ask_before_post", true)

    fun getFirstComment(context: Context): String =
        prefs(context).getString("first_comment", "").orEmpty()

    fun isReady(context: Context): Boolean =
        getPageId(context).isNotBlank() &&
            getPageToken(context).isNotBlank() &&
            getGroqKey(context).isNotBlank()
}
