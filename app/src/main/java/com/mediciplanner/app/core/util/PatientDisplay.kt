package com.mediciplanner.app.core.util

/**
 * Display-only localisation of profile data that is stored as plain text.
 *
 * The default profile is created in Bengali ("নিজে" for both name and relation) and the relation
 * choices are stored as the Bengali label that was tapped. In English mode those values are shown
 * translated. Stored data is never changed, and anything the user typed themselves is shown as is.
 */
object PatientDisplay {
    /** Bengali relation label -> English label (same order as patient_relation_options). */
    val RELATION_EN: Map<String, String> = linkedMapOf(
        "নিজে" to "Myself",
        "মা" to "Mother",
        "বাবা" to "Father",
        "দাদা" to "Grandfather (paternal)",
        "দাদি" to "Grandmother (paternal)",
        "নানা" to "Grandfather (maternal)",
        "নানি" to "Grandmother (maternal)",
        "সন্তান" to "Child",
        "অন্যান্য" to "Other"
    )

    private const val DEFAULT_NAME_BN = "নিজে"
    private const val DEFAULT_NAME_EN = "Me"

    fun name(raw: String): String =
        if (AppLanguage.isEnglish() && raw.trim() == DEFAULT_NAME_BN) DEFAULT_NAME_EN else raw

    fun relation(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return if (AppLanguage.isEnglish()) RELATION_EN[value] ?: value else value
    }

    /** The second line is dropped when it would only repeat the name (default "নিজে" / "নিজে"). */
    fun relationLine(rawName: String, rawRelation: String?): String? {
        val relation = rawRelation?.trim().orEmpty()
        if (relation.isEmpty() || relation == rawName.trim()) return null
        return relation(rawRelation)
    }
}
