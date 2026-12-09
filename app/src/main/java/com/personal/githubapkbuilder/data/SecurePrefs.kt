package com.personal.githubapkbuilder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class AiProvider(
    val displayName: String,
    val defaultModel: String
) {
    GEMINI("Google Gemini", "gemini-2.5-pro"),
    OPENAI("OpenAI", "gpt-4o"),
    GROQ("Groq (Llama 3.3)", "llama-3.3-70b-versatile")
}

class SecurePrefs(context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "apk_builder_pro_v2_vault",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var githubToken: String
        get() = prefs.getString("gh_pat", "") ?: ""
        set(value) = prefs.edit().putString("gh_pat", value.trim()).apply()

    var githubOwner: String
        get() = prefs.getString("gh_owner", "") ?: ""
        set(value) = prefs.edit().putString("gh_owner", value.trim()).apply()

    var selectedProvider: AiProvider
        get() {
            val raw = prefs.getString("ai_provider", AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
            return runCatching { AiProvider.valueOf(raw) }.getOrDefault(AiProvider.GEMINI)
        }
        set(value) = prefs.edit().putString("ai_provider", value.name).apply()

    var geminiKey: String
        get() = prefs.getString("key_gemini", "") ?: ""
        set(value) = prefs.edit().putString("key_gemini", value.trim()).apply()

    var openAiKey: String
        get() = prefs.getString("key_openai", "") ?: ""
        set(value) = prefs.edit().putString("key_openai", value.trim()).apply()

    var groqKey: String
        get() = prefs.getString("key_groq", "") ?: ""
        set(value) = prefs.edit().putString("key_groq", value.trim()).apply()

    fun getActiveAiKey(): String = when (selectedProvider) {
        AiProvider.GEMINI -> geminiKey
        AiProvider.OPENAI -> openAiKey
        AiProvider.GROQ -> groqKey
    }
}
