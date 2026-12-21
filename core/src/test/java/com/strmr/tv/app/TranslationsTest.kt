package com.strmr.tv.app

import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The translation lookup, and that every text in the code has its French. */
class TranslationsTest {
    private val saved = Locale.getDefault()
    private val french = Translations.load("fr")

    @After
    fun restore() {
        Translations.use("en")
        Locale.setDefault(saved)
    }

    @Test
    fun englishIsTheTextInTheCode() {
        assertEquals("Season 2", tr("Season %d", 2))
        assertEquals("Cast", trKey("cast.people", "Cast"))
        assertEquals("0 episodes", trCount(0, "%d episode", "%d episodes"))
        assertEquals("1 episode", trCount(1, "%d episode", "%d episodes"))
        assertEquals("100%", tr("100%"))
    }

    @Test
    fun frenchReplacesItAndCountsZeroAsSingular() {
        Translations.use("fr")
        assertEquals("Annuler", tr("Cancel"))
        assertEquals("Distribution", trKey("cast.people", "Cast"))
        assertEquals("0 épisode", trCount(0, "%d episode", "%d episodes"))
        assertEquals("2 épisodes", trCount(2, "%d episode", "%d episodes"))
        assertEquals("No such text", tr("No such text"))
    }

    @Test
    fun aChoiceKeepsTheDevicesRegion() {
        val canada = Locale("en", "CA")
        assertEquals("en", AppLanguage.language(AppLanguage.SYSTEM, canada))
        assertEquals("fr", AppLanguage.language(AppLanguage.SYSTEM, Locale("fr", "FR")))
        assertEquals("en", AppLanguage.language(AppLanguage.SYSTEM, Locale("de", "DE")))
        assertEquals(Locale("fr", "CA"), AppLanguage.locale(AppLanguage.FRENCH, canada))
        assertEquals(canada, AppLanguage.locale(AppLanguage.ENGLISH, canada))
    }

    @Test
    fun everyTextHasFrenchWithTheSamePlaceholders() {
        val texts = SourceText.all()
        assertTrue("found only ${texts.size} texts: is the scan broken?", texts.size > 1000)
        val missing = texts.keys - french.keys
        assertTrue("Add to core/src/main/resources/l10n/fr.json:\n" + missing.sorted().joinToString("\n"), missing.isEmpty())
        val wrong = texts.filter { (key, english) -> placeholders(english) != placeholders(french.getValue(key)) }
        assertTrue("Placeholders differ from the English:\n" + wrong.keys.joinToString("\n"), wrong.isEmpty())
        val unused = french.keys - texts.keys
        assertTrue("No longer in the code, remove from fr.json:\n" + unused.sorted().joinToString("\n"), unused.isEmpty())
    }

    /** By position, so a translation may reorder them with `%2$s`. */
    private fun placeholders(text: String): Map<Int, String> {
        var next = 0
        return Regex("""%(?:(\d+)\$)?([-,.0-9]*[sdf])""").findAll(text.replace("%%", ""))
            .associate { m -> (m.groupValues[1].toIntOrNull() ?: ++next) to m.groupValues[2] }
    }
}

/** Every literal given to tr, trKey, trCount and trMark in the three modules, key to English. */
private object SourceText {
    private const val LITERAL = """"(?:[^"\\$]|\\.)*""""
    private val argument = Regex("""\s*($LITERAL(?:\s*\+\s*$LITERAL)*)\s*[,)]""")
    private val call = Regex("""(?<!fun )\b(tr|trKey|trCount|trMark)\(""")

    fun all(): Map<String, String> {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val texts = sortedMapOf<String, String>()
        listOf("core", "app", "mobile").map { File(root, "$it/src/main/java") }.forEach { dir ->
            dir.walk().filter { it.extension == "kt" && it.name != "Translations.kt" }.forEach { read(it.readText(), texts) }
        }
        return texts
    }

    private fun read(source: String, into: MutableMap<String, String>) = call.findAll(source).forEach { m ->
        val name = m.groupValues[1]
        val start = m.range.last + 1
        val first = if (name == "trCount") afterFirstArgument(source, start) else start
        val count = if (name == "tr" || name == "trMark") 1 else 2
        val found = mutableListOf<String>()
        var at = first
        while (found.size < count) {
            val next = argument.matchAt(source, at) ?: return@forEach
            found += unescape(next.groupValues[1])
            at = next.range.last + 1
        }
        if (name == "trKey") into[found[0]] = found[1] else found.forEach { into[it] = it }
    }

    private fun afterFirstArgument(source: String, start: Int): Int {
        var depth = 0
        var i = start
        while (depth > 0 || source[i] != ',') {
            if (source[i] in "([{") depth++
            if (source[i] in ")]}") depth--
            i++
        }
        return i + 1
    }

    private fun unescape(literals: String): String = Regex(LITERAL).findAll(literals).joinToString("") { l ->
        Regex("""\\(u[0-9a-fA-F]{4}|.)""").replace(l.value.drop(1).dropLast(1)) { e ->
            val code = e.groupValues[1]
            Regex.escapeReplacement(
                when {
                    code.length == 5 -> code.drop(1).toInt(16).toChar().toString()
                    code == "n" -> "\n"
                    code == "t" -> "\t"
                    else -> code
                },
            ).replace("\\\\", "\\").replace("\\$", "$")
        }
    }
}
