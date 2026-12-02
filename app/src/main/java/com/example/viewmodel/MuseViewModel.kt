package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.agent.AgentActionType
import com.example.agent.AgentPhase
import com.example.agent.AgentStepLog
import com.example.agent.MuseBrowserEngine
import com.example.agent.PendingLoginApproval
import com.example.agent.StepStatus
import com.example.agent.VaultDomainHint
import com.example.ai.AiProvider
import com.example.ai.MissingApiKeyException
import com.example.ai.MuseAiPlanner
import com.example.data.ApiKeyStore
import com.example.data.MuseRepository
import com.example.data.local.MuseDatabase
import com.example.data.local.RunHistoryEntity
import com.example.data.local.SavedMissionEntity
import com.example.data.local.SiteCredentialEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MuseTab {
    AGENT,
    MISSIONS,
    VAULT
}

data class MuseUiState(
    val selectedTab: MuseTab = MuseTab.AGENT,
    val goalInput: String = "",
    val activeGoal: String = "",
    val phase: AgentPhase = AgentPhase.IDLE,
    val currentStep: Int = 0,
    val maxSteps: Int = 16,
    val latestThought: String = "",
    val stepLogs: List<AgentStepLog> = emptyList(),
    val pendingLoginApproval: PendingLoginApproval? = null,
    val takeoverReason: String? = null,
    val finalSummary: String? = null,
    val errorMessage: String? = null,
    val needsApiKey: Boolean = false,
    val showDomBadges: Boolean = true,
    val isTimelineExpanded: Boolean = false,
    val snackbarMessage: String? = null
)

class MuseViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MuseViewModel"
        private const val MAX_STEPS = 16
    }

    private val database = MuseDatabase.getInstance(application)
    private val repository = MuseRepository(database.museDao())
    private val apiKeyStore = ApiKeyStore(application)
    private val planner = MuseAiPlanner(
        credentialsProvider = {
            val provider = apiKeyStore.currentProvider()
            val key = apiKeyStore.currentKeyFor(provider)
                .ifBlank { if (provider == AiProvider.GEMINI) BuildConfig.GEMINI_API_KEY else "" }
            provider to key
        }
    )
    val browserEngine = MuseBrowserEngine()

    /** The AI provider the user picked (Gemini by default). */
    val selectedProvider: StateFlow<AiProvider> = apiKeyStore.selectedProvider
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiProvider.GEMINI)

    /** The key saved for the currently selected provider ("" when none yet). */
    val savedApiKey: StateFlow<String> = selectedProvider
        .flatMapLatest { apiKeyStore.keyFlow(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    val credentials: StateFlow<List<SiteCredentialEntity>> = repository.credentials
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val missions: StateFlow<List<SavedMissionEntity>> = repository.missions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val runHistory: StateFlow<List<RunHistoryEntity>> = repository.runHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(MuseUiState())
    val uiState: StateFlow<MuseUiState> = _uiState.asStateFlow()

    private var agentJob: Job? = null
    private var loginApprovalDeferred: CompletableDeferred<Boolean>? = null
    private var takeoverResumeDeferred: CompletableDeferred<Unit>? = null

    init {
        viewModelScope.launch {
            repository.seedDefaultMissionsIfEmpty()
        }
    }

    fun selectTab(tab: MuseTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateGoalInput(text: String) {
        _uiState.update { it.copy(goalInput = text) }
    }

    fun toggleDomBadges() {
        val next = !_uiState.value.showDomBadges
        _uiState.update { it.copy(showDomBadges = next) }
        if (!next) {
            viewModelScope.launch { browserEngine.clearVisualMarkers() }
        }
    }

    fun toggleTimelineExpanded() {
        _uiState.update { it.copy(isTimelineExpanded = !it.isTimelineExpanded) }
    }

    fun dismissFinalSummary() {
        _uiState.update {
            it.copy(
                finalSummary = null,
                phase = if (it.phase == AgentPhase.COMPLETED) AgentPhase.IDLE else it.phase
            )
        }
    }

    fun dismissError() {
        _uiState.update {
            it.copy(
                errorMessage = null,
                phase = if (it.phase == AgentPhase.ERROR) AgentPhase.IDLE else it.phase
            )
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun dismissApiKeySetup() {
        _uiState.update { it.copy(needsApiKey = false) }
    }

    fun saveApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isBlank()) return
        val resumeGoal = _uiState.value.activeGoal
        val wasNeeded = _uiState.value.needsApiKey
        viewModelScope.launch {
            apiKeyStore.saveKeyFor(apiKeyStore.currentProvider(), trimmed)
            _uiState.update {
                it.copy(
                    needsApiKey = false,
                    snackbarMessage = getApplication<Application>()
                        .getString(R.string.api_key_saved_snackbar)
                )
            }
            // The mission stopped only because no key was set — run it now.
            if (wasNeeded && resumeGoal.isNotBlank()) {
                startAgentMission(goal = resumeGoal)
            }
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            apiKeyStore.clearKeyFor(apiKeyStore.currentProvider())
            _uiState.update {
                it.copy(
                    snackbarMessage = getApplication<Application>()
                        .getString(R.string.api_key_cleared_snackbar)
                )
            }
        }
    }

    fun selectProvider(provider: AiProvider) {
        val resumeGoal = _uiState.value.activeGoal
        val wasNeeded = _uiState.value.needsApiKey
        viewModelScope.launch {
            apiKeyStore.saveProvider(provider)
            // The mission was waiting for a key and the newly picked
            // provider already has one saved — run it now.
            if (wasNeeded && resumeGoal.isNotBlank() &&
                apiKeyStore.currentKeyFor(provider).isNotBlank()
            ) {
                _uiState.update { it.copy(needsApiKey = false) }
                startAgentMission(goal = resumeGoal)
            }
        }
    }

    fun navigateToUrl(rawInput: String) {
        viewModelScope.launch {
            browserEngine.navigate(rawInput)
        }
    }

    fun openUrlInBrowserForManualLogin(url: String) {
        _uiState.update { it.copy(selectedTab = MuseTab.AGENT) }
        viewModelScope.launch {
            browserEngine.navigate(url)
        }
    }

    fun reloadBrowser() {
        viewModelScope.launch { browserEngine.reload() }
    }

    fun browserGoBack() {
        viewModelScope.launch { browserEngine.goBack() }
    }

    fun toggleDesktopMode() {
        viewModelScope.launch { browserEngine.toggleDesktopMode() }
    }

    fun clearBrowserCookies() {
        viewModelScope.launch {
            browserEngine.clearAllCookies()
            _uiState.update {
                it.copy(snackbarMessage = "تمام کوکی‌ها و نشست‌های مرورگر پاک شدند")
            }
        }
    }

    fun startMissionFromTemplate(mission: SavedMissionEntity) {
        _uiState.update {
            it.copy(
                selectedTab = MuseTab.AGENT,
                goalInput = mission.prompt
            )
        }
        startAgentMission(goal = mission.prompt, startUrl = mission.startUrl.takeIf { it.isNotBlank() })
    }

    fun startAgentMission(goal: String = _uiState.value.goalInput, startUrl: String? = null) {
        val trimmedGoal = goal.trim()
        if (trimmedGoal.isBlank()) return

        stopAgent()

        val initialUrl = startUrl ?: browserEngine.currentUrl.value
        _uiState.update {
            it.copy(
                selectedTab = MuseTab.AGENT,
                activeGoal = trimmedGoal,
                goalInput = "",
                phase = AgentPhase.OBSERVING,
                currentStep = 0,
                maxSteps = MAX_STEPS,
                latestThought = "در حال آماده‌سازی مرورگر و بررسی صفحه...",
                stepLogs = emptyList(),
                pendingLoginApproval = null,
                takeoverReason = null,
                finalSummary = null,
                errorMessage = null,
                isTimelineExpanded = false
            )
        }

        agentJob = viewModelScope.launch {
            runAutonomousLoop(trimmedGoal, startUrl, initialUrl)
        }
    }

    fun stopAgent() {
        loginApprovalDeferred?.cancel()
        loginApprovalDeferred = null
        takeoverResumeDeferred?.cancel()
        takeoverResumeDeferred = null
        agentJob?.cancel()
        agentJob = null

        viewModelScope.launch {
            browserEngine.clearVisualMarkers()
        }
        _uiState.update {
            it.copy(
                phase = AgentPhase.IDLE,
                pendingLoginApproval = null,
                takeoverReason = null
            )
        }
    }

    fun requestManualTakeoverByUser() {
        val currentPhase = _uiState.value.phase
        if (currentPhase == AgentPhase.OBSERVING ||
            currentPhase == AgentPhase.THINKING ||
            currentPhase == AgentPhase.ACTING
        ) {
            takeoverResumeDeferred = CompletableDeferred()
            viewModelScope.launch { browserEngine.clearVisualMarkers() }
            _uiState.update {
                it.copy(
                    phase = AgentPhase.HUMAN_TAKEOVER,
                    takeoverReason = "شما کنترل دستی مرورگر را در دست گرفتید. پس از انجام کار، «ادامه بده» را بزنید."
                )
            }
        }
    }

    fun resumeFromTakeover() {
        _uiState.update {
            it.copy(
                phase = AgentPhase.OBSERVING,
                takeoverReason = null
            )
        }
        takeoverResumeDeferred?.complete(Unit)
        takeoverResumeDeferred = null
    }

    fun respondToLoginApproval(approved: Boolean) {
        _uiState.update { it.copy(pendingLoginApproval = null) }
        loginApprovalDeferred?.complete(approved)
        loginApprovalDeferred = null
    }

    // Vault CRUD
    fun saveCredential(
        siteName: String,
        domain: String,
        loginUrl: String,
        username: String,
        password: String
    ) {
        viewModelScope.launch {
            try {
                repository.saveCredential(siteName, domain, loginUrl, username, password)
                _uiState.update {
                    it.copy(snackbarMessage = "حساب $siteName با رمزنگاری محلی ذخیره شد")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving credential", e)
                _uiState.update {
                    it.copy(snackbarMessage = "خطا در رمزنگاری و ذخیره حساب")
                }
            }
        }
    }

    fun deleteCredential(id: Long) {
        viewModelScope.launch { repository.deleteCredential(id) }
    }

    // Missions CRUD
    fun saveCustomMission(title: String, prompt: String, startUrl: String) {
        viewModelScope.launch {
            repository.saveMission(title, prompt, startUrl)
            _uiState.update {
                it.copy(snackbarMessage = "مأموریت «$title» ذخیره شد")
            }
        }
    }

    fun deleteMission(id: Long) {
        viewModelScope.launch { repository.deleteMission(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteRunHistory(id) }
    }

    private suspend fun runAutonomousLoop(
        goal: String,
        startUrl: String?,
        initialUrl: String
    ) {
        var executedSteps = 0
        try {
            if (!startUrl.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        phase = AgentPhase.ACTING,
                        latestThought = "باز کردن آدرس شروع: $startUrl"
                    )
                }
                browserEngine.navigate(startUrl)
                browserEngine.waitForPageSettle()
            } else {
                // Give WebView a brief moment if it's currently loading
                if (browserEngine.isLoadingPage.value) {
                    browserEngine.waitForPageSettle()
                }
            }

            for (step in 1..MAX_STEPS) {
                // If user manually paused for takeover before this step
                awaitTakeoverIfActive()

                executedSteps = step
                _uiState.update {
                    it.copy(
                        phase = AgentPhase.OBSERVING,
                        currentStep = step,
                        latestThought = "اسکن عناصر تعاملی صفحه (گام $step)..."
                    )
                }

                val snapshot = browserEngine.captureDomSnapshot(showMarkers = _uiState.value.showDomBadges)
                val screenshot = browserEngine.captureScreenshot()

                awaitTakeoverIfActive()

                _uiState.update {
                    it.copy(
                        phase = AgentPhase.THINKING,
                        latestThought = "Muse در حال تحلیل صفحه و انتخاب بهترین مانور..."
                    )
                }

                // Never pass plaintext passwords to the AI — only domain & masked username hints!
                val vaultHints = repository.getAllCredentialsOnce().map { cred ->
                    VaultDomainHint(
                        siteName = cred.siteName,
                        domain = cred.domain,
                        loginUrl = cred.loginUrl,
                        usernameMasked = maskUsername(cred.username)
                    )
                }

                val planned = planner.planNextStep(
                    goal = goal,
                    snapshot = snapshot,
                    screenshot = screenshot,
                    history = _uiState.value.stepLogs,
                    vaultHints = vaultHints,
                    stepNumber = step,
                    maxSteps = MAX_STEPS
                )

                awaitTakeoverIfActive()

                _uiState.update {
                    it.copy(
                        phase = AgentPhase.ACTING,
                        latestThought = planned.thought
                    )
                }

                when (planned.action) {
                    AgentActionType.NAVIGATE -> {
                        val targetUrl = planned.url ?: MuseBrowserEngine.HOME_URL
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "انتقال به آدرس",
                                thought = planned.thought,
                                detail = targetUrl,
                                status = StepStatus.SUCCESS
                            )
                        )
                        browserEngine.navigate(targetUrl)
                        browserEngine.waitForPageSettle()
                    }

                    AgentActionType.CLICK -> {
                        val elId = planned.elementId ?: 0
                        val result = browserEngine.clickElement(elId)
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "کلیک روی #$elId",
                                thought = planned.thought,
                                detail = result,
                                status = if (result.contains("not found")) StepStatus.FAILED else StepStatus.SUCCESS
                            )
                        )
                        browserEngine.waitForPageSettle(3_800L)
                    }

                    AgentActionType.TYPE -> {
                        val elId = planned.elementId ?: 0
                        val text = planned.text.orEmpty()
                        val result = browserEngine.typeIntoElement(elId, text, planned.submit)
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "تایپ در #$elId",
                                thought = planned.thought,
                                detail = if (planned.submit) "$result + ارسال" else result,
                                status = if (result.contains("not found")) StepStatus.FAILED else StepStatus.SUCCESS
                            )
                        )
                        if (planned.submit) {
                            browserEngine.waitForPageSettle(4_200L)
                        } else {
                            delay(650L)
                        }
                    }

                    AgentActionType.FILL_CREDENTIAL -> {
                        val lookupKey = planned.vaultDomain ?: snapshot.url
                        val matchedCred = repository.findMatchingCredential(lookupKey)
                            ?: repository.findMatchingCredential(snapshot.url)

                        if (matchedCred == null) {
                            val reason = "حسابی برای دامنه ${MuseRepository.normalizeDomain(snapshot.url)} در خزانه پیدا نشد. لطفاً دستی وارد شوید و «ادامه بده» را بزنید."
                            pauseForHumanTakeover(step, planned.thought, reason)
                        } else {
                            val approvalRequest = PendingLoginApproval(
                                siteName = matchedCred.siteName,
                                domain = matchedCred.domain,
                                username = matchedCred.username,
                                credentialId = matchedCred.id,
                                usernameElementId = planned.usernameElementId ?: 0,
                                passwordElementId = planned.passwordElementId ?: 0,
                                submitElementId = planned.submitElementId ?: 0,
                                reason = planned.thought
                            )
                            val deferred = CompletableDeferred<Boolean>()
                            loginApprovalDeferred = deferred
                            _uiState.update {
                                it.copy(
                                    phase = AgentPhase.WAITING_APPROVAL,
                                    pendingLoginApproval = approvalRequest
                                )
                            }

                            val approved = deferred.await()
                            if (approved) {
                                _uiState.update { it.copy(phase = AgentPhase.ACTING) }
                                val decryptedPassword = repository.decryptPassword(matchedCred)
                                val fillResult = browserEngine.fillLoginCredentials(
                                    usernameElementId = approvalRequest.usernameElementId,
                                    passwordElementId = approvalRequest.passwordElementId,
                                    submitElementId = approvalRequest.submitElementId,
                                    username = matchedCred.username,
                                    password = decryptedPassword
                                )
                                appendStep(
                                    AgentStepLog(
                                        stepNumber = step,
                                        actionLabel = "ورود امن به ${matchedCred.siteName}",
                                        thought = planned.thought,
                                        detail = "تأیید کاربر انجام شد • $fillResult",
                                        status = StepStatus.SUCCESS
                                    )
                                )
                                browserEngine.waitForPageSettle(5_000L)
                            } else {
                                pauseForHumanTakeover(
                                    step,
                                    planned.thought,
                                    "ورود خودکار توسط شما رد شد. در صورت تمایل دستی وارد شوید و «ادامه بده» را بزنید."
                                )
                            }
                        }
                    }

                    AgentActionType.SCROLL -> {
                        val dir = planned.scrollDirection
                        val result = browserEngine.scrollPage(dir)
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = if (dir.equals("UP", true)) "اسکرول به بالا" else "اسکرول به پایین",
                                thought = planned.thought,
                                detail = result,
                                status = StepStatus.SUCCESS
                            )
                        )
                        delay(800L)
                    }

                    AgentActionType.GO_BACK -> {
                        val wentBack = browserEngine.goBack()
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "بازگشت به صفحه قبل",
                                thought = planned.thought,
                                detail = if (wentBack) "بازگشت انجام شد" else "صفحه قبلی وجود نداشت",
                                status = if (wentBack) StepStatus.SUCCESS else StepStatus.FAILED
                            )
                        )
                        browserEngine.waitForPageSettle(3_500L)
                    }

                    AgentActionType.WAIT -> {
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "انتظار برای بارگذاری",
                                thought = planned.thought,
                                detail = "۲ ثانیه صبر برای تکمیل صفحه",
                                status = StepStatus.SUCCESS
                            )
                        )
                        delay(2_000L)
                    }

                    AgentActionType.REQUEST_TAKEOVER -> {
                        val reason = planned.reason
                            ?: "برای ادامه (مانند کپچا، کد تأیید یا ورود دستی) نیاز به کمک شماست."
                        pauseForHumanTakeover(step, planned.thought, reason)
                    }

                    AgentActionType.DONE -> {
                        val summary = planned.finalSummary?.ifBlank { null } ?: planned.thought
                        appendStep(
                            AgentStepLog(
                                stepNumber = step,
                                actionLabel = "اتمام مأموریت",
                                thought = planned.thought,
                                detail = "کار با موفقیت تکمیل شد",
                                status = StepStatus.SUCCESS
                            )
                        )
                        browserEngine.clearVisualMarkers()
                        _uiState.update {
                            it.copy(
                                phase = AgentPhase.COMPLETED,
                                finalSummary = summary,
                                latestThought = "مأموریت با موفقیت انجام شد."
                            )
                        }
                        repository.logRunHistory(
                            goal = goal,
                            startUrl = initialUrl,
                            finalUrl = browserEngine.currentUrl.value,
                            status = "موفق",
                            summary = summary,
                            stepCount = executedSteps
                        )
                        return
                    }
                }
            }

            // Reached max steps gracefully
            browserEngine.clearVisualMarkers()
            val maxMsg = "سقف $MAX_STEPS گام برای این مأموریت به پایان رسید. آخرین وضعیت روی مرورگر قابل مشاهده است."
            _uiState.update {
                it.copy(
                    phase = AgentPhase.COMPLETED,
                    finalSummary = maxMsg
                )
            }
            repository.logRunHistory(
                goal = goal,
                startUrl = initialUrl,
                finalUrl = browserEngine.currentUrl.value,
                status = "پایان سقف گام",
                summary = maxMsg,
                stepCount = executedSteps
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: MissingApiKeyException) {
            Log.w(TAG, "Mission stopped: no AI key configured", e)
            browserEngine.clearVisualMarkers()
            _uiState.update {
                it.copy(
                    phase = AgentPhase.IDLE,
                    needsApiKey = true,
                    errorMessage = null,
                    pendingLoginApproval = null,
                    takeoverReason = null
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Autonomous agent loop failed", e)
            browserEngine.clearVisualMarkers()
            val errMsg = e.localizedMessage ?: "خطای غیرمنتظره در اجرای مأموریت."
            _uiState.update {
                it.copy(
                    phase = AgentPhase.ERROR,
                    errorMessage = errMsg,
                    pendingLoginApproval = null,
                    takeoverReason = null
                )
            }
            repository.logRunHistory(
                goal = goal,
                startUrl = initialUrl,
                finalUrl = browserEngine.currentUrl.value,
                status = "خطا",
                summary = errMsg,
                stepCount = executedSteps
            )
        }
    }

    private suspend fun pauseForHumanTakeover(step: Int, thought: String, reason: String) {
        browserEngine.clearVisualMarkers()
        appendStep(
            AgentStepLog(
                stepNumber = step,
                actionLabel = "واگذاری کنترل به کاربر",
                thought = thought,
                detail = reason,
                status = StepStatus.WAITING
            )
        )
        val deferred = CompletableDeferred<Unit>()
        takeoverResumeDeferred = deferred
        _uiState.update {
            it.copy(
                phase = AgentPhase.HUMAN_TAKEOVER,
                takeoverReason = reason
            )
        }
        deferred.await()
        browserEngine.waitForPageSettle(2_500L)
    }

    private suspend fun awaitTakeoverIfActive() {
        val pending = takeoverResumeDeferred
        if (pending != null && !pending.isCompleted) {
            pending.await()
        }
    }

    private fun appendStep(log: AgentStepLog) {
        _uiState.update { state ->
            state.copy(stepLogs = state.stepLogs + log)
        }
    }

    private fun maskUsername(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length <= 3) return "***"
        return "${trimmed.take(2)}***${trimmed.takeLast(2)}"
    }
}
