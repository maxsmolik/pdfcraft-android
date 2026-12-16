package io.github.artcraftandroid.pdfcraft.ui

import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/**
 * App language and day/night mode: persisted in the "app" prefs, applied through
 * [AppCompatDelegate] so system chrome and Compose stay in sync.
 */
object AppAppearance {
    const val PREFS = "app"
    const val KEY_THEME = "theme"
    const val KEY_LOCALE = "appLocale"

    /** Language tags we ship under res/values-* (empty = follow the system). */
    val languageTags: List<String> = listOf(
        "", // system
        "en", "ru", "de", "es", "fr", "it", "pt-BR", "sk", "ar", "cs", "ko",
    )

    fun applyStored(prefs: SharedPreferences) {
        applyTheme(readTheme(prefs))
        applyLocale(prefs.getString(KEY_LOCALE, "") ?: "")
    }

    fun readTheme(prefs: SharedPreferences): ThemeChoice =
        runCatching { ThemeChoice.valueOf(prefs.getString(KEY_THEME, ThemeChoice.System.name) ?: ThemeChoice.System.name) }
            .getOrDefault(ThemeChoice.System)

    fun applyTheme(choice: ThemeChoice) {
        AppCompatDelegate.setDefaultNightMode(
            when (choice) {
                ThemeChoice.System -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeChoice.Light -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeChoice.Dark -> AppCompatDelegate.MODE_NIGHT_YES
            },
        )
    }

    /** [tag] empty → follow the device language; otherwise a BCP-47 tag we ship. */
    fun applyLocale(tag: String) {
        val locales = if (tag.isBlank()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    /** Endonym for a shipped tag (e.g. "Deutsch", "português (Brasil)"); blank → null. */
    fun languageLabel(tag: String): String? {
        if (tag.isBlank()) return null
        val locale = Locale.forLanguageTag(tag)
        val name = locale.getDisplayName(locale)
        return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }
}
