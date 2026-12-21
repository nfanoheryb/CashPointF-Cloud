package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CashOperator(val label: String, val shortCode: String) {
    MVOLA("MVola", "MV"),
    ORANGE("Orange", "OM"),
    AIRTEL("Airtel", "AM"),
    CASH("Cash", "Ar");

    companion object {
        fun fromRaw(raw: String): CashOperator =
            entries.firstOrNull { it.name == raw } ?: MVOLA
    }
}

enum class TxType(val label: String, val cashMultiplier: Long, val floatMultiplier: Long) {
    // Deposit: customer gives cash to agent (+Cash), agent sends e-money (-Float)
    DEPOT("Dépôt", +1L, -1L),
    // Withdrawal: agent gives cash to customer (-Cash), agent receives e-money (+Float)
    RETRAIT("Retrait", -1L, +1L),
    // Transfer: cash received (+Cash), float sent (-Float)
    TRANSFERT("Transfert", +1L, -1L),
    // Airtime / Credit purchase: cash received (+Cash), float spent (-Float)
    CREDIT("Crédit", +1L, -1L),
    // JIRAMA electricity bill payment: cash received (+Cash), float spent (-Float)
    JIRAMA("JIRAMA", +1L, -1L);

    companion object {
        fun fromRaw(raw: String): TxType =
            entries.firstOrNull { it.name == raw } ?: DEPOT
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountId: String = "",
    val gmail: String = "",
    val shopName: String = "",
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val openingCash: Long = 0L,
    val openingMvola: Long = 0L,
    val openingAirtel: Long = 0L,
    val openingOrange: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DeviceSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val active: Boolean = false,
    val revokedByDeviceName: String? = null,
    @ServerTimestamp val activatedAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    val revokedAt: Timestamp? = null,
)

/**
 * CashPointF transaction model.
 * Columns A..G are visible on screen (Date/Time, Operator, Type, Customer, Amount, Commission, Note/Ref).
 * Internal reconciliation fields (internal*) are saved in cloud ONLY and NEVER rendered on screen.
 */
@Keep
@IgnoreExtraProperties
data class CashTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = todayDateKey(),
    val operator: String = CashOperator.MVOLA.name,
    val txType: String = TxType.DEPOT.name,
    val customerRef: String = "",
    val amount: Long = 0L,
    val commission: Long = 0L,
    val note: String? = null,
    val smsRef: String? = null,
    val smsTime: String? = null,
    val balanceAfter: Long? = null,
    val frais: Long? = null,
    // Hidden internal cloud calculation fields — NEVER displayed in UI
    val internalNetDelta: Long? = null,
    val internalAuditRate: Double? = null,
    val internalReserve: Long? = null,
    val internalBatchCode: String? = null,
    val internalFormulaHash: String? = null,
    val internalSyncFlag: Long? = null,
    val deviceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedOperator: CashOperator
        get() = CashOperator.fromRaw(operator)

    val parsedType: TxType
        get() = TxType.fromRaw(txType)
}

@Keep
@IgnoreExtraProperties
data class DailyClosing(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = todayDateKey(),
    val countedCash: Long = 0L,
    val countedMvola: Long = 0L,
    val countedAirtel: Long = 0L,
    val countedOrange: Long = 0L,
    val totalCommission: Long = 0L,
    val variance: Long = 0L,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class WalletBalances(
    val cash: Long = 0L,
    val mvola: Long = 0L,
    val orange: Long = 0L,
    val airtel: Long = 0L,
    val todayCommission: Long = 0L,
    val totalCommission: Long = 0L,
    val todayCount: Int = 0,
    val todayInflow: Long = 0L,
    val todayOutflow: Long = 0L,
) {
    val totalBalance: Long
        get() = cash + mvola + orange + airtel
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun todayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date())
}

fun yesterdayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(System.currentTimeMillis() - 86_400_000L))
}

fun computeBalances(
    account: UserAccount?,
    transactions: List<CashTransaction>,
    todayKey: String = todayDateKey()
): WalletBalances {
    var cash = account?.openingCash ?: 0L
    var mvola = account?.openingMvola ?: 0L
    var orange = account?.openingOrange ?: 0L
    var airtel = account?.openingAirtel ?: 0L
    var todayCommission = 0L
    var totalCommission = 0L
    var todayCount = 0
    var todayInflow = 0L
    var todayOutflow = 0L

    for (tx in transactions) {
        val op = tx.parsedOperator
        val type = tx.parsedType
        val isToday = tx.dateKey == todayKey

        if (op == CashOperator.CASH) {
            cash += if (type == TxType.RETRAIT) -tx.amount else tx.amount
        } else {
            val isIncomingTransfer = type == TxType.TRANSFERT &&
                tx.note?.contains("azo", ignoreCase = true) == true
            val cashMult = if (isIncomingTransfer) -1L else type.cashMultiplier
            val floatMult = if (isIncomingTransfer) +1L else type.floatMultiplier
            cash += cashMult * tx.amount
            val floatDelta = floatMult * tx.amount
            when (op) {
                CashOperator.MVOLA -> mvola += floatDelta
                CashOperator.ORANGE -> orange += floatDelta
                CashOperator.AIRTEL -> airtel += floatDelta
                CashOperator.CASH -> Unit
            }
        }

        totalCommission += tx.commission
        if (isToday) {
            todayCommission += tx.commission
            todayCount += 1
            val isIncomingTransfer = type == TxType.TRANSFERT &&
                tx.note?.contains("azo", ignoreCase = true) == true
            val effectiveCashMult = if (isIncomingTransfer) -1L else type.cashMultiplier
            if (effectiveCashMult > 0L) todayInflow += tx.amount else todayOutflow += tx.amount
        }
    }

    return WalletBalances(
        cash = cash,
        mvola = mvola,
        orange = orange,
        airtel = airtel,
        todayCommission = todayCommission,
        totalCommission = totalCommission,
        todayCount = todayCount,
        todayInflow = todayInflow,
        todayOutflow = todayOutflow,
    )
}
