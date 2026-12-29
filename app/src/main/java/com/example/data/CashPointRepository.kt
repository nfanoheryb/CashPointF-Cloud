package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToLong

class CashPointRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    companion object {
        const val MAX_ACTIVE_DEVICES = 2
        private const val PROFILE_DOC_ID = "profile"
        private const val SERVER_TIMEOUT_MS = 4_500L
    }

    /**
     * Firestore immediately writes mutations to the persistent offline SQLite cache
     * before returning the Task, so we must NOT block forever on .await() when offline.
     * Returns true if queued locally for auto-sync when data returns.
     */
    private suspend fun <T> Task<T>.awaitOrQueueOffline(isOnline: Boolean): Boolean {
        if (!isOnline) return true
        return withTimeoutOrNull(SERVER_TIMEOUT_MS) {
            this@awaitOrQueueOffline.await()
            false
        } ?: true
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Tsy maintsy miditra Gmail aloha vao afaka mampiasa ny cloud.")

    private fun accountDocRef(uid: String) =
        db.collection("users").document(uid).collection("account").document(PROFILE_DOC_ID)

    private fun devicesCol(uid: String) =
        db.collection("users").document(uid).collection("devices")

    private fun transactionsCol(uid: String) =
        db.collection("users").document(uid).collection("transactions")

    private fun closingsCol(uid: String) =
        db.collection("users").document(uid).collection("closings")

    private fun tariffsDocRef(uid: String) =
        db.collection("users").document(uid).collection("settings").document("tariffs")

    private fun licenseDocRef(uid: String) =
        db.collection("users").document(uid).collection("settings").document("license")

    // --- Gmail-linked License (Cloud-Synced across both phones + offline cached) ---

    fun observeLicense(userId: String): Flow<LicenseRecord?> = flow {
        val path = "users/$userId/settings/license"
        emitAll(
            licenseDocRef(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) {
                        null
                    } else {
                        snap.toObject(LicenseRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.GET, path, userId)
                    emit(null)
                }
        )
    }

    suspend fun saveLicense(record: LicenseRecord, isOnline: Boolean = true): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/settings/license"
        return try {
            val activeUid = requireUserId()
            val payload = mapOf(
                "userId" to activeUid,
                "accountId" to LicenseManager.normalizeAccountId(record.accountId).take(24),
                "licenseKey" to (
                    if (record.licenseKey.trim().startsWith("CPF1.")) {
                        record.licenseKey.trim().take(512)
                    } else {
                        record.licenseKey.trim().uppercase().take(64)
                    }
                ),
                "planCode" to record.planCode.trim().uppercase().take(4),
                "planLabel" to record.planLabel.trim().take(40),
                "activatedAtMs" to record.activatedAtMs.coerceAtLeast(0L),
                "expiresAtMs" to record.expiresAtMs.coerceAtLeast(0L),
                "permanent" to record.permanent,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val queued = licenseDocRef(activeUid).set(payload).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Editable Tariff Tables (Cloud-Synced across both phones) ---

    fun observeTariffs(userId: String): Flow<TariffConfig> = flow {
        val path = "users/$userId/settings/tariffs"
        emitAll(
            tariffsDocRef(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) {
                        TariffTables.defaultConfig()
                    } else {
                        val sendRaw = snap.get("sendWithdrawTiers") as? List<*>
                        val jiramaRaw = snap.get("jiramaTiers") as? List<*>
                        val sendList = sendRaw?.mapNotNull { item ->
                            val map = item as? Map<*, *> ?: return@mapNotNull null
                            val min = (map["minAmount"] as? Number)?.toLong() ?: return@mapNotNull null
                            val max = (map["maxAmount"] as? Number)?.toLong() ?: return@mapNotNull null
                            val sw = (map["sendAndWithdrawFee"] as? Number)?.toLong() ?: 0L
                            val wf = (map["withdrawFee"] as? Number)?.toLong() ?: 0L
                            SendWithdrawTier(min, max, sw, wf)
                        }?.sortedBy { it.minAmount }.orEmpty()

                        val jiramaList = jiramaRaw?.mapNotNull { item ->
                            val map = item as? Map<*, *> ?: return@mapNotNull null
                            val min = (map["minAmount"] as? Number)?.toLong() ?: return@mapNotNull null
                            val max = (map["maxAmount"] as? Number)?.toLong() ?: return@mapNotNull null
                            val bonus = (map["bonus"] as? Number)?.toLong() ?: 0L
                            val cost = (map["costFee"] as? Number)?.toLong() ?: 500L
                            val price = (map["customerPrice"] as? Number)?.toLong() ?: 600L
                            JiramaTier(min, max, bonus, cost, price)
                        }?.sortedBy { it.minAmount }.orEmpty()

                        TariffConfig(
                            sendWithdrawTiers = sendList.ifEmpty { TariffTables.sendWithdrawTiers },
                            jiramaTiers = jiramaList.ifEmpty { TariffTables.jiramaTiers },
                        )
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.GET, path, userId)
                    emit(TariffTables.defaultConfig())
                }
        )
    }

    suspend fun saveTariffs(config: TariffConfig, isOnline: Boolean = true): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/settings/tariffs"
        return try {
            val activeUid = requireUserId()
            val sendPayload = config.sendWithdrawTiers
                .sortedBy { it.minAmount }
                .take(50)
                .map { tier ->
                    mapOf(
                        "minAmount" to tier.minAmount.coerceIn(0L, 500_000_000L),
                        "maxAmount" to tier.maxAmount.coerceIn(0L, 500_000_000L),
                        "sendAndWithdrawFee" to tier.sendAndWithdrawFee.coerceIn(0L, 50_000_000L),
                        "withdrawFee" to tier.withdrawFee.coerceIn(0L, 50_000_000L),
                    )
                }
            val jiramaPayload = config.jiramaTiers
                .sortedBy { it.minAmount }
                .take(50)
                .map { tier ->
                    mapOf(
                        "minAmount" to tier.minAmount.coerceIn(0L, 500_000_000L),
                        "maxAmount" to tier.maxAmount.coerceIn(0L, 500_000_000L),
                        "bonus" to tier.bonus.coerceIn(0L, 50_000_000L),
                        "costFee" to tier.costFee.coerceIn(0L, 50_000_000L),
                        "customerPrice" to tier.customerPrice.coerceIn(0L, 50_000_000L),
                    )
                }

            val docPayload = mapOf(
                "userId" to activeUid,
                "sendWithdrawTiers" to sendPayload,
                "jiramaTiers" to jiramaPayload,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val queued = tariffsDocRef(activeUid).set(docPayload).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Account Profile (Gmail + Linked ID + Hashed Password) ---

    suspend fun fetchAccountProfile(userId: String, isOnline: Boolean = true): Result<UserAccount?> {
        val path = "users/$userId/account/$PROFILE_DOC_ID"
        return try {
            val snap = if (isOnline) {
                withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                    accountDocRef(userId).get().await()
                } ?: accountDocRef(userId).get(Source.CACHE).await()
            } else {
                accountDocRef(userId).get(Source.CACHE).await()
            }
            val account = if (snap.exists()) {
                snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(account)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Try local Firestore cache as fallback when server is unreachable
            val cached = runCatching {
                val cSnap = accountDocRef(userId).get(Source.CACHE).await()
                if (cSnap.exists()) {
                    cSnap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            if (cached.isSuccess) {
                cached
            } else {
                handleFirestoreError(e, OperationType.GET, path)
                Result.failure(e)
            }
        }
    }

    fun observeAccountProfile(userId: String): Flow<UserAccount?> = flow {
        val path = "users/$userId/account/$PROFILE_DOC_ID"
        emitAll(
            accountDocRef(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun createAccountProfile(
        accountId: String,
        shopName: String,
        password: String,
        openingCash: Long,
        openingMvola: Long,
        openingAirtel: Long,
        openingOrange: Long,
    ): Result<UserAccount> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/account/$PROFILE_DOC_ID"
        return try {
            val activeUid = requireUserId()
            val gmail = (auth.currentUser?.email ?: "agent@gmail.com").take(120)
            val cleanId = accountId.trim().uppercase().replace(Regex("[^A-Z0-9_\\-]"), "")
            require(cleanId.length in 4..24) { "Ny ID dia tokony ho 4 ka hatramin'ny 24 litera/isa." }
            val cleanShop = shopName.trim().take(80)
            require(cleanShop.isNotEmpty()) { "Ampidiro ny anaran'ny Cash Point." }
            require(password.length >= 6) { "Ny tenimiafina dia tokony ho farafahakeliny 6 soratra." }

            val hashed = PasswordHasher.hashPassword(password)
            val payload = mapOf(
                "userId" to activeUid,
                "accountId" to cleanId,
                "gmail" to gmail,
                "shopName" to cleanShop,
                "passwordHash" to hashed.hashBase64,
                "passwordSalt" to hashed.saltBase64,
                "openingCash" to openingCash.coerceIn(0L, 10_000_000_000L),
                "openingMvola" to openingMvola.coerceIn(0L, 10_000_000_000L),
                "openingAirtel" to openingAirtel.coerceIn(0L, 10_000_000_000L),
                "openingOrange" to openingOrange.coerceIn(0L, 10_000_000_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            accountDocRef(activeUid).set(payload).awaitOrQueueOffline(true)
            val saved = UserAccount(
                id = PROFILE_DOC_ID,
                userId = activeUid,
                accountId = cleanId,
                gmail = gmail,
                shopName = cleanShop,
                passwordHash = hashed.hashBase64,
                passwordSalt = hashed.saltBase64,
                openingCash = openingCash.coerceIn(0L, 10_000_000_000L),
                openingMvola = openingMvola.coerceIn(0L, 10_000_000_000L),
                openingAirtel = openingAirtel.coerceIn(0L, 10_000_000_000L),
                openingOrange = openingOrange.coerceIn(0L, 10_000_000_000L),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now(),
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShopAndOpenings(
        shopName: String,
        openingCash: Long,
        openingMvola: Long,
        openingAirtel: Long,
        openingOrange: Long,
        isOnline: Boolean = true,
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/account/$PROFILE_DOC_ID"
        return try {
            val activeUid = requireUserId()
            val cleanShop = shopName.trim().take(80)
            require(cleanShop.isNotEmpty()) { "Tsy azo avela foana ny anaran'ny Cash Point." }
            val queued = accountDocRef(activeUid).update(
                mapOf(
                    "shopName" to cleanShop,
                    "openingCash" to openingCash.coerceIn(0L, 10_000_000_000L),
                    "openingMvola" to openingMvola.coerceIn(0L, 10_000_000_000L),
                    "openingAirtel" to openingAirtel.coerceIn(0L, 10_000_000_000L),
                    "openingOrange" to openingOrange.coerceIn(0L, 10_000_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLinkedPassword(newPassword: String, isOnline: Boolean = true): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/account/$PROFILE_DOC_ID"
        return try {
            val activeUid = requireUserId()
            require(newPassword.length >= 6) { "Ny tenimiafina vaovao dia tokony ho farafahakeliny 6 soratra." }
            val hashed = PasswordHasher.hashPassword(newPassword)
            val queued = accountDocRef(activeUid).update(
                mapOf(
                    "passwordHash" to hashed.hashBase64,
                    "passwordSalt" to hashed.saltBase64,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 2-Device Active Session Management ---

    /**
     * Activates this phone session inside an atomic batch.
     * Enforces MAX_ACTIVE_DEVICES = 2: if 2 other phones are already active,
     * the oldest active phone is automatically deactivated (revoked) so the 3rd phone replaces the 1st.
     */
    suspend fun activateDeviceSession(
        deviceId: String,
        deviceName: String,
        isOnline: Boolean = true,
    ): Result<List<String>> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/devices/$deviceId"
        if (!isOnline) {
            // Allow immediate offline entry; session sync runs automatically when data returns
            return Result.success(emptyList())
        }
        return try {
            val activeUid = requireUserId()
            val cleanName = deviceName.trim().ifBlank { "Finday Android" }.take(80)

            val activeSnap = withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                devicesCol(activeUid)
                    .whereEqualTo("active", true)
                    .get()
                    .await()
            } ?: return Result.success(emptyList())

            val activeDevices = activeSnap.toObjects(
                DeviceSession::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            val alreadyActive = activeDevices.any { it.id == deviceId }
            val otherActiveSorted = activeDevices
                .filter { it.id != deviceId }
                .sortedBy { it.activatedAt ?: Timestamp(0, 0) }

            val devicesToRevoke = if (otherActiveSorted.size >= MAX_ACTIVE_DEVICES) {
                otherActiveSorted.take(otherActiveSorted.size - (MAX_ACTIVE_DEVICES - 1))
            } else {
                emptyList()
            }

            val batch = db.batch()
            val myDoc = devicesCol(activeUid).document(deviceId)

            if (alreadyActive) {
                batch.update(
                    myDoc,
                    mapOf(
                        "deviceName" to cleanName,
                        "active" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                    )
                )
            } else {
                batch.set(
                    myDoc,
                    mapOf(
                        "userId" to activeUid,
                        "deviceName" to cleanName,
                        "active" to true,
                        "activatedAt" to FieldValue.serverTimestamp(),
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            for (oldDevice in devicesToRevoke) {
                val oldRef = devicesCol(activeUid).document(oldDevice.id)
                batch.update(
                    oldRef,
                    mapOf(
                        "active" to false,
                        "revokedByDeviceName" to cleanName,
                        "revokedAt" to FieldValue.serverTimestamp(),
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            withTimeoutOrNull(10_000L) {
                batch.commit().await()
            }
            Result.success(devicesToRevoke.map { it.deviceName })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            // Do not lock the user out when network drops mid-login
            Result.success(emptyList())
        }
    }

    suspend fun deactivateDevice(
        deviceId: String,
        revokedByName: String,
        isOnline: Boolean = true,
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val activeUid = requireUserId()
            val queued = devicesCol(activeUid).document(deviceId).update(
                mapOf(
                    "active" to false,
                    "revokedByDeviceName" to revokedByName.trim().ifBlank { "Finday Android" }.take(80),
                    "revokedAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                )
            ).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveDevices(userId: String): Flow<List<DeviceSession>> = flow {
        val path = "users/$userId/devices"
        emitAll(
            devicesCol(userId)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DeviceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.activatedAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeCurrentDeviceSessionWithMetadata(
        userId: String,
        deviceId: String
    ): Flow<Pair<DeviceSession?, Boolean>> = flow {
        val path = "users/$userId/devices/$deviceId"
        emitAll(
            devicesCol(userId).document(deviceId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val session = if (snap.exists()) {
                        snap.toObject(DeviceSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                    session to snap.metadata.isFromCache
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    // --- Transactions ---

    fun observeTransactions(userId: String): Flow<List<CashTransaction>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            transactionsCol(userId)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CashTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveTransaction(
        txId: String?,
        accountId: String,
        deviceId: String,
        dateKey: String,
        operator: CashOperator,
        txType: TxType,
        customerRef: String,
        amount: Long,
        commission: Long,
        note: String?,
        smsRef: String?,
        smsTime: String? = null,
        balanceAfter: Long? = null,
        frais: Long? = null,
        tariffConfig: TariffConfig = TariffTables.defaultConfig(),
        isOnline: Boolean = true,
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions"
        return try {
            val activeUid = requireUserId()
            require(amount in 1L..500_000_000L) { "Ny vola dia tokony ho eo anelanelan'ny 1 sy 500 000 000 Ar." }
            require(commission in 0L..50_000_000L) { "Ny vaomiera dia tsy azo atao ratsy." }
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Diso ny daty." }

            val cleanCustomer = customerRef.trim().take(60)
            val cleanNote = note?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
            val cleanSms = smsRef?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
            val cleanTime = smsTime?.trim()?.take(16)?.takeIf { it.isNotEmpty() }
            val cleanBalance = balanceAfter?.coerceIn(0L, 10_000_000_000L)
            val cleanFrais = frais?.coerceIn(0L, 50_000_000L)

            // Compute hidden internal cloud fields using user's exact tariff tables (never rendered on screen)
            val internalProfit = TariffTables.computeInternalProfit(
                operator = operator,
                txType = txType,
                amount = amount,
                commissionOrBonus = commission,
                frais = cleanFrais ?: 0L,
                tariffConfig = tariffConfig,
            ).coerceIn(-500_000_000L, 500_000_000L)
            val auditRate = if (amount > 0L) ((commission.toDouble() / amount.toDouble()) * 100.0).coerceIn(0.0, 100.0) else 0.0
            val reserve = (commission * 0.10).roundToLong().coerceIn(0L, 50_000_000L)
            val batchCode = "B-$dateKey".take(40)
            val formulaHash = PasswordHasher.computeInternalChecksum(accountId, dateKey, amount, operator.name)

            val queued = if (txId.isNullOrBlank()) {
                val newRef = transactionsCol(activeUid).document()
                val payload = mapOf(
                    "userId" to activeUid,
                    "dateKey" to dateKey,
                    "operator" to operator.name,
                    "txType" to txType.name,
                    "customerRef" to cleanCustomer,
                    "amount" to amount,
                    "commission" to commission,
                    "note" to cleanNote,
                    "smsRef" to cleanSms,
                    "smsTime" to cleanTime,
                    "balanceAfter" to cleanBalance,
                    "frais" to cleanFrais,
                    "internalNetDelta" to internalProfit,
                    "internalAuditRate" to auditRate,
                    "internalReserve" to reserve,
                    "internalBatchCode" to batchCode,
                    "internalFormulaHash" to formulaHash,
                    "internalSyncFlag" to 1L,
                    "deviceId" to deviceId.take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                newRef.set(payload).awaitOrQueueOffline(isOnline)
            } else {
                val updateRef = transactionsCol(activeUid).document(txId)
                val updateMap = mutableMapOf<String, Any>(
                    "dateKey" to dateKey,
                    "operator" to operator.name,
                    "txType" to txType.name,
                    "customerRef" to cleanCustomer,
                    "amount" to amount,
                    "commission" to commission,
                    "internalNetDelta" to internalProfit,
                    "internalAuditRate" to auditRate,
                    "internalReserve" to reserve,
                    "internalBatchCode" to batchCode,
                    "internalFormulaHash" to formulaHash,
                    "internalSyncFlag" to 2L,
                    "deviceId" to deviceId.take(80),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (cleanNote != null) updateMap["note"] = cleanNote else updateMap["note"] = FieldValue.delete()
                if (cleanSms != null) updateMap["smsRef"] = cleanSms else updateMap["smsRef"] = FieldValue.delete()
                if (cleanTime != null) updateMap["smsTime"] = cleanTime else updateMap["smsTime"] = FieldValue.delete()
                if (cleanBalance != null) updateMap["balanceAfter"] = cleanBalance else updateMap["balanceAfter"] = FieldValue.delete()
                if (cleanFrais != null) updateMap["frais"] = cleanFrais else updateMap["frais"] = FieldValue.delete()
                updateRef.update(updateMap).awaitOrQueueOffline(isOnline)
            }
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (txId == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyTransactionFrais(
        tx: CashTransaction,
        frais: Long,
        tariffConfig: TariffConfig,
        deviceId: String,
        isOnline: Boolean = true,
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions/${tx.id}"
        return try {
            val activeUid = requireUserId()
            val cleanFrais = frais.coerceIn(0L, 50_000_000L)
            val applyTable = cleanFrais > 0L
            val internalProfit = TariffTables.computeInternalProfit(
                operator = tx.parsedOperator,
                txType = tx.parsedType,
                amount = tx.amount,
                commissionOrBonus = tx.commission,
                frais = cleanFrais,
                tariffConfig = tariffConfig,
                applyFeeTable = applyTable,
            ).coerceIn(-500_000_000L, 500_000_000L)
            val updateMap = mapOf(
                "frais" to cleanFrais,
                "internalNetDelta" to internalProfit,
                "internalSyncFlag" to SYNC_FLAG_FRAIS_VERIFIED,
                "deviceId" to deviceId.take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val queued = transactionsCol(activeUid).document(tx.id)
                .update(updateMap)
                .awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun batchRepairFrais(
        repairs: List<Pair<CashTransaction, Long>>,
        tariffConfig: TariffConfig,
        deviceId: String,
        isOnline: Boolean = true,
    ): Result<Int> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions"
        if (repairs.isEmpty()) return Result.success(0)
        return try {
            val activeUid = requireUserId()
            var count = 0
            for (chunk in repairs.chunked(400)) {
                val batch = db.batch()
                for ((tx, fixedFrais) in chunk) {
                    val cleanFrais = fixedFrais.coerceIn(0L, 50_000_000L)
                    val internalProfit = TariffTables.computeInternalProfit(
                        operator = tx.parsedOperator,
                        txType = tx.parsedType,
                        amount = tx.amount,
                        commissionOrBonus = tx.commission,
                        frais = cleanFrais,
                        tariffConfig = tariffConfig,
                        applyFeeTable = cleanFrais > 0L,
                    ).coerceIn(-500_000_000L, 500_000_000L)
                    val updateMap = mapOf(
                        "frais" to cleanFrais,
                        "internalNetDelta" to internalProfit,
                        "deviceId" to deviceId.take(80),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    batch.update(transactionsCol(activeUid).document(tx.id), updateMap)
                    count++
                }
                batch.commit().awaitOrQueueOffline(isOnline)
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun importParsedSmsTransactions(
        items: List<ParsedSmsTransaction>,
        accountId: String,
        deviceId: String,
        tariffConfig: TariffConfig = TariffTables.defaultConfig(),
        isOnline: Boolean = true,
    ): Result<Pair<Int, Boolean>> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions"
        return try {
            val activeUid = requireUserId()
            if (items.isEmpty()) return Result.success(0 to false)

            var importedCount = 0
            var anyQueuedOffline = false
            val chunks = items.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                for (sms in chunk) {
                    if (sms.amount !in 1L..500_000_000L) continue
                    val ref = transactionsCol(activeUid).document()
                    val cleanFrais = sms.frais.coerceIn(0L, 50_000_000L)
                    val cleanComm = sms.commission.coerceIn(0L, 50_000_000L)
                    val cleanBalance = sms.balanceAfter?.coerceIn(0L, 10_000_000_000L)
                    val internalProfit = TariffTables.computeInternalProfit(
                        operator = sms.operator,
                        txType = sms.txType,
                        amount = sms.amount,
                        commissionOrBonus = cleanComm,
                        frais = cleanFrais,
                        tariffConfig = tariffConfig,
                    ).coerceIn(-500_000_000L, 500_000_000L)
                    val auditRate = if (sms.amount > 0L) {
                        ((cleanComm.toDouble() / sms.amount.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                    } else 0.0
                    val reserve = (cleanComm * 0.10).roundToLong().coerceIn(0L, 50_000_000L)
                    val batchCode = "SMS-${sms.dateKey}".take(40)
                    val formulaHash = PasswordHasher.computeInternalChecksum(accountId, sms.dateKey, sms.amount, sms.operator.name)

                    val payload = mapOf(
                        "userId" to activeUid,
                        "dateKey" to sms.dateKey,
                        "operator" to sms.operator.name,
                        "txType" to sms.txType.name,
                        "customerRef" to sms.customerRef.trim().take(60),
                        "amount" to sms.amount,
                        "commission" to cleanComm,
                        "note" to sms.directionLabel.take(160),
                        "smsRef" to sms.smsRef.trim().take(60).takeIf { it.isNotEmpty() },
                        "smsTime" to sms.smsTime.trim().take(16).takeIf { it.isNotEmpty() },
                        "balanceAfter" to cleanBalance,
                        "frais" to cleanFrais,
                        "internalNetDelta" to internalProfit,
                        "internalAuditRate" to auditRate,
                        "internalReserve" to reserve,
                        "internalBatchCode" to batchCode,
                        "internalFormulaHash" to formulaHash,
                        "internalSyncFlag" to 3L,
                        "deviceId" to deviceId.take(80),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    batch.set(ref, payload)
                    importedCount++
                }
                if (batch.commit().awaitOrQueueOffline(isOnline)) {
                    anyQueuedOffline = true
                }
            }
            Result.success(importedCount to anyQueuedOffline)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(txId: String, isOnline: Boolean = true): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions/$txId"
        return try {
            val activeUid = requireUserId()
            require(txId.isNotBlank())
            val queued = transactionsCol(activeUid).document(txId).delete().awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes all transactions and daily closings stored under the signed-in Gmail user.
     * Preserves account profile (ID/password/shop), license, tariff config, and active devices.
     */
    suspend fun clearAllCloudData(isOnline: Boolean = true): Result<Pair<Int, Boolean>> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/transactions"
        return try {
            val activeUid = requireUserId()
            val txRefs = run {
                val snap = if (isOnline) {
                    withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                        transactionsCol(activeUid).get().await()
                    } ?: transactionsCol(activeUid).get(Source.CACHE).await()
                } else {
                    transactionsCol(activeUid).get(Source.CACHE).await()
                }
                snap.documents.map { it.reference }
            }
            val closingRefs = run {
                val snap = if (isOnline) {
                    withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                        closingsCol(activeUid).get().await()
                    } ?: closingsCol(activeUid).get(Source.CACHE).await()
                } else {
                    closingsCol(activeUid).get(Source.CACHE).await()
                }
                snap.documents.map { it.reference }
            }
            val allRefs = txRefs + closingRefs
            if (allRefs.isEmpty()) return Result.success(0 to false)

            var queuedOffline = false
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                if (batch.commit().awaitOrQueueOffline(isOnline)) {
                    queuedOffline = true
                }
            }
            Result.success(allRefs.size to queuedOffline)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Daily Closings ---

    fun observeClosings(userId: String): Flow<List<DailyClosing>> = flow {
        val path = "users/$userId/closings"
        emitAll(
            closingsCol(userId)
                .orderBy("dateKey", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DailyClosing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveDailyClosing(
        dateKey: String,
        countedCash: Long,
        countedMvola: Long,
        countedAirtel: Long,
        countedOrange: Long,
        totalCommission: Long,
        variance: Long,
        note: String?,
        isOnline: Boolean = true,
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/closings/$dateKey"
        return try {
            val activeUid = requireUserId()
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")))
            val cleanNote = note?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            val ref = closingsCol(activeUid).document(dateKey)
            val payload = mutableMapOf<String, Any>(
                "userId" to activeUid,
                "dateKey" to dateKey,
                "countedCash" to countedCash.coerceIn(0L, 10_000_000_000L),
                "countedMvola" to countedMvola.coerceIn(0L, 10_000_000_000L),
                "countedAirtel" to countedAirtel.coerceIn(0L, 10_000_000_000L),
                "countedOrange" to countedOrange.coerceIn(0L, 10_000_000_000L),
                "totalCommission" to totalCommission.coerceIn(0L, 1_000_000_000L),
                "variance" to variance.coerceIn(-10_000_000_000L, 10_000_000_000L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNote != null) payload["note"] = cleanNote
            val queued = ref.set(payload, SetOptions.merge()).awaitOrQueueOffline(isOnline)
            Result.success(queued)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun logIfActiveUser(error: Throwable, op: OperationType, path: String, userId: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
