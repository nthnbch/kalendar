package ch.nthnbch.kalendar.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** The few choices the user can make in the app's settings. Language is kept by AppCompat itself. */
object Settings {

    const val REPO_URL = "https://github.com/nthnbch/kalendar"

    /** Infomaniak's page where a sync password is created. */
    const val SYNC_SETUP_URL = "https://config.infomaniak.com/"

    /** GitHub redirects this to the newest release, where the APK can be downloaded. */
    const val LATEST_RELEASE_URL = "$REPO_URL/releases/latest"

    /** Languages the app is translated into, as BCP 47 tags. */
    val LANGUAGES = listOf("en", "fr", "de", "es", "it")

    enum class Theme { SYSTEM, LIGHT, DARK }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun theme(context: Context): Theme =
        runCatching { Theme.valueOf(prefs(context).getString("theme", null) ?: "SYSTEM") }.getOrDefault(Theme.SYSTEM)

    fun setTheme(context: Context, theme: Theme) {
        prefs(context).edit().putString("theme", theme.name).apply()
        applyTheme(theme)
    }

    /** Called at startup, and after a change: the whole app (including Compose) then follows the chosen mode. */
    fun applyTheme(context: Context) = applyTheme(theme(context))

    private fun applyTheme(theme: Theme) = AppCompatDelegate.setDefaultNightMode(
        when (theme) {
            Theme.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            Theme.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            Theme.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        },
    )

    /** The language picked in the app, or null to follow the system. */
    fun language(): String? = AppCompatDelegate.getApplicationLocales().get(0)?.language?.takeIf { it in LANGUAGES }

    fun setLanguage(tag: String?) {
        AppCompatDelegate.setApplicationLocales(
            if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag),
        )
    }

    fun appLock(context: Context): Boolean = prefs(context).getBoolean("app_lock", false)
    fun setAppLock(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("app_lock", enabled).apply()

    fun notifyReplies(context: Context): Boolean = prefs(context).getBoolean("notify_replies", true)
    fun setNotifyReplies(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("notify_replies", enabled).apply()

    fun updateCheck(context: Context): Boolean = prefs(context).getBoolean("update_check", true)
    fun setUpdateCheck(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("update_check", enabled).apply()

    fun lastUpdateNotified(context: Context): String? = prefs(context).getString("update_notified", null)
    fun setLastUpdateNotified(context: Context, version: String) = prefs(context).edit().putString("update_notified", version).apply()
}
