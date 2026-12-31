package com.example.data.service

import com.oistars.billings.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class KycSubmissionRequest(
    val legalName: String,
    val countryCode: String,
    val docType: String,
    val docReference: String
)

data class KycSubmissionResult(
    val accepted: Boolean,
    val newState: KycState,
    val referenceId: String,
    val message: String,
    val syncedToBackend: Boolean
)

object KycOnboardingService {
    val SUPPORTED_DOC_TYPES = listOf("Passport", "National ID", "Residence Permit", "Chamber Extract")
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun validate(request: KycSubmissionRequest): String? {
        if (request.legalName.trim().length < 2) return "Enter your full legal name."
        val cc = request.countryCode.trim().uppercase(Locale.US)
        if (cc.length != 2 || !cc.all { it in 'A'..'Z' }) return "Enter a valid 2-letter country code (e.g., NL)."
        if (request.docReference.trim().length < 4) return "Enter a valid document or registration reference."
        return null
    }

    /**
     * Never self-approves VERIFIED on device. Submits to remote HTTPS backend when configured and
     * authenticated, or saves locally in PENDING status awaiting backend verification.
     */
    suspend fun submit(
        request: KycSubmissionRequest,
        liveReadiness: LiveReadinessSnapshot,
        authBearerToken: String? = null,
        backendBaseUrl: String = BuildConfig.BACKEND_BASE_URL
    ): KycSubmissionResult {
        validate(request)?.let { err ->
            return KycSubmissionResult(
                accepted = false,
                newState = liveReadiness.kycState,
                referenceId = "",
                message = err,
                syncedToBackend = false
            )
        }

        val cleanName = request.legalName.trim()
        val cleanCountry = request.countryCode.trim().uppercase(Locale.US)
        val cleanDocRef = request.docReference.trim()
        val localRef = "KYC-${System.currentTimeMillis() % 1_000_000}"

        if (!liveReadiness.hasRemoteHttpsBackend || !liveReadiness.authSessionReady) {
            return KycSubmissionResult(
                accepted = true,
                newState = KycState.PENDING,
                referenceId = localRef,
                message = "KYC draft saved locally as PENDING ($localRef). Connect an authenticated HTTPS backend to complete live verification.",
                syncedToBackend = false
            )
        }

        val normalizedBase = backendBaseUrl.trim().trimEnd('/')
        val payload = JSONObject()
            .put("legal_name", cleanName)
            .put("country_code", cleanCountry)
            .put("document_type", request.docType)
            .put("document_reference", cleanDocRef)
            .toString()

        return withContext(Dispatchers.IO) {
            try {
                val builder = Request.Builder()
                    .url("$normalizedBase/api/kyc/submit")
                    .post(payload.toRequestBody(jsonMediaType))
                if (!authBearerToken.isNullOrBlank()) {
                    builder.addHeader("Authorization", "Bearer $authBearerToken")
                }
                client.newCall(builder.build()).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = runCatching { JSONObject(bodyStr).optString("detail") }
                            .getOrNull()
                            .orEmpty()
                        KycSubmissionResult(
                            accepted = false,
                            newState = KycState.PENDING,
                            referenceId = localRef,
                            message = "KYC backend returned HTTP ${resp.code}: ${detail.ifBlank { "Saved locally as PENDING" }}",
                            syncedToBackend = false
                        )
                    } else {
                        val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                        val serverRef = json?.optString("reference_id")?.takeIf { it.isNotBlank() } ?: localRef
                        val status = KycState.fromString(json?.optString("status") ?: "PENDING")
                        KycSubmissionResult(
                            accepted = true,
                            newState = if (status == KycState.UNVERIFIED) KycState.PENDING else status,
                            referenceId = serverRef,
                            message = "KYC submitted to backend ($serverRef) — status: ${status.label}.",
                            syncedToBackend = true
                        )
                    }
                }
            } catch (e: Exception) {
                KycSubmissionResult(
                    accepted = true,
                    newState = KycState.PENDING,
                    referenceId = localRef,
                    message = "KYC saved locally as PENDING ($localRef); backend unreachable: ${e.message ?: "offline"}.",
                    syncedToBackend = false
                )
            }
        }
    }
}
