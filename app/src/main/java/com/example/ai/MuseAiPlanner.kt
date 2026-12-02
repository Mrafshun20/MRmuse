package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.agent.AgentActionType
import com.example.agent.AgentStepLog
import com.example.agent.PageSnapshot
import com.example.agent.PlannedAction
import com.example.agent.VaultDomainHint
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Thrown when no AI key is available anywhere, so the UI can offer the
 * in-app key entry instead of showing an error. The key comes from the
 * in-app settings (DataStore) first, then the build-time default.
 */
class MissingApiKeyException :
    IllegalStateException("کلید هوش مصنوعی وارد نشده است.")

/**
 * Gemini 3.8 Flash multimodal autonomous web-agent planner.
 * Reads live DOM maps + optional WebView screenshots and returns strictly typed JSON actions.
 *
 * Backend order: Firebase AI Logic first when the app is configured for it.
 * When that is unavailable (or its call fails), planning falls back to the
 * REST API of the provider the user picked (Gemini by default, or a free
 * alternative such as Groq or OpenRouter) using the key the user entered
 * inside the app for that provider.
 */
class MuseAiPlanner(
    private val credentialsProvider: suspend () -> Pair<AiProvider, String> =
        { AiProvider.GEMINI to BuildConfig.GEMINI_API_KEY }
) {

    companion object {
        private const val TAG = "MuseAiPlanner"
        // Single source of truth for the model: the REST fallback in
        // GeminiRestPlanner uses this same name, so the two paths can
        // never drift apart again.
        internal const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 55_000L
    }

    private val actionSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(
                description = "Brief reasoning in the user's language (Persian if user wrote Persian) explaining what you see on the page and the exact next step."
            ),
            "action" to Schema.enumeration(
                values = listOf(
                    "NAVIGATE",
                    "CLICK",
                    "TYPE",
                    "FILL_CREDENTIAL",
                    "SCROLL",
                    "GO_BACK",
                    "WAIT",
                    "REQUEST_TAKEOVER",
                    "DONE"
                ),
                description = "The single atomic browser maneuver to execute next."
            ),
            "url" to Schema.string(description = "Full https:// URL when action is NAVIGATE."),
            "elementId" to Schema.integer(description = "Target numeric data-muse-id when action is CLICK or TYPE."),
            "text" to Schema.string(description = "Text to type when action is TYPE."),
            "submit" to Schema.boolean(description = "Set true to press Enter or submit form after TYPE."),
            "vaultDomain" to Schema.string(description = "Domain name from availableVaultAccounts when action is FILL_CREDENTIAL."),
            "usernameElementId" to Schema.integer(description = "Numeric data-muse-id of username/email field for FILL_CREDENTIAL."),
            "passwordElementId" to Schema.integer(description = "Numeric data-muse-id of password field for FILL_CREDENTIAL."),
            "submitElementId" to Schema.integer(description = "Numeric data-muse-id of login submit button for FILL_CREDENTIAL."),
            "scrollDirection" to Schema.enumeration(
                values = listOf("DOWN", "UP"),
                description = "Direction when action is SCROLL."
            ),
            "reason" to Schema.string(description = "Clear explanation to the user when action is REQUEST_TAKEOVER (e.g., CAPTCHA, 2FA/OTP, payment confirmation, or missing login credential)."),
            "finalSummary" to Schema.string(description = "Complete, well-structured final answer/report for the user when action is DONE.")
        ),
        optionalProperties = listOf(
            "url",
            "elementId",
            "text",
            "submit",
            "vaultDomain",
            "usernameElementId",
            "passwordElementId",
            "submitElementId",
            "scrollDirection",
            "reason",
            "finalSummary"
        )
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.2f
                responseMimeType = "application/json"
                responseSchema = actionSchema
            }
        )
    }

    suspend fun planNextStep(
        goal: String,
        snapshot: PageSnapshot,
        screenshot: Bitmap?,
        history: List<AgentStepLog>,
        vaultHints: List<VaultDomainHint>,
        stepNumber: Int,
        maxSteps: Int
    ): PlannedAction {
        val promptText = buildPrompt(
            goal = goal,
            snapshot = snapshot,
            history = history,
            vaultHints = vaultHints,
            stepNumber = stepNumber,
            maxSteps = maxSteps
        )

        return try {
            planViaFirebase(promptText, screenshot)
        } catch (e: CancellationException) {
            throw e
        } catch (firebaseError: Exception) {
            Log.w(TAG, "Firebase AI planning failed, trying REST fallback", firebaseError)
            val (provider, apiKey) = credentialsProvider()
            val key = apiKey.trim()
            if (key.isBlank()) {
                throw MissingApiKeyException()
            }
            try {
                val rawJson = when (val config = provider.openAiConfig) {
                    null -> GeminiRestPlanner.generateActionJson(promptText, screenshot, key)
                    else -> OpenAiCompatiblePlanner.generateActionJson(
                        config = config,
                        prompt = promptText,
                        // Text-only models get no screenshot; the prompt
                        // already carries the page accessibility snapshot.
                        screenshot = if (config.supportsVision) screenshot else null,
                        apiKey = key
                    )
                }
                parsePlannedAction(rawJson)
            } catch (restError: CancellationException) {
                throw restError
            } catch (restError: Exception) {
                Log.e(TAG, "REST fallback also failed", restError)
                throw IllegalStateException(
                    restError.localizedMessage ?: "خطا در ارتباط با موتور هوش مصنوعی Muse."
                )
            }
        }
    }

    private suspend fun planViaFirebase(promptText: String, screenshot: Bitmap?): PlannedAction {
        return try {
            val response = withTimeout(TIMEOUT_MS) {
                model.generateContent(
                    content {
                        if (screenshot != null) {
                            image(screenshot)
                        }
                        text(promptText)
                    }
                )
            }
            val rawJson = response.text?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("مدل هوش مصنوعی پاسخ خالی برگرداند.")

            parsePlannedAction(rawJson)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI planning timed out", e)
            throw IllegalStateException("پاسخ‌دهی هوش مصنوعی بیش از حد طول کشید. لطفاً دوباره تلاش کنید.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI planning failed", e)
            throw e
        }
    }

    private fun buildPrompt(
        goal: String,
        snapshot: PageSnapshot,
        history: List<AgentStepLog>,
        vaultHints: List<VaultDomainHint>,
        stepNumber: Int,
        maxSteps: Int
    ): String {
        val elementsBlock = if (snapshot.elements.isEmpty()) {
            "(No interactive elements detected on screen)"
        } else {
            snapshot.elements.joinToString("\n") { el ->
                buildString {
                    append("[#${el.id}] <${el.tag}")
                    if (el.type.isNotBlank()) append(" type=${el.type}")
                    if (el.role.isNotBlank()) append(" role=${el.role}")
                    if (el.isPassword) append(" PASSWORD_FIELD")
                    append("> ")
                    if (el.label.isNotBlank()) append("label=\"${el.label}\" ")
                    if (el.placeholder.isNotBlank() && el.placeholder != el.label) {
                        append("placeholder=\"${el.placeholder}\" ")
                    }
                    if (el.name.isNotBlank()) append("name=\"${el.name}\" ")
                    if (el.value.isNotBlank()) append("value=\"${el.value}\" ")
                    if (el.href.isNotBlank()) append("href=\"${el.href}\"")
                }
            }
        }

        val historyBlock = if (history.isEmpty()) {
            "(No previous steps yet)"
        } else {
            history.takeLast(8).joinToString("\n") { step ->
                "Step ${step.stepNumber}: ${step.actionLabel} -> ${step.detail} (${step.status})"
            }
        }

        val vaultBlock = if (vaultHints.isEmpty()) {
            "(None saved)"
        } else {
            vaultHints.joinToString("\n") { hint ->
                "- site=\"${hint.siteName}\", domain=\"${hint.domain}\", loginUrl=\"${hint.loginUrl}\", user=\"${hint.usernameMasked}\""
            }
        }

        return """
You are Muse, an autonomous AI web browser agent operating directly inside a live Android Chromium browser.
You can navigate to websites, click elements by their [#id], fill forms, log into websites using the user's on-device encrypted vault (with their approval), scroll, read results, and hand off to the user for CAPTCHAs/2FA/payments.

USER GOAL:
$goal

CURRENT EXECUTION STATE:
- Step: $stepNumber of $maxSteps
- Current URL: ${snapshot.url}
- Page Title: ${snapshot.title}
- Scroll position: ${snapshot.scrollY} / ${snapshot.scrollHeight} (viewport height: ${snapshot.viewportHeight})
- Password field visible: ${snapshot.hasPasswordField}
- Captcha detected: ${snapshot.hasCaptchaHint}

SAVED ENCRYPTED VAULT ACCOUNTS (domains only — passwords stay encrypted locally):
$vaultBlock

RECENT STEPS TAKEN:
$historyBlock

INTERACTIVE ELEMENTS ON CURRENT PAGE (labeled with [#id] badges in screenshot):
$elementsBlock

VISIBLE PAGE TEXT EXCERPT:
${snapshot.pageText.take(2200)}

RULES FOR HIGH-PRECISION MANEUVERING:
1. Respond in the same language as USER GOAL (Persian if Persian, English if English) for `thought`, `reason`, and `finalSummary`.
2. If you need to visit a different website to accomplish the goal, emit `NAVIGATE` with a clean `https://` URL.
3. To click a button, link, tab, or menu item, emit `CLICK` with its exact `elementId`.
4. To type into a search box or non-password form field, emit `TYPE` with `elementId`, `text`, and `submit` (true for search boxes so it submits immediately).
5. LOGIN MANEUVERS:
   - If the page asks to log in and there is a matching domain in SAVED ENCRYPTED VAULT ACCOUNTS, emit `FILL_CREDENTIAL` with `vaultDomain`, `usernameElementId`, `passwordElementId`, and `submitElementId`. The local app will ask the user for 1-tap approval and inject the credentials securely.
   - If the user explicitly provided test/demo credentials directly in USER GOAL (e.g., demo login site), you may type them directly using `TYPE` and then `CLICK` submit.
   - If login is required, no matching account exists in the vault, and no credentials were given in USER GOAL, emit `REQUEST_TAKEOVER` so the user can sign in manually in the live browser and tap Resume.
6. SAFETY & HUMAN-IN-THE-LOOP:
   - Always emit `REQUEST_TAKEOVER` if a CAPTCHA, SMS/OTP/2FA verification code, or real-money checkout/payment confirmation appears.
7. Avoid repeating the exact same failing action twice. If an item isn't visible, `SCROLL` DOWN or navigate directly.
8. Once the goal is fully achieved (or all requested information is gathered on screen), emit `DONE` with a clear, thorough `finalSummary`.
        """.trimIndent()
    }

    private fun parsePlannedAction(jsonString: String): PlannedAction {
        val obj = JSONObject(jsonString)
        val rawAction = obj.optString("action", "WAIT").uppercase()
        val actionType = runCatching { AgentActionType.valueOf(rawAction) }
            .getOrDefault(AgentActionType.WAIT)

        return PlannedAction(
            thought = obj.optString("thought", "در حال بررسی صفحه..."),
            action = actionType,
            url = obj.optString("url").takeIf { it.isNotBlank() },
            elementId = if (obj.has("elementId") && !obj.isNull("elementId")) obj.optInt("elementId") else null,
            text = obj.optString("text").takeIf { obj.has("text") && !obj.isNull("text") },
            submit = obj.optBoolean("submit", false),
            vaultDomain = obj.optString("vaultDomain").takeIf { it.isNotBlank() },
            usernameElementId = if (obj.has("usernameElementId") && !obj.isNull("usernameElementId")) obj.optInt("usernameElementId") else null,
            passwordElementId = if (obj.has("passwordElementId") && !obj.isNull("passwordElementId")) obj.optInt("passwordElementId") else null,
            submitElementId = if (obj.has("submitElementId") && !obj.isNull("submitElementId")) obj.optInt("submitElementId") else null,
            scrollDirection = obj.optString("scrollDirection", "DOWN"),
            reason = obj.optString("reason").takeIf { it.isNotBlank() },
            finalSummary = obj.optString("finalSummary").takeIf { it.isNotBlank() }
        )
    }
}
