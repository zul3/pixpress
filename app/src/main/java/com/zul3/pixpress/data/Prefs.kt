package com.zul3.pixpress.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AiProvider(val label: String, val defaultModel: String, val keyHint: String) {
    GEMINI("Google Gemini", "gemini-flash-latest", "Get a free key at aistudio.google.com"),
    OPENAI("OpenAI", "gpt-5-mini", "Get a key at platform.openai.com"),
    CLAUDE("Anthropic Claude", "claude-opus-5-5", "Get a key at console.anthropic.com"),
}

/** Max long edge choices. 0 keeps the original size. */
val SIZE_CHOICES = listOf(0 to "Original", 3840 to "4K", 2560 to "2K", 1920 to "Full HD")

data class Settings(
    val nightlyEnabled: Boolean = true,
    val quality: Int = 80,
    val maxEdge: Int = 0,
    val includeCamera: Boolean = false,
    val notifyResults: Boolean = true,
    val organise: Boolean = false,
    val organiseByDate: Boolean = true,
    val organiseByCategory: Boolean = true,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val aiModel: String = "",
    val hasAiKey: Boolean = false,
) {
    val model get() = aiModel.ifBlank { aiProvider.defaultModel }
    /** Category sorting only happens when the user turned it on AND saved a key. */
    val sortByCategory get() = organise && organiseByCategory && hasAiKey
}

data class Stats(
    val totalConverted: Long = 0,
    val totalSavedBytes: Long = 0,
    val lastRunAt: Long = 0,
    val lastRunOk: Boolean = true,
    val lastRunSummary: String = "",
)

/** Settings and stats in SharedPreferences, with flows the UI can watch. */
class Prefs private constructor(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("pixpress", Context.MODE_PRIVATE)

    /** The AI key is kept encrypted on this phone only. It is never sent anywhere but the AI provider. */
    private val secret: SharedPreferences? = runCatching {
        val key = MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            ctx, "pixpress_secret", key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _stats = MutableStateFlow(readStats())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private fun readSettings() = Settings(
        nightlyEnabled = sp.getBoolean("nightly", true),
        quality = sp.getInt("quality", 80),
        maxEdge = sp.getInt("maxEdge", 0),
        includeCamera = sp.getBoolean("includeCamera", false),
        notifyResults = sp.getBoolean("notifyResults", true),
        organise = sp.getBoolean("organise", false),
        organiseByDate = sp.getBoolean("organiseByDate", true),
        organiseByCategory = sp.getBoolean("organiseByCategory", true),
        aiProvider = runCatching { AiProvider.valueOf(sp.getString("aiProvider", null) ?: "") }
            .getOrDefault(AiProvider.GEMINI),
        aiModel = sp.getString("aiModel", "") ?: "",
        hasAiKey = !aiKey().isNullOrBlank(),
    )

    private fun readStats() = Stats(
        totalConverted = sp.getLong("totalConverted", 0),
        totalSavedBytes = sp.getLong("totalSaved", 0),
        lastRunAt = sp.getLong("lastRunAt", 0),
        lastRunOk = sp.getBoolean("lastRunOk", true),
        lastRunSummary = sp.getString("lastRunSummary", "") ?: "",
    )

    fun update(block: (Settings) -> Settings) {
        val s = block(_settings.value)
        sp.edit()
            .putBoolean("nightly", s.nightlyEnabled)
            .putInt("quality", s.quality)
            .putInt("maxEdge", s.maxEdge)
            .putBoolean("includeCamera", s.includeCamera)
            .putBoolean("notifyResults", s.notifyResults)
            .putBoolean("organise", s.organise)
            .putBoolean("organiseByDate", s.organiseByDate)
            .putBoolean("organiseByCategory", s.organiseByCategory)
            .putString("aiProvider", s.aiProvider.name)
            .putString("aiModel", s.aiModel.trim())
            .apply()
        _settings.value = s.copy(hasAiKey = !aiKey().isNullOrBlank())
    }

    fun aiKey(): String? = secret?.getString("aiKey", null)

    fun setAiKey(key: String?) {
        val s = secret ?: return
        if (key.isNullOrBlank()) s.edit().remove("aiKey").apply() else s.edit().putString("aiKey", key.trim()).apply()
        _settings.value = _settings.value.copy(hasAiKey = !key.isNullOrBlank())
    }

    val canStoreKey get() = secret != null

    fun recordRun(converted: Int, saved: Long, ok: Boolean, summary: String) {
        val st = _stats.value
        val n = st.copy(
            totalConverted = st.totalConverted + converted,
            totalSavedBytes = st.totalSavedBytes + saved,
            lastRunAt = System.currentTimeMillis(),
            lastRunOk = ok,
            lastRunSummary = summary,
        )
        sp.edit()
            .putLong("totalConverted", n.totalConverted)
            .putLong("totalSaved", n.totalSavedBytes)
            .putLong("lastRunAt", n.lastRunAt)
            .putBoolean("lastRunOk", n.lastRunOk)
            .putString("lastRunSummary", n.lastRunSummary)
            .apply()
        _stats.value = n
    }

    // ---- Nightly bookkeeping (used to spot a 3 AM check that never ran) ----

    /** When the nightly check was last switched on. Nights before this aren't "missed". */
    var nightlySince: Long
        get() = sp.getLong("nightlySince", 0)
        set(v) = sp.edit().putLong("nightlySince", v).apply()

    /** Day key (yyyy-MM-dd) of the last 3 AM check that finished. */
    var nightDone: String
        get() = sp.getString("nightDone", "") ?: ""
        set(v) = sp.edit().putString("nightDone", v).apply()

    /** Day key we already warned about, so we warn once per night. */
    var nightWarned: String
        get() = sp.getString("nightWarned", "") ?: ""
        set(v) = sp.edit().putString("nightWarned", v).apply()

    companion object {
        @Volatile private var inst: Prefs? = null
        fun get(ctx: Context): Prefs =
            inst ?: synchronized(this) { inst ?: Prefs(ctx.applicationContext).also { inst = it } }
    }
}
