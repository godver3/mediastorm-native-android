package com.strmr.tv.app

import java.util.Locale
import kotlinx.serialization.json.Json

/**
 * The interface text in the app's language. English is written in the code and is the key into
 * `core/src/main/resources/l10n/<language>.json`; text without a translation stays English.
 * No Android resources, so the shared rules that make text stay testable on the JVM.
 *
 * Read text when it is shown (a function or a getter), never into a `val` that outlives a change
 * of language. TranslationsTest fails the build for text missing from the French file.
 */
object Translations {
    @Volatile
    private var table: Map<String, String> = emptyMap()

    /** The language in use: "en" or "fr". */
    @Volatile
    var language: String = "en"
        private set

    fun use(language: String) {
        if (language == this.language) return
        table = if (language == "en") emptyMap() else load(language)
        this.language = language
    }

    internal fun load(language: String): Map<String, String> {
        val file = Translations::class.java.getResourceAsStream("/l10n/$language.json") ?: return emptyMap()
        return Json.decodeFromString(file.use { it.readBytes().decodeToString() })
    }

    fun text(key: String, english: String, args: Array<out Any?>): String {
        val text = table[key] ?: english
        return if (args.isEmpty()) text else String.format(Locale.getDefault(), text, *args)
    }
}

/** [english] in the app's language, with `%s` / `%d` filled from [args]: `tr("Season %d", number)`. */
fun tr(english: String, vararg args: Any?): String = Translations.text(english, english, args)

/** As [tr], for an English word that needs different translations by place: `trKey("cast.people", "Cast")`. */
fun trKey(key: String, english: String, vararg args: Any?): String = Translations.text(key, english, args)

/**
 * The form for [count]: `trCount(n, "%d episode", "%d episodes")`. [args] default to the count.
 * French uses the singular for 0 as well as 1.
 */
fun trCount(count: Int, one: String, other: String, vararg args: Any?): String {
    val singular = count == 1 || (count == 0 && Translations.language == "fr")
    return tr(if (singular) one else other, *(if (args.isEmpty()) arrayOf<Any?>(count) else args))
}

/** Marks text kept in English in a constant, for the translation file; show it with `tr(value)`. */
fun trMark(english: String): String = english
