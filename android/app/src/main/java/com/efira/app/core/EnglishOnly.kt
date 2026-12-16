package com.efira.app.core

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Keeps the app in a language it has texts for (English, Japanese): code also formats with Locale.getDefault()
 * (dates, numbers), so other phone languages fall back to English. A phone already in English or Japanese keeps
 * its own locale (en-GB stays en-GB).
 */
object EnglishOnly {
    /** The language the user picked ("en"/"ja"), or null to follow the phone; read in [wrap]. */
    @Volatile private var picked: String? = null

    /**
     * For attachBaseContext of the application, activity and service. Also undoes a negative system font weight
     * adjustment (MIUI's slider, fontWeightAdjustment), which thinned every weight in the app to the lightest; a
     * positive one (bold text) is kept.
     */
    fun wrap(base: Context): Context {
        picked = base.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getString("appLanguage", null)?.takeIf { it == "en" || it == "ja" }
        val system = base.resources.configuration
        val want = picked ?: system.locales[0].language.takeIf { it == "ja" } ?: "en"
        val foreign = system.locales[0].language != want
        val thinned = Build.VERSION.SDK_INT >= 31 && system.fontWeightAdjustment < 0
        if (!foreign && !thinned) return base
        // A delta, not a copy of the current configuration, which would freeze orientation, size, night mode etc.
        // fontScale 0 = not overridden (Configuration() defaults to 1, which would undo the system font size).
        val override = Configuration().apply {
            fontScale = 0f
            if (foreign) setLocales(LocaleList(if (want == "ja") Locale.JAPANESE else Locale.ENGLISH))
            if (thinned) fontWeightAdjustment = 0
        }
        return base.createConfigurationContext(override)
    }

    /** Android resets the default locale to the system's on every configuration change: call this there too. */
    fun applyDefault() {
        val want = picked ?: Locale.getDefault().language.takeIf { it == "ja" } ?: "en"
        if (Locale.getDefault().language != want) {
            LocaleList.setDefault(LocaleList(if (want == "ja") Locale.JAPANESE else Locale.ENGLISH))
        }
    }
}
