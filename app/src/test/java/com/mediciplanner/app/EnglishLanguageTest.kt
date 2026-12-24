package com.mediciplanner.app

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.home.buildGreetingString
import com.mediciplanner.app.ui.screens.home.formatBengaliDate
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineSummary
import com.mediciplanner.app.ui.screens.prescription.validatePrescriptionDraft
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        val localeManager = context.getSystemService(LocaleManager::class.java)
        localeManager?.applicationLocales = LocaleList.getEmptyLocaleList()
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

    @Test
    fun defaultValuesResources_remainByteIdenticalToBengali() {
        val defaultText = File("src/main/res/values/strings.xml").readText(Charsets.UTF_8)
        val bnText = File("src/main/res/values-bn/strings.xml").readText(Charsets.UTF_8)
        assertEquals(defaultText, bnText)
    }

    @Test
    fun validationSummaryAndFallback_resolveInBengaliAndEnglish() {
        val draft = DraftPrescription(
            date = "",
            medicines = listOf(
                DraftMedicine(
                    name = "",
                    type = null,
                    strength = "500",
                    strengthUnit = "",
                    schedules = listOf(
                        DraftSchedule(slot = DoseSlot.MORNING, time = "", doseAmount = "", doseUnit = "", foodRule = null)
                    ),
                    durationDays = ""
                )
            )
        )
        val summarySchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, time = "08:00", doseAmount = "1", doseUnit = "pcs"),
            DraftSchedule(slot = DoseSlot.NIGHT, time = "20:00", doseAmount = "1", doseUnit = "pcs")
        )

        // Default Bengali
        val bnIssues = validatePrescriptionDraft(draft, context)
        assertTrue(bnIssues.any { it.groupLabel == "সাধারণ তথ্য" })
        assertTrue(bnIssues.any { it.groupLabel == "ওষুধ ১" })
        assertTrue(bnIssues.any { it.message.contains("সকাল:") })
        assertEquals("মোট ওষুধ লাগবে: 14 টি", computeTotalMedicineSummary(7, 1, summarySchedules, context))
        assertEquals("ওষুধ", context.getString(R.string.fallback_medicine_name))

        // Switch to English
        AppLanguage.set(context, AppLanguage.ENGLISH)
        AppLanguage.apply(context)

        val enIssues = validatePrescriptionDraft(draft, context)
        assertTrue(enIssues.any { it.groupLabel == "General information" })
        assertTrue(enIssues.any { it.groupLabel == "Medicine 1" })
        assertTrue(enIssues.any { it.message.contains("Morning:") })
        assertEquals("Total needed: 14 pcs", computeTotalMedicineSummary(7, 1, summarySchedules, context))
        assertEquals("Medicine", context.getString(R.string.fallback_medicine_name))

        // Null-context fallback also respects AppLanguage
        assertEquals("Total needed: 14 pcs", computeTotalMedicineSummary(7, 1, summarySchedules, null))
        assertTrue(validatePrescriptionDraft(draft, null).any { it.groupLabel == "General information" })
    }

    @Test
    fun translateValidationIllegalArgument_parsesBengaliAndEnglishAllowedUnitsInBothLanguages() {
        val db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val vm = PrescriptionCarouselViewModel(
                prescriptionRepository = PrescriptionRepository(db.prescriptionDao()),
                appContext = context
            )
            val bnAllowedEx = IllegalArgumentException(
                "Invalid dose unit 'mL' for medicine type ${MedicineType.TABLET.name}. অনুমোদিত একক: pcs, টি"
            )
            val enAllowedEx = IllegalArgumentException(
                "Invalid strength unit 'mL' for medicine type ${MedicineType.TABLET.name}. Allowed units: mg, mcg"
            )

            // Bengali mode
            val bnDoseMsg = vm.translateValidationIllegalArgument(bnAllowedEx)
            assertTrue(bnDoseMsg.contains("ট্যাবলেট"))
            assertTrue(bnDoseMsg.contains("pcs, টি"))
            assertTrue(bnDoseMsg.contains("অনুমোদিত একক"))

            val bnStrengthMsg = vm.translateValidationIllegalArgument(enAllowedEx)
            assertTrue(bnStrengthMsg.contains("ট্যাবলেট"))
            assertTrue(bnStrengthMsg.contains("mg, mcg"))
            assertTrue(bnStrengthMsg.contains("অনুমোদিত একক"))

            // English mode
            AppLanguage.set(context, AppLanguage.ENGLISH)
            AppLanguage.apply(context)

            val enDoseMsg = vm.translateValidationIllegalArgument(bnAllowedEx)
            assertTrue(enDoseMsg.contains("Tablet"))
            assertTrue(enDoseMsg.contains("pcs, টি"))
            assertTrue(enDoseMsg.contains("Allowed units:"))

            val enStrengthMsg = vm.translateValidationIllegalArgument(enAllowedEx)
            assertTrue(enStrengthMsg.contains("Tablet"))
            assertTrue(enStrengthMsg.contains("mg, mcg"))
            assertTrue(enStrengthMsg.contains("Allowed units:"))
        } finally {
            db.close()
        }
    }

    @Test
    fun api33_emptyLocaleList_defaultsToBengaliAndReadsNullSystemLocale() {
        val localeManager = context.getSystemService(LocaleManager::class.java)!!
        localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
        context.getSharedPreferences("medici_language_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        assertNull(AppLanguage.readSystemAppLocale(context))
        assertEquals(AppLanguage.BENGALI, AppLanguage.current(context))
    }

    @Test
    fun api33_externalLocaleManagerEnglish_overridesPrefsAndSetAvoidsRedundantWrite() {
        val localeManager = context.getSystemService(LocaleManager::class.java)!!
        context.getSharedPreferences("medici_language_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("app_language", AppLanguage.BENGALI)
            .commit()

        localeManager.applicationLocales = LocaleList.forLanguageTags("en-US")
        assertEquals(AppLanguage.ENGLISH, AppLanguage.readSystemAppLocale(context))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.current(context))

        // Setting the same language already present in LocaleManager must not trigger OS write/recreate.
        assertFalse(AppLanguage.set(context, AppLanguage.ENGLISH))
        // Non-English non-empty tag maps to Bengali.
        localeManager.applicationLocales = LocaleList.forLanguageTags("fr")
        assertEquals(AppLanguage.BENGALI, AppLanguage.readSystemAppLocale(context))
        assertEquals(AppLanguage.BENGALI, AppLanguage.current(context))
        // Changing to English actually updates LocaleManager and returns true.
        assertTrue(AppLanguage.set(context, AppLanguage.ENGLISH))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.readSystemAppLocale(context))
    }

    @Test
    fun api33_migrateIfNeeded_migratesStoredEnglishOnceAndNeverOverwritesLaterOsChoice() {
        val localeManager = context.getSystemService(LocaleManager::class.java)!!
        val prefs = context.getSharedPreferences("medici_language_prefs", Context.MODE_PRIVATE)

        // 1. Pre-upgrade English pref + empty LocaleManager -> migrates once.
        localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
        prefs.edit().clear().putString("app_language", AppLanguage.ENGLISH).commit()

        AppLanguage.migrateIfNeeded(context)
        assertEquals(AppLanguage.ENGLISH, AppLanguage.readSystemAppLocale(context))
        assertTrue(prefs.getBoolean("locale_manager_migrated", false))

        // 2. Subsequent OS change (cleared to empty or set to bn) must not be overwritten.
        localeManager.applicationLocales = LocaleList.getEmptyLocaleList()
        AppLanguage.migrateIfNeeded(context)
        assertNull(AppLanguage.readSystemAppLocale(context))

        // 3. If LocaleManager already holds a non-empty value before migration, preserve it.
        prefs.edit()
            .putString("app_language", AppLanguage.ENGLISH)
            .putBoolean("locale_manager_migrated", false)
            .commit()
        localeManager.applicationLocales = LocaleList.forLanguageTags(AppLanguage.BENGALI)
        AppLanguage.migrateIfNeeded(context)
        assertEquals(AppLanguage.BENGALI, AppLanguage.readSystemAppLocale(context))
        assertTrue(prefs.getBoolean("locale_manager_migrated", false))
    }

    @Test
    fun applyUsesLanguageTag_andLocalizedContextResolvesStringsWithoutAffectingSourceContext() {
        val appliedBn = AppLanguage.apply(context)
        assertEquals(AppLanguage.BENGALI, appliedBn)
        assertEquals(Locale.forLanguageTag(AppLanguage.BENGALI), Locale.getDefault())
        assertEquals("হোম", AppLanguage.localizedContext(context).getString(R.string.nav_home))

        val localeManager = context.getSystemService(LocaleManager::class.java)!!
        localeManager.applicationLocales = LocaleList.forLanguageTags(AppLanguage.ENGLISH)
        val localizedEn = AppLanguage.localizedContext(context)
        assertEquals("Home", localizedEn.getString(R.string.nav_home))
        assertEquals("হোম", context.getString(R.string.nav_home))

        val appliedEn = AppLanguage.apply(context)
        assertEquals(AppLanguage.ENGLISH, appliedEn)
        assertEquals(Locale.forLanguageTag(AppLanguage.ENGLISH), Locale.getDefault())
        assertEquals("Home", context.getString(R.string.nav_home))
    }
}
