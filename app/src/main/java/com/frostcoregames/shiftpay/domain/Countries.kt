package com.frostcoregames.shiftpay.domain

import com.frostcoregames.shiftpay.trucker.TruckerRegion
import java.util.Locale

object Countries {
    val BY_REGION: Map<TruckerRegion, List<String>> = mapOf(
        TruckerRegion.EUROPE to listOf("PT", "ES", "FR", "DE", "PL", "RO", "IT", "NL", "BE", "GB", "IE", "CZ", "HU", "BG", "LT", "LV", "UA", "CH", "AT", "SE", "NO", "DK", "FI", "GR"),
        TruckerRegion.USA to listOf("US"),
        TruckerRegion.CANADA to listOf("CA"),
        TruckerRegion.AFRICA to listOf("MA", "ZA", "NG", "KE", "EG", "DZ", "TN", "GH", "TZ", "UG", "SN", "CI", "ET", "MZ", "AO"),
        TruckerRegion.MIDDLE_EAST to listOf("SA", "AE", "QA", "KW", "OM", "BH", "JO", "IQ", "TR"),
        TruckerRegion.LATIN_AMERICA to listOf("BR", "MX", "AR", "CL", "CO", "PE", "UY", "PY", "EC", "BO"),
        TruckerRegion.OTHER to listOf("US", "IN", "AU", "NZ", "JP", "KR", "CN")
    )

    fun name(code: String, displayLocale: Locale = Locale.getDefault()): String =
        if (code.isBlank()) "" else Locale("", code).getDisplayCountry(displayLocale).ifBlank { code }

    /** Best guess from the device locale's country (no GPS, no network). */
    fun guessRegion(country: String): TruckerRegion {
        val c = country.uppercase(Locale.US)
        for ((region, list) in BY_REGION) {
            if (region != TruckerRegion.OTHER && c in list) return region
        }
        return if (c.isBlank()) TruckerRegion.EUROPE else TruckerRegion.OTHER
    }
}
