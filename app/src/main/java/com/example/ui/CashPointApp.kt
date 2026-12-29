package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CashTransaction
import com.example.data.LicenseStatus
import com.example.data.TxType
import com.example.data.UiState
import com.example.data.needsFraisReview
import com.example.data.performSignOut
import com.example.ui.components.FraisVerificationDialog
import com.example.ui.components.LicenseExpiredGate
import com.example.ui.screens.ClosingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceRevokedScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SetupLinkedAccountScreen
import com.example.ui.screens.SmsImportScreen
import com.example.ui.screens.TariffTableScreen
import com.example.ui.screens.TransactionEditorSheet
import com.example.ui.screens.UnlockAccountScreen
import com.example.ui.viewmodel.AccountGateState
import com.example.ui.viewmodel.CashPointViewModel

enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
) {
    HOME("Topimaso", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    LEDGER("Tabilao", Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_ledger"),
    CLOSING("Famaranana", Icons.AutoMirrored.Filled.FactCheck, Icons.AutoMirrored.Outlined.FactCheck, "nav_closing"),
    SETTINGS("Paramètres", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
}

@Composable
fun AuthenticatedCashPointApp(
    viewModel: CashPointViewModel,
    pendingActivationKey: String? = null,
    onActivationKeyConsumed: () -> Unit = {},
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val gateState by viewModel.gateState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactions.collectAsStateWithLifecycle()
    val activeDevicesState by viewModel.activeDevices.collectAsStateWithLifecycle()
    val closingsState by viewModel.closings.collectAsStateWithLifecycle()
    val tariffConfig by viewModel.tariffConfig.collectAsStateWithLifecycle()
    val licenseStatus by viewModel.licenseStatus.collectAsStateWithLifecycle()
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()

    LaunchedEffect(pendingActivationKey, gateState) {
        if (!pendingActivationKey.isNullOrBlank() && gateState is AccountGateState.Unlocked) {
            onActivationKeyConsumed()
            viewModel.activateLicenseKey(pendingActivationKey) { res ->
                res.onFailure { err ->
                    viewModel.showFeedback(err.localizedMessage ?: "Diso ny lakile avy amin'ny rohy.")
                }
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    val signOutAction: () -> Unit = {
        performSignOut(
            credentialManager = credentialManager,
            scope = scope,
            beforeSignOut = { viewModel.releaseCurrentDeviceForSignOut() },
            onSignOutComplete = onSignedOut,
        )
    }

    when (val gate = gateState) {
        is AccountGateState.Checking -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is AccountGateState.Error -> {
            DeviceRevokedScreen(
                replacedByDeviceName = gate.message,
                onReturnToLogin = signOutAction
            )
        }
        is AccountGateState.SetupRequired -> {
            SetupLinkedAccountScreen(
                gmail = viewModel.userGmail,
                suggestedAccountId = gate.suggestedAccountId,
                isBusy = isBusy,
                errorMessage = authError,
                onSave = viewModel::setupNewAccount,
                onSignOut = signOutAction
            )
        }
        is AccountGateState.UnlockRequired -> {
            UnlockAccountScreen(
                account = gate.account,
                deviceName = viewModel.currentDeviceName,
                isBusy = isBusy,
                errorMessage = authError,
                onUnlock = viewModel::unlockWithIdAndPassword,
                onSignOut = signOutAction
            )
        }
        is AccountGateState.DeviceRevoked -> {
            DeviceRevokedScreen(
                replacedByDeviceName = gate.replacedByDeviceName,
                isBusy = isBusy,
                onReclaimDevice = viewModel::reclaimThisDevice,
                onReturnToLogin = signOutAction
            )
        }
        is AccountGateState.Unlocked -> {
            if (licenseStatus is LicenseStatus.TrialExpired || licenseStatus is LicenseStatus.Expired) {
                LicenseExpiredGate(
                    accountId = account?.accountId.orEmpty(),
                    gmail = viewModel.userGmail,
                    licenseStatus = licenseStatus,
                    isBusy = isBusy,
                    onActivate = viewModel::activateLicenseKey,
                    onNotice = { msg -> viewModel.showFeedback(msg) },
                    onSignOut = signOutAction,
                )
                return
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.autoSyncSms(scanInbox = true)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            var currentTab by remember { mutableStateOf(AppTab.HOME) }
            var showEditor by remember { mutableStateOf(false) }
            var showSmsImport by remember { mutableStateOf(false) }
            var openSmsWithPaste by remember { mutableStateOf(false) }
            var openLedgerPendingFrais by remember { mutableStateOf(false) }
            var showTariffTable by remember { mutableStateOf(false) }
            var editingTx by remember { mutableStateOf<CashTransaction?>(null) }
            var initialType by remember { mutableStateOf(TxType.DEPOT) }
            var verifyQueueIds by remember { mutableStateOf<List<String>>(emptyList()) }
            var verifyQueueIndex by remember { mutableStateOf(0) }

            val activeDeviceCount = (activeDevicesState as? UiState.Success)?.data?.size ?: 1
            val existingTxList = (transactionsState as? UiState.Success)?.data ?: emptyList()

            val openAddSheet: (TxType) -> Unit = { type ->
                editingTx = null
                initialType = type
                showEditor = true
            }
            val openEditSheet: (CashTransaction) -> Unit = { tx ->
                editingTx = tx
                initialType = tx.parsedType
                showEditor = true
            }
            val onTxRowClick: (CashTransaction) -> Unit = { tx ->
                if (tx.needsFraisReview()) {
                    verifyQueueIds = listOf(tx.id)
                    verifyQueueIndex = 0
                } else {
                    openEditSheet(tx)
                }
            }
            val startPendingQueue: () -> Unit = {
                val pending = existingTxList.filter { it.needsFraisReview() }.map { it.id }
                if (pending.isNotEmpty()) {
                    verifyQueueIds = pending
                    verifyQueueIndex = 0
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    floatingActionButton = {
                        if (!showSmsImport && !showTariffTable && (currentTab == AppTab.HOME || currentTab == AppTab.LEDGER)) {
                            ExtendedFloatingActionButton(
                                onClick = { openAddSheet(TxType.DEPOT) },
                                icon = { Icon(Icons.Filled.Add, contentDescription = "Hanampy") },
                                text = { Text("Hanampy") },
                                modifier = Modifier.testTag("add_transaction_fab")
                            )
                        }
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, maxLines = 1) },
                                        modifier = Modifier.testTag(tab.tag)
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
                            NavigationRail {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag(tab.tag)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                AppTab.HOME -> DashboardScreen(
                                    account = account,
                                    balances = balances,
                                    activeDeviceCount = activeDeviceCount,
                                    transactionsState = transactionsState,
                                    onQuickAdd = openAddSheet,
                                    onTransactionClick = onTxRowClick,
                                    onSeeAllClick = {
                                        openLedgerPendingFrais = false
                                        currentTab = AppTab.LEDGER
                                    },
                                    onOpenSmsImport = {
                                        openSmsWithPaste = false
                                        showSmsImport = true
                                    },
                                    onOpenPasteSms = {
                                        openSmsWithPaste = true
                                        showSmsImport = true
                                    },
                                    onOpenTariffTable = { showTariffTable = true },
                                    onStartPendingVerification = startPendingQueue,
                                    onOpenPendingFrais = {
                                        openLedgerPendingFrais = true
                                        currentTab = AppTab.LEDGER
                                    },
                                    isOnline = isOnline,
                                )
                                AppTab.LEDGER -> LedgerScreen(
                                    transactionsState = transactionsState,
                                    initialNeedsFraisOnly = openLedgerPendingFrais,
                                    onOpenPasteSms = {
                                        openSmsWithPaste = true
                                        showSmsImport = true
                                    },
                                    onTransactionClick = onTxRowClick
                                )
                                AppTab.CLOSING -> ClosingScreen(
                                    balances = balances,
                                    transactions = existingTxList,
                                    closingsState = closingsState,
                                    isBusy = isBusy,
                                    onSaveClosing = viewModel::saveClosing
                                )
                                AppTab.SETTINGS -> SettingsScreen(
                                    account = account,
                                    currentDeviceId = viewModel.currentDeviceId,
                                    activeDevicesState = activeDevicesState,
                                    transactions = existingTxList,
                                    tariffConfig = tariffConfig,
                                    licenseStatus = licenseStatus,
                                    isBusy = isBusy,
                                    onCopyIdNotice = { msg -> viewModel.showFeedback(msg) },
                                    onActivateLicense = viewModel::activateLicenseKey,
                                    onUpdateShopAndOpenings = viewModel::updateShopAndOpenings,
                                    onChangePassword = viewModel::changePassword,
                                    onDisconnectOtherDevice = viewModel::disconnectOtherDevice,
                                    onOpenSmsImport = {
                                        openSmsWithPaste = false
                                        showSmsImport = true
                                    },
                                    onOpenTariffTable = { showTariffTable = true },
                                    onRestoreBackupJson = viewModel::restoreBackupJson,
                                    onClearCloudData = { viewModel.clearAllCloudData() },
                                    onSignOut = signOutAction
                                )
                            }
                        }
                    }
                }

                if (showSmsImport) {
                    SmsImportScreen(
                        existingTransactions = existingTxList,
                        tariffConfig = tariffConfig,
                        isBusy = isBusy,
                        startWithPasteExpanded = openSmsWithPaste,
                        onImportSelected = { items ->
                            viewModel.importSmsTransactions(items) { count ->
                                if (count > 0) showSmsImport = false
                            }
                        },
                        onBack = { showSmsImport = false }
                    )
                }

                if (showTariffTable) {
                    TariffTableScreen(
                        tariffConfig = tariffConfig,
                        isBusy = isBusy,
                        onSaveTariffs = viewModel::saveTariffConfig,
                        onResetTariffs = viewModel::resetTariffConfig,
                        onBack = { showTariffTable = false }
                    )
                }

                val currentVerifyTx = verifyQueueIds.getOrNull(verifyQueueIndex)?.let { targetId ->
                    existingTxList.firstOrNull { it.id == targetId }
                }
                if (currentVerifyTx != null) {
                    FraisVerificationDialog(
                        transaction = currentVerifyTx,
                        queuePosition = verifyQueueIndex + 1,
                        queueTotal = verifyQueueIds.size,
                        tariffConfig = tariffConfig,
                        isBusy = isBusy,
                        onConfirm = { frais ->
                            viewModel.verifyTransactionFrais(currentVerifyTx, frais) {
                                if (verifyQueueIndex + 1 < verifyQueueIds.size) {
                                    verifyQueueIndex += 1
                                } else {
                                    verifyQueueIds = emptyList()
                                    verifyQueueIndex = 0
                                }
                            }
                        },
                        onEditFull = {
                            verifyQueueIds = emptyList()
                            verifyQueueIndex = 0
                            openEditSheet(currentVerifyTx)
                        },
                        onDismiss = {
                            verifyQueueIds = emptyList()
                            verifyQueueIndex = 0
                        }
                    )
                }

                if (showEditor) {
                    TransactionEditorSheet(
                        editingTx = editingTx,
                        initialType = initialType,
                        tariffConfig = tariffConfig,
                        isBusy = isBusy,
                        onDismiss = { showEditor = false },
                        onSave = { txId, dateKey, op, type, customer, amount, comm, frais, note, sms, smsTime, balanceAfter ->
                            viewModel.saveTransaction(
                                txId = txId,
                                dateKey = dateKey,
                                operator = op,
                                txType = type,
                                customerRef = customer,
                                amount = amount,
                                commission = comm,
                                frais = frais,
                                note = note,
                                smsRef = sms,
                                smsTime = smsTime,
                                balanceAfter = balanceAfter,
                            ) { showEditor = false }
                        },
                        onDelete = { txId ->
                            viewModel.deleteTransaction(txId) { showEditor = false }
                        }
                    )
                }
            }
        }
    }
}
