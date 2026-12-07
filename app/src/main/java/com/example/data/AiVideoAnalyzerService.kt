package com.example.data

import android.util.Base64
import android.util.Log
import com.example.model.AiProvider
import com.example.model.AspectRatioOption
import com.example.model.CaptionFontOption
import com.example.model.CaptionLanguage
import com.example.model.CaptionPositionOption
import com.example.model.CaptionSegment
import com.example.model.CutCategory
import com.example.model.ViralCut
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "AiVideoAnalyzer"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiAnalysisResult(
    val summary: String,
    val cuts: List<ViralCut>
)

class AiVideoAnalyzerService {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val analysisResponseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Resumo objetivo do vídeo e potencial viral em português"),
                "cuts" to Schema.array(
                    description = "Lista dos melhores cortes virais encontrados",
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(description = "Título curto e chamativo do corte"),
                            "category" to Schema.enumeration(
                                values = listOf("VIRAL", "ENGRAÇADO", "FALA_CHAVE", "CURIOSIDADE", "EMOCIONANTE"),
                                description = "Categoria do momento"
                            ),
                            "viralScore" to Schema.integer(description = "Nota de 0 a 100 do potencial viral"),
                            "hookReason" to Schema.string(description = "Explicação curta de por que este corte engaja"),
                            "startMs" to Schema.integer(description = "Início do corte em ms dentro do vídeo"),
                            "endMs" to Schema.integer(description = "Fim do corte em ms dentro do vídeo"),
                            "captions" to Schema.array(
                                description = "Legendas sincronizadas relativas ao início do corte (0 até duração do corte)",
                                items = Schema.obj(
                                    properties = mapOf(
                                        "startMs" to Schema.integer(description = "Início da legenda em ms relativo ao corte"),
                                        "endMs" to Schema.integer(description = "Fim da legenda em ms relativo ao corte"),
                                        "text" to Schema.string(description = "Texto da fala nesse trecho"),
                                        "keywords" to Schema.array(
                                            items = Schema.string(),
                                            description = "1 a 2 palavras importantes para destacar"
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
    }

    private fun buildFirebaseModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisResponseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryFirebaseModel by lazy {
        buildFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackFirebaseModel by lazy {
        buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    suspend fun testConnection(
        provider: AiProvider,
        model: String,
        apiKey: String
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        try {
            if (provider.requiresApiKey && apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Insira a chave de API para ${provider.displayName}.")
                )
            }

            when (provider) {
                AiProvider.GEMINI_FIREBASE -> {
                    val chosen = model.ifBlank { "gemini-4-hydrogen" }
                    val level = if (chosen == "gemini-3.5-flash-lite") ThinkingLevel.MINIMAL else ThinkingLevel.LOW
                    val testModel = Firebase.ai.generativeModel(
                        modelName = chosen,
                        generationConfig = generationConfig {
                            maxOutputTokens = 32
                            thinkingConfig = thinkingConfig { thinkingLevel = level }
                        }
                    )
                    val response = withTimeout(20_000L) {
                        testModel.generateContent("Responda apenas OK.")
                    }
                    val elapsed = System.currentTimeMillis() - startTime
                    if (response.text.isNullOrBlank()) {
                        Result.failure(IllegalStateException("Resposta vazia do Firebase AI Logic."))
                    } else {
                        Result.success("Conectado com sucesso ($chosen)" to elapsed)
                    }
                }

                AiProvider.GEMINI_API -> {
                    val url = "https://generativelanguage.googleapis.com/v1beta/models?key=${apiKey.trim()}"
                    val req = Request.Builder().url(url).get().build()
                    executeTestRequest(req, "Google Gemini API ($model)", startTime)
                }

                AiProvider.OPENAI -> {
                    val req = Request.Builder()
                        .url("https://api.openai.com/v1/models")
                        .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                        .get()
                        .build()
                    executeTestRequest(req, "OpenAI ($model)", startTime)
                }

                AiProvider.GROK -> {
                    val req = Request.Builder()
                        .url("https://api.x.ai/v1/models")
                        .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                        .get()
                        .build()
                    executeTestRequest(req, "Grok xAI ($model)", startTime)
                }

                AiProvider.DEEPSEEK -> {
                    val req = Request.Builder()
                        .url("https://api.deepseek.com/models")
                        .addHeader("Authorization", "Bearer ${apiKey.trim()}")
                        .get()
                        .build()
                    executeTestRequest(req, "DeepSeek ($model)", startTime)
                }

                AiProvider.ANTHROPIC -> {
                    val bodyJson = JSONObject().apply {
                        put("model", model.ifBlank { provider.defaultModel })
                        put("max_tokens", 8)
                        put("messages", JSONArray().put(JSONObject().apply {
                            put("role", "user")
                            put("content", "OK")
                        }))
                    }
                    val req = Request.Builder()
                        .url("https://api.anthropic.com/v1/messages")
                        .addHeader("x-api-key", apiKey.trim())
                        .addHeader("anthropic-version", "2023-06-01")
                        .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    executeTestRequest(req, "Anthropic Claude ($model)", startTime)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Result.failure(IOException("Tempo limite esgotado ao conectar com ${provider.displayName}."))
        } catch (e: Exception) {
            Log.e(TAG, "Erro no teste de conexão (${provider.name})", e)
            Result.failure(e)
        }
    }

    private fun executeTestRequest(
        request: Request,
        label: String,
        startTime: Long
    ): Result<Pair<String, Long>> {
        httpClient.newCall(request).execute().use { response ->
            val elapsed = System.currentTimeMillis() - startTime
            val bodyStr = response.body?.string().orEmpty()
            return if (response.isSuccessful) {
                Result.success("Conexão validada em $label" to elapsed)
            } else {
                val msg = extractApiErrorMessage(response.code, bodyStr)
                Result.failure(IOException(msg))
            }
        }
    }

    suspend fun analyzeVideo(
        videoContext: ExtractedVideoContext,
        provider: AiProvider,
        model: String,
        apiKey: String,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String
    ): Result<AiAnalysisResult> = withContext(Dispatchers.IO) {
        try {
            if (provider.requiresApiKey && apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Chave de API não configurada para ${provider.displayName}. Acesse Configurações de API."
                    )
                )
            }

            val rawJson = when (provider) {
                AiProvider.GEMINI_FIREBASE -> analyzeWithFirebaseAi(
                    videoContext, model, targetDurationSec, desiredCutCount, language, focusTopic
                )
                AiProvider.GEMINI_API -> analyzeWithGeminiRest(
                    videoContext, model, apiKey.trim(), targetDurationSec, desiredCutCount, language, focusTopic
                )
                AiProvider.OPENAI -> analyzeWithOpenAi(
                    videoContext, model, apiKey.trim(), targetDurationSec, desiredCutCount, language, focusTopic
                )
                AiProvider.GROK -> analyzeWithOpenAiCompatible(
                    baseUrl = "https://api.x.ai/v1/chat/completions",
                    providerName = "Grok xAI",
                    model = model.ifBlank { provider.defaultModel },
                    apiKey = apiKey.trim(),
                    supportsVision = model.contains("vision", ignoreCase = true) || model.contains("grok-2", ignoreCase = true),
                    supportsJsonObject = false,
                    videoContext = videoContext,
                    targetDurationSec = targetDurationSec,
                    desiredCutCount = desiredCutCount,
                    language = language,
                    focusTopic = focusTopic,
                    extraTranscript = null
                )
                AiProvider.DEEPSEEK -> analyzeWithOpenAiCompatible(
                    baseUrl = "https://api.deepseek.com/chat/completions",
                    providerName = "DeepSeek",
                    model = model.ifBlank { provider.defaultModel },
                    apiKey = apiKey.trim(),
                    supportsVision = false,
                    supportsJsonObject = model == "deepseek-chat",
                    videoContext = videoContext,
                    targetDurationSec = targetDurationSec,
                    desiredCutCount = desiredCutCount,
                    language = language,
                    focusTopic = focusTopic,
                    extraTranscript = null
                )
                AiProvider.ANTHROPIC -> analyzeWithAnthropic(
                    videoContext, model.ifBlank { provider.defaultModel }, apiKey.trim(),
                    targetDurationSec, desiredCutCount, language, focusTopic
                )
            }

            val parsed = parseAnalysisJson(
                rawJson = rawJson,
                videoDurationMs = videoContext.metadata.durationMs
            )
            if (parsed.cuts.isEmpty()) {
                Result.failure(IllegalStateException("A IA não retornou cortes válidos para este vídeo."))
            } else {
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timeout durante análise com ${provider.name}", e)
            Result.failure(IOException("A análise atingiu o tempo limite. Verifique sua conexão ou tente um modelo mais rápido."))
        } catch (e: Exception) {
            Log.e(TAG, "Falha na análise com ${provider.name}", e)
            Result.failure(e)
        } finally {
            videoContext.audioFile?.delete()
        }
    }

    private suspend fun analyzeWithFirebaseAi(
        videoContext: ExtractedVideoContext,
        requestedModel: String,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String
    ): String {
        val primary = when (requestedModel) {
            "gemini-3.5-flash-lite" -> buildFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
            "gemini-3.8-flash" -> buildFirebaseModel("gemini-3.8-flash", ThinkingLevel.LOW)
            else -> primaryFirebaseModel
        }

        val promptText = buildAnalysisPrompt(
            videoContext = videoContext,
            targetDurationSec = targetDurationSec,
            desiredCutCount = desiredCutCount,
            language = language,
            focusTopic = focusTopic,
            extraTranscript = null
        )

        val audioBytes = videoContext.audioFile?.let { file ->
            if (file.exists() && file.length() in 1024L..(11 * 1024 * 1024L)) {
                file.readBytes()
            } else null
        }

        val inputContent = content {
            text(promptText)
            videoContext.frames.forEach { frame ->
                text("Quadro em ${frame.timestampMs}ms:")
                image(frame.bitmap)
            }
            if (audioBytes != null) {
                inlineData(audioBytes, "audio/mp4")
            }
        }

        return runFirebaseWithFallback(primary, fallbackFirebaseModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    private suspend fun <T> runFirebaseWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Timeout no modelo primário; alternando para fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFirebaseFailure(e)) throw e
            Log.w(TAG, "Erro transitório no modelo primário; alternando para fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientFirebaseFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun analyzeWithGeminiRest(
        videoContext: ExtractedVideoContext,
        model: String,
        apiKey: String,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String
    ): String {
        val chosenModel = model.ifBlank { AiProvider.GEMINI_API.defaultModel }
        val parts = JSONArray()
        parts.put(JSONObject().put("text", buildAnalysisPrompt(videoContext, targetDurationSec, desiredCutCount, language, focusTopic, null)))

        videoContext.frames.forEach { frame ->
            val jpeg = VideoMetadataExtractor.bitmapToJpegBytes(frame.bitmap, 70)
            parts.put(JSONObject().put("text", "Quadro em ${frame.timestampMs}ms:"))
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                )
            )
        }

        val audioFile = videoContext.audioFile
        if (audioFile != null && audioFile.exists() && audioFile.length() in 1024L..(7 * 1024 * 1024L)) {
            val b64Audio = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "audio/mp4")
                        .put("data", b64Audio)
                )
            )
        }

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("maxOutputTokens", 8192)
            })
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$chosenModel:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(extractApiErrorMessage(response.code, bodyStr))
            }
            val root = JSONObject(bodyStr)
            return root.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun analyzeWithOpenAi(
        videoContext: ExtractedVideoContext,
        model: String,
        apiKey: String,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String
    ): String {
        val transcript = transcribeWithOpenAiWhisper(videoContext.audioFile, apiKey, language)
        return analyzeWithOpenAiCompatible(
            baseUrl = "https://api.openai.com/v1/chat/completions",
            providerName = "OpenAI",
            model = model.ifBlank { AiProvider.OPENAI.defaultModel },
            apiKey = apiKey,
            supportsVision = true,
            supportsJsonObject = true,
            videoContext = videoContext,
            targetDurationSec = targetDurationSec,
            desiredCutCount = desiredCutCount,
            language = language,
            focusTopic = focusTopic,
            extraTranscript = transcript
        )
    }

