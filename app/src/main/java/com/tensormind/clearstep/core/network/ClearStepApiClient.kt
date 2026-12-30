package com.tensormind.clearstep.core.network

import android.os.Build
import com.tensormind.clearstep.BuildConfig
import com.tensormind.clearstep.core.model.AppStatusResponse
import com.tensormind.clearstep.core.model.FollowupChatRequest
import com.tensormind.clearstep.core.model.FollowupChatResponse
import com.tensormind.clearstep.core.model.MedicineCheckResponse
import com.tensormind.clearstep.core.model.NearbyCareRequest
import com.tensormind.clearstep.core.model.NearbyCareResponse
import com.tensormind.clearstep.core.model.QuizAnalyzeRequest
import com.tensormind.clearstep.core.model.QuizAnalyzeResponse
import com.tensormind.clearstep.core.model.RegionInfo
import com.tensormind.clearstep.core.model.TelemetryPingRequest
import com.tensormind.clearstep.core.model.TriageRequest
import com.tensormind.clearstep.core.model.TriageResponse
import com.tensormind.clearstep.core.model.UrgentExplainRequest
import com.tensormind.clearstep.core.model.UrgentExplainResponse
import com.tensormind.clearstep.core.model.VisualGuidesRequest
import com.tensormind.clearstep.core.model.VisualGuidesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Talks strictly to the Cloudflare Worker proxy over HTTPS.
 * Zero Groq or secret API keys exist anywhere inside the Android APK.
 */
class ClearStepApiClient(
    private val baseUrl: String = BuildConfig.WORKER_BASE_URL.trimEnd('/')
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val deviceLabel: String =
        "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
            .replace(Regex("[^\\w .()\\-/+]"), "")
            .trim()
            .take(80)

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("X-ClearStep-Device", deviceLabel)
                .build()
            chain.proceed(req)
        }
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && !baseUrl.contains(".example.")

    suspend fun detectRegion(): Result<RegionInfo> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val httpReq = Request.Builder()
                .url("$baseUrl/api/region")
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(80)}")
                }
                json.decodeFromString<RegionInfo>(raw)
            }
        }
    }

    suspend fun runTriage(request: TriageRequest): Result<TriageResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/triage")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<TriageResponse>(raw)
            }
        }
    }

    suspend fun checkMedicines(names: List<String>): Result<MedicineCheckResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val joined = names.joinToString(",") { it.trim() }
            val url = "$baseUrl/api/medicine".toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("q", joined)
                ?.build()
                ?: error("Invalid medicine endpoint URL")
            val httpReq = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<MedicineCheckResponse>(raw)
            }
        }
    }

    suspend fun askFollowup(request: FollowupChatRequest): Result<FollowupChatResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/followup")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<FollowupChatResponse>(raw)
            }
        }
    }

    suspend fun analyzeQuiz(request: QuizAnalyzeRequest): Result<QuizAnalyzeResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/quiz-analyze")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<QuizAnalyzeResponse>(raw)
            }
        }
    }

    suspend fun sendTelemetryPing(section: String, durationMs: Long) = withContext(Dispatchers.IO) {
        if (!isConfigured || durationMs < 1000L) return@withContext
        runCatching {
            val payload = json.encodeToString(
                TelemetryPingRequest(section = section, durationMs = durationMs.coerceAtMost(3_600_000L))
            )
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/telemetry")
                .post(body)
                .build()
            client.newCall(httpReq).execute().close()
        }
    }

    suspend fun explainUrgentSafety(request: UrgentExplainRequest): Result<UrgentExplainResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/urgent-explain")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<UrgentExplainResponse>(raw)
            }
        }
    }

    suspend fun findNearbyCare(request: NearbyCareRequest): Result<NearbyCareResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/nearby-care")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (res.code == 429 && raw.startsWith("{")) {
                    return@use json.decodeFromString<NearbyCareResponse>(raw)
                }
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<NearbyCareResponse>(raw)
            }
        }
    }

    suspend fun fetchVisualGuides(request: VisualGuidesRequest): Result<VisualGuidesResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Worker URL not deployed yet"))
        }
        runCatching {
            val payload = json.encodeToString(request)
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpReq = Request.Builder()
                .url("$baseUrl/api/visual-guides")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (res.code == 429 && raw.startsWith("{")) {
                    return@use json.decodeFromString<VisualGuidesResponse>(raw)
                }
                if (!res.isSuccessful) {
                    error("HTTP ${res.code}: ${raw.take(120)}")
                }
                json.decodeFromString<VisualGuidesResponse>(raw)
            }
        }
    }

    suspend fun fetchAppStatus(forceRefresh: Boolean = false): Result<AppStatusResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.success(AppStatusResponse(mode = "active"))
        }
        runCatching {
            val suffix = if (forceRefresh) "?refresh=1" else ""
            val httpReq = Request.Builder()
                .url("$baseUrl/api/app-status$suffix")
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(httpReq).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                json.decodeFromString<AppStatusResponse>(raw)
            }
        }
    }
}
