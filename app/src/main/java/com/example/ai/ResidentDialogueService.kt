package com.example.ai

import android.util.Log
import com.example.core.AppLanguage
import com.example.simulation.ResidentAgent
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ResidentDialogueAI"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class DialogueMessage(
    val speaker: String,
    val isPlayer: Boolean,
    val text: String,
    val speechAct: String = "INFORM",
    val sourceLabel: String = "Gemini"
)

data class DialogueOutcome(
    val replyText: String,
    val speechAct: String,
    val extractedMemorySummary: String,
    val proposedIntent: String,
    val usedFallbackScript: Boolean = false
)

sealed interface DialogueUiState {
    data object Idle : DialogueUiState
    data object Loading : DialogueUiState
    data class Streaming(val partialText: String) : DialogueUiState
    data class Success(val outcome: DialogueOutcome) : DialogueUiState
    data class Error(val message: String) : DialogueUiState
}

class ResidentDialogueService {
    var dailyCallsUsed: Int = 0
        private set
    val dailyCallBudget: Int = 60

    private val dialogueSchema = Schema.obj(
        properties = mapOf(
            "replyText" to Schema.string(description = "In-character response in the resident's language (Swahili or English)"),
            "speechAct" to Schema.enumeration(
                values = listOf("GREET", "INFORM", "GOSSIP", "TRADE_OFFER", "WARN", "REQUEST"),
                description = "Structured speech act classification"
            ),
            "extractedMemorySummary" to Schema.string(description = "One-sentence subjective episodic memory formed from this conversation"),
            "proposedIntent" to Schema.enumeration(
                values = listOf("NONE", "SHARE_MARKET_TIP", "OFFER_TRADE", "REPORT_RUMOR", "GREET_FRIENDLY"),
                description = "Validated world intent proposed to the rules engine"
            )
        )
    )

    private fun dialogueConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = dialogueSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "You are a fictional AI resident living in Kayanga, Karagwe District, Tanzania inside the Project Earth simulation. " +
                "Stay strictly in character. Never claim to be an AI assistant, never mention real private individuals, " +
                "and answer in the resident's primary language (Swahili if SW, English if EN). Keep replies concise (1-3 sentences)."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = dialogueConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = dialogueConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun converseWithResident(
        resident: ResidentAgent,
        playerName: String,
        playerMessage: String,
        weatherLabel: String,
        worldTime: String,
        onPartialJson: (String) -> Unit = {}
    ): Result<DialogueOutcome> {
        if (dailyCallsUsed >= dailyCallBudget) {
            return Result.success(scriptedBudgetCapReply(resident, playerMessage))
        }

        val memoryExcerpts = resident.memories.take(3).joinToString("; ") {
            "[${it.source.name}] ${it.what} (${it.wherePlace})"
        }.ifBlank { "No notable recent incidents." }

        val prompt = """
            Resident Persona:
            - Name: ${resident.fullName} (Age ${resident.age}, Occupation: ${resident.occupation})
            - Language: ${resident.language.displayName} (${resident.language.code})
            - Current Activity: ${resident.currentAction}
            - Goal: ${resident.longTermGoal}
            - Needs: Hunger ${resident.needs.hunger.toInt()}%, Rest ${resident.needs.rest.toInt()}%, Social ${resident.needs.social.toInt()}%
            - Recent Episodic Memories: $memoryExcerpts
            - World Context: Kayanga, Karagwe • Time $worldTime • Weather $weatherLabel
            - Speaker: $playerName says: "$playerMessage"
        """.trimIndent()

        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onPartialJson(buffer.toString())
                    }
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }
            dailyCallsUsed++
            val obj = JSONObject(jsonString)
            Result.success(
                DialogueOutcome(
                    replyText = obj.getString("replyText"),
                    speechAct = obj.optString("speechAct", "INFORM"),
                    extractedMemorySummary = obj.optString("extractedMemorySummary", "Spoke with $playerName in Kayanga."),
                    proposedIntent = obj.optString("proposedIntent", "GREET_FRIENDLY"),
                    usedFallbackScript = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Dialogue request timed out after fallback", e)
            Result.failure(IllegalStateException("AI dialogue timed out. Check connection and try again."))
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI dialogue error", e)
            Result.failure(e)
        }
    }

    /**
     * Explicit rule-based speech act fallback ONLY when daily token cap is reached or user chooses Offline Mode (D7, 4.5.1).
     */
    fun scriptedBudgetCapReply(resident: ResidentAgent, playerMessage: String): DialogueOutcome {
        val isSw = resident.language == AppLanguage.SW
        val lower = playerMessage.lowercase()
        val (reply, act, intent) = when {
            "price" in lower || "bei" in lower || "buy" in lower || "nunua" in lower -> Triple(
                if (isSw) "Soko Kuu leo lina ndizi za kupika kwa TZS 4,500 na kahawa safi ya Kagera."
                else "At Soko Kuu today, matoke is TZS 4,500 and fresh Kagera coffee beans are moving steadily.",
                "TRADE_OFFER",
                "SHARE_MARKET_TIP"
            )
            "police" in lower || "polisi" in lower || "theft" in lower || "wizi" in lower -> Triple(
                if (isSw) "Kama umeona jambo la kutiliwa shaka, ripoti kwenye Kituo cha Polisi Kayanga. Tuhuma si hatia."
                else "If you witnessed an incident, report it at Kayanga Police Post. Remember, suspicion is not guilt.",
                "WARN",
                "REPORT_RUMOR"
            )
            else -> Triple(
                if (isSw) "Habari! Niko kazini (${resident.occupation}) hapa Kayanga. Hali ya mji ni tulivu."
                else "Hello! I am working as ${resident.occupation} here in Kayanga. Things are steady today.",
                "GREET",
                "GREET_FRIENDLY"
            )
        }
        return DialogueOutcome(
            replyText = reply,
            speechAct = act,
            extractedMemorySummary = "Exchanged greeting with player regarding ${resident.occupation}.",
            proposedIntent = intent,
            usedFallbackScript = true
        )
    }
}