    private fun transcribeWithOpenAiWhisper(
        audioFile: File?,
        apiKey: String,
        language: CaptionLanguage
    ): String? {
        if (audioFile == null || !audioFile.exists() || audioFile.length() < 2048L) return null
        return try {
            val multipartBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    "audio.m4a",
                    audioFile.asRequestBody("audio/mp4".toMediaType())
                )
                .addFormDataPart("model", "whisper-1")
                .addFormDataPart("response_format", "verbose_json")
            if (language != CaptionLanguage.AUTO) {
                multipartBuilder.addFormDataPart("language", language.code.substringBefore("-"))
            }

            val req = Request.Builder()
                .url("https://api.openai.com/v1/audio/transcriptions")
                .addHeader("Authorization", "Bearer $apiKey")
                .post(multipartBuilder.build())
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Whisper retornou HTTP ${resp.code}")
                    return null
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val segments = json.optJSONArray("segments")
                if (segments != null && segments.length() > 0) {
                    buildString {
                        for (i in 0 until segments.length()) {
                            val seg = segments.getJSONObject(i)
                            val startMs = (seg.optDouble("start", 0.0) * 1000).toLong()
                            val endMs = (seg.optDouble("end", 0.0) * 1000).toLong()
                            val text = seg.optString("text", "").trim()
                            appendLine("[${startMs}ms - ${endMs}ms] $text")
                        }
                    }
                } else {
                    json.optString("text").takeIf { it.isNotBlank() }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Transcrição Whisper opcional falhou, prosseguindo com análise visual", e)
            null
        }
    }

