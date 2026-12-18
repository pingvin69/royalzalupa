package com.royalesight.app.gemini

import com.royalesight.app.BuildConfig
import com.royalesight.app.data.FrameAnalysisDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class GeminiDeckClient(
    private val apiKey: String = BuildConfig.GEMINI_API_KEY
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun analyzeFrame(
        jpegBase64: String,
        knownOpponentCards: List<String>
    ): Result<FrameAnalysisDto> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Не задан GEMINI_API_KEY в local.properties перед сборкой APK.")
            )
        }

        try {
            val prompt = buildString {
                appendLine("Проанализируй кадр экрана Clash Royale.")
                if (knownOpponentCards.isNotEmpty()) {
                    appendLine("Уже подтверждённые карты соперника: ${knownOpponentCards.joinToString(", ")}.")
                }
                appendLine("Определи состояние экрана (menu / matchmaking / battle_start / in_battle / battle_end / other), карты соперника на арене (красная сторона) и предскажи оставшиеся карты до полной колоды из 8 карт.")
                appendLine("Дай 1 короткий совет по контригре на русском языке.")
            }

            val payload = buildJsonObject {
                put("model", MODEL_NAME)
                put("store", false)
                put(
                    "system_instruction",
                    "You are an expert Clash Royale esports vision analyst. Identify battle state, opponent (red side) units/buildings/spells, and predict the full 8-card meta deck with official English and Russian card names."
                )
                put("input", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "image")
                        put("mime_type", "image/jpeg")
                        put("data", jpegBase64)
                    })
                    add(buildJsonObject {
                        put("type", "text")
                        put("text", prompt)
                    })
                })
                put("generation_config", buildJsonObject {
                    put("thinking_level", "low")
                })
                put("response_format", buildJsonObject {
                    put("type", "text")
                    put("mime_type", "application/json")
                    put("schema", buildResponseSchema())
                })
            }

            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("Content-Type", "application/json")
                .addHeader("x-goog-api-key", apiKey)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        RuntimeException("Gemini HTTP ${response.code}: ${rawBody.take(180)}")
                    )
                }

                val root = json.parseToJsonElement(rawBody).jsonObject
                val outputText = extractOutputText(root)
                    ?: return@withContext Result.failure(RuntimeException("Пустой ответ от Gemini."))

                val parsed = json.decodeFromString<FrameAnalysisDto>(outputText)
                Result.success(parsed)
            }
        } catch (err: Exception) {
            Result.failure(err)
        }
    }

    private fun extractOutputText(root: JsonObject): String? {
        root["output_text"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
            return it.trim()
        }
        val outputs = root["outputs"] as? JsonArray ?: root["steps"] as? JsonArray ?: return null
        val builder = StringBuilder()
        for (item in outputs) {
            val obj = item.jsonObject
            obj["text"]?.jsonPrimitive?.contentOrNull?.let { builder.append(it) }
            val content = obj["content"] as? JsonArray
            content?.forEach { block ->
                val bObj = block.jsonObject
                if (bObj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                    bObj["text"]?.jsonPrimitive?.contentOrNull?.let { builder.append(it) }
                }
            }
        }
        return builder.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun buildResponseSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            put("screenState", buildJsonObject {
                put("type", "string")
                put("enum", buildJsonArray {
                    add(JsonPrimitive("menu"))
                    add(JsonPrimitive("matchmaking"))
                    add(JsonPrimitive("battle_start"))
                    add(JsonPrimitive("in_battle"))
                    add(JsonPrimitive("battle_end"))
                    add(JsonPrimitive("other"))
                })
            })
            put("opponentName", buildJsonObject { put("type", "string") })
            put("timeRemaining", buildJsonObject { put("type", "string") })
            put("isDoubleElixir", buildJsonObject { put("type", "boolean") })
            put("opponentCardsSeen", buildJsonObject {
                put("type", "array")
                put("items", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        put("nameEn", buildJsonObject { put("type", "string") })
                        put("nameRu", buildJsonObject { put("type", "string") })
                        put("isEvolution", buildJsonObject { put("type", "boolean") })
                        put("confidence", buildJsonObject { put("type", "number") })
                    })
                    put("required", buildJsonArray {
                        add(JsonPrimitive("nameEn"))
                        add(JsonPrimitive("nameRu"))
                        add(JsonPrimitive("isEvolution"))
                        add(JsonPrimitive("confidence"))
                    })
                })
            })
            put("predictedArchetype", buildJsonObject { put("type", "string") })
            put("predictedRemainingCards", buildJsonObject {
                put("type", "array")
                put("items", buildJsonObject {
                    put("type", "object")
                    put("properties", buildJsonObject {
                        put("nameEn", buildJsonObject { put("type", "string") })
                        put("nameRu", buildJsonObject { put("type", "string") })
                        put("probability", buildJsonObject { put("type", "integer") })
                    })
                    put("required", buildJsonArray {
                        add(JsonPrimitive("nameEn"))
                        add(JsonPrimitive("nameRu"))
                        add(JsonPrimitive("probability"))
                    })
                })
            })
            put("tacticalTip", buildJsonObject { put("type", "string") })
            put("summary", buildJsonObject { put("type", "string") })
        })
        put("required", buildJsonArray {
            add(JsonPrimitive("screenState"))
            add(JsonPrimitive("opponentCardsSeen"))
            add(JsonPrimitive("predictedArchetype"))
            add(JsonPrimitive("predictedRemainingCards"))
            add(JsonPrimitive("tacticalTip"))
        })
    }

    companion object {
        private const val MODEL_NAME = "gemini-4-hydrogen"
        private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/interactions"
    }
}
