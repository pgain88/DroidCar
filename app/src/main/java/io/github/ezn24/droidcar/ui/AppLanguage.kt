package io.github.ezn24.droidcar.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** The preference is persisted by the app and AppCompat syncs all Activities; Service/Application Contexts use the same language. */
object AppLanguage {
    const val ENGLISH_TAG = "en"

    fun current(context: Context): String = ENGLISH_TAG

    fun set(
        context: Context,
        tag: String,
    ) {
        context
            .getSharedPreferences("settings", Context.MODE_PRIVATE)
            .edit()
            .putString("appLanguage", ENGLISH_TAG)
            .apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(ENGLISH_TAG))
    }

    fun restore(context: Context) {
        context
            .getSharedPreferences("settings", Context.MODE_PRIVATE)
            .edit()
            .putString("appLanguage", ENGLISH_TAG)
            .apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(ENGLISH_TAG))
    }

    fun localized(context: Context): Context {
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(ENGLISH_TAG))
        return context.createConfigurationContext(config)
    }
}
