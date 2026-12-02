package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.GoogleAuthHelper
import com.example.data.firestore.FinanceRepository
import com.example.data.local.LocalSecurityPrefs
import com.example.data.local.LocalSecurityStore
import com.example.notifications.FinanceNotificationHelper
import com.example.security.BiometricAuthHelper
import com.example.ui.screens.AddAccountDialog
import com.example.ui.screens.AddBudgetDialog
import com.example.ui.screens.AddCreditCardDialog
import com.example.ui.screens.AddLoanDialog
import com.example.ui.screens.AddTransactionDialog
import com.example.ui.screens.AlertsBottomSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.LoansScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PasteEmailDialog
import com.example.ui.screens.SettingsBottomSheet
import com.example.ui.screens.SpendingScreen
import com.example.ui.screens.StatementsScreen
import com.example.ui.theme.CashCraftTheme
import com.example.ui.viewmodel.FinanceViewModel
import com.example.worker.GmailAutoScanWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FinanceNotificationHelper.ensureChannels(this)

        val sharedSubject = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        } else ""
        val sharedBody = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        } else ""

        setContent {
            val localStore = remember { LocalSecurityStore(applicationContext) }
            val localPrefs by localStore.prefsFlow.collectAsStateWithLifecycle(initialValue = LocalSecurityPrefs())

            CashCraftTheme(themeMode = localPrefs.themeMode, dynamicColor = true) {
                CashCraftRoot(
                    activity = this,
                    localStore = localStore,
                    localPrefs = localPrefs,
                    initialSharedSubject = sharedSubject,
                    initialSharedBody = sharedBody
                )
            }
        }
    }
}

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW("Overview", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    STATEMENTS("Statements", Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
    SPENDING("Spending", Icons.AutoMirrored.Filled.ShowChart, Icons.Outlined.AccountBalanceWallet),
    LOANS("Loans", Icons.Filled.Calculate, Icons.Outlined.Calculate)
}

@Composable
private fun CashCraftRoot(
    activity: FragmentActivity,
    localStore: LocalSecurityStore,
    localPrefs: LocalSecurityPrefs,
    initialSharedSubject: String,
    initialSharedBody: String
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        val userEmail = currentUser!!.email.orEmpty()
        key(uid) {
            AuthenticatedCashCraftShell(
                activity = activity,
                currentUserId = uid,
                userEmail = userEmail,
                localStore = localStore,
                localPrefs = localPrefs,
                initialSharedSubject = initialSharedSubject,
                initialSharedBody = initialSharedBody
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedCashCraftShell(
    activity: FragmentActivity,
    currentUserId: String,
    userEmail: String,
    localStore: LocalSecurityStore,
    localPrefs: LocalSecurityPrefs,
    initialSharedSubject: String,
    initialSharedBody: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FinanceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                FinanceViewModel(
                    appContext = context.applicationContext,
                    repository = FinanceRepository(context.applicationContext),
                    localStore = localStore
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val calcState by viewModel.calculatorState.collectAsStateWithLifecycle()
    val debtReport by viewModel.debtComparisonReport.collectAsStateWithLifecycle()
    val extraDebtPayment by viewModel.extraDebtPayment.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val pendingGmailConsent by viewModel.pendingGmailConsent.collectAsStateWithLifecycle()

    // Biometric lock state
    val biometricEnabled = localPrefs.biometricLockEnabled || state.preferences.biometricLockEnabled
    var isVaultUnlocked by rememberSaveable(currentUserId) { mutableStateOf(!localPrefs.biometricLockEnabled) }
    var biometricError by remember { mutableStateOf<String?>(null) }

    // Re-lock when app goes to background if biometric lock is active
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, biometricEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && biometricEnabled) {
                isVaultUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Gmail OAuth Consent Launcher
    val gmailConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleGmailConsentResult(result.data)
    }

    LaunchedEffect(pendingGmailConsent) {
        val intent = pendingGmailConsent ?: return@LaunchedEffect
        viewModel.consumePendingGmailConsent()
        try {
            gmailConsentLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
        } catch (e: Exception) {
            // Consent intent launch failed
        }
    }

    // Zero-Permission CSV File Picker (SAF)
    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCsvFile(uri)
        }
    }

    // Android 13+ POST_NOTIFICATIONS Runtime Permission Launcher
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
    }

    val performSignOut: () -> Unit = {
        GmailAutoScanWorker.cancel(context.applicationContext)
        GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            scope = scope
        )
    }

    // Biometric Lock Overlay Gate
    if (biometricEnabled && !isVaultUnlocked) {
        BiometricLockScreen(
            errorText = biometricError,
            onRequestUnlock = {
                biometricError = null
                BiometricAuthHelper.authenticate(
                    activity = activity,
                    onSuccess = {
                        biometricError = null
                        isVaultUnlocked = true
                    },
                    onError = { msg -> biometricError = msg }
                )
            },
            onSignOut = performSignOut
        )
        return
    }

    // Active Navigation & Modal States
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showAddCardDialog by remember { mutableStateOf(false) }
    var showAddBudgetDialog by remember { mutableStateOf(false) }
    var showAddLoanDialog by remember { mutableStateOf(false) }
    var showPasteEmailDialog by remember { mutableStateOf(initialSharedBody.isNotBlank()) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }
    LaunchedEffect(state.errorMessage) {
        val err = state.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(err)
    }

    // System Back returns to Overview tab when on another tab
    BackHandler(enabled = selectedTabIndex != 0) {
        selectedTabIndex = 0
    }

    val activeTab = AppTab.entries[selectedTabIndex]

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when (activeTab) {
                                AppTab.OVERVIEW -> "Cash Craft"
                                AppTab.STATEMENTS -> "Statements & Cards"
                                AppTab.SPENDING -> "Spending & Budgets"
                                AppTab.LOANS -> "Loans & Payoff Plan"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        IconButton(
                            onClick = { showAlertsSheet = true },
                            modifier = Modifier.testTag("top_alerts_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (state.unreadAlertCount > 0) {
                                        Badge { Text(state.unreadAlertCount.coerceAtMost(99).toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications"
                                )
                            }
                        }
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("top_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings and Privacy"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar {
                        AppTab.entries.forEachIndexed { idx, tab ->
                            val selected = selectedTabIndex == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        when (activeTab) {
                            AppTab.LOANS -> showAddLoanDialog = true
                            else -> showAddTxDialog = true
                        }
                    },
                    modifier = Modifier.testTag("main_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = if (activeTab == AppTab.LOANS) "Add loan" else "Add transaction"
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.weight(0.2f))
                        AppTab.entries.forEachIndexed { idx, tab ->
                            val selected = selectedTabIndex == idx
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 860.dp)
                            .fillMaxSize()
                    ) {
                        when (activeTab) {
                            AppTab.OVERVIEW -> OverviewScreen(
                                state = state,
                                onTogglePrivacyMask = viewModel::togglePrivacyMask,
                                onConnectOrScanGmail = viewModel::connectOrScanGmail,
                                onOpenSettings = { showSettingsSheet = true },
                                onImportCsv = { csvPickerLauncher.launch(arrayOf("text/*", "text/csv", "application/csv")) },
                                onPasteEmail = { showPasteEmailDialog = true },
                                onAddTransaction = { showAddTxDialog = true },
                                onAddAccount = { showAddAccountDialog = true },
                                onAddCreditCard = { showAddCardDialog = true },
                                onToggleCardPaid = viewModel::toggleCreditCardPaid,
                                onNavigateToStatements = { selectedTabIndex = AppTab.STATEMENTS.ordinal },
                                onNavigateToSpending = { selectedTabIndex = AppTab.SPENDING.ordinal },
                                onNavigateToLoans = { selectedTabIndex = AppTab.LOANS.ordinal }
                            )

                            AppTab.STATEMENTS -> StatementsScreen(
                                state = state,
                                onConnectOrScanGmail = viewModel::connectOrScanGmail,
                                onImportCsv = { csvPickerLauncher.launch(arrayOf("text/*", "text/csv", "application/csv")) },
                                onAddAccount = { showAddAccountDialog = true },
                                onAddCreditCard = { showAddCardDialog = true },
                                onAddTransaction = { showAddTxDialog = true },
                                onDeleteAccount = viewModel::deleteAccount,
                                onToggleCardPaid = viewModel::toggleCreditCardPaid,
                                onDeleteCreditCard = viewModel::deleteCreditCard,
                                onDeleteTransaction = viewModel::deleteTransaction
                            )

                            AppTab.SPENDING -> SpendingScreen(
                                state = state,
                                onPreviousMonth = viewModel::previousMonth,
                                onNextMonth = viewModel::nextMonth,
                                onSelectCategoryFilter = viewModel::selectCategoryFilter,
                                onAddBudget = { showAddBudgetDialog = true },
                                onDeleteBudget = viewModel::deleteBudget,
                                onAddTransaction = { showAddTxDialog = true },
                                onDeleteTransaction = viewModel::deleteTransaction
                            )

                            AppTab.LOANS -> LoansScreen(
                                state = state,
                                calculatorState = calcState,
                                debtReport = debtReport,
                                extraDebtPayment = extraDebtPayment,
                                onAddLoan = { showAddLoanDialog = true },
                                onDeleteLoan = viewModel::deleteLoan,
                                onUpdateCalculator = viewModel::updateCalculator,
                                onSaveCalculatorLoan = viewModel::saveCalculatorToPortfolio,
                                onSetExtraDebtPayment = viewModel::setExtraDebtPayment
                            )
                        }
                    }
                }
            }
        }
    }

    // Modals & Bottom Sheets
    if (showAlertsSheet) {
        AlertsBottomSheet(
            alerts = state.alerts,
            onMarkAllRead = viewModel::markAllAlertsRead,
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showSettingsSheet) {
        val biometricAvailability = remember(context) { BiometricAuthHelper.checkAvailability(context) }
        SettingsBottomSheet(
            state = state,
            userEmail = userEmail,
            biometricAvailability = biometricAvailability,
            onConnectOrScanGmail = viewModel::connectOrScanGmail,
            onDisconnectGmail = viewModel::disconnectGmail,
            onToggleGmailAutoScan = viewModel::setGmailAutoScanEnabled,
            onToggleBiometricLock = { enable ->
                if (enable) {
                    BiometricAuthHelper.authenticate(
                        activity = activity,
                        title = "Enable Biometric Lock",
                        subtitle = "Verify your biometrics or device PIN to activate vault protection",
                        onSuccess = {
                            isVaultUnlocked = true
                            viewModel.setBiometricLock(true)
                        },
                        onError = { /* user cancelled biometric verification */ }
                    )
                } else {
                    viewModel.setBiometricLock(false)
                }
            },
            onTogglePrivacyMask = viewModel::togglePrivacyMask,
            onSetThemeMode = viewModel::setThemeMode,
            onToggleNotifications = { enable ->
                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !FinanceNotificationHelper.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.setNotificationsEnabled(enable)
                }
            },
            onSetLargeExpenseThreshold = viewModel::setLargeExpenseThreshold,
            onSetDueReminderDays = viewModel::setDueReminderDays,
            onDeleteAllData = viewModel::deleteAllData,
            onSignOut = {
                showSettingsSheet = false
                performSignOut()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showAddTxDialog) {
        AddTransactionDialog(
            onDismiss = { showAddTxDialog = false },
            onSave = viewModel::saveTransaction
        )
    }
    if (showAddAccountDialog) {
        AddAccountDialog(
            onDismiss = { showAddAccountDialog = false },
            onSave = viewModel::saveAccount
        )
    }
    if (showAddCardDialog) {
        AddCreditCardDialog(
            onDismiss = { showAddCardDialog = false },
            onSave = viewModel::saveCreditCard
        )
    }
    if (showAddBudgetDialog) {
        AddBudgetDialog(
            onDismiss = { showAddBudgetDialog = false },
            onSave = viewModel::saveBudget
        )
    }
    if (showAddLoanDialog) {
        AddLoanDialog(
            onDismiss = { showAddLoanDialog = false },
            onSave = viewModel::saveLoan
        )
    }
    if (showPasteEmailDialog) {
        PasteEmailDialog(
            initialSubject = initialSharedSubject,
            initialBody = initialSharedBody,
            onDismiss = { showPasteEmailDialog = false },
            onImport = { subject, body -> viewModel.importPastedEmailText(subject, body) }
        )
    }
}
