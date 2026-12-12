package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.UiEvent
import com.example.ui.UpiStudioViewModel
import com.example.ui.components.QrDetailSheet
import com.example.ui.screens.CreateQrScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.UpiQrStudioTheme

private data class StudioDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private object Routes {
    const val OVERVIEW = "overview"
    const val CREATE = "create"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: UpiStudioViewModel = viewModel(
                factory = UpiStudioViewModel.Factory(applicationContext)
            )
            val themePreference by viewModel.themePreference.collectAsStateWithLifecycle()

            UpiQrStudioTheme(themePreference = themePreference) {
                UpiQrStudioApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpiQrStudioApp(viewModel: UpiStudioViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val savedProfile by viewModel.savedProfile.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val generatorState by viewModel.generatorState.collectAsStateWithLifecycle()
    val allHistory by viewModel.allHistory.collectAsStateWithLifecycle()
    val filteredHistory by viewModel.filteredHistory.collectAsStateWithLifecycle()
    val historyFilter by viewModel.historyFilter.collectAsStateWithLifecycle()
    val themePreference by viewModel.themePreference.collectAsStateWithLifecycle()
    val diagnosticResult by viewModel.diagnosticResult.collectAsStateWithLifecycle()
    val selectedHistoryEntry by viewModel.selectedHistoryEntry.collectAsStateWithLifecycle()
    val selectedHistoryBitmap by viewModel.selectedHistoryBitmap.collectAsStateWithLifecycle()

    val destinations = remember {
        listOf(
            StudioDestination(
                route = Routes.OVERVIEW,
                label = "Overview",
                selectedIcon = Icons.Filled.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard
            ),
            StudioDestination(
                route = Routes.CREATE,
                label = "Create QR",
                selectedIcon = Icons.Filled.QrCode2,
                unselectedIcon = Icons.Outlined.QrCode2
            ),
            StudioDestination(
                route = Routes.HISTORY,
                label = "History",
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History
            ),
            StudioDestination(
                route = Routes.SETTINGS,
                label = "Settings",
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Routes.OVERVIEW
    val currentTitle = destinations.firstOrNull { it.route == currentRoute }?.label ?: "QR Mini Pay"

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        viewModel.showMessage("Copied $text")
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is UiEvent.LaunchShareIntent -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        putExtra(Intent.EXTRA_TEXT, event.summaryText)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share QR Mini Pay Code"))
                }
            }
        }
    }

    selectedHistoryEntry?.let { entry ->
        QrDetailSheet(
            entry = entry,
            bitmap = selectedHistoryBitmap,
            onDismiss = { viewModel.closeHistoryDetail() },
            onDownloadPng = {
                viewModel.downloadQrPng(
                    context = context,
                    paymentUri = entry.paymentUri,
                    payeeName = entry.payeeName,
                    upiId = entry.upiId,
                    amount = entry.amount
                )
            },
            onShareQr = {
                viewModel.shareQrPng(
                    context = context,
                    paymentUri = entry.paymentUri,
                    payeeName = entry.payeeName,
                    upiId = entry.upiId,
                    amount = entry.amount
                )
            },
            onCopyUpiId = { copyToClipboard("UPI ID", entry.upiId) }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = if (currentRoute == Routes.OVERVIEW) "QR Mini Pay" else currentTitle,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                if (useNavRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.OVERVIEW,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.OVERVIEW) {
                        OverviewScreen(
                            profile = savedProfile,
                            stats = stats,
                            recentHistory = allHistory,
                            onQuickAmountClick = { amount ->
                                viewModel.selectQuickAmount(amount)
                                navigateToTab(Routes.CREATE)
                            },
                            onNavigateToCreate = { navigateToTab(Routes.CREATE) },
                            onNavigateToSettings = { navigateToTab(Routes.SETTINGS) },
                            onNavigateToHistory = { navigateToTab(Routes.HISTORY) },
                            onOpenHistoryEntry = { viewModel.openHistoryDetail(it) },
                            onCopyUpiId = { copyToClipboard("UPI ID", it) }
                        )
                    }

                    composable(Routes.CREATE) {
                        CreateQrScreen(
                            state = generatorState,
                            onUpiIdChanged = viewModel::updateUpiIdInput,
                            onPayeeNameChanged = viewModel::updatePayeeNameInput,
                            onAmountChanged = viewModel::updateAmountInput,
                            onQuickAmountSelected = viewModel::selectQuickAmount,
                            onGenerateQr = viewModel::generateQr,
                            onResetForAnother = viewModel::resetForAnotherQr,
                            onDownloadQr = { payload ->
                                viewModel.downloadQrPng(
                                    context = context,
                                    paymentUri = payload.paymentUri,
                                    payeeName = payload.payeeName,
                                    upiId = payload.upiId,
                                    amount = payload.amount
                                )
                            },
                            onShareQr = { payload ->
                                viewModel.shareQrPng(
                                    context = context,
                                    paymentUri = payload.paymentUri,
                                    payeeName = payload.payeeName,
                                    upiId = payload.upiId,
                                    amount = payload.amount
                                )
                            },
                            onCopyUpiId = { copyToClipboard("UPI ID", it) },
                            onImagePickedForDecode = { uri ->
                                viewModel.inspectUploadedQrImage(context, uri)
                            },
                            onApplyInspectedUpi = viewModel::applyInspectedUpiAndGenerate,
                            onDismissInspection = viewModel::dismissImportedInspection
                        )
                    }

                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            items = filteredHistory,
                            totalUnfilteredCount = allHistory.size,
                            filterState = historyFilter,
                            onSearchChanged = viewModel::updateSearchQuery,
                            onAmountFilterChanged = viewModel::updateAmountFilter,
                            onDateFilterChanged = viewModel::updateDateFilter,
                            onViewQr = { viewModel.openHistoryDetail(it) },
                            onDownloadQr = { entry ->
                                viewModel.downloadQrPng(
                                    context = context,
                                    paymentUri = entry.paymentUri,
                                    payeeName = entry.payeeName,
                                    upiId = entry.upiId,
                                    amount = entry.amount
                                )
                            },
                            onDeleteItem = viewModel::deleteHistoryEntry,
                            onClearAll = viewModel::clearAllHistory
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            savedProfile = savedProfile,
                            themePreference = themePreference,
                            stats = stats,
                            diagnosticResult = diagnosticResult,
                            onSaveUpiProfile = { upiId, payeeName ->
                                viewModel.saveUpiProfile(upiId, payeeName)
                            },
                            onThemeChanged = viewModel::setThemePreference,
                            onRunSelfTest = viewModel::runRoundTripSelfTest
                        )
                    }
                }
            }
        }
    }
}
