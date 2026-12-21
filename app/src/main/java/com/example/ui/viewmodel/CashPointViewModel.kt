package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CashOperator
import com.example.data.CashPointRepository
import com.example.data.CashTransaction
import com.example.data.DailyClosing
import com.example.data.DeviceSession
import com.example.data.PasswordHasher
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
    val currentUserId: String,
    val currentDeviceId: String,
    val currentDeviceName: String,
    val userGmail: String,
) : ViewModel() {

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

    private val _tariffConfig = MutableStateFlow(TariffTables.defaultConfig())
    val tariffConfig: StateFlow<TariffConfig> = _tariffConfig.asStateFlow()

    val balances: StateFlow<WalletBalances> = combine(_account, _transactions) { acc, txState ->
        val list = if (txState is UiState.Success) txState.data else emptyList()
        computeBalances(acc, list)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = WalletBalances()
    )

    private var dataJobs: MutableList<Job> = mutableListOf()

    init {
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
            val result = repository.fetchAccountProfile(currentUserId)
            result.fold(
                onSuccess = { profile ->
                    if (profile == null) {
                        _gateState.value = AccountGateState.SetupRequired(
                            suggestedAccountId = PasswordHasher.generateAccountId()
                        )
                    } else {
                        _account.value = profile
                        _gateState.value = AccountGateState.UnlockRequired(profile)
                    }
                },
                onFailure = { error ->
                    _gateState.value = AccountGateState.Error(
                        error.localizedMessage ?: "Tsy afaka naka ny kaonty tao amin'ny cloud."
                    )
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

    private suspend fun activateDeviceAndEnterApp() {
        val sessionResult = repository.activateDeviceSession(currentDeviceId, currentDeviceName)
        _isBusy.value = false
        sessionResult.fold(
            onSuccess = { revokedNames ->
                if (revokedNames.isNotEmpty()) {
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

        // 1. Real-time device revocation watchdog (auto-logout when 3rd phone replaces this phone)
        dataJobs += viewModelScope.launch {
            repository.observeCurrentDeviceSession(currentUserId, currentDeviceId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w("CashPointVM", "Device session observer error", unwrapFirestoreError(error))
                }
                .collect { session ->
                    if (session != null && !session.active && _gateState.value is AccountGateState.Unlocked) {
                        val replacedBy = session.revokedByDeviceName ?: "Finday vaovao"
                        stopLiveObservers()
                        _gateState.value = AccountGateState.DeviceRevoked(replacedBy)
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
                    if (profile != null) _account.value = profile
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
        dataJobs += viewModelScope.launch {
            repository.observeTransactions(currentUserId)
                .map<List<CashTransaction>, UiState<List<CashTransaction>>> { UiState.Success(it) }
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    emit(UiState.Error(unwrapFirestoreError(error).message ?: "Tsy azo ny lisitry ny fifanakalozana."))
                }
                .collect { _transactions.value = it }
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
    }

    fun stopLiveObservers() {
        dataJobs.forEach { it.cancel() }
        dataJobs.clear()
    }

    suspend fun releaseCurrentDeviceForSignOut() {
        stopLiveObservers()
        if (_gateState.value is AccountGateState.Unlocked) {
            repository.deactivateDevice(currentDeviceId, currentDeviceName)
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
        note: String?,
        smsRef: String?,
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
                tariffConfig = _tariffConfig.value,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value = if (txId == null) "Voatahiry tao amin'ny cloud!" else "Voaova soa aman-tsara!"
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voatahiry ny fifanakalozana."
                }
            )
        }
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
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { count ->
                    _feedbackMessage.value = "SMS $count voatahiry ao amin'ny cloud!"
                    onDone(count)
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy tafiditra ireo SMS."
                }
            )
        }
    }

    fun saveTariffConfig(config: TariffConfig, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveTariffs(config)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _tariffConfig.value = config
                    _feedbackMessage.value = "Voatahiry tao amin'ny cloud ny tarifa vaovao!"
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

    fun deleteTransaction(txId: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteTransaction(txId)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value = "Voafafa tao amin'ny cloud."
                    onDone()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "Tsy voafafa."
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
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { _feedbackMessage.value = "Voatahiry ny famaranana ($dateKey)!" },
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
                shopName, openingCash, openingMvola, openingAirtel, openingOrange
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value = "Voaova ny fikirana!"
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
                repository.updateLinkedPassword(newPassword)
            }
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _feedbackMessage.value = "Voaova soa aman-tsara ny tenimiafina!"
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
            val res = repository.deactivateDevice(deviceId, currentDeviceName)
            res.fold(
                onSuccess = { _feedbackMessage.value = "Nosarahina ny finday faharoa." },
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
