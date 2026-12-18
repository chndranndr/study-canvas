package dev.studycanvas.app.tutor

import android.content.Context
import android.content.SharedPreferences

object ApiKeyStorage {
    private const val PREFS_NAME = "study_canvas_ai_prefs"
    private const val KEY_GEMINI = "gemini_api_key"
    private const val KEY_ENABLED = "use_gemini"
    private const val KEY_MODEL = "gemini_model_name"
    const val DEFAULT_MODEL = "gemini-3.5-flash"
    private const val LEGACY_DEFAULT_MODEL = "gemini-1.5-flash"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun useGemini(context: Context): Boolean =
        getApiKey(context).isNotBlank() && getPrefs(context).getBoolean(KEY_ENABLED, false)

    fun setUseGemini(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled && getApiKey(context).isNotBlank()).apply()
    }

    fun getApiKey(context: Context): String =
        getPrefs(context).getString(KEY_GEMINI, "").orEmpty()

    fun setApiKey(context: Context, key: String) {
        getPrefs(context).edit().putString(KEY_GEMINI, key.trim()).apply()
    }

    fun clearApiKey(context: Context) {
        getPrefs(context).edit().remove(KEY_GEMINI).remove(KEY_ENABLED).apply()
    }

    fun getModel(context: Context): String {
        val raw = getPrefs(context).getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        if (raw == LEGACY_DEFAULT_MODEL) {
            setModel(context, DEFAULT_MODEL)
            return DEFAULT_MODEL
        }
        return raw
    }

    fun setModel(context: Context, model: String) {
        val clean = model.trim().ifBlank { DEFAULT_MODEL }
        getPrefs(context).edit().putString(KEY_MODEL, clean).apply()
    }
}
