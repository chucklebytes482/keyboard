package runee.`fun`.keyboard.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

enum class AiTextAction(val promptInstruction: String) {
    FIX(
        "Fix spelling, punctuation, and grammar while keeping the original language " +
            "(Indonesian stays Indonesian, English stays English) and tone. " +
            "Return only the corrected text without quotes or explanations."
    ),
    TRANSLATE(
        "Auto-detect the language: if predominantly Indonesian translate naturally to English; " +
            "if predominantly English translate naturally to Indonesian. " +
            "Return only the translated text without quotes or explanations."
    ),
    FORMAL(
        "Rewrite clearly in a polite, natural, professional tone while keeping the original language " +
            "(Indonesian stays Indonesian, English stays English). " +
            "Return only the rewritten text without quotes or explanations."
    ),
}

data class GeminiModelSpec(
    val modelId: String,
    val thinkingLevel: String? = null,
    val readTimeoutMs: Int,
)

data class GeminiHttpResponse(
    val code: Int,
    val body: String,
)

fun interface GeminiHttpTransport {
    fun postJson(
        url: String,
        apiKey: String,
        jsonBody: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): GeminiHttpResponse
}

sealed class GeminiResult {
    data class Success(
        val text: String,
        val modelId: String,
        val latencyMs: Long,
    ) : GeminiResult()

    data class Failure(
        val kind: ErrorKind,
        val httpCode: Int = 0,
    ) : GeminiResult()

    enum class ErrorKind {
        EMPTY_KEY,
        INVALID_KEY,
        RATE_LIMITED,
        TOO_LONG,
        NETWORK,
        BAD_RESPONSE,
    }
}

/**
 * Klien REST native Gemini tanpa dependency tambahan (HttpURLConnection + org.json).
 * Strategi latensi minimum hasil uji nyata pada akun pemilik:
 * 1) Parallel race (tanpa thinkingConfig): gemini-3.1-flash-lite ∥ gemini-3.5-flash-lite
 *    - Respons valid pertama dipakai, permintaan yang kalah langsung dibatalkan & disconnect.
 * 2) Fallback darurat (hanya jika kedua model lite gagal): gemini-4-helium (MINIMAL).
 * 3) Keep-alive TLS reuse + prewarm GET 0-token saat teks disorot.
 */
object GeminiTextClient {
    const val MAX_INPUT_CHARS = 1500
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val PREWARM_TIMEOUT_MS = 4_000
    private const val PREWARM_COOLDOWN_MS = 45_000L
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    val DEFAULT_RACE_MODELS: List<GeminiModelSpec> = listOf(
        GeminiModelSpec(modelId = "gemini-3.1-flash-lite", thinkingLevel = null, readTimeoutMs = 8_000),
        GeminiModelSpec(modelId = "gemini-3.5-flash-lite", thinkingLevel = null, readTimeoutMs = 8_000),
    )

    val DEFAULT_FALLBACK_MODELS: List<GeminiModelSpec> = listOf(
        GeminiModelSpec(modelId = "gemini-4-helium", thinkingLevel = "MINIMAL", readTimeoutMs = 12_000),
    )

    val DEFAULT_MODEL_CHAIN: List<GeminiModelSpec> = DEFAULT_RACE_MODELS + DEFAULT_FALLBACK_MODELS

    val CHAIN_LABEL: String = buildString {
        append(DEFAULT_RACE_MODELS.joinToString(" ∥ ") { it.modelId })
        if (DEFAULT_FALLBACK_MODELS.isNotEmpty()) {
            append(" → ")
            append(DEFAULT_FALLBACK_MODELS.joinToString(" → ") { it.modelId })
        }
    }

    @Volatile
    private var lastPrewarmAtMs: Long = 0L

