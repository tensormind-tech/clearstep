package com.tensormind.clearstep.core.model

import java.util.Locale

data class CountryOption(
    val code: String,
    val name: String,
    val flag: String,
    val emergencyNumber: String,
    val altEmergencyNumber: String,
    val emergencyLabel: String = "Emergency Services",
    val altEmergencyLabel: String = "Alternative Emergency Line",
    val crisisNumber: String = "",
    val crisisLabel: String = "Confidential Crisis Directory: findahelpline.com"
)

object RegionDirectory {
    val countries: List<CountryOption> = listOf(
        CountryOption("IN", "India", "🇮🇳", "112", "108", "National Emergency", "Ambulance / Medical Emergency", "14416", "Tele-MANAS Mental Health (24/7)"),
        CountryOption("US", "United States", "🇺🇸", "911", "988", "Emergency Services", "Suicide & Crisis Lifeline", "988", "Suicide & Crisis Lifeline (24/7)"),
        CountryOption("CA", "Canada", "🇨🇦", "911", "811", "Emergency Services", "Health Advice Nurse Line", "988", "Suicide Crisis Helpline (24/7)"),
        CountryOption("GB", "United Kingdom", "🇬🇧", "999", "111", "Emergency Services", "NHS Urgent Advice", "116123", "Samaritans Crisis Support (24/7)"),
        CountryOption("AU", "Australia", "🇦🇺", "000", "112", "Emergency Services", "Mobile Emergency", "131114", "Lifeline Crisis Support (24/7)"),
        CountryOption("NZ", "New Zealand", "🇳🇿", "111", "112", "Emergency Services", "Mobile Emergency", "1737", "Need to Talk? Crisis Line (24/7)"),
        CountryOption("DE", "Germany", "🇩🇪", "112", "116117", "Emergency Services", "On-Call Medical Line", "08001110111", "TelefonSeelsorge (24/7)"),
        CountryOption("FR", "France", "🇫🇷", "112", "15", "Emergency Services", "SAMU Medical Emergency", "3114", "Crisis Prevention Line (24/7)"),
        CountryOption("ES", "Spain", "🇪🇸", "112", "061", "Emergency Services", "Medical Emergency", "024", "Crisis Support Line (24/7)"),
        CountryOption("IT", "Italy", "🇮🇹", "112", "118", "Emergency Services", "Medical Emergency", "800860022", "Telefono Amico"),
        CountryOption("NL", "Netherlands", "🇳🇱", "112", "112", "Emergency Services", "Emergency Services", "113", "113 Suicide Prevention (24/7)"),
        CountryOption("SE", "Sweden", "🇸🇪", "112", "1177", "Emergency Services", "Healthcare Advice"),
        CountryOption("NO", "Norway", "🇳🇴", "113", "112", "Medical Emergency", "Emergency Services"),
        CountryOption("CH", "Switzerland", "🇨🇭", "144", "112", "Medical Emergency", "Emergency Services", "143", "Die Dargebotene Hand"),
        CountryOption("IE", "Ireland", "🇮🇪", "999", "112", "Emergency Services", "European Emergency", "116123", "Samaritans (24/7)"),
        CountryOption("AE", "United Arab Emirates", "🇦🇪", "998", "999", "Ambulance", "Police / Emergency"),
        CountryOption("SA", "Saudi Arabia", "🇸🇦", "997", "911", "Red Crescent Ambulance", "Unified Emergency"),
        CountryOption("SG", "Singapore", "🇸🇬", "995", "112", "Emergency Ambulance", "Emergency Services", "1767", "Samaritans of Singapore (24/7)"),
        CountryOption("MY", "Malaysia", "🇲🇾", "999", "112"),
        CountryOption("PH", "Philippines", "🇵🇭", "911", "112"),
        CountryOption("ID", "Indonesia", "🇮🇩", "112", "119", "Emergency Services", "Medical Emergency"),
        CountryOption("TH", "Thailand", "🇹🇭", "1669", "191", "Medical Emergency", "Police / Emergency"),
        CountryOption("PK", "Pakistan", "🇵🇰", "1122", "115", "Rescue Ambulance", "Edhi Ambulance"),
        CountryOption("BD", "Bangladesh", "🇧🇩", "999", "16263", "Emergency Services", "Health Advice Line"),
        CountryOption("NP", "Nepal", "🇳🇵", "102", "100", "Ambulance", "Emergency Police"),
        CountryOption("LK", "Sri Lanka", "🇱🇰", "1990", "110", "Suwa Seriya Ambulance", "Emergency Services"),
        CountryOption("ZA", "South Africa", "🇿🇦", "10177", "112", "Ambulance", "Mobile Emergency"),
        CountryOption("KE", "Kenya", "🇰🇪", "999", "112"),
        CountryOption("NG", "Nigeria", "🇳🇬", "112", "199"),
        CountryOption("EG", "Egypt", "🇪🇬", "123", "112", "Ambulance", "Emergency Services"),
        CountryOption("BR", "Brazil", "🇧🇷", "192", "193", "SAMU Ambulance", "Fire / Rescue", "188", "CVV Emotional Support (24/7)"),
        CountryOption("MX", "Mexico", "🇲🇽", "911", "112", "Emergency Services", "Emergency Services", "8009112000", "Línea de la Vida (24/7)"),
        CountryOption("AR", "Argentina", "🇦🇷", "107", "911", "SAME Ambulance", "Emergency Services"),
        CountryOption("JP", "Japan", "🇯🇵", "119", "112", "Ambulance / Fire", "Emergency Services"),
        CountryOption("KR", "South Korea", "🇰🇷", "119", "112", "Emergency Ambulance", "Police / Emergency"),
        CountryOption("GLOBAL", "Other / Global", "🌍", "112", "911", "International Emergency", "US / Regional Emergency")
    )

    fun findByCode(code: String?): CountryOption? {
        val norm = code?.trim()?.uppercase(Locale.US).orEmpty()
        if (norm.isBlank()) return null
        return countries.firstOrNull { it.code == norm }
    }

    fun flagForCode(code: String?): String {
        val norm = code?.trim()?.uppercase(Locale.US).orEmpty()
        findByCode(norm)?.let { return it.flag }
        if (norm.length != 2 || norm.any { it !in 'A'..'Z' }) return "🌍"
        val first = Character.toChars(0x1F1E6 + (norm[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (norm[1] - 'A'))
        return String(first) + String(second)
    }

    fun fallbackFromLocale(): CountryOption {
        val iso = Locale.getDefault().country.uppercase(Locale.US)
        return findByCode(iso) ?: countries.last()
    }
}
