package com.example.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CashOperator
import com.example.data.CashPointRepository
import com.example.data.CashTransaction
import com.example.data.DailyClosing
import com.example.data.DeviceSession
import com.example.data.LicenseManager
import com.example.data.LicenseRecord
import com.example.data.LicenseStatus
import com.example.data.LicenseStore
import com.example.data.OfflineCacheStore
import com.example.data.ParsedSmsTransaction
import com.example.data.PasswordHasher
import com.example.data.SmsAutoEvents
import com.example.data.SmsReader
import com.example.data.TariffConfig
import com.example.data.TariffTables
import com.example.data.TxType
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.data.WalletBalances
import com.example.data.computeBalances
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AccountGateState {
    data object Checking : AccountGateState
    data class SetupRequired(val suggestedAccountId: String) : AccountGateState
    data class UnlockRequired(val account: UserAccount) : AccountGateState
    data object Unlocked : AccountGateState
    data class DeviceRevoked(val replacedByDeviceName: String) : AccountGateState
    data class Error(val message: String) : AccountGateState
}

class CashPointViewModel(
    private val repository: CashPointRepository,
    private val offlineCache: OfflineCacheStore,
    appContext: Context,
    val currentUserId: String,
    val currentDeviceId: String,
    val currentDeviceName: String,
    val userGmail: String,
) : ViewModel() {

    private val _isOnline = MutableStateFlow(OfflineCacheStore.isNetworkAvailable(appContext))
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _gateState = MutableStateFlow<AccountGateState>(AccountGateState.Checking)
    val gateState: StateFlow<AccountGateState> = _gateState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _account = MutableStateFlow<UserAccount?>(null)
    val account: StateFlow<UserAccount?> = _account.asStateFlow()

    private val _transactions = MutableStateFlow<UiState<List<CashTransaction>>>(UiState.Loading)
    val transactions: StateFlow<UiState<List<CashTransaction>>> = _transactions.asStateFlow()

    private val _activeDevices = MutableStateFlow<UiState<List<DeviceSession>>>(UiState.Loading)
    val activeDevices: StateFlow<UiState<List<DeviceSession>>> = _activeDevices.asStateFlow()

    private val _closings = MutableStateFlow<UiState<List<DailyClosing>>>(UiState.Loading)
    val closings: StateFlow<UiState<List<DailyClosing>>> = _closings.asStateFlow()

    private val licenseStore = LicenseStore(appContext.applicationContext)

    private val _tariffConfig = MutableStateFlow(TariffTables.defaultConfig())
    val tariffConfig: StateFlow<TariffConfig> = _tariffConfig.asStateFlow()

    private val _licenseRecord = MutableStateFlow(licenseStore.load(currentUserId))
    val licenseRecord: StateFlow<LicenseRecord?> = _licenseRecord.asStateFlow()

    private val _trialStartMs = MutableStateFlow(licenseStore.getOrInitTrialStartMs(currentUserId))

    val licenseStatus: StateFlow<LicenseStatus> = combine(_licenseRecord, _trialStartMs) { rec, trialStart ->
        LicenseManager.computeStatus(rec, trialStart)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LicenseManager.computeStatus(licenseStore.load(currentUserId), _trialStartMs.value),
    )

    val balances: StateFlow<WalletBalances> = combine(_account, _transactions) { acc, txState ->
        val list = if (txState is UiState.Success) txState.data else emptyList()
        computeBalances(acc, list)
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WalletBalances()
    )

    private val appCtx: Context = appContext.applicationContext
    private var dataJobs: MutableList<Job> = mutableListOf()
    private var deviceActivatedLocallyAtMs: Long = 0L
    private var autoSmsSyncJob: Job? = null
    private var hasAutoSyncedAfterUnlock: Boolean = false
    @Volatile private var pendingResyncRequested: Boolean = false
    @Volatile private var pendingResyncScanInbox: Boolean = false

    init {
        viewModelScope.launch {
            var previousOnline = _isOnline.value
            OfflineCacheStore.observeNetworkAvailable(appContext.applicationContext)
                .collect { online ->
                    _isOnline.value = online
                    if (!previousOnline && online && _gateState.value is AccountGateState.Unlocked) {
                        val syncRes = repository.activateDeviceSession(
                            deviceId = currentDeviceId,
                            deviceName = currentDeviceName,
                            isOnline = true
                        )
                        syncRes.onSuccess { revokedNames ->
                            if (revokedNames.isNotEmpty()) {
                                _feedbackMessage.value =
                                    "Nikatona ho azy ny finday taloha (${revokedNames.joinToString()}) — finday 2 ihany no mahazo miditra."
                            } else {
                                _feedbackMessage.value =
                                    "Niverina ny data — tafiditra ao amin'ny cloud ny angona rehetra!"
                            }
                        }
                    }
                    previousOnline = online
                }
        }
        checkExistingAccount()
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun checkExistingAccount() {
        viewModelScope.launch {
            _gateState.value = AccountGateState.Checking
            _authError.value = null
            val cachedProfile = offlineCache.loadAccount(currentUserId)
            val alreadyUnlocked = offlineCache.isUnlockedOnDevice(currentUserId, currentDeviceId)

            // Instant offline startup using locally cached profile & session flag
            if (!_isOnline.value && cachedProfile != null) {
                _account.value = cachedProfile
                if (alreadyUnlocked) {
                    _gateState.value = AccountGateState.Unlocked
                    startLiveObservers()
                } else {
                    _gateState.value = AccountGateState.UnlockRequired(cachedProfile)
                }
                return@launch
            }

            val result = repository.fetchAccountProfile(currentUserId, isOnline = _isOnline.value)
            result.fold(
                onSuccess = { profile ->
                    when {
                        profile != null -> {
                            offlineCache.saveAccount(currentUserId, profile)
                            _account.value = profile
                            if (alreadyUnlocked) {
                                _gateState.value = AccountGateState.Unlocked
                                startLiveObservers()
                            } else {
                                _gateState.value = AccountGateState.UnlockRequired(profile)
                            }
                        }
                        cachedProfile != null -> {
                            // Never falsely push an existing offline user back into Setup
                            _account.value = cachedProfile
                            if (alreadyUnlocked) {
                                _gateState.value = AccountGateState.Unlocked
                                startLiveObservers()
                            } else {
                                _gateState.value = AccountGateState.UnlockRequired(cachedProfile)
                            }
                        }
                        else -> {
                            _gateState.value = AccountGateState.SetupRequired(
                                suggestedAccountId = PasswordHasher.generateAccountId()
                            )
                        }
                    }
                },
                onFailure = { error ->
                    if (cachedProfile != null) {
                        _account.value = cachedProfile
                        if (alreadyUnlocked) {
                            _gateState.value = AccountGateState.Unlocked
                            startLiveObservers()
                        } else {
                            _gateState.value = AccountGateState.UnlockRequired(cachedProfile)
                        }
                    } else {
                        _gateState.value = AccountGateState.Error(
                            error.localizedMessage ?: "Tsy afaka naka ny kaonty tao amin'ny cloud."
                        )
                    }
                }
            )
        }
    }

    fun setupNewAccount(
        accountId: String,
        shopName: String,
        password: String,
        confirmPassword: String,
        openingCash: Long,
        openingMvola: Long,
        openingAirtel: Long,
        openingOrange: Long,
    ) {
        val cleanId = accountId.trim().uppercase()
        if (cleanId.length !in 4..24 || !cleanId.matches(Regex("^[A-Z0-9_\\-]+$"))) {
            _authError.value = "Ny ID dia 4–24 litera/isa tsy misy elanelana (ohatra: CPF-102938)."
            return
        }
        if (shopName.trim().isEmpty()) {
            _authError.value = "Ampidiro azafady ny anaran'ny Cash Point."
            return
        }
        if (password.length < 6) {
            _authError.value = "Ny tenimiafina dia tokony ho farafahakeliny 6 soratra."
            return
        }
        if (password != confirmPassword) {
            _authError.value = "Tsy mitovy ireo tenimiafina roa."
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val created = withContext(Dispatchers.Default) {
                repository.createAccountProfile(
                    accountId = cleanId,
                    shopName = shopName,
                    password = password,
                    openingCash = openingCash,
                    openingMvola = openingMvola,
                    openingAirtel = openingAirtel,
                    openingOrange = openingOrange,
                )
            }
            created.fold(
                onSuccess = { profile ->
                    _account.value = profile
                    activateDeviceAndEnterApp()
                },
                onFailure = { error ->
                    _isBusy.value = false
                    _authError.value = error.localizedMessage ?: "Tsy voatahiry ny kaonty."
                }
            )
        }
    }

    fun unlockWithIdAndPassword(enteredId: String, enteredPassword: String) {
        val profile = _account.value ?: return
        if (enteredId.trim().uppercase() != profile.accountId.uppercase()) {
            _authError.value = "Diso ny ID nampidirinao."
            return
        }
        if (enteredPassword.isEmpty()) {
            _authError.value = "Ampidiro ny tenimiafina."
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            val valid = withContext(Dispatchers.Default) {
                PasswordHasher.verifyPassword(
                    enteredPassword,
                    profile.passwordHash,
                    profile.passwordSalt
                )
            }
            if (!valid) {
                _isBusy.value = false
                _authError.value = "Diso ny tenimiafina. Andramo indray."
                return@launch
            }
            activateDeviceAndEnterApp()
        }
    }

    fun reclaimThisDevice() {
        viewModelScope.launch {
            _isBusy.value = true
            _authError.value = null
            activateDeviceAndEnterApp()
        }
    }

    private suspend fun activateDeviceAndEnterApp() {
        val online = _isOnline.value
        deviceActivatedLocallyAtMs = System.currentTimeMillis()
        val sessionResult = repository.activateDeviceSession(
            deviceId = currentDeviceId,
            deviceName = currentDeviceName,
            isOnline = online,
        )
        _isBusy.value = false
        sessionResult.fold(
            onSuccess = { revokedNames ->
                deviceActivatedLocallyAtMs = System.currentTimeMillis()
                _account.value?.let { offlineCache.saveAccount(currentUserId, it) }
                offlineCache.setUnlockedOnDevice(currentUserId, currentDeviceId, true)
                if (!online) {
                    _feedbackMessage.value = "Misokatra offline — halefa ao amin'ny cloud rehefa misy data."
                } else if (revokedNames.isNotEmpty()) {
                    _feedbackMessage.value =
                        "Nikatona ho azy ny finday taloha (${revokedNames.joinToString()}) — finday 2 ihany no mahazo miditra."
                }
                _gateState.value = AccountGateState.Unlocked
                startLiveObservers()
            },
            onFailure = { error ->
                _authError.value = error.localizedMessage ?: "Tsy afaka nanoratra ity finday ity."
            }
        )
    }

    private fun startLiveObservers() {
        stopLiveObservers()

        // 1. Real-time device revocation watchdog (ignores stale local cache snapshots so a reclaimed phone stays unlocked)
        dataJobs += viewModelScope.launch {
            repository.observeCurrentDeviceSessionWithMetadata(currentUserId, currentDeviceId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w("CashPointVM", "Device session observer error", unwrapFirestoreError(error))
                }
                .collect { (session, isFromCache) ->
                    if (session != null && !session.active && !isFromCache && _gateState.value is AccountGateState.Unlocked) {
                        val revokedMs = session.revokedAt?.toDate()?.time ?: 0L
                        val isStaleBeforeActivation =
                            revokedMs > 0L && revokedMs < (deviceActivatedLocallyAtMs - 5_000L)
                        if (!isStaleBeforeActivation) {
                            val replacedBy = session.revokedByDeviceName ?: "Finday vaovao"
                            stopLiveObservers()
                            _gateState.value = AccountGateState.DeviceRevoked(replacedBy)
                        }
                    }
                }
        }

        // 2. Account profile updates
        dataJobs += viewModelScope.launch {
            repository.observeAccountProfile(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w("CashPointVM", "Profile observer error", unwrapFirestoreError(error))
                }
                .collect { profile ->
                    if (profile != null) {
                        offlineCache.saveAccount(currentUserId, profile)
                        _account.value = profile
                        _trialStartMs.value = licenseStore.getOrInitTrialStartMs(
                            userId = currentUserId,
                            accountCreatedAtMs = profile.createdAt?.toDate()?.time,
                        )
                    }
                }
        }

        // 3. Active devices list (X/2)
        dataJobs += viewModelScope.launch {
            repository.observeActiveDevices(currentUserId)
                .map<List<DeviceSession>, UiState<List<DeviceSession>>> { UiState.Success(it) }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    emit(UiState.Error(unwrapFirestoreError(error).message ?: "Tsy hita ny lisitry ny finday."))
                }
                .collect { _activeDevices.value = it }
        }

        // 4. Transactions stream
        hasAutoSyncedAfterUnlock = false
        dataJobs += viewModelScope.launch {
            repository.observeTransactions(currentUserId)
                .map<List<CashTransaction>, UiState<List<CashTransaction>>> { UiState.Success(it) }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    emit(UiState.Error(unwrapFirestoreError(error).message ?: "Tsy azo ny lisitry ny fifanakalozana."))
                }
                .collect { state ->
                    _transactions.value = state
                    if (state is UiState.Success && !hasAutoSyncedAfterUnlock) {
                        hasAutoSyncedAfterUnlock = true
                        autoSyncSms(scanInbox = true)
                    }
                }
        }

        // 4b. Instant offline ingestion when a new SMS arrives while the app is open
        dataJobs += viewModelScope.launch {
            SmsAutoEvents.incomingSmsSignal.collect {
                autoSyncSms(scanInbox = false)
            }
        }

        // 5. Daily closings stream
        dataJobs += viewModelScope.launch {
            repository.observeClosings(currentUserId)
                .map<List<DailyClosing>, UiState<List<DailyClosing>>> { UiState.Success(it) }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    emit(UiState.Error(unwrapFirestoreError(error).message ?: "Tsy azo ny famaranana."))
                }
                .collect { _closings.value = it }
        }

        // 6. Editable tariff tables stream (auto-syncs across both phones)
        dataJobs += viewModelScope.launch {
            repository.observeTariffs(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w("CashPointVM", "Tariff observer error", unwrapFirestoreError(error))
                }
                .collect { config -> _tariffConfig.value = config }
        }

        // 7. Gmail-linked license stream (auto-syncs across both phones + offline cache)
        dataJobs += viewModelScope.launch {
            repository.observeLicense(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w("CashPointVM", "License observer error", unwrapFirestoreError(error))
                }
                .collect { cloudLicense ->
                    if (cloudLicense != null &&
                        LicenseManager.verifySignatureOnly(
                            accountId = cloudLicense.accountId,
                            rawInput = cloudLicense.licenseKey,
                            userEmail = _account.value?.gmail.orEmpty(),
                        )
                    ) {
                        licenseStore.save(currentUserId, cloudLicense)
                        _licenseRecord.value = cloudLicense
                    }
                }
        }
    }

    fun stopLiveObservers() {
        dataJobs.forEach { it.cancel() }
        dataJobs.clear()
    }

    suspend fun releaseCurrentDeviceForSignOut() {
        stopLiveObservers()
        offlineCache.clearUserSession(currentUserId, currentDeviceId)
        if (_gateState.value is AccountGateState.Unlocked) {
            repository.deactivateDevice(
                deviceId = currentDeviceId,
                revokedByName = currentDeviceName,
                isOnline = _isOnline.value,
            )
        }
    }

    fun saveTransaction(
        txId: String?,
        dateKey: String,
        operator: CashOperator,
        txType: TxType,
        customerRef: String,
        amount: Long,
        commission: Long,
        frais: Long = 0L,
        note: String?,
        smsRef: String?,
        smsTime: String? = null,
        balanceAfter: Long? = null,
        onDone: () -> Unit,
    ) {
        val accId = _account.value?.accountId ?: "CPF-CLOUD"
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveTransaction(
                txId = txId,
                accountId = accId,
                deviceId = currentDeviceId,
                dateKey = dateKey,
                operator = operator,
                txType = txType,
                customerRef = customerRef,
                amount = amount,
                commission = commission,
                note = note,
                smsRef = smsRef,
                smsTime = smsTime,
                balanceAfter = balanceAfter,
                frais = frais,
                tariffConfig = _tariffConfig.value,
                isOnline = _isOnline.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = when {
                        queuedOffline -> "Voatahiry offline — halefa cloud rehefa misy data!"
                        txId == null -> "Voatahiry tao amin'ny cloud!"
                        else -> "Voaova soa aman-tsara!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voatahiry ny fifanakalozana."
                }
            )
        }
    }

    fun restoreBackupJson(rawJson: String) {
        val existingList = (_transactions.value as? UiState.Success)?.data ?: emptyList()
        val existingRefs = existingList
            .mapNotNull { it.smsRef?.trim()?.uppercase()?.takeIf(String::isNotEmpty) }
            .toSet()

        val parsed = com.example.data.ExportUtils.parseBackupJson(rawJson)
        parsed.fold(
            onSuccess = { backup ->
                val toImport = backup.transactions.filter { item ->
                    val ref = item.smsRef.trim().uppercase()
                    ref.isEmpty() || ref !in existingRefs
                }
                viewModelScope.launch {
                    _isBusy.value = true
                    var msg = ""
                    val online = _isOnline.value
                    if (backup.tariffs != null) {
                        repository.saveTariffs(backup.tariffs, isOnline = online).onSuccess {
                            _tariffConfig.value = backup.tariffs
                        }
                    }
                    if (toImport.isNotEmpty()) {
                        val accId = _account.value?.accountId ?: "CPF-CLOUD"
                        repository.importParsedSmsTransactions(
                            items = toImport,
                            accountId = accId,
                            deviceId = currentDeviceId,
                            tariffConfig = backup.tariffs ?: _tariffConfig.value,
                            isOnline = online,
                        ).fold(
                            onSuccess = { (count, queuedOffline) ->
                                msg = if (queuedOffline) {
                                    "Tahiry JSON voatahiry offline ($count) — halefa cloud rehefa misy data!"
                                } else {
                                    "Tahiry JSON tafiditra: fifanakalozana $count!"
                                }
                            },
                            onFailure = { err -> msg = err.localizedMessage ?: "Tsy tafiditra ny tahiry." }
                        )
                    } else {
                        msg = "Efa voatahiry daholo ireo tao anatin'ny JSON."
                    }
                    _isBusy.value = false
                    _feedbackMessage.value = msg
                }
            },
            onFailure = {
                _feedbackMessage.value = "Tsy mety ny endrik'ilay rakitra JSON."
            }
        )
    }

    fun importSmsTransactions(
        items: List<com.example.data.ParsedSmsTransaction>,
        onDone: (Int) -> Unit = {},
    ) {
        if (items.isEmpty()) return
        val accId = _account.value?.accountId ?: "CPF-CLOUD"
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.importParsedSmsTransactions(
                items = items,
                accountId = accId,
                deviceId = currentDeviceId,
                tariffConfig = _tariffConfig.value,
                isOnline = _isOnline.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { (count, queuedOffline) ->
                    offlineCache.markSmsKeysProcessed(
                        currentUserId,
                        items.map { smsDedupKey(it) } + items.map { it.uniqueKey }
                    )
                    _feedbackMessage.value = if (queuedOffline) {
                        "SMS $count voatahiry offline — halefa cloud rehefa misy data!"
                    } else {
                        "SMS $count voatahiry ao amin'ny cloud!"
                    }
                    onDone(count)
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy tafiditra ireo SMS."
                }
            )
        }
    }

    /**
     * Automatically drains SMS captured by SmsAutoReceiver and (optionally) scans recent inbox SMS
     * (last 7 days, up to 200 messages) when READ_SMS permission is already granted.
     * Saves immediately into Firestore's offline cache — no manual "SMS taloha" tap needed!
     */
    fun autoSyncSms(scanInbox: Boolean = true) {
        if (_gateState.value !is AccountGateState.Unlocked) return
        if (autoSmsSyncJob?.isActive == true) {
            pendingResyncRequested = true
            if (scanInbox) pendingResyncScanInbox = true
            return
        }
        autoSmsSyncJob = viewModelScope.launch {
            var currentScanInbox = scanInbox
            while (true) {
                val queued = withContext(Dispatchers.IO) { offlineCache.readPendingSmsQueue() }
                val hasReadSms = ContextCompat.checkSelfPermission(
                    appCtx,
                    Manifest.permission.READ_SMS
                ) == PackageManager.PERMISSION_GRANTED

                val inboxItems = if (currentScanInbox && hasReadSms) {
                    SmsReader.readInboxTransactions(
                        context = appCtx,
                        sinceDays = 7,
                        maxMessages = 600,
                    ).getOrElse { emptyList() }
                } else {
                    emptyList()
                }

                val candidates = LinkedHashMap<String, ParsedSmsTransaction>()
                for (item in queued) candidates[item.uniqueKey] = item
                for (item in inboxItems) {
                    if (!candidates.containsKey(item.uniqueKey)) {
                        candidates[item.uniqueKey] = item
                    }
                }

                if (candidates.isNotEmpty()) {
                    val existingList = (_transactions.value as? UiState.Success)?.data ?: emptyList()

                    // Auto-repair any existing rows saved by older versions with truncated spaced frais (e.g. "1 900" -> "1")
                    if (currentScanInbox && inboxItems.isNotEmpty() && existingList.isNotEmpty()) {
                        val inboxByRef = HashMap<String, ParsedSmsTransaction>(inboxItems.size)
                        for (sms in inboxItems) {
                            val r = sms.smsRef.trim().uppercase()
                            if (r.isNotEmpty() && sms.frais >= 100L) {
                                inboxByRef[r] = sms
                            }
                        }
                        if (inboxByRef.isNotEmpty()) {
                            val repairs = existingList.mapNotNull { tx ->
                                val curFrais = tx.frais ?: 0L
                                val refUpper = tx.smsRef.orEmpty().trim().uppercase()
                                if (curFrais in 1L..99L && refUpper.isNotEmpty()) {
                                    val matched = inboxByRef[refUpper]
                                    if (matched != null && matched.frais >= 100L &&
                                        matched.frais.toString().startsWith(curFrais.toString())
                                    ) {
                                        tx to matched.frais
                                    } else null
                                } else null
                            }
                            if (repairs.isNotEmpty()) {
                                repository.batchRepairFrais(
                                    repairs = repairs,
                                    tariffConfig = _tariffConfig.value,
                                    deviceId = currentDeviceId,
                                    isOnline = _isOnline.value,
                                ).onSuccess { fixed ->
                                    if (fixed > 0) {
                                        _feedbackMessage.value = "Sarany diso taloha $fixed nahitsy ho azy!"
                                    }
                                }
                            }
                        }
                    }

                    val existingRefs = existingList
                        .mapNotNull { it.smsRef?.trim()?.uppercase()?.takeIf(String::isNotEmpty) }
                        .toHashSet()
                    val existingFingerprints = existingList
                        .map { "${it.operator}_${it.amount}_${it.dateKey}_${it.smsTime.orEmpty()}" }
                        .toHashSet()
                    val processedKeys = offlineCache.getProcessedSmsKeys(currentUserId)

                    val newItems = candidates.values.filter { sms ->
                        val refUpper = sms.smsRef.trim().uppercase()
                        val fingerprint = "${sms.operator.name}_${sms.amount}_${sms.dateKey}_${sms.smsTime}"
                        val dedupKey = smsDedupKey(sms)
                        val alreadyInCloud = (refUpper.isNotEmpty() && refUpper in existingRefs) ||
                            fingerprint in existingFingerprints
                        val alreadyProcessed = dedupKey in processedKeys || sms.uniqueKey in processedKeys
                        !alreadyInCloud && !alreadyProcessed
                    }

                    val queuedKeys = queued.map { it.uniqueKey }.toSet()
                    if (newItems.isEmpty()) {
                        if (queuedKeys.isNotEmpty()) {
                            withContext(Dispatchers.IO) { offlineCache.clearPendingSmsQueue(queuedKeys) }
                        }
                    } else {
                        val accId = _account.value?.accountId ?: "CPF-CLOUD"
                        val online = _isOnline.value
                        val res = repository.importParsedSmsTransactions(
                            items = newItems,
                            accountId = accId,
                            deviceId = currentDeviceId,
                            tariffConfig = _tariffConfig.value,
                            isOnline = online,
                        )
                        res.onSuccess { (count, queuedOffline) ->
                            val doneKeys = newItems.flatMap { listOf(it.uniqueKey, smsDedupKey(it)) }
                            withContext(Dispatchers.IO) {
                                offlineCache.markSmsKeysProcessed(currentUserId, doneKeys)
                                if (queuedKeys.isNotEmpty()) {
                                    offlineCache.clearPendingSmsQueue(queuedKeys)
                                }
                            }
                            if (count > 0) {
                                _feedbackMessage.value = if (queuedOffline || !online) {
                                    "SMS vaovao $count voatahiry ho azy (offline)!"
                                } else {
                                    "SMS vaovao $count voatahiry ho azy!"
                                }
                            }
                        }.onFailure { err ->
                            Log.w("CashPointVM", "Auto SMS sync failed", err)
                        }
                    }
                }

                if (!pendingResyncRequested) break
                currentScanInbox = pendingResyncScanInbox
                pendingResyncRequested = false
                pendingResyncScanInbox = false
            }
        }
    }

    private fun smsDedupKey(sms: ParsedSmsTransaction): String {
        val refUpper = sms.smsRef.trim().uppercase()
        return if (refUpper.isNotEmpty()) {
            "${sms.operator.name}_REF_$refUpper"
        } else {
            "${sms.operator.name}_${sms.amount}_${sms.dateKey}_${sms.smsTime}"
        }
    }

    fun saveTariffConfig(config: TariffConfig, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveTariffs(config, isOnline = _isOnline.value)
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _tariffConfig.value = config
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voatahiry offline ny tarifa vaovao — halefa cloud rehefa misy data!"
                    } else {
                        "Voatahiry tao amin'ny cloud ny tarifa vaovao!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voatahiry ny tarifa."
                }
            )
        }
    }

    fun resetTariffConfig(onDone: () -> Unit = {}) {
        saveTariffConfig(TariffTables.defaultConfig(), onDone)
    }

    fun activateLicenseKey(
        rawKeyOrLink: String,
        onResult: (Result<LicenseRecord>) -> Unit = {},
    ) {
        val accId = _account.value?.accountId.orEmpty()
        val accEmail = _account.value?.gmail.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val verified = withContext(Dispatchers.Default) {
                LicenseManager.verifyAndBuildRecord(
                    userId = currentUserId,
                    accountId = accId,
                    rawInput = rawKeyOrLink,
                    userEmail = accEmail,
                )
            }
            verified.fold(
                onSuccess = { record ->
                    licenseStore.save(currentUserId, record)
                    _licenseRecord.value = record
                    val saveRes = repository.saveLicense(record, isOnline = _isOnline.value)
                    _isBusy.value = false
                    saveRes.fold(
                        onSuccess = { queuedOffline ->
                            _feedbackMessage.value = if (queuedOffline) {
                                "Lisansa mavitrika (offline) — halefa ao amin'ny Gmail rehefa misy data!"
                            } else {
                                "Lisansa mavitrika ary voatahiry ao amin'ny Gmail (${record.planLabel})!"
                            }
                        },
                        onFailure = {
                            _feedbackMessage.value =
                                "Lisansa mavitrika eto amin'ny finday (${record.planLabel})."
                        }
                    )
                    onResult(Result.success(record))
                },
                onFailure = { err ->
                    _isBusy.value = false
                    onResult(Result.failure(err))
                }
            )
        }
    }

    fun verifyTransactionFrais(
        tx: CashTransaction,
        frais: Long,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.verifyTransactionFrais(
                tx = tx,
                frais = frais,
                tariffConfig = _tariffConfig.value,
                deviceId = currentDeviceId,
                isOnline = _isOnline.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voamarina offline — halefa cloud rehefa misy data!"
                    } else {
                        "Voamarina soa aman-tsara!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voamarina."
                }
            )
        }
    }

    fun deleteTransaction(txId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteTransaction(txId, isOnline = _isOnline.value)
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voafafa offline — halefa cloud rehefa misy data."
                    } else {
                        "Voafafa tao amin'ny cloud."
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voafafa."
                }
            )
        }
    }

    fun clearAllCloudData(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.clearAllCloudData(isOnline = _isOnline.value)
            _isBusy.value = false
            res.fold(
                onSuccess = { (count, queuedOffline) ->
                    _feedbackMessage.value = when {
                        count == 0 -> "Tsy misy tahiry hofafana ao amin'ny Gmail."
                        queuedOffline -> "Voafafa offline ny tahiry ($count) — hofafana ao amin'ny cloud rehefa misy data."
                        else -> "Voafafa avokoa ny tahiry ao amin'ny Gmail ($count)!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voafafa ny tahiry."
                }
            )
        }
    }

    fun saveClosing(
        dateKey: String,
        countedCash: Long,
        countedMvola: Long,
        countedAirtel: Long,
        countedOrange: Long,
        totalCommission: Long,
        variance: Long,
        note: String?,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveDailyClosing(
                dateKey = dateKey,
                countedCash = countedCash,
                countedMvola = countedMvola,
                countedAirtel = countedAirtel,
                countedOrange = countedOrange,
                totalCommission = totalCommission,
                variance = variance,
                note = note,
                isOnline = _isOnline.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voatahiry offline ny famaranana ($dateKey) — halefa cloud rehefa misy data!"
                    } else {
                        "Voatahiry ny famaranana ($dateKey)!"
                    }
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voatahiry ny famaranana."
                }
            )
        }
    }

    fun updateShopAndOpenings(
        shopName: String,
        openingCash: Long,
        openingMvola: Long,
        openingAirtel: Long,
        openingOrange: Long,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateShopAndOpenings(
                shopName = shopName,
                openingCash = openingCash,
                openingMvola = openingMvola,
                openingAirtel = openingAirtel,
                openingOrange = openingOrange,
                isOnline = _isOnline.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _account.value?.let { current ->
                        val updated = current.copy(
                            shopName = shopName.trim().take(80),
                            openingCash = openingCash.coerceIn(0L, 10_000_000_000L),
                            openingMvola = openingMvola.coerceIn(0L, 10_000_000_000L),
                            openingAirtel = openingAirtel.coerceIn(0L, 10_000_000_000L),
                            openingOrange = openingOrange.coerceIn(0L, 10_000_000_000L),
                        )
                        _account.value = updated
                        offlineCache.saveAccount(currentUserId, updated)
                    }
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voaova offline — halefa cloud rehefa misy data!"
                    } else {
                        "Voaova ny fikirana!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voatahiry ny fanovana."
                }
            )
        }
    }

    fun changePassword(oldPassword: String, newPassword: String, confirmPassword: String, onDone: () -> Unit) {
        val profile = _account.value ?: return
        if (newPassword.length < 6) {
            _feedbackMessage.value = "Ny tenimiafina vaovao dia tokony ho farafahakeliny 6 soratra."
            return
        }
        if (newPassword != confirmPassword) {
            _feedbackMessage.value = "Tsy mitovy ireo tenimiafina vaovao."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val valid = withContext(Dispatchers.Default) {
                PasswordHasher.verifyPassword(oldPassword, profile.passwordHash, profile.passwordSalt)
            }
            if (!valid) {
                _isBusy.value = false
                _feedbackMessage.value = "Diso ny tenimiafina taloha."
                return@launch
            }
            val res = withContext(Dispatchers.Default) {
                repository.updateLinkedPassword(newPassword, isOnline = _isOnline.value)
            }
            _isBusy.value = false
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = if (queuedOffline) {
                        "Voaova offline ny tenimiafina — halefa cloud rehefa misy data!"
                    } else {
                        "Voaova soa aman-tsara ny tenimiafina!"
                    }
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voaova ny tenimiafina."
                }
            )
        }
    }

    fun disconnectOtherDevice(deviceId: String) {
        if (deviceId == currentDeviceId) return
        viewModelScope.launch {
            val res = repository.deactivateDevice(
                deviceId = deviceId,
                revokedByName = currentDeviceName,
                isOnline = _isOnline.value,
            )
            res.fold(
                onSuccess = { queuedOffline ->
                    _feedbackMessage.value = if (queuedOffline) {
                        "Nofafana offline ilay finday faharoa — halefa cloud rehefa misy data."
                    } else {
                        "Nosarahina ny finday faharoa."
                    }
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy tafasaraka ilay finday."
                }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopLiveObservers()
    }

    private fun unwrapFirestoreError(error: Throwable): Throwable =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull() ?: error

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fsError == null && error is CancellationException
    }
}
