package com.arafat.moneyplant.ui

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.arafat.moneyplant.MoneyPlantApplication
import com.arafat.moneyplant.data.remote.GoogleAuthHelper
import com.arafat.moneyplant.domain.AppSettings
import com.arafat.moneyplant.domain.CashTransaction
import com.arafat.moneyplant.domain.FirstSignInChoice
import com.arafat.moneyplant.domain.TransactionType
import com.arafat.moneyplant.ui.screens.AddEditTransactionScreen
import com.arafat.moneyplant.ui.screens.AppLockScreen
import com.arafat.moneyplant.ui.screens.HistoryScreen
import com.arafat.moneyplant.ui.screens.HomeScreen
import com.arafat.moneyplant.ui.screens.ReportScreen
import com.arafat.moneyplant.ui.screens.SettingsScreen
import com.arafat.moneyplant.ui.theme.LocalAppStrings
import com.arafat.moneyplant.ui.theme.MoneyPlantTheme
import com.example.R
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private enum class MainTab {
    HOME, HISTORY, REPORT, SETTINGS
}

@Composable
fun MoneyPlantApp() {
    val context = LocalContext.current
    val app = context.applicationContext as MoneyPlantApplication
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by app.settingsDataStore.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())

    val localizedResources = remember(settings.language, context) {
        val config = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(settings.language))
        }
        context.createConfigurationContext(config).resources
    }

    val currentUser by GoogleAuthHelper.authStateFlow(context)
        .collectAsStateWithLifecycle(initialValue = GoogleAuthHelper.currentUser(context))

    // Silent startup auto sign-in when configured
    LaunchedEffect(Unit) {
        GoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {},
            onUnauthenticated = {}
        )
    }

    var isUnlocked by rememberSaveable { mutableStateOf(false) }
    val requiresLock = settings.appLockEnabled && !settings.pinHash.isNullOrBlank() && !isUnlocked

    MoneyPlantTheme(
        themeMode = settings.themeMode,
        language = settings.language,
        localizedResources = localizedResources
    ) {
        if (requiresLock) {
            AppLockScreen(
                expectedPinHash = settings.pinHash!!,
                onUnlocked = { isUnlocked = true }
            )
        } else {
            val uid = currentUser?.uid
            key(uid ?: "guest") {
                MoneyPlantAuthenticatedOrGuestRoot(
                    currentAuthUid = uid,
                    signedInEmail = currentUser?.email,
                    signedInName = currentUser?.displayName,
                    signedInPhotoUrl = currentUser?.photoUrl?.toString(),
                    credentialManager = credentialManager
                )
            }
        }
    }
}

