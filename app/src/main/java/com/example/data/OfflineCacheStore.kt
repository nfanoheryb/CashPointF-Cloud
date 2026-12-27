package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the signed-in UserAccount metadata and unlock flag locally on device
 * so CashPointF Cloud opens immediately offline (no mobile data required).
 * Actual transactions, closings, and tariffs are also persisted offline by
 * Firestore's PersistentCacheSettings and auto-sync when connectivity returns.
 */
class OfflineCacheStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveAccount(userId: String, account: UserAccount) {
        if (userId.isBlank()) return
        val json = JSONObject()
            .put("id", account.id)
            .put("userId", account.userId.ifBlank { userId })
            .put("accountId", account.accountId)
            .put("gmail", account.gmail)
            .put("shopName", account.shopName)
            .put("passwordHash", account.passwordHash)
            .put("passwordSalt", account.passwordSalt)
            .put("openingCash", account.openingCash)
            .put("openingMvola", account.openingMvola)
            .put("openingAirtel", account.openingAirtel)
            .put("openingOrange", account.openingOrange)
        prefs.edit().putString(accountKey(userId), json.toString()).apply()
    }

    fun loadAccount(userId: String): UserAccount? {
        if (userId.isBlank()) return null
        val raw = prefs.getString(accountKey(userId), null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val accountId = obj.optString("accountId")
            if (accountId.isBlank()) return null
            UserAccount(
                id = obj.optString("id", "profile"),
                userId = obj.optString("userId", userId),
                accountId = accountId,
                gmail = obj.optString("gmail"),
                shopName = obj.optString("shopName"),
                passwordHash = obj.optString("passwordHash"),
                passwordSalt = obj.optString("passwordSalt"),
                openingCash = obj.optLong("openingCash", 0L),
                openingMvola = obj.optLong("openingMvola", 0L),
                openingAirtel = obj.optLong("openingAirtel", 0L),
                openingOrange = obj.optLong("openingOrange", 0L),
            )
        }.getOrNull()
    }

    fun setUnlockedOnDevice(userId: String, deviceId: String, unlocked: Boolean) {
        if (userId.isBlank() || deviceId.isBlank()) return
        prefs.edit().putBoolean(unlockKey(userId, deviceId), unlocked).apply()
    }

    fun isUnlockedOnDevice(userId: String, deviceId: String): Boolean {
        if (userId.isBlank() || deviceId.isBlank()) return false
        return prefs.getBoolean(unlockKey(userId, deviceId), false)
    }

    fun clearUserSession(userId: String, deviceId: String) {
        if (userId.isBlank()) return
        prefs.edit()
            .remove(unlockKey(userId, deviceId))
            .apply()
    }

    // --- Automatic SMS offline queue & deduplication ---

    @Synchronized
    fun enqueuePendingSms(tx: ParsedSmsTransaction) {
        val existingArr = runCatching {
            JSONArray(prefs.getString(PENDING_SMS_QUEUE_KEY, "[]") ?: "[]")
        }.getOrElse { JSONArray() }

        for (i in 0 until existingArr.length()) {
            val obj = existingArr.optJSONObject(i) ?: continue
            if (obj.optString("uniqueKey") == tx.uniqueKey) return
        }

        val item = JSONObject()
            .put("uniqueKey", tx.uniqueKey)
            .put("operator", tx.operator.name)
            .put("txType", tx.txType.name)
            .put("dateKey", tx.dateKey)
            .put("smsTime", tx.smsTime)
            .put("customerName", tx.customerName)
            .put("customerPhone", tx.customerPhone)
            .put("customerRef", tx.customerRef)
            .put("amount", tx.amount)
            .put("commission", tx.commission)
            .put("frais", tx.frais)
            .put("balanceAfter", tx.balanceAfter ?: -1L)
            .put("smsRef", tx.smsRef)
            .put("directionLabel", tx.directionLabel)
            .put("sender", tx.sender)
            .put("rawBody", tx.rawBody.take(400))
            .put("timestampMillis", tx.timestampMillis)
            .put("isCashIn", tx.isCashIn)
            .put("needsFraisReview", tx.needsFraisReview)

        existingArr.put(item)
        // Keep queue bounded
        val trimmed = if (existingArr.length() > MAX_PENDING_SMS) {
            val copy = JSONArray()
            for (i in (existingArr.length() - MAX_PENDING_SMS) until existingArr.length()) {
                copy.put(existingArr.optJSONObject(i))
            }
            copy
        } else {
            existingArr
        }
        prefs.edit().putString(PENDING_SMS_QUEUE_KEY, trimmed.toString()).commit()
    }

    @Synchronized
    fun readPendingSmsQueue(): List<ParsedSmsTransaction> {
        val arr = runCatching {
            JSONArray(prefs.getString(PENDING_SMS_QUEUE_KEY, "[]") ?: "[]")
        }.getOrElse { return emptyList() }
        val result = ArrayList<ParsedSmsTransaction>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val balRaw = obj.optLong("balanceAfter", -1L)
            result.add(
                ParsedSmsTransaction(
                    uniqueKey = obj.optString("uniqueKey"),
                    operator = CashOperator.fromRaw(obj.optString("operator")),
                    txType = TxType.fromRaw(obj.optString("txType")),
                    dateKey = obj.optString("dateKey", todayDateKey()),
                    smsTime = obj.optString("smsTime"),
                    customerName = obj.optString("customerName"),
                    customerPhone = obj.optString("customerPhone"),
                    customerRef = obj.optString("customerRef"),
                    amount = obj.optLong("amount", 0L),
                    commission = obj.optLong("commission", 0L),
                    frais = obj.optLong("frais", 0L),
                    balanceAfter = if (balRaw >= 0L) balRaw else null,
                    smsRef = obj.optString("smsRef"),
                    directionLabel = obj.optString("directionLabel"),
                    sender = obj.optString("sender"),
                    rawBody = obj.optString("rawBody"),
                    timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                    isCashIn = obj.optBoolean("isCashIn", true),
                    needsFraisReview = obj.optBoolean("needsFraisReview", false),
                )
            )
        }
        return result
    }

    @Synchronized
    fun clearPendingSmsQueue(processedKeys: Set<String>) {
        if (processedKeys.isEmpty()) return
        val arr = runCatching {
            JSONArray(prefs.getString(PENDING_SMS_QUEUE_KEY, "[]") ?: "[]")
        }.getOrElse { return }
        val remaining = JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("uniqueKey") !in processedKeys) {
                remaining.put(obj)
            }
        }
        prefs.edit().putString(PENDING_SMS_QUEUE_KEY, remaining.toString()).apply()
    }

    fun getProcessedSmsKeys(userId: String): Set<String> {
        if (userId.isBlank()) return emptySet()
        return prefs.getStringSet(processedSmsKey(userId), emptySet())?.toSet() ?: emptySet()
    }

    @Synchronized
    fun markSmsKeysProcessed(userId: String, newKeys: Collection<String>) {
        if (userId.isBlank() || newKeys.isEmpty()) return
        val current = LinkedHashSet<String>(prefs.getStringSet(processedSmsKey(userId), emptySet()) ?: emptySet())
        current.addAll(newKeys.filter(String::isNotBlank))
        val trimmed = if (current.size > MAX_PROCESSED_KEYS) {
            current.toList().takeLast(MAX_PROCESSED_KEYS).toSet()
        } else {
            current
        }
        prefs.edit().putStringSet(processedSmsKey(userId), trimmed).apply()
    }

    private fun accountKey(userId: String) = "acc_profile_$userId"
    private fun unlockKey(userId: String, deviceId: String) = "unlocked_${userId}_$deviceId"
    private fun processedSmsKey(userId: String) = "processed_sms_keys_$userId"

    companion object {
        private const val PREFS_NAME = "cashpointf_offline_cache"
        private const val PENDING_SMS_QUEUE_KEY = "pending_sms_queue_v1"
        private const val MAX_PENDING_SMS = 200
        private const val MAX_PROCESSED_KEYS = 2000

        fun isNetworkAvailable(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

        fun observeNetworkAvailable(context: Context): Flow<Boolean> = callbackFlow {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                trySend(false)
                close()
                return@callbackFlow
            }

            fun currentState(): Boolean {
                val active = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            trySend(currentState())

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(currentState())
                }

                override fun onLost(network: Network) {
                    trySend(currentState())
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    trySend(
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                            networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    )
                }
            }

            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            runCatching { cm.registerNetworkCallback(request, callback) }
                .onFailure { trySend(currentState()) }

            awaitClose {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }.distinctUntilChanged()
    }
}
