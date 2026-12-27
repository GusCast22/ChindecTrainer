package com.chindec.trainer

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale

/** Every string formats with the arguments the code passes, in English and in Spanish. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class StringResourcesTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val placeholder = Regex("%(\\d+)\\$([sd])")

    private fun localized(tag: String): Context =
        app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

    private fun strings(ctx: Context): Map<String, String> =
        R.string::class.java.fields.associate { f -> f.name to ctx.resources.getString(f.getInt(null)) }

    private fun specs(text: String): Set<Pair<Int, String>> =
        placeholder.findAll(text).map { it.groupValues[1].toInt() to it.groupValues[2] }.toSet()

    @Test fun translationsFormatWithTheSameArguments() {
        val en = strings(localized("en"))
        val es = strings(localized("es"))
        assertTrue(en.size > 300)
        var formatted = 0
        for ((name, text) in en) {
            val want = specs(text)
            val other = es.getValue(name)
            assertEquals("$name: ES placeholders", want, specs(other))
            if (want.isEmpty()) continue
            val args = (1..want.maxOf { it.first }).map { i -> if ((i to "d") in want) 7 else "x" }.toTypedArray()
            for ((lang, t) in listOf("en" to text, "es" to other)) {
                try {
                    String.format(Locale.forLanguageTag(lang), t, *args)
                } catch (e: IllegalArgumentException) {
                    fail("$name ($lang) does not format: ${e.message} in \"$t\"")
                }
            }
            formatted++
        }
        assertTrue(formatted > 50)
        // Spanish really is translated.
        assertEquals("Semiarqueo (4 dedos)", es["grip_half_crimp"])
        assertEquals("Half crimp (4 fingers)", en["grip_half_crimp"])
    }

    /** Every quantity string formats in both languages, whatever the count. */
    @Test fun pluralsFormatInBothLanguages() {
        val en = localized("en").resources
        val es = localized("es").resources
        val ids = R.plurals::class.java.fields.associate { f -> f.name to f.getInt(null) }
        assertTrue(ids.size >= 14)
        for ((name, id) in ids) {
            val want = specs(en.getQuantityText(id, 7).toString())
            assertEquals("$name: ES placeholders", want, specs(es.getQuantityText(id, 7).toString()))
            val max = want.maxOfOrNull { it.first } ?: 1
            val args = (1..max).map { i -> if ((i to "s") in want) "x" else 7 }.toTypedArray()
            for ((lang, res) in listOf("en" to en, "es" to es)) {
                for (q in listOf(0, 1, 2, 7, 1_000_000)) {
                    val text = res.getQuantityText(id, q).toString()
                    assertTrue("$name ($lang, $q): \"$text\"", want.containsAll(specs(text)))
                    try {
                        res.getQuantityString(id, q, *args)
                    } catch (e: IllegalArgumentException) {
                        fail("$name ($lang, $q) does not format: ${e.message} in \"$text\"")
                    }
                }
            }
        }
        assertEquals("días de racha", es.getQuantityString(R.plurals.streak_label, 12, 12))
        assertEquals("Best: 1 day", en.getQuantityString(R.plurals.streak_best_days, 1, 1))
        assertEquals("Mejor: 3 días", es.getQuantityString(R.plurals.streak_best_days, 3, 3))
    }
}