@Composable
private fun MoneyPlantAuthenticatedOrGuestRoot(
    currentAuthUid: String?,
    signedInEmail: String?,
    signedInName: String?,
    signedInPhotoUrl: String?,
    credentialManager: CredentialManager
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val viewModel: MoneyPlantViewModel = viewModel(
        key = currentAuthUid ?: "guest",
        factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY]) as MoneyPlantApplication
                MoneyPlantViewModel(
                    repository = application.repository,
                    currentAuthUid = currentAuthUid
                )
            }
        }
    )

    val dashboard by viewModel.dashboardState.collectAsStateWithLifecycle()
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val syncMetadata by viewModel.syncMetadata.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val pendingMergePrompt by viewModel.pendingMergePrompt.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var showAddEdit by remember { mutableStateOf(false) }
    var addEditInitialType by remember { mutableStateOf(TransactionType.DEPOSIT) }
    var editingTransaction by remember { mutableStateOf<CashTransaction?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }

    val backupBeforeMergeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = viewModel.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(context, strings.getString(R.string.backup_export_success), Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, e.localizedMessage ?: "Export failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val startGoogleSignIn: () -> Unit = {
        isSigningIn = true
        GoogleAuthHelper.launchInteractiveSignIn(
            activityContext = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { isSigningIn = false },
            onAuthError = { msg ->
                isSigningIn = false
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            },
            onAuthCancelled = { isSigningIn = false }
        )
    }

    if (showAddEdit) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AddEditTransactionScreen(
                initialType = addEditInitialType,
                editingTransaction = editingTransaction,
                allTransactions = transactions,
                enabledSpecs = dashboard.enabledSpecs,
                onSave = { type, date, counts, reason, note ->
                    viewModel.saveTransaction(editingTransaction, type, date, counts, reason, note)
                },
                formatConflictMessage = { conflict ->
                    viewModel.formatConflictMessage(strings, conflict, isDelete = false)
                },
                onClose = {
                    showAddEdit = false
                    editingTransaction = null
                }
            )
        }
    } else {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = activeTab == MainTab.HOME,
                        onClick = { activeTab = MainTab.HOME },
                        icon = {
                            Icon(
                                imageVector = if (activeTab == MainTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = strings.getString(R.string.nav_home)
                            )
                        },
                        label = { Text(strings.getString(R.string.nav_home), maxLines = 1) },
                        modifier = Modifier.testTag("nav_home")
                    )
                    NavigationBarItem(
                        selected = activeTab == MainTab.HISTORY,
                        onClick = { activeTab = MainTab.HISTORY },
                        icon = {
                            Icon(
                                imageVector = if (activeTab == MainTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                                contentDescription = strings.getString(R.string.nav_history)
                            )
                        },
                        label = { Text(strings.getString(R.string.nav_history), maxLines = 1) },
                        modifier = Modifier.testTag("nav_history")
                    )
                    NavigationBarItem(
                        selected = activeTab == MainTab.REPORT,
                        onClick = { activeTab = MainTab.REPORT },
                        icon = {
                            Icon(
                                imageVector = if (activeTab == MainTab.REPORT) Icons.Filled.BarChart else Icons.Outlined.BarChart,
                                contentDescription = strings.getString(R.string.nav_report)
                            )
                        },
                        label = { Text(strings.getString(R.string.nav_report), maxLines = 1) },
                        modifier = Modifier.testTag("nav_report")
                    )
                    NavigationBarItem(
                        selected = activeTab == MainTab.SETTINGS,
                        onClick = { activeTab = MainTab.SETTINGS },
                        icon = {
                            Icon(
                                imageVector = if (activeTab == MainTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = strings.getString(R.string.nav_settings)
                            )
                        },
                        label = { Text(strings.getString(R.string.nav_settings), maxLines = 1) },
                        modifier = Modifier.testTag("nav_settings")
                    )
                }
            }
        ) { innerPadding ->
            val contentModifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)

            when (activeTab) {
                MainTab.HOME -> HomeScreen(
                    dashboard = dashboard,
                    syncMetadata = syncMetadata,
                    pendingCount = pendingCount,
                    isSyncing = isSyncing,
                    signedInEmail = signedInEmail,
                    signedInName = signedInName,
                    signedInPhotoUrl = signedInPhotoUrl,
                    isFirebaseConfigured = viewModel.isFirebaseConfigured(),
                    isSigningIn = isSigningIn,
                    onDepositClick = {
                        editingTransaction = null
                        addEditInitialType = TransactionType.DEPOSIT
                        showAddEdit = true
                    },
                    onWithdrawClick = {
                        editingTransaction = null
                        addEditInitialType = TransactionType.WITHDRAWAL
                        showAddEdit = true
                    },
                    onSetGoal = { viewModel.setSavingsGoal(it) },
                    onGoogleSignInClick = startGoogleSignIn,
                    onOpenSettings = { activeTab = MainTab.SETTINGS },
                    onOpenHistory = { activeTab = MainTab.HISTORY },
                    modifier = contentModifier
                )

                MainTab.HISTORY -> HistoryScreen(
                    transactions = transactions,
                    isSignedIn = currentAuthUid != null,
                    onEditTransaction = { tx ->
                        editingTransaction = tx
                        addEditInitialType = tx.type
                        showAddEdit = true
                    },
                    onDeleteTransaction = { txId ->
                        viewModel.deleteTransaction(txId)
                    },
                    formatDeleteConflict = { conflict ->
                        viewModel.formatConflictMessage(strings, conflict, isDelete = true)
                    },
                    modifier = contentModifier
                )

                MainTab.REPORT -> ReportScreen(
                    transactions = transactions,
                    enabledSpecs = dashboard.enabledSpecs,
                    language = settings.language,
                    modifier = contentModifier
                )

                MainTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    syncMetadata = syncMetadata,
                    pendingCount = pendingCount,
                    isSyncing = isSyncing,
                    signedInEmail = signedInEmail,
                    signedInName = signedInName,
                    signedInPhotoUrl = signedInPhotoUrl,
                    isFirebaseConfigured = viewModel.isFirebaseConfigured(),
                    isSigningIn = isSigningIn,
                    onGoogleSignInClick = startGoogleSignIn,
                    onSyncNow = { viewModel.syncNow() },
                    onSignOutConfirmed = { keepLocal ->
                        GoogleAuthHelper.signOut(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            beforeSignOut = { viewModel.handleSignOut(keepLocal) },
                            onSignOutComplete = {}
                        )
                    },
                    onDeleteCloudData = { viewModel.deleteCloudData() },
                    onLanguageChange = { viewModel.setLanguage(it) },
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    onOneTakaNoteToggle = { viewModel.setOneTakaNoteEnabled(it) },
                    onCoinsToggle = { viewModel.setCoinsEnabled(it) },
                    onGoalChange = { viewModel.setSavingsGoal(it) },
                    onReminderChange = { freq, hour, min -> viewModel.setReminder(freq, hour, min) },
                    onSetupOrChangePin = { viewModel.setAppLockPin(it) },
                    onDisableAppLock = { viewModel.disableAppLock() },
                    onExportBackupJson = { viewModel.exportBackupJson() },
                    onPreviewRestoreCount = { json -> viewModel.previewRestoreCount(json) },
                    onRestoreBackupJson = { json -> viewModel.restoreBackupJson(json) },
                    modifier = contentModifier
                )
            }
        }
    }

    // First sign-in merge prompt when both local & cloud data exist
    val mergePrompt = pendingMergePrompt
    if (mergePrompt != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(strings.getString(R.string.sync_merge_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.getString(
                            R.string.sync_merge_message,
                            mergePrompt.localCount,
                            mergePrompt.cloudCount
                        )
                    )
                    OutlinedButton(
                        onClick = {
                            backupBeforeMergeLauncher.launch("moneyplant_pre_merge_${LocalDate.now()}.json")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.getString(R.string.sync_backup_first))
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Button(
                        onClick = { viewModel.resolveMerge(FirstSignInChoice.MERGE_BY_UUID) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.getString(R.string.sync_merge_option_merge))
                    }
                    OutlinedButton(
                        onClick = { viewModel.resolveMerge(FirstSignInChoice.KEEP_CLOUD_ONLY) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.getString(R.string.sync_merge_option_cloud))
                    }
                    TextButton(
                        onClick = { viewModel.resolveMerge(FirstSignInChoice.KEEP_LOCAL_ONLY) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.getString(R.string.sync_merge_option_local))
                    }
                }
            },
            confirmButton = {}
        )
    }
}
