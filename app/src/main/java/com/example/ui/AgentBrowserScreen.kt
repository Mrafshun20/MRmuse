package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.agent.AgentPhase
import com.example.agent.AgentStepLog
import com.example.agent.MuseBrowserEngine
import com.example.agent.PendingLoginApproval
import com.example.agent.StepStatus
import com.example.ai.AiProvider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MuseAmber
import com.example.ui.theme.MuseAmberContainer
import com.example.ui.theme.MuseCoral
import com.example.ui.theme.MuseCyan
import com.example.ui.theme.MuseCyanContainer
import com.example.ui.theme.MuseEmerald
import com.example.ui.theme.MuseIndigo
import com.example.ui.theme.MuseIndigoContainer
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.MuseUiState

@Composable
fun AgentBrowserScreen(
    uiState: MuseUiState,
    browserEngine: MuseBrowserEngine,
    isVisible: Boolean,
    currentUrl: String,
    loadProgress: Int,
    isLoadingPage: Boolean,
    canGoBack: Boolean,
    isDesktopMode: Boolean,
    onNavigate: (String) -> Unit,
    onGoBack: () -> Unit,
    onReload: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onGoalInputChange: (String) -> Unit,
    onRunMission: () -> Unit,
    onStopAgent: () -> Unit,
    onRequestManualTakeover: () -> Unit,
    onResumeFromTakeover: () -> Unit,
    onRespondLoginApproval: (Boolean) -> Unit,
    onToggleDomBadges: () -> Unit,
    onToggleTimeline: () -> Unit,
    onDismissSummary: () -> Unit,
    onDismissError: () -> Unit,
    savedApiKey: String,
    selectedProvider: AiProvider,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSelectProvider: (AiProvider) -> Unit,
    onDismissApiKeySetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var urlDraft by remember { mutableStateOf(currentUrl) }
    var isEditingUrl by remember { mutableStateOf(false) }

    LaunchedEffect(currentUrl, isEditingUrl) {
        if (!isEditingUrl) {
            urlDraft = currentUrl
        }
    }

    val isRunning = uiState.phase == AgentPhase.OBSERVING ||
        uiState.phase == AgentPhase.THINKING ||
        uiState.phase == AgentPhase.ACTING

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Sleek Precision Top Browser Bar
        BrowserTopBar(
            urlDraft = urlDraft,
            canGoBack = canGoBack,
            isDesktopMode = isDesktopMode,
            isLoadingPage = isLoadingPage,
            loadProgress = loadProgress,
            onUrlChange = {
                isEditingUrl = true
                urlDraft = it
            },
            onSubmitUrl = {
                isEditingUrl = false
                focusManager.clearFocus()
                onNavigate(urlDraft)
            },
            onGoBack = onGoBack,
            onReload = onReload,
            onToggleDesktopMode = onToggleDesktopMode
        )

        // 2. Live WebView Maneuvering Viewport + Floating Agent HUD
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // Keep WebView in LTR so websites render natively without forced RTL flipping
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            browserEngine.attachWebView(this)
                        }
                    },
                    update = { webView ->
                        webView.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.GONE
                        browserEngine.attachWebView(webView)
                    },
                    onRelease = { webView ->
                        browserEngine.detachWebView(webView)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("muse_live_webview")
                )
            }

            // Luminous active border pulse while Muse is actively maneuvering
            if (isRunning) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(listOf(MuseCyan, MuseIndigo)),
                            shape = RoundedCornerShape(0.dp)
                        )
                )
            }

            // Floating Agent Status HUD Pill at top of viewport
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.phase != AgentPhase.IDLE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                LiveAgentHudPill(
                    phase = uiState.phase,
                    step = uiState.currentStep,
                    maxSteps = uiState.maxSteps,
                    thought = uiState.latestThought,
                    isRunning = isRunning,
                    onManualTakeover = onRequestManualTakeover,
                    onResume = onResumeFromTakeover,
                    onStop = onStopAgent
                )
            }

            // Bottom Overlay Stack inside Viewport (Approvals, Takeover, Results, Errors)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Pending Secure Login Approval Card
                AnimatedVisibility(visible = uiState.pendingLoginApproval != null) {
                    uiState.pendingLoginApproval?.let { pending ->
                        LoginApprovalCard(
                            approval = pending,
                            onApprove = { onRespondLoginApproval(true) },
                            onDeny = { onRespondLoginApproval(false) }
                        )
                    }
                }

                // Human Takeover Card (CAPTCHA / 2FA / Manual Control)
                AnimatedVisibility(visible = uiState.phase == AgentPhase.HUMAN_TAKEOVER) {
                    HumanTakeoverBanner(
                        reason = uiState.takeoverReason
                            ?: stringResource(R.string.takeover_banner_hint),
                        onResume = onResumeFromTakeover,
                        onStop = onStopAgent
                    )
                }

                // Mission Completed Result Card
                AnimatedVisibility(visible = !uiState.finalSummary.isNullOrBlank()) {
                    MissionSummaryCard(
                        summary = uiState.finalSummary.orEmpty(),
                        stepCount = uiState.stepLogs.size,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Muse Result", uiState.finalSummary))
                        },
                        onDismiss = onDismissSummary
                    )
                }

                // Transparent Error Card
                AnimatedVisibility(visible = !uiState.errorMessage.isNullOrBlank()) {
                    ErrorStatusCard(
                        message = uiState.errorMessage.orEmpty(),
                        onDismiss = onDismissError
                    )
                }

                // No AI key yet — offer the in-app key entry right here.
                AnimatedVisibility(visible = uiState.needsApiKey) {
                    ApiKeySettingsCard(
                        selectedProvider = selectedProvider,
                        savedKey = savedApiKey,
                        onSaveKey = onSaveApiKey,
                        onClearKey = onClearApiKey,
                        onSelectProvider = onSelectProvider,
                        onDismiss = onDismissApiKeySetup
                    )
                }
            }
        }

        // 3. Expandable Live Step Timeline Drawer
        if (uiState.stepLogs.isNotEmpty()) {
            StepTimelineDrawer(
                steps = uiState.stepLogs,
                expanded = uiState.isTimelineExpanded,
                onToggle = onToggleTimeline
            )
        }

        // 4. Docked Muse Command Composer
        MuseCommandComposer(
            goalInput = uiState.goalInput,
            isRunning = isRunning || uiState.phase == AgentPhase.WAITING_APPROVAL,
            showDomBadges = uiState.showDomBadges,
            onGoalChange = onGoalInputChange,
            onToggleDomBadges = onToggleDomBadges,
            onRun = {
                focusManager.clearFocus()
                onRunMission()
            },
            onStop = onStopAgent
        )
    }
}

