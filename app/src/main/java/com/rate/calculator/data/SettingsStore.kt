package com.rate.calculator.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark");

    fun isDark(systemIsDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemIsDark
        LIGHT -> false
        DARK -> true
    }
}

/** Accent colour of the app. [DYNAMIC] uses the wallpaper colours (Android 12+ only). */
enum class Accent(val label: String) {
    BLUE("Blue"), GREEN("Green"), PURPLE("Purple"), ORANGE("Orange"), TEAL("Teal"), DYNAMIC("Wallpaper")
}

/** Multiplies the system font size; layouts in dp are unaffected. */
enum class FontSize(val label: String, val scale: Float) {
    SMALL("Small", 0.85f), MEDIUM("Medium", 1f), LARGE("Large", 1.15f), XLARGE("XL", 1.3f)
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.BLUE,
    val fontSize: FontSize = FontSize.MEDIUM,
    /** As typed: a gist ID or a pasted gist URL. Use [GistId.normalize] before calling GitHub. */
    val gistId: String = "",
    val gistFileName: String = "rate-data.json",
    val hasToken: Boolean = false,
    /** The `updatedAt` both sides agreed on at the last successful sync (0 = never). */
    val lastSyncedUpdatedAt: Long = 0L,
    /** Wall-clock time of the last successful sync, epoch millis (0 = never). */
    val lastSyncAt: Long = 0L,
)

/**
 * App preferences in SharedPreferences. The GitHub token is stored separately,
 * encrypted with a Keystore key (see [SecretBox]); it is never held in [settings].
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load() = AppSettings(
        themeMode = enumOr(prefs.getString(THEME, null), ThemeMode.SYSTEM),
        accent = enumOr(prefs.getString(ACCENT, null), Accent.BLUE),
        fontSize = enumOr(prefs.getString(FONT, null), FontSize.MEDIUM),
        gistId = prefs.getString(GIST_ID, "").orEmpty(),
        gistFileName = prefs.getString(GIST_FILE, null) ?: "rate-data.json",
        hasToken = secrets.contains(TOKEN),
        lastSyncedUpdatedAt = prefs.getLong(LAST_SYNCED, 0L),
        lastSyncAt = prefs.getLong(LAST_SYNC_AT, 0L),
    )

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        runCatching { enumValueOf<E>(name.orEmpty()) }.getOrDefault(default)

    fun setThemeMode(v: ThemeMode) { prefs.edit().putString(THEME, v.name).apply(); refresh() }
    fun setAccent(v: Accent) { prefs.edit().putString(ACCENT, v.name).apply(); refresh() }
    fun setFontSize(v: FontSize) { prefs.edit().putString(FONT, v.name).apply(); refresh() }

    fun setGist(id: String, fileName: String) {
        prefs.edit().putString(GIST_ID, id).putString(GIST_FILE, fileName).apply()
        refresh()
    }

    fun setLastSync(updatedAt: Long, at: Long) {
        prefs.edit().putLong(LAST_SYNCED, updatedAt).putLong(LAST_SYNC_AT, at).apply()
        refresh()
    }

    /** The saved token, or null if none (or it can't be decrypted any more). */
    fun token(): String? = secrets.getString(TOKEN, null)?.let { SecretBox.decrypt(it) }

    fun saveToken(token: String) {
        secrets.edit().putString(TOKEN, SecretBox.encrypt(token.trim())).apply()
        refresh()
    }

    fun clearToken() { secrets.edit().remove(TOKEN).apply(); refresh() }

    private fun refresh() { _settings.value = load() }

    private companion object {
        const val THEME = "theme"
        const val ACCENT = "accent"
        const val FONT = "font"
        const val GIST_ID = "gist_id"
        const val GIST_FILE = "gist_file"
        const val TOKEN = "pat"
        const val LAST_SYNCED = "last_synced_updated_at"
        const val LAST_SYNC_AT = "last_sync_at"
    }
}
