package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AgentBrowserScreen
import com.example.ui.MissionsScreen
import com.example.ui.VaultScreen
import com.example.ui.theme.MuseCyan
import com.example.ui.theme.MuseIndigo
import com.example.ui.theme.MuseIndigoContainer
import com.example.ui.theme.MuseTheme
import com.example.ui.theme.ObsidianSurface
import com.example.viewmodel.MuseTab
import com.example.viewmodel.MuseViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            MuseTheme(darkTheme = true) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    MuseRootApp()
                }
            }
        }
    }
}

@Composable
private fun MuseRootApp(
    viewModel: MuseViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val credentials by viewModel.credentials.collectAsStateWithLifecycle()
    val savedApiKey by viewModel.savedApiKey.collectAsStateWithLifecycle()
    val selectedProvider by viewModel.selectedProvider.collectAsStateWithLifecycle()
    val missions by viewModel.missions.collectAsStateWithLifecycle()
    val runHistory by viewModel.runHistory.collectAsStateWithLifecycle()

    val currentUrl by viewModel.browserEngine.currentUrl.collectAsStateWithLifecycle()
    val loadProgress by viewModel.browserEngine.loadProgress.collectAsStateWithLifecycle()
    val isLoadingPage by viewModel.browserEngine.isLoadingPage.collectAsStateWithLifecycle()
    val canGoBack by viewModel.browserEngine.canGoBack.collectAsStateWithLifecycle()
    val isDesktopMode by viewModel.browserEngine.isDesktopMode.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Back handling across tabs and WebView history
    BackHandler(enabled = uiState.selectedTab != MuseTab.AGENT || canGoBack) {
        if (uiState.selectedTab != MuseTab.AGENT) {
            viewModel.selectTab(MuseTab.AGENT)
        } else if (canGoBack) {
            viewModel.browserGoBack()
        }
    }

    val navItems = listOf(
        Triple(MuseTab.AGENT, stringResource(R.string.nav_agent), Icons.Filled.Explore to Icons.Outlined.Explore),
        Triple(MuseTab.MISSIONS, stringResource(R.string.nav_missions), Icons.Filled.AutoAwesome to Icons.Outlined.AutoAwesome),
        Triple(MuseTab.VAULT, stringResource(R.string.nav_vault), Icons.Filled.Shield to Icons.Outlined.Shield)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = uiState.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MuseCyan,
                                    selectedTextColor = MuseCyan,
                                    indicatorColor = MuseIndigoContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = uiState.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MuseCyan,
                                    selectedTextColor = MuseCyan,
                                    indicatorColor = MuseIndigoContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                // Persistent container keeping WebView alive across tab switches so active website logins never reset!
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    AgentBrowserScreen(
                        uiState = uiState,
                        browserEngine = viewModel.browserEngine,
                        isVisible = uiState.selectedTab == MuseTab.AGENT,
                        currentUrl = currentUrl,
                        loadProgress = loadProgress,
                        isLoadingPage = isLoadingPage,
                        canGoBack = canGoBack,
                        isDesktopMode = isDesktopMode,
                        onNavigate = viewModel::navigateToUrl,
                        onGoBack = viewModel::browserGoBack,
                        onReload = viewModel::reloadBrowser,
                        onToggleDesktopMode = viewModel::toggleDesktopMode,
                        onGoalInputChange = viewModel::updateGoalInput,
                        onRunMission = { viewModel.startAgentMission() },
                        onStopAgent = viewModel::stopAgent,
                        onRequestManualTakeover = viewModel::requestManualTakeoverByUser,
                        onResumeFromTakeover = viewModel::resumeFromTakeover,
                        onRespondLoginApproval = viewModel::respondToLoginApproval,
                        onToggleDomBadges = viewModel::toggleDomBadges,
                        onToggleTimeline = viewModel::toggleTimelineExpanded,
                        onDismissSummary = viewModel::dismissFinalSummary,
                        onDismissError = viewModel::dismissError,
                        savedApiKey = savedApiKey,
                        selectedProvider = selectedProvider,
                        onSaveApiKey = viewModel::saveApiKey,
                        onClearApiKey = viewModel::clearApiKey,
                        onSelectProvider = viewModel::selectProvider,
                        onDismissApiKeySetup = viewModel::dismissApiKeySetup,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (uiState.selectedTab == MuseTab.AGENT) 2f else 0f)
                            .alpha(if (uiState.selectedTab == MuseTab.AGENT) 1f else 0f)
                    )

                    if (uiState.selectedTab == MuseTab.MISSIONS) {
                        MissionsScreen(
                            missions = missions,
                            history = runHistory,
                            onRunMission = viewModel::startMissionFromTemplate,
                            onCreateMission = viewModel::saveCustomMission,
                            onDeleteMission = viewModel::deleteMission,
                            onDeleteHistory = viewModel::deleteHistoryItem,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(3f)
                        )
                    }

                    if (uiState.selectedTab == MuseTab.VAULT) {
                        VaultScreen(
                            credentials = credentials,
                            savedApiKey = savedApiKey,
                            selectedProvider = selectedProvider,
                            onAddCredential = viewModel::saveCredential,
                            onDeleteCredential = viewModel::deleteCredential,
                            onOpenLoginUrl = viewModel::openUrlInBrowserForManualLogin,
                            onClearBrowserCookies = viewModel::clearBrowserCookies,
                            onSaveApiKey = viewModel::saveApiKey,
                            onClearApiKey = viewModel::clearApiKey,
                            onSelectProvider = viewModel::selectProvider,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(3f)
                        )
                    }
                }
            }
        }
    }
}
