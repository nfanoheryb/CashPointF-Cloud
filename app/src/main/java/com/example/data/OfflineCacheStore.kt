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

    private fun accountKey(userId: String) = "acc_profile_$userId"
    private fun unlockKey(userId: String, deviceId: String) = "unlocked_${userId}_$deviceId"

    companion object {
        private const val PREFS_NAME = "cashpointf_offline_cache"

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
