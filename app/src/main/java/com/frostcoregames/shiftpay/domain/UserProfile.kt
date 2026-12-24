package com.frostcoregames.shiftpay.domain

enum class AgeRange(val label: String) {
    UNDER_18("Under 18"),
    A18_24("18–24"),
    A25_34("25–34"),
    A35_44("35–44"),
    A45_54("45–54"),
    A55_PLUS("55+")
}

enum class DataConsent { NOT_ASKED, GRANTED, DECLINED }

data class UserProfile(
    /** App language tag ("en", "pt", ...). Empty = follow device language. */
    val languageTag: String = "",
    val ageRange: AgeRange? = null,
    /** ISO 3166-1 alpha-2 country chosen by the user (never GPS). Empty = not set. */
    val countryCode: String = "",
    val dataConsent: DataConsent = DataConsent.NOT_ASKED,
    /** Random anonymous ID generated on device only after consent. */
    val anonymousId: String = "",
    val lastWeeklyStatsSentWeek: String = "",
    val profileSetupCompleted: Boolean = false,
    /** ISO week key of the last end-of-week share prompt shown (v1.2). */
    val lastWeeklyCardPromptWeek: String = ""
) {
    val isUnderAge: Boolean get() = ageRange == AgeRange.UNDER_18
}
