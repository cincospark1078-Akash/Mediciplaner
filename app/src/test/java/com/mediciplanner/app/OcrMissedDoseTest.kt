package com.mediciplanner.app

import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.data.local.entity.DoseSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrMissedDoseTest {

    private fun single(line: String) = OcrParser.parseMedicines(line).single()

    @Test
    fun printedHalfKeepsMorningDose() {
        val med = single("Tab. Rivotril 0.5mg ½+0+1")
        assertEquals(listOf(DoseSlot.MORNING, DoseSlot.NIGHT), med.parsedDoses.map { it.slot })
        assertEquals(0.5, med.parsedDoses.first().doseAmount, 0.0)
        assertEquals(1.5, single("Tab. Napa 500mg 1½+0+1").parsedDoses.first().doseAmount, 0.0)
    }

    @Test
    fun slotPatternWithoutFormOrUnitIsKept() {
        val med = single("Napa 500 1+0+1")
        assertEquals("Napa 500", med.name)
        assertTrue(OcrParser.isValidParsedMedicine(med))
    }

    @Test
    fun frequencyWordsLeaveNameAndSetNoDose() {
        listOf("Cap. Maxpro 20mg BD", "Cap. Maxpro 20mg TDS", "Cap. Maxpro 20mg 3 times daily").forEach {
            val med = single(it)
            assertNull(med.dose)
            assertEquals("Maxpro", OcrParser.toDraftMedicine(med).name)
        }
    }

    @Test
    fun shortDurationForm() {
        val draft = OcrParser.toDraftMedicine(single("Tab. Ace 500mg 1+0+1 2/52"))
        assertEquals("14", draft.durationDays)
        assertEquals("Ace", draft.name)
    }
}
