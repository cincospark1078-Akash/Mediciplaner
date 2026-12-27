package com.mediciplanner.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.core.util.PatientDisplay
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientDisplayTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun resetToBengali() {
        AppLanguage.set(context, AppLanguage.BENGALI)
        AppLanguage.apply(context)
    }

    private fun relationOptions(path: String): List<String> {
        val xml = File(path).readText(Charsets.UTF_8)
        val array = Regex("""<string-array name="patient_relation_options">(.*?)</string-array>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)!!.groupValues[1]
        return Regex("""<item>(.*?)</item>""").findAll(array).map { it.groupValues[1] }.toList()
    }

    @Test
    fun relationTranslationTable_matchesTheResourceArrays() {
        val bn = relationOptions("src/main/res/values-bn/strings.xml")
        val en = relationOptions("src/main/res/values-en/strings.xml")
        assertEquals(bn.zip(en).toMap(), PatientDisplay.RELATION_EN.mapValues { it.value }.let { table ->
            // the default profile relation is shown as "Myself" in the array and the table
            table
        })
    }

    @Test
    fun bengaliMode_showsStoredValuesUnchanged_andDropsTheRepeatedDefaultLine() {
        assertEquals("নিজে", PatientDisplay.name("নিজে"))
        assertEquals("মা", PatientDisplay.relation("মা"))
        assertNull(PatientDisplay.relationLine("নিজে", "নিজে"))
        assertEquals("দাদি", PatientDisplay.relationLine("রহিমা", "দাদি"))
    }

    @Test
    fun englishMode_translatesTheDefaultProfileAndKnownRelations_butNotUserText() {
        AppLanguage.set(context, AppLanguage.ENGLISH)
        AppLanguage.apply(context)

        assertEquals("Me", PatientDisplay.name("নিজে"))
        assertEquals("Rahima", PatientDisplay.name("Rahima"))
        assertEquals("রহিমা", PatientDisplay.name("রহিমা"))
        assertEquals("Mother", PatientDisplay.relation("মা"))
        assertEquals("Grandmother (paternal)", PatientDisplay.relation("দাদি"))
        assertEquals("Neighbour", PatientDisplay.relation("Neighbour"))
        assertNull(PatientDisplay.relationLine("নিজে", "নিজে"))
        assertEquals("Mother", PatientDisplay.relationLine("Rahima", "মা"))
    }
}
