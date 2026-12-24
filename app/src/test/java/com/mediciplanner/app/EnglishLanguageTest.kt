package com.mediciplanner.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.ui.screens.home.buildGreetingString
import com.mediciplanner.app.ui.screens.home.formatBengaliDate
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import java.io.File
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * English is opt-in; Bengali stays the default. These tests cover (1) resource parity between the
 * languages, (2) language-aware helpers, and (3) the saved language preference.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnglishLanguageTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun resetToBengali() {
        AppLanguage.set(context, AppLanguage.BENGALI)
        AppLanguage.apply(context)
    }

    private fun readKeys(path: String): Map<String, String> {
        val text = File(path).readText(Charsets.UTF_8)
        return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    @Test
    fun englishResources_haveTheSameKeysAndFormatArgsAsBengali() {
        val bn = readKeys("src/main/res/values-bn/strings.xml")
        val en = readKeys("src/main/res/values-en/strings.xml")
        assertEquals("keys missing in English", emptySet<String>(), bn.keys - en.keys)
        assertEquals("extra English keys", emptySet<String>(), en.keys - bn.keys)
        val formatArg = Regex("""%\d\$[sd]|%[sd]""")
        val mismatched = bn.keys.filter {
            formatArg.findAll(bn.getValue(it)).map { m -> m.value }.sorted().toList() !=
                formatArg.findAll(en.getValue(it)).map { m -> m.value }.sorted().toList()
        }
        assertEquals("format arguments differ for $mismatched", emptyList<String>(), mismatched)
    }

    @Test
    fun englishResources_containNoBengaliText_exceptTheLanguageNameItself() {
        val en = readKeys("src/main/res/values-en/strings.xml")
        val bengali = Regex("[\u0980-\u09FF]")
        val offenders = en.filter { (key, value) ->
            key != "settings_language_bn" && bengali.containsMatchIn(value)
        }.keys
        assertEquals(emptySet<String>(), offenders)
    }

    @Test
    fun englishChoice_resolvesEnglishStrings_andBengaliChoiceResolvesBengali() {
        // MediciApplication re-applies the saved language, so drive the test through the preference.
        assertEquals("হোম", context.getString(R.string.nav_home))

        AppLanguage.set(context, AppLanguage.ENGLISH)
        AppLanguage.apply(context)
        assertEquals("Home", context.getString(R.string.nav_home))
        assertEquals("Settings", context.getString(R.string.menu_settings))
        assertEquals("Mark as taken", context.getString(R.string.action_mark_taken))

        AppLanguage.set(context, AppLanguage.BENGALI)
        AppLanguage.apply(context)
        assertEquals("হোম", context.getString(R.string.nav_home))
    }

    @Test
    fun defaultLanguage_isBengali_andPersistsWhenChanged() {
        assertEquals(AppLanguage.BENGALI, AppLanguage.current(context))
        AppLanguage.set(context, AppLanguage.ENGLISH)
        assertEquals(AppLanguage.ENGLISH, AppLanguage.current(context))
        AppLanguage.set(context, "anything-else")
        assertEquals(AppLanguage.BENGALI, AppLanguage.current(context))
    }

    @Test
    fun helpers_followTheAppliedLanguage() {
        // Bengali (default): Bengali digits, month name and greeting.
        assertEquals("১২৩", toBengaliDigits("123"))
        assertEquals("২৩ ডিসেম্বর, ২০২৬", formatBengaliDate(LocalDate.of(2026, 12, 23)))
        assertEquals("শুভ সকাল", buildGreetingString("universal", "", hour = 8))

        AppLanguage.set(context, AppLanguage.ENGLISH)
        AppLanguage.apply(context)
        assertTrue(AppLanguage.isEnglish())
        assertEquals("123", toBengaliDigits("123"))
        assertEquals("23 December, 2026", formatBengaliDate(LocalDate.of(2026, 12, 23)))
        assertEquals("Good morning", buildGreetingString("universal", "", hour = 8))
        assertEquals("Good afternoon, Rina", buildGreetingString("universal", "Rina", hour = 13))
        assertEquals("Good evening", buildGreetingString("universal", "", hour = 20))

        AppLanguage.set(context, AppLanguage.BENGALI)
        AppLanguage.apply(context)
        assertFalse(AppLanguage.isEnglish())
        assertEquals("১২৩", toBengaliDigits("123"))
    }
}
