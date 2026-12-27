package com.mediciplanner.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards for the English integration (plain JVM tests, no Android needed).
 *
 * 1. The ViewModel keeps a hardcoded en/bn fallback for validation messages (used when no Context is
 *    available). It must never drift from the string resources.
 * 2. User-visible text must come from string resources, so no new Bengali string literal may appear in
 *    UI code outside a small allowlist of files that legitimately hold Bengali (parsers, stored unit keys,
 *    language-aware fallbacks).
 */
class EnglishIntegrationGuardTest {

    private val mainKotlin = File("src/main/java/com/mediciplanner/app")

    private fun readResources(path: String): Map<String, String> {
        val text = File(path).readText(Charsets.UTF_8)
        return Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun unescapeXml(v: String) = v.replace("\\'", "'").replace("\\\"", "\"").replace("\\u0027", "'")

    private fun unescapeKotlin(v: String) = v.replace("\\$", "$").replace("\\\"", "\"").replace("\\'", "'")

    @Test
    fun viewModelFallbackStrings_matchTheStringResources() {
        val source = File(mainKotlin, "ui/screens/prescription/PrescriptionCarouselViewModel.kt")
            .readText(Charsets.UTF_8)
        val fallbacks = Regex("""R\.string\.(\w+) -> if \(isEn\) "((?:[^"\\]|\\.)*)" else "((?:[^"\\]|\\.)*)"""")
            .findAll(source)
            .map { Triple(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
            .toList()
        assertTrue("fallback table not found (${fallbacks.size} entries)", fallbacks.size >= 50)

        val en = readResources("src/main/res/values-en/strings.xml")
        val bn = readResources("src/main/res/values-bn/strings.xml")
        val drift = fallbacks.flatMap { (key, enText, bnText) ->
            buildList {
                if (en[key]?.let(::unescapeXml) != unescapeKotlin(enText)) add("en:$key")
                if (bn[key]?.let(::unescapeXml) != unescapeKotlin(bnText)) add("bn:$key")
            }
        }
        assertEquals("Fallback text differs from resources for $drift", emptyList<String>(), drift)
    }

    @Test
    fun noBengaliLiteralsInUiCode_outsideTheAllowlist() {
        val allowedFiles = setOf(
            // language-aware fallbacks / formatting helpers
            "ui/screens/prescription/PrescriptionCarouselViewModel.kt",
            "ui/screens/home/HomeViewModel.kt",
            "data/repository/PatientRepository.kt",
            "core/util/PatientDisplay.kt", // Bengali profile values -> English display table
            // Bengali input parsing and stored unit keys (data, not display text)
            "core/util/DateParsingHelper.kt",
            "core/util/DoseAmountHelper.kt",
            "core/util/OcrParser.kt",
            "core/util/UnitHelper.kt",
            "data/util/UnitValidator.kt",
            "ui/screens/prescription/PrescriptionUiMappers.kt",
            "ui/screens/prescription/components/Card4DurationNotes.kt",
            "ui/screens/prescription/components/MedicineFormCard.kt",
            // seeded data / comments
            "data/local/MediciDatabase.kt",
            "data/local/entity/PatientEntity.kt",
            "data/local/entity/ReminderEntity.kt"
        )
        val bengali = Regex("[\u0980-\u09FF]")
        val offenders = mainKotlin.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file -> allowedFiles.none { file.invariantSeparatorsPath.endsWith(it) } }
            .flatMap { file ->
                file.readLines(Charsets.UTF_8).withIndex().mapNotNull { (index, line) ->
                    val code = line.trim()
                    if (code.startsWith("//") || code.startsWith("*") || code.startsWith("/*")) return@mapNotNull null
                    val withoutTrailingComment = code.substringBefore(" //")
                    if (bengali.containsMatchIn(withoutTrailingComment)) {
                        "${file.name}:${index + 1}: ${code.take(80)}"
                    } else {
                        null
                    }
                }
            }
            .toList()
        assertEquals(
            "Move user-visible text to string resources (values/, values-bn/, values-en/):\n" + offenders.joinToString("\n"),
            emptyList<String>(),
            offenders
        )
    }
}
