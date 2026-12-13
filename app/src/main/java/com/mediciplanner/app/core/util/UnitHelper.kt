package com.mediciplanner.app.core.util

import com.mediciplanner.app.data.local.entity.MedicineType

object UnitHelper {
    fun getStrengthUnitsForType(type: MedicineType?): List<String> {
        return when (type) {
            MedicineType.TABLET, MedicineType.CAPSULE -> listOf("mg", "mcg")
            MedicineType.SYRUP -> listOf("mg/5mL")
            MedicineType.DROPS -> listOf("mg/mL")
            MedicineType.INHALER -> listOf("mcg/puff")
            MedicineType.SPRAY -> listOf("mcg/spray", "mcg/puff", "mcg", "mg/mL", "%")
            MedicineType.INJECTION -> listOf("mg/mL", "IU/mL")
            MedicineType.OINTMENT -> listOf("%", "mg/g")
            null -> emptyList()
        }
    }

    fun getDoseUnitsForType(type: MedicineType?): List<String> {
        return when (type) {
            MedicineType.TABLET, MedicineType.CAPSULE -> listOf("টি", "pcs")
            MedicineType.SYRUP -> listOf("mL", "tsp")
            MedicineType.DROPS -> listOf("drop", "mL")
            MedicineType.INHALER -> listOf("puff")
            MedicineType.SPRAY -> listOf("spray", "puff")
            MedicineType.INJECTION -> listOf("mL", "unit")
            MedicineType.OINTMENT -> listOf("application")
            null -> emptyList()
        }
    }

    fun getDefaultDoseUnitForType(type: MedicineType?): String {
        return when (type) {
            MedicineType.TABLET, MedicineType.CAPSULE -> "টি"
            MedicineType.SYRUP, MedicineType.INJECTION -> "mL"
            MedicineType.DROPS -> "drop"
            MedicineType.INHALER -> "puff"
            MedicineType.SPRAY -> "spray"
            MedicineType.OINTMENT -> "application"
            null -> ""
        }
    }
}
