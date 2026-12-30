package com.tensormind.clearstep.core.history

import android.content.Context
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.core.model.UserProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class HistoryEntry(
    val id: String = UUID.randomUUID().toString().take(8).uppercase(),
    val timestampMs: Long = System.currentTimeMillis(),
    val query: String,
    val report: TriageResponse
)

/**
 * Strictly on-device private storage inside app-private filesDir (excluded from cloud backup).
 * ZERO data is ever uploaded to any server or database.
 */
class LocalStorageRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val historyFile = File(context.filesDir, "clearstep_history.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun hasAcceptedTerms(): Boolean = prefs.getBoolean(KEY_TERMS_ACCEPTED, false)

    fun setTermsAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_TERMS_ACCEPTED, accepted).apply()
    }

    fun isSaveHistoryEnabled(): Boolean = prefs.getBoolean(KEY_SAVE_HISTORY, true)

    fun setSaveHistoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SAVE_HISTORY, enabled).apply()
    }

    fun getTriageCooldownUntilMs(): Long = prefs.getLong(KEY_TRIAGE_COOLDOWN_UNTIL, 0L)

    fun startTriageCooldown(durationMs: Long = 30_000L): Long {
        val until = System.currentTimeMillis() + durationMs
        prefs.edit().putLong(KEY_TRIAGE_COOLDOWN_UNTIL, until).apply()
        return until
    }

    fun loadUserProfile(): UserProfile {
        val rawAge = prefs.getInt(KEY_PROFILE_AGE, -1)
        return UserProfile(
            age = if (rawAge in 1..120) rawAge else null,
            gender = prefs.getString(KEY_PROFILE_GENDER, "").orEmpty(),
            countryCode = prefs.getString(KEY_PROFILE_COUNTRY_CODE, "").orEmpty(),
            countryName = prefs.getString(KEY_PROFILE_COUNTRY_NAME, "").orEmpty(),
            emergencyNumber = prefs.getString(KEY_PROFILE_EMERGENCY, "112").orEmpty().ifBlank { "112" },
            emergencyLabel = prefs.getString(KEY_PROFILE_EMERGENCY_LABEL, "Emergency Services").orEmpty().ifBlank { "Emergency Services" },
            altEmergencyNumber = prefs.getString(KEY_PROFILE_ALT_EMERGENCY, "911").orEmpty().ifBlank { "911" },
            altEmergencyLabel = prefs.getString(KEY_PROFILE_ALT_EMERGENCY_LABEL, "Alternative Emergency Line").orEmpty().ifBlank { "Alternative Emergency Line" },
            crisisNumber = prefs.getString(KEY_PROFILE_CRISIS, "").orEmpty(),
            crisisLabel = prefs.getString(KEY_PROFILE_CRISIS_LABEL, "Confidential Crisis Directory: findahelpline.com").orEmpty().ifBlank { "Confidential Crisis Directory: findahelpline.com" },
            countryAutoDetected = prefs.getBoolean(KEY_PROFILE_AUTO_COUNTRY, false),
            completed = prefs.getBoolean(KEY_PROFILE_COMPLETED, false)
        )
    }

    fun saveUserProfile(profile: UserProfile) {
        prefs.edit()
            .putInt(KEY_PROFILE_AGE, profile.age ?: -1)
            .putString(KEY_PROFILE_GENDER, profile.gender)
            .putString(KEY_PROFILE_COUNTRY_CODE, profile.countryCode)
            .putString(KEY_PROFILE_COUNTRY_NAME, profile.countryName)
            .putString(KEY_PROFILE_EMERGENCY, profile.emergencyNumber.ifBlank { "112" })
            .putString(KEY_PROFILE_EMERGENCY_LABEL, profile.emergencyLabel.ifBlank { "Emergency Services" })
            .putString(KEY_PROFILE_ALT_EMERGENCY, profile.altEmergencyNumber.ifBlank { "911" })
            .putString(KEY_PROFILE_ALT_EMERGENCY_LABEL, profile.altEmergencyLabel.ifBlank { "Alternative Emergency Line" })
            .putString(KEY_PROFILE_CRISIS, profile.crisisNumber)
            .putString(KEY_PROFILE_CRISIS_LABEL, profile.crisisLabel.ifBlank { "Confidential Crisis Directory: findahelpline.com" })
            .putBoolean(KEY_PROFILE_AUTO_COUNTRY, profile.countryAutoDetected)
            .putBoolean(KEY_PROFILE_COMPLETED, profile.completed)
            .apply()
    }

    fun loadHistory(): List<HistoryEntry> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val raw = historyFile.readText()
            json.decodeFromString<List<HistoryEntry>>(raw)
                .sortedByDescending { it.timestampMs }
        }.getOrElse { emptyList() }
    }

    fun saveEntry(query: String, report: TriageResponse): List<HistoryEntry> {
        if (!isSaveHistoryEnabled()) return loadHistory()
        val existing = loadHistory().toMutableList()
        existing.add(
            0,
            HistoryEntry(
                query = query.trim().take(500),
                report = report
            )
        )
        val capped = existing.take(MAX_HISTORY_ITEMS)
        persist(capped)
        return capped
    }

    fun deleteEntry(id: String): List<HistoryEntry> {
        val next = loadHistory().filterNot { it.id == id }
        persist(next)
        return next
    }

    fun clearHistory(): List<HistoryEntry> {
        runCatching { if (historyFile.exists()) historyFile.delete() }
        return emptyList()
    }

    private fun persist(items: List<HistoryEntry>) {
        runCatching {
            historyFile.writeText(json.encodeToString(items))
        }
    }

    companion object {
        private const val PREFS_NAME = "clearstep_prefs"
        private const val KEY_TERMS_ACCEPTED = "terms_privacy_accepted_v1"
        private const val KEY_SAVE_HISTORY = "save_local_history"
        private const val KEY_TRIAGE_COOLDOWN_UNTIL = "triage_cooldown_until_ms"
        private const val KEY_PROFILE_AGE = "profile_age"
        private const val KEY_PROFILE_GENDER = "profile_gender"
        private const val KEY_PROFILE_COUNTRY_CODE = "profile_country_code"
        private const val KEY_PROFILE_COUNTRY_NAME = "profile_country_name"
        private const val KEY_PROFILE_EMERGENCY = "profile_emergency_number"
        private const val KEY_PROFILE_EMERGENCY_LABEL = "profile_emergency_label"
        private const val KEY_PROFILE_ALT_EMERGENCY = "profile_alt_emergency_number"
        private const val KEY_PROFILE_ALT_EMERGENCY_LABEL = "profile_alt_emergency_label"
        private const val KEY_PROFILE_CRISIS = "profile_crisis_number"
        private const val KEY_PROFILE_CRISIS_LABEL = "profile_crisis_label"
        private const val KEY_PROFILE_AUTO_COUNTRY = "profile_country_auto"
        private const val KEY_PROFILE_COMPLETED = "profile_completed_v1"
        private const val MAX_HISTORY_ITEMS = 60
    }
}
