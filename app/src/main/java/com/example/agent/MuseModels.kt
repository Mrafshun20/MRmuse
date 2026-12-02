package com.example.agent

data class DomElementInfo(
    val id: Int,
    val tag: String,
    val type: String,
    val role: String,
    val label: String,
    val placeholder: String,
    val name: String,
    val value: String,
    val href: String,
    val isPassword: Boolean
)

data class PageSnapshot(
    val url: String,
    val title: String,
    val pageText: String,
    val elements: List<DomElementInfo>,
    val scrollY: Int,
    val scrollHeight: Int,
    val viewportHeight: Int,
    val hasPasswordField: Boolean,
    val hasCaptchaHint: Boolean
)

enum class AgentActionType {
    NAVIGATE,
    CLICK,
    TYPE,
    FILL_CREDENTIAL,
    SCROLL,
    GO_BACK,
    WAIT,
    REQUEST_TAKEOVER,
    DONE
}

data class PlannedAction(
    val thought: String,
    val action: AgentActionType,
    val url: String? = null,
    val elementId: Int? = null,
    val text: String? = null,
    val submit: Boolean = false,
    val vaultDomain: String? = null,
    val usernameElementId: Int? = null,
    val passwordElementId: Int? = null,
    val submitElementId: Int? = null,
    val scrollDirection: String = "DOWN",
    val reason: String? = null,
    val finalSummary: String? = null
)

enum class AgentPhase {
    IDLE,
    OBSERVING,
    THINKING,
    ACTING,
    WAITING_APPROVAL,
    HUMAN_TAKEOVER,
    COMPLETED,
    ERROR
}

enum class StepStatus {
    RUNNING,
    SUCCESS,
    WAITING,
    FAILED
}

data class AgentStepLog(
    val stepNumber: Int,
    val actionLabel: String,
    val thought: String,
    val detail: String,
    val status: StepStatus,
    val timestamp: Long = System.currentTimeMillis()
)

data class PendingLoginApproval(
    val siteName: String,
    val domain: String,
    val username: String,
    val credentialId: Long,
    val usernameElementId: Int,
    val passwordElementId: Int,
    val submitElementId: Int,
    val reason: String
)

data class VaultDomainHint(
    val siteName: String,
    val domain: String,
    val loginUrl: String,
    val usernameMasked: String
)