    private fun executeHttpPost(
        url: String,
        apiKey: String,
        jsonBody: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        activeConnRef: AtomicReference<HttpURLConnection?>? = null,
    ): GeminiHttpResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
            setRequestProperty("Connection", "keep-alive")
        }
        activeConnRef?.set(conn)
        var keepSocketAlive = false
        try {
            conn.outputStream.use { out ->
                out.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            // Setelah stream 2xx habis dibaca, jangan disconnect() agar koneksi TLS tetap di pool keep-alive.
            keepSocketAlive = code in 200..299
            return GeminiHttpResponse(code = code, body = body)
        } finally {
            activeConnRef?.compareAndSet(conn, null)
            if (!keepSocketAlive) {
                conn.disconnect()
            }
        }
    }

    private val defaultTransport = GeminiHttpTransport { url, apiKey, jsonBody, connectTimeoutMs, readTimeoutMs ->
        executeHttpPost(url, apiKey, jsonBody, connectTimeoutMs, readTimeoutMs)
    }

    /**
     * Pemanasan TLS 0-token ke host Gemini (di-throttle 45 dtk) agar handshake TCP+TLS
     * sudah selesai saat pengguna mengetuk tombol Fix/ID↔EN/Formal.
     */
    fun prewarm(
        apiKey: String,
        nowMs: Long = System.currentTimeMillis(),
        action: (url: String, cleanKey: String) -> Unit = ::defaultPrewarmGet,
    ): Boolean {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return false
        val prev = lastPrewarmAtMs
        if (prev > 0L && nowMs - prev < PREWARM_COOLDOWN_MS) return false
        lastPrewarmAtMs = nowMs
        return runCatching {
            val primary = DEFAULT_RACE_MODELS.firstOrNull()?.modelId ?: "gemini-3.1-flash-lite"
            action("$BASE_URL/$primary", cleanKey)
            true
        }.getOrDefault(false)
    }

    private fun defaultPrewarmGet(url: String, cleanKey: String) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = PREWARM_TIMEOUT_MS
            readTimeout = PREWARM_TIMEOUT_MS
            setRequestProperty("x-goog-api-key", cleanKey)
            setRequestProperty("Connection", "keep-alive")
        }
        var keepAlive = false
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.use { s ->
                val buf = ByteArray(1024)
                while (s.read(buf) >= 0) {
                    // Drain penuh agar socket kembali ke pool keep-alive.
                }
            }
            keepAlive = code in 200..299
        } finally {
            if (!keepAlive) conn.disconnect()
        }
    }

    suspend fun process(
        apiKey: String,
        inputText: String,
        action: AiTextAction,
        raceModels: List<GeminiModelSpec> = DEFAULT_RACE_MODELS,
        fallbackModels: List<GeminiModelSpec> = DEFAULT_FALLBACK_MODELS,
        transport: GeminiHttpTransport = defaultTransport,
    ): GeminiResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.EMPTY_KEY)
        }
        val cleanInput = inputText.trim()
        if (cleanInput.isEmpty()) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.BAD_RESPONSE)
        }
        if (cleanInput.length > MAX_INPUT_CHARS) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.TOO_LONG)
        }
        return executeRaceThenFallback(
            cleanKey = cleanKey,
            systemInstruction = action.promptInstruction,
            userText = cleanInput,
            raceModels = raceModels,
            fallbackModels = fallbackModels,
            transport = transport,
        )
    }

    suspend fun testConnection(
        apiKey: String,
        raceModels: List<GeminiModelSpec> = DEFAULT_RACE_MODELS,
        fallbackModels: List<GeminiModelSpec> = DEFAULT_FALLBACK_MODELS,
        transport: GeminiHttpTransport = defaultTransport,
    ): GeminiResult {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.EMPTY_KEY)
        }
        return executeRaceThenFallback(
            cleanKey = cleanKey,
            systemInstruction = null,
            userText = "Reply only: OK",
            raceModels = raceModels,
            fallbackModels = fallbackModels,
            transport = transport,
        )
    }

    private suspend fun executeRaceThenFallback(
        cleanKey: String,
        systemInstruction: String?,
        userText: String,
        raceModels: List<GeminiModelSpec>,
        fallbackModels: List<GeminiModelSpec>,
        transport: GeminiHttpTransport,
    ): GeminiResult {
        val useDefault = transport === defaultTransport
        var lastFailure = GeminiResult.Failure(GeminiResult.ErrorKind.NETWORK)

        if (raceModels.isNotEmpty()) {
            val raceResult = executeRace(
                cleanKey = cleanKey,
                systemInstruction = systemInstruction,
                userText = userText,
                models = raceModels,
                transport = transport,
                useDefault = useDefault,
            )
            when (raceResult) {
                is GeminiResult.Success -> return raceResult
                is GeminiResult.Failure -> {
                    if (raceResult.kind == GeminiResult.ErrorKind.INVALID_KEY) return raceResult
                    if (raceResult.httpCode == 400) return raceResult
                    lastFailure = raceResult
                }
            }
        }

        for (spec in fallbackModels) {
            coroutineContext.ensureActive()
            val attempt = executeSingle(
                cleanKey = cleanKey,
                systemInstruction = systemInstruction,
                userText = userText,
                spec = spec,
                transport = transport,
                useDefault = useDefault,
                activeConnRef = null,
            )
            when (attempt) {
                is GeminiResult.Success -> return attempt
                is GeminiResult.Failure -> {
                    if (attempt.kind == GeminiResult.ErrorKind.INVALID_KEY || attempt.httpCode == 400) {
                        return attempt
                    }
                    lastFailure = attempt
                }
            }
        }
        return lastFailure
    }

    private suspend fun executeRace(
        cleanKey: String,
        systemInstruction: String?,
        userText: String,
        models: List<GeminiModelSpec>,
        transport: GeminiHttpTransport,
        useDefault: Boolean,
    ): GeminiResult {
        if (models.size == 1) {
            return executeSingle(cleanKey, systemInstruction, userText, models[0], transport, useDefault, null)
        }
        return supervisorScope {
            val results = Channel<GeminiResult>(capacity = models.size)
            val connRefs = List(models.size) { AtomicReference<HttpURLConnection?>(null) }
            val jobs = models.mapIndexed { idx, spec ->
                launch(Dispatchers.IO) {
                    val outcome = executeSingle(
                        cleanKey = cleanKey,
                        systemInstruction = systemInstruction,
                        userText = userText,
                        spec = spec,
                        transport = transport,
                        useDefault = useDefault,
                        activeConnRef = if (useDefault) connRefs[idx] else null,
                    )
                    results.trySend(outcome)
                }
            }
            fun cancelAll() {
                jobs.forEachIndexed { idx, job ->
                    job.cancel()
                    connRefs[idx].getAndSet(null)?.disconnect()
                }
            }
            try {
                var lastFailure = GeminiResult.Failure(GeminiResult.ErrorKind.NETWORK)
                var allBadRequest = true
                repeat(models.size) {
                    val outcome = results.receive()
                    when (outcome) {
                        is GeminiResult.Success -> {
                            cancelAll()
                            return@supervisorScope outcome
                        }
                        is GeminiResult.Failure -> {
                            if (outcome.kind == GeminiResult.ErrorKind.INVALID_KEY) {
                                cancelAll()
                                return@supervisorScope outcome
                            }
                            if (outcome.httpCode != 400) {
                                allBadRequest = false
                            }
                            lastFailure = outcome
                        }
                    }
                }
                if (allBadRequest) {
                    GeminiResult.Failure(GeminiResult.ErrorKind.BAD_RESPONSE, 400)
                } else {
                    lastFailure
                }
            } finally {
                cancelAll()
                results.close()
            }
        }
    }

    private suspend fun executeSingle(
        cleanKey: String,
        systemInstruction: String?,
        userText: String,
        spec: GeminiModelSpec,
        transport: GeminiHttpTransport,
        useDefault: Boolean,
        activeConnRef: AtomicReference<HttpURLConnection?>?,
    ): GeminiResult {
        coroutineContext.ensureActive()
        val payload = buildRequestJson(
            systemInstruction = systemInstruction,
            userText = userText,
            thinkingLevel = spec.thinkingLevel,
        )
        val url = "$BASE_URL/${spec.modelId}:generateContent"
        val startMs = System.currentTimeMillis()
        val response = try {
            if (useDefault) {
                executeHttpPost(
                    url = url,
                    apiKey = cleanKey,
                    jsonBody = payload,
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                    readTimeoutMs = spec.readTimeoutMs,
                    activeConnRef = activeConnRef,
                )
            } else {
                transport.postJson(
                    url = url,
                    apiKey = cleanKey,
                    jsonBody = payload,
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                    readTimeoutMs = spec.readTimeoutMs,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.NETWORK)
        } catch (_: Exception) {
            return GeminiResult.Failure(GeminiResult.ErrorKind.NETWORK)
        }
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        return when (response.code) {
            in 200..299 -> {
                val extracted = parseResponseText(response.body)
                if (!extracted.isNullOrBlank()) {
                    GeminiResult.Success(
                        text = extracted,
                        modelId = spec.modelId,
                        latencyMs = elapsedMs,
                    )
                } else {
                    GeminiResult.Failure(GeminiResult.ErrorKind.BAD_RESPONSE, response.code)
                }
            }
            401, 403 -> GeminiResult.Failure(GeminiResult.ErrorKind.INVALID_KEY, response.code)
            400 -> GeminiResult.Failure(GeminiResult.ErrorKind.BAD_RESPONSE, response.code)
            429 -> GeminiResult.Failure(GeminiResult.ErrorKind.RATE_LIMITED, response.code)
            404, 500, 502, 503, 504 -> GeminiResult.Failure(GeminiResult.ErrorKind.NETWORK, response.code)
            else -> GeminiResult.Failure(GeminiResult.ErrorKind.BAD_RESPONSE, response.code)
        }
    }

    internal fun buildRequestJson(
        systemInstruction: String?,
        userText: String,
        thinkingLevel: String?,
    ): String {
        val root = JSONObject()
        if (!systemInstruction.isNullOrBlank()) {
            val sysPart = JSONObject().put("text", systemInstruction)
            root.put("systemInstruction", JSONObject().put("parts", JSONArray().put(sysPart)))
        }
        val part = JSONObject().put("text", userText)
        val content = JSONObject().put("parts", JSONArray().put(part))
        root.put("contents", JSONArray().put(content))
        if (!thinkingLevel.isNullOrBlank()) {
            val thinkingConfig = JSONObject().put("thinkingLevel", thinkingLevel)
            root.put("generationConfig", JSONObject().put("thinkingConfig", thinkingConfig))
        }
        return root.toString()
    }

    internal fun parseResponseText(rawJson: String): String? = runCatching {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates") ?: return@runCatching null
        if (candidates.length() == 0) return@runCatching null
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return@runCatching null
        val parts = content.optJSONArray("parts") ?: return@runCatching null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val chunk = part.optString("text", "")
            if (chunk.isNotEmpty()) sb.append(chunk)
        }
        sb.toString().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()

    internal fun resetPrewarmCooldownForTest() {
        lastPrewarmAtMs = 0L
    }
}
