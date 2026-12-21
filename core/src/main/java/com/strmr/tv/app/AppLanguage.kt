package com.strmr.tv.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Settings › Language: this device's choice of interface language, dates and numbers included. */
enum class AppLanguage(val code: String?) {
    SYSTEM(null), ENGLISH("en"), FRENCH("fr");

    /** Languages by their own names, so they can be found from any language. */
    val label: String
        get() = when (this) {
            SYSTEM -> tr("Device Language")
            ENGLISH -> "English"
            FRENCH -> "Français"
        }

    companion object {
        private const val KEY = "appLanguage"
        private val prefs by lazy { App.context.getSharedPreferences("strmr", Context.MODE_PRIVATE) }

        val current: AppLanguage
            get() = prefs.getString(KEY, null).let { saved -> entries.firstOrNull { it.code == saved } } ?: SYSTEM

        /** The language to show for a choice on a device set to [device]. */
        internal fun language(choice: AppLanguage, device: Locale): String =
            choice.code ?: if (device.language == "fr") "fr" else "en"

        /** The formats that go with it: the device's own, or its region in the chosen language. */
        internal fun locale(choice: AppLanguage, device: Locale): Locale =
            if (choice.code == null || choice.code == device.language) device else Locale(choice.code, device.country)

        private val device: Locale get() = Resources.getSystem().configuration.locales[0]

        /** At launch, and whenever Android has put the device's own locale back. */
        fun apply() {
            Locale.setDefault(locale(current, device))
            Translations.use(language(current, device))
        }

        /** From each activity's attachBaseContext, so Android's own text and formats follow. */
        fun attach(activity: Activity) {
            apply()
            if (current == SYSTEM) return
            activity.applyOverrideConfiguration(Configuration().apply { setLocale(locale(current, device)) })
        }

        /** Saves the choice and redraws [activity] in it. */
        fun choose(language: AppLanguage, activity: Activity) {
            if (language == current) return
            prefs.edit().putString(KEY, language.code).apply()
            apply()
            activity.recreate()
        }
    }
}
