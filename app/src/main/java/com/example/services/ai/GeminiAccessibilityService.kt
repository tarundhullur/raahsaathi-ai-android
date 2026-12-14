package com.example.services.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AppLanguage
import com.example.model.CameraAiMode
import com.example.model.DetectedObstacle
import com.example.model.DetectionRecord
import com.example.model.ObstacleDirection
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import kotlin.math.max

/**
 * Modular AI detection & conversational service powered by Firebase AI Logic.
 * Strictly separates Real AI mode (consent-gated, on-demand single frame) from Demo Simulation mode.
 */
class GeminiAccessibilityService {

    companion object {
        private const val TAG = "GeminiAccessibility"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val obstacleSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(
                description = "A concise 1-2 sentence spoken environmental description for a blind or low-vision pedestrian. Never claim exact distances in meters or feet."
            ),
            "cautionLevel" to Schema.enumeration(
                values = listOf("SAFE", "CAUTION", "URGENT"),
                description = "Overall caution level of the visible walkway ahead."
            ),
            "obstacles" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "category" to Schema.enumeration(
                            values = listOf(
                                "Person",
                                "Vehicle",
                                "Bicycle",
                                "Motorcycle",
                                "Chair",
                                "Table",
                                "Bag",
                                "Large Object",
                                "Other Obstacle"
                            ),
                            description = "Category of visible obstacle."
                        ),
                        "direction" to Schema.enumeration(
                            values = listOf("LEFT", "CENTRE", "RIGHT"),
                            description = "Horizontal position in the camera view."
                        ),
                        "note" to Schema.string(
                            description = "Brief helpful visual detail without claiming exact distance."
                        )
                    )
                ),
                description = "List of clearly visible obstacles in the camera image. Empty if path appears clear."
            )
        )
    )

    private fun visionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = obstacleSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun assistantConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val visionSystemInstruction = content {
        text(
            "You are RaahSaathi AI, an environmental awareness assistant for blind and low-vision pedestrians. " +
                "Analyze the single rear-camera frame honestly. Report only obstacles genuinely visible in the image. " +
                "Classify horizontal positions strictly as LEFT, CENTRE, or RIGHT. " +
                "NEVER fabricate exact distances or claim the path is guaranteed safe. " +
                "Keep the summary calm, direct, and easy to understand when read aloud."
        )
    }

    private val assistantSystemInstruction = content {
        text(
            "You are RaahaSaathi AI (pronounced Raaha Saathi), a compassionate, concise voice companion helping blind and low-vision pedestrians navigate safely. " +
                "Respond in 1 to 3 clear, spoken-friendly sentences without markdown formatting, asterisks, or emojis. " +
                "Never claim to replace a white cane, guide dog, or safe street-crossing checks. " +
                "Match the requested language (English or Hindi)."
        )
    }

    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = visionConfig(ThinkingLevel.LOW),
            systemInstruction = visionSystemInstruction
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = visionConfig(ThinkingLevel.MINIMAL),
            systemInstruction = visionSystemInstruction
        )
    }

    private val primaryAssistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = assistantConfig(ThinkingLevel.LOW),
            systemInstruction = assistantSystemInstruction
        )
    }

    private val fallbackAssistantModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = assistantConfig(ThinkingLevel.MINIMAL),
            systemInstruction = assistantSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun downscaleForUpload(source: Bitmap, maxEdge: Int = 960): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxEdge) return source
        val ratio = maxEdge.toFloat() / largest.toFloat()
        val w = (source.width * ratio).toInt().coerceAtLeast(1)
        val h = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    suspend fun analyzeCameraFrame(
        bitmap: Bitmap,
        language: AppLanguage
    ): DetectionRecord {
        val scaled = downscaleForUpload(bitmap)
        val langPrompt = if (language == AppLanguage.HINDI) {
            "Describe visible obstacles ahead and write the summary and obstacle notes in simple, clear Hindi (Devanagari). Keep JSON enum values (SAFE/CAUTION/URGENT, LEFT/CENTRE/RIGHT, category) in English."
        } else {
            "Describe visible obstacles ahead and write the summary and obstacle notes in simple, clear English."
        }

        val prompt = content {
            image(scaled)
            text(langPrompt)
        }

        val jsonText = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI Vision returned an empty response.")
        }

        val root = JSONObject(jsonText)
        val summary = root.optString("summary", "Scene analyzed.")
        val caution = root.optString("cautionLevel", "CAUTION")
        val obstaclesJson = root.optJSONArray("obstacles")
        val obstacles = mutableListOf<DetectedObstacle>()
        if (obstaclesJson != null) {
            for (i in 0 until obstaclesJson.length()) {
                val item = obstaclesJson.optJSONObject(i) ?: continue
                val cat = item.optString("category", "Other Obstacle")
                val dir = when (item.optString("direction", "CENTRE").uppercase()) {
                    "LEFT" -> ObstacleDirection.LEFT
                    "RIGHT" -> ObstacleDirection.RIGHT
                    else -> ObstacleDirection.CENTRE
                }
                val note = item.optString("note", "")
                obstacles.add(DetectedObstacle(cat, dir, note))
            }
        }

        return DetectionRecord(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            sourceMode = CameraAiMode.REAL_AI,
            summary = summary,
            cautionLevel = caution,
            obstacles = obstacles
        )
    }

    suspend fun askVoiceAssistant(
        userMessage: String,
        history: List<Content>,
        contextSummary: String,
        language: AppLanguage
    ): String {
        val languageDirective = if (language == AppLanguage.HINDI) {
            "Reply in clear, natural Hindi."
        } else {
            "Reply in clear, natural English."
        }
        val composedInput = "Context: $contextSummary\n$languageDirective\nUser says: $userMessage"

        return runWithFallback(primaryAssistantModel, fallbackAssistantModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(composedInput).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }.ifBlank {
            throw IllegalStateException("Assistant returned an empty response.")
        }
    }

    /**
     * Clearly labeled Demo Simulation output so users and judges can preview
     * directional alerts, TTS, and vibration without uploading camera frames.
     */
    private var demoCounter = 0

    fun runDemoSimulation(language: AppLanguage): DetectionRecord {
        val scenariosEn = listOf(
            Triple(
                "Demonstration alert: A parked motorcycle appears on your right and a pedestrian ahead on the left.",
                "CAUTION",
                listOf(
                    DetectedObstacle("Motorcycle", ObstacleDirection.RIGHT, "Demo sample — parked along curb"),
                    DetectedObstacle("Person", ObstacleDirection.LEFT, "Demo sample — walking ahead")
                )
            ),
            Triple(
                "Demonstration alert: A chair and a bag appear near the centre of the pathway. Please proceed with your mobility aid.",
                "URGENT",
                listOf(
                    DetectedObstacle("Chair", ObstacleDirection.CENTRE, "Demo sample — blocking centre lane"),
                    DetectedObstacle("Bag", ObstacleDirection.CENTRE, "Demo sample — placed on ground")
                )
            ),
            Triple(
                "Demonstration alert: No major obstacles simulated in the centre path. A bicycle is noted on the left side.",
                "SAFE",
                listOf(
                    DetectedObstacle("Bicycle", ObstacleDirection.LEFT, "Demo sample — stationary near edge")
                )
            )
        )

        val scenariosHi = listOf(
            Triple(
                "डेमो चेतावनी: दाईं ओर एक खड़ी मोटरसाइकिल और बाईं ओर आगे एक पैदल यात्री का नमूना दिखाया गया है।",
                "CAUTION",
                listOf(
                    DetectedObstacle("Motorcycle", ObstacleDirection.RIGHT, "डेमो नमूना — किनारे खड़ी"),
                    DetectedObstacle("Person", ObstacleDirection.LEFT, "डेमो नमूना — आगे चल रहे हैं")
                )
            ),
            Triple(
                "डेमो चेतावनी: रास्ते के बीच में कुर्सी और बैग का नमूना है। कृपया अपनी छड़ी के साथ सावधानी से आगे बढ़ें।",
                "URGENT",
                listOf(
                    DetectedObstacle("Chair", ObstacleDirection.CENTRE, "डेमो नमूना — बीच रास्ते में"),
                    DetectedObstacle("Bag", ObstacleDirection.CENTRE, "डेमो नमूना — ज़मीन पर रखा")
                )
            ),
            Triple(
                "डेमो चेतावनी: बीच के रास्ते में कोई बड़ी बाधा नहीं है। बाईं ओर एक साइकिल का नमूना है।",
                "SAFE",
                listOf(
                    DetectedObstacle("Bicycle", ObstacleDirection.LEFT, "डेमो नमूना — किनारे पर")
                )
            )
        )

        val list = if (language == AppLanguage.HINDI) scenariosHi else scenariosEn
        val picked = list[demoCounter % list.size]
        demoCounter++

        return DetectionRecord(
            id = UUID.randomUUID().toString(),
            timestampMillis = System.currentTimeMillis(),
            sourceMode = CameraAiMode.DEMO,
            summary = picked.first,
            cautionLevel = picked.second,
            obstacles = picked.third
        )
    }
}