    private fun analyzeWithOpenAiCompatible(
        baseUrl: String,
        providerName: String,
        model: String,
        apiKey: String,
        supportsVision: Boolean,
        supportsJsonObject: Boolean,
        videoContext: ExtractedVideoContext,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String,
        extraTranscript: String?
    ): String {
        val promptText = buildAnalysisPrompt(
            videoContext, targetDurationSec, desiredCutCount, language, focusTopic, extraTranscript
        )

        val userContent: Any = if (supportsVision && videoContext.frames.isNotEmpty()) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", promptText))
                videoContext.frames.take(5).forEach { frame ->
                    val b64 = Base64.encodeToString(
                        VideoMetadataExtractor.bitmapToJpegBytes(frame.bitmap, 65),
                        Base64.NO_WRAP
                    )
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put(
                                "image_url",
                                JSONObject().put("url", "data:image/jpeg;base64,$b64")
                            )
                    )
                }
            }
        } else {
            promptText
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.4)
            if (supportsJsonObject) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put("messages", JSONArray().apply {
                put(
                    JSONObject()
                        .put("role", "system")
                        .put("content", "Você é um editor sênior de vídeos virais. Responda APENAS JSON válido sem markdown.")
                )
                put(JSONObject().put("role", "user").put("content", userContent))
            })
        }

        val request = Request.Builder()
            .url(baseUrl)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("$providerName: ${extractApiErrorMessage(response.code, bodyStr)}")
            }
            val root = JSONObject(bodyStr)
            return root.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private fun analyzeWithAnthropic(
        videoContext: ExtractedVideoContext,
        model: String,
        apiKey: String,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String
    ): String {
        val promptText = buildAnalysisPrompt(
            videoContext, targetDurationSec, desiredCutCount, language, focusTopic, null
        )

        val contentArr = JSONArray().apply {
            videoContext.frames.take(5).forEach { frame ->
                val b64 = Base64.encodeToString(
                    VideoMetadataExtractor.bitmapToJpegBytes(frame.bitmap, 65),
                    Base64.NO_WRAP
                )
                put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", b64)
                        )
                )
            }
            put(JSONObject().put("type", "text").put("text", promptText))
        }

        val payload = JSONObject().apply {
            put("model", model)
            put("max_tokens", 4096)
            put("system", "Você é um especialista em cortes virais para TikTok, Reels e Shorts. Retorne APENAS JSON puro válido.")
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
        }

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Claude: ${extractApiErrorMessage(response.code, bodyStr)}")
            }
            val root = JSONObject(bodyStr)
            return root.getJSONArray("content")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun buildAnalysisPrompt(
        videoContext: ExtractedVideoContext,
        targetDurationSec: Int,
        desiredCutCount: Int,
        language: CaptionLanguage,
        focusTopic: String,
        extraTranscript: String?
    ): String {
        val meta = videoContext.metadata
        val langLabel = if (language == CaptionLanguage.AUTO) "no mesmo idioma falado no vídeo (ou português do Brasil)" else "em ${language.labelPt}"
        val framesDesc = videoContext.frames.joinToString(", ") { "${it.timestampMs}ms" }
        val topicLine = if (focusTopic.isNotBlank()) "Foco/Tema indicado pelo criador: $focusTopic." else ""
        val transcriptSection = if (!extraTranscript.isNullOrBlank()) {
            "\nTranscrição real extraída do áudio:\n$extraTranscript\n"
        } else {
            ""
        }

        return """
Analise este vídeo chamado "${meta.fileName}" com duração total de ${meta.durationMs}ms (${meta.width}x${meta.height}).
Quadros extraídos nos instantes: $framesDesc.
$topicLine
$transcriptSection
OBJETIVO:
1. Identifique exatamente $desiredCutCount cortes de alto potencial viral (momentos engraçados, falas marcantes, curiosidades, partes emocionantes ou ganchos fortes).
2. Cada corte deve ter duração aproximada de ${targetDurationSec}s (${targetDurationSec * 1000L}ms), respeitando rigorosamente o intervalo [0, ${meta.durationMs}]. Se o vídeo for curto, ajuste proporcionalmente para que todos os cortes sejam válidos (endMs > startMs).
3. Gere legendas sincronizadas $langLabel para cada corte, com startMs e endMs relativos ao início do corte (de 0 até endMs-startMs do corte), destacando de 1 a 2 palavras importantes em "keywords".
4. Todos os títulos, resumos e motivos de gancho devem ser escritos em português do Brasil.

Retorne EXATAMENTE um JSON válido neste formato (sem texto fora do JSON):
{
  "summary": "Resumo da análise do vídeo...",
  "cuts": [
    {
      "title": "Título chamativo",
      "category": "VIRAL",
      "viralScore": 92,
      "hookReason": "Explicação do gancho",
      "startMs": 0,
      "endMs": 30000,
      "captions": [
        {
          "startMs": 0,
          "endMs": 2800,
          "text": "Frase sincronizada da legenda",
          "keywords": ["sincronizada"]
        }
      ]
    }
  ]
}
Valores válidos para category: VIRAL, ENGRAÇADO, FALA_CHAVE, CURIOSIDADE, EMOCIONANTE.
        """.trimIndent()
    }

    private fun parseAnalysisJson(
        rawJson: String,
        videoDurationMs: Long
    ): AiAnalysisResult {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val jsonStart = cleaned.indexOf('{')
        val jsonEnd = cleaned.lastIndexOf('}')
        val jsonSlice = if (jsonStart >= 0 && jsonEnd > jsonStart) {
            cleaned.substring(jsonStart, jsonEnd + 1)
        } else {
            cleaned
        }

        val root = JSONObject(jsonSlice)
        val summary = root.optString("summary", "Análise inteligente concluída.")
        val cutsArray = root.optJSONArray("cuts") ?: JSONArray()
        val maxDuration = videoDurationMs.coerceAtLeast(2000L)

        val cuts = mutableListOf<ViralCut>()
        for (i in 0 until cutsArray.length()) {
            val item = cutsArray.optJSONObject(i) ?: continue
            var startMs = item.optLong("startMs", 0L).coerceIn(0L, maxDuration - 1000L)
            var endMs = item.optLong("endMs", startMs + 15000L).coerceIn(startMs + 1000L, maxDuration)
            if (endMs <= startMs) {
                startMs = 0L
                endMs = maxDuration
            }
            val cutDuration = (endMs - startMs).coerceAtLeast(1000L)

            val captionsArray = item.optJSONArray("captions") ?: JSONArray()
            val captions = mutableListOf<CaptionSegment>()
            for (c in 0 until captionsArray.length()) {
                val cap = captionsArray.optJSONObject(c) ?: continue
                val cStart = cap.optLong("startMs", 0L).coerceIn(0L, cutDuration - 200L)
                val cEnd = cap.optLong("endMs", cStart + 2000L).coerceIn(cStart + 200L, cutDuration)
                val cText = cap.optString("text", "").trim()
                if (cText.isBlank()) continue
                val kwArr = cap.optJSONArray("keywords") ?: JSONArray()
                val keywords = (0 until kwArr.length())
                    .mapNotNull { kwArr.optString(it).takeIf { s -> s.isNotBlank() } }
                captions += CaptionSegment(
                    startMs = cStart,
                    endMs = cEnd,
                    text = cText,
                    keywords = keywords
                )
            }

            cuts += ViralCut(
                title = item.optString("title", "Corte Viral #${i + 1}").take(140),
                category = CutCategory.fromRaw(item.optString("category", "VIRAL")).name,
                viralScore = item.optInt("viralScore", 88).coerceIn(0, 100),
                hookReason = item.optString("hookReason", "Momento com alto potencial de retenção.").take(800),
                startMs = startMs,
                endMs = endMs,
                aspectRatio = AspectRatioOption.NINE_SIXTEEN.name,
                captionsEnabled = true,
                captionFont = CaptionFontOption.SPACE_GROTESK.name,
                captionColorHex = "#FFFFFF",
                highlightColorHex = "#00D4FF",
                captionSizeSp = 22,
                captionPosition = CaptionPositionOption.BOTTOM.name,
                captions = captions
            )
        }

        return AiAnalysisResult(
            summary = summary.take(2500),
            cuts = cuts
        )
    }

    private fun extractApiErrorMessage(code: Int, body: String): String {
        val parsed = try {
            val json = JSONObject(body)
            json.optJSONObject("error")?.optString("message")
                ?: json.optString("message").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return when (code) {
            401, 403 -> "Chave de API inválida ou sem permissão (HTTP $code). ${parsed.orEmpty()}"
            429 -> "Limite de requisições ou cota excedida (HTTP 429). ${parsed.orEmpty()}"
            else -> "Erro na API (HTTP $code): ${parsed ?: body.take(180)}"
        }
    }
}