@Composable
private fun BrowserTopBar(
    urlDraft: String,
    canGoBack: Boolean,
    isDesktopMode: Boolean,
    isLoadingPage: Boolean,
    loadProgress: Int,
    onUrlChange: (String) -> Unit,
    onSubmitUrl: () -> Unit,
    onGoBack: () -> Unit,
    onReload: () -> Unit,
    onToggleDesktopMode: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onGoBack,
                    enabled = canGoBack,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("browser_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                    )
                }

                // LTR Omnibox Pill
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ObsidianSurfaceElevated)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (urlDraft.startsWith("https://")) MuseCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (urlDraft.isBlank()) {
                                Text(
                                    text = "https://...",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = urlDraft,
                                onValueChange = onUrlChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MuseCyan),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { onSubmitUrl() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("url_omnibox_input")
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onReload,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("browser_reload_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.action_reload),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onToggleDesktopMode,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("desktop_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (isDesktopMode) Icons.Default.Computer else Icons.Default.Smartphone,
                        contentDescription = stringResource(
                            if (isDesktopMode) R.string.action_desktop_mode else R.string.action_mobile_mode
                        ),
                        tint = if (isDesktopMode) MuseCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isLoadingPage && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MuseCyan,
                    trackColor = Color.Transparent
                )
            }
        }
    }
}

@Composable
private fun LiveAgentHudPill(
    phase: AgentPhase,
    step: Int,
    maxSteps: Int,
    thought: String,
    isRunning: Boolean,
    onManualTakeover: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    val statusText = when (phase) {
        AgentPhase.OBSERVING -> stringResource(R.string.status_observing)
        AgentPhase.THINKING -> stringResource(R.string.status_thinking)
        AgentPhase.ACTING -> stringResource(R.string.status_acting)
        AgentPhase.WAITING_APPROVAL -> stringResource(R.string.status_waiting_approval)
        AgentPhase.HUMAN_TAKEOVER -> stringResource(R.string.status_takeover)
        AgentPhase.COMPLETED -> stringResource(R.string.status_completed)
        AgentPhase.ERROR -> stringResource(R.string.status_error)
        AgentPhase.IDLE -> stringResource(R.string.status_idle)
    }

    val accentColor = when (phase) {
        AgentPhase.WAITING_APPROVAL, AgentPhase.HUMAN_TAKEOVER -> MuseAmber
        AgentPhase.COMPLETED -> MuseEmerald
        AgentPhase.ERROR -> MuseCoral
        else -> MuseCyan
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }

                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (step > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ObsidianSurfaceElevated
                        ) {
                            Text(
                                text = "$step/$maxSteps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isRunning) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MuseAmberContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onManualTakeover)
                                .testTag("takeover_hud_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PanTool,
                                    contentDescription = stringResource(R.string.action_takeover),
                                    tint = MuseAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_takeover),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MuseAmber
                                )
                            }
                        }
                    }

                    if (phase == AgentPhase.HUMAN_TAKEOVER) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MuseCyanContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onResume)
                                .testTag("resume_hud_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = stringResource(R.string.action_resume_agent),
                                    tint = MuseCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_resume_agent),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MuseCyan
                                )
                            }
                        }
                    }

                    if (isRunning || phase == AgentPhase.WAITING_APPROVAL || phase == AgentPhase.HUMAN_TAKEOVER) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onStop)
                                .testTag("stop_hud_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = stringResource(R.string.action_stop_agent),
                                tint = MuseCoral,
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(15.dp)
                            )
                        }
                    }
                }
            }

            if (thought.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = thought,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (step > 0 && maxSteps > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (step.toFloat() / maxSteps).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = accentColor,
                    trackColor = ObsidianSurfaceElevated
                )
            }
        }
    }
}

