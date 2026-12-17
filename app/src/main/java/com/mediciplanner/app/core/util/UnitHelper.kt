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

    const val ML_PER_TSP = 5.0

    /**
     * Converts a dose amount in [doseUnit] to the medicine's stock unit.
     * For SYRUP, stock is stored in mL while doses may be entered in "tsp" (1 tsp = 5 mL).
     */
    fun toStockQuantity(doseAmount: Double, doseUnit: String): Double {
        return when (doseUnit.trim().lowercase(java.util.Locale.US)) {
            "tsp" -> doseAmount * ML_PER_TSP
            else -> doseAmount
        }
    }
}