@Composable
private fun LoginApprovalCard(
    approval: PendingLoginApproval,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface.copy(alpha = 0.98f),
        border = BorderStroke(1.5.dp, MuseAmber),
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MuseAmberContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = null,
                        tint = MuseAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.approval_login_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MuseAmber
                    )
                    Text(
                        text = "${approval.siteName} (${approval.domain})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = SpaceGroteskFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurfaceElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = stringResource(R.string.cd_security_shield),
                        tint = MuseCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "حساب: ${approval.username} • تزریق مستقیم روی مرورگر بدون ارسال رمز به AI",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("deny_login_button")
                ) {
                    Text(text = stringResource(R.string.approval_deny))
                }
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MuseIndigo,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("approve_login_button")
                ) {
                    Text(text = stringResource(R.string.approval_allow_once))
                }
            }
        }
    }
}

@Composable
private fun HumanTakeoverBanner(
    reason: String,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface.copy(alpha = 0.97f),
        border = BorderStroke(1.2.dp, MuseCyan),
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PanTool,
                    contentDescription = null,
                    tint = MuseCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.takeover_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MuseCyan
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("takeover_stop_button")
                ) {
                    Text(stringResource(R.string.action_stop_agent))
                }
                Button(
                    onClick = onResume,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MuseCyan,
                        contentColor = Color(0xFF042222)
                    ),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(48.dp)
                        .testTag("takeover_resume_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_return_to_muse),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MissionSummaryCard(
    summary: String,
    stepCount: Int,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianSurface.copy(alpha = 0.98f),
        border = BorderStroke(1.2.dp, MuseEmerald.copy(alpha = 0.8f)),
        shadowElevation = 12.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MuseEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "گزارش نهایی Muse ($stepCount گام)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MuseEmerald
                    )
                }
                Row {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = stringResource(R.string.action_copy_result),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("dismiss_summary_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ErrorStatusCard(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MuseCoral),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MuseCoral,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = MuseCoral,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun StepTimelineDrawer(
    steps: List<AgentStepLog>,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("timeline_toggle_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MuseIndigo,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.action_toggle_timeline)} (${steps.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(steps.reversed()) { step ->
                        val chipColor = when (step.status) {
                            StepStatus.SUCCESS -> MuseEmerald
                            StepStatus.WAITING -> MuseAmber
                            StepStatus.FAILED -> MuseCoral
                            StepStatus.RUNNING -> MuseCyan
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianSurfaceElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = chipColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "#${step.stepNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chipColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.actionLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = step.thought,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MuseCommandComposer(
    goalInput: String,
    isRunning: Boolean,
    showDomBadges: Boolean,
    onGoalChange: (String) -> Unit,
    onToggleDomBadges: () -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = ObsidianSurface,
        tonalElevation = 4.dp
    ) {
        androidx.compose.foundation.layout.Column {
        if (goalInput.isBlank() && !isRunning) {
            val suggestions = listOf(
                stringResource(R.string.suggestion_wikipedia),
                stringResource(R.string.suggestion_hackernews),
                stringResource(R.string.suggestion_price)
            )
            androidx.compose.foundation.lazy.LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                items(suggestions.size) { index ->
                    val text = suggestions[index]
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ObsidianSurfaceElevated,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onGoalChange(text) }
                            .testTag("muse_suggestion_$index")
                    ) {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium,
                            color = MuseCyan,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onToggleDomBadges,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (showDomBadges) MuseIndigoContainer else ObsidianSurfaceElevated)
                    .testTag("toggle_dom_badges_button")
            ) {
                Icon(
                    imageVector = if (showDomBadges) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = stringResource(R.string.action_clear_markers),
                    tint = if (showDomBadges) MuseCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurfaceElevated)
                    .border(
                        width = 1.dp,
                        color = if (goalInput.isNotBlank()) MuseIndigo.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (goalInput.isBlank()) {
                    Text(
                        text = stringResource(R.string.command_input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = goalInput,
                    onValueChange = onGoalChange,
                    maxLines = 3,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MuseCyan),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (goalInput.isNotBlank() && !isRunning) onRun()
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("muse_command_input")
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .alpha(if (isRunning || goalInput.isNotBlank()) 1f else 0.45f)
                    .clip(RoundedCornerShape(15.dp))
                    .background(
                        brush = if (isRunning) {
                            Brush.linearGradient(listOf(MuseCoral, Color(0xFFD93848)))
                        } else {
                            Brush.linearGradient(listOf(MuseIndigo, MuseCyan))
                        }
                    )
                    .clickable {
                        if (isRunning) onStop() else if (goalInput.isNotBlank()) onRun()
                    }
                    .testTag("muse_run_or_stop_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(
                        if (isRunning) R.string.action_stop_agent else R.string.action_run_agent
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        }
    }
}
