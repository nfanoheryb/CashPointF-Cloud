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

data class CategorySummary(
    val depotAmount: Long = 0L,
    val depotCount: Int = 0,
    val retraitAmount: Long = 0L,
    val retraitCount: Int = 0,
    val fahanaAmount: Long = 0L,
    val fahanaCount: Int = 0,
    val faktioraAmount: Long = 0L,
    val faktioraCount: Int = 0,
    val transferInAmount: Long = 0L,
    val transferInCount: Int = 0,
    val transferOutAmount: Long = 0L,
    val transferOutCount: Int = 0,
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
    val usingSmsMvola: Boolean = false,
    val usingSmsOrange: Boolean = false,
    val usingSmsAirtel: Boolean = false,
    val pendingFraisCount: Int = 0,
    val allCategories: CategorySummary = CategorySummary(),
    val todayCategories: CategorySummary = CategorySummary(),
) {
    val totalFloat: Long
        get() = mvola + orange + airtel

    val totalBalance: Long
        get() = cash + mvola + orange + airtel
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun CashTransaction.isIncomingTransfer(): Boolean =
    parsedType == TxType.TRANSFERT &&
        note?.contains("azo", ignoreCase = true) == true

fun CashTransaction.needsFraisReview(): Boolean {
    val op = parsedOperator
    val type = parsedType
    val currentFrais = frais ?: 0L
    return currentFrais == 0L && (
        ((op == CashOperator.ORANGE || op == CashOperator.AIRTEL) && type == TxType.DEPOT) ||
            type == TxType.TRANSFERT
        )
}

fun CashTransaction.displayCategoryLabel(): String = when (parsedType) {
    TxType.DEPOT -> "Dépôt"
    TxType.RETRAIT -> "Retrait"
    TxType.CREDIT -> "Fahana"
    TxType.JIRAMA -> "Faktiora"
    TxType.TRANSFERT -> if (isIncomingTransfer()) "Afindra Miditra" else "Afindra Mivoaka"
}

fun todayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date())
}

fun yesterdayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(System.currentTimeMillis() - 86_400_000L))
}

private fun CategorySummary.add(tx: CashTransaction): CategorySummary = when (tx.parsedType) {
    TxType.DEPOT -> copy(depotAmount = depotAmount + tx.amount, depotCount = depotCount + 1)
    TxType.RETRAIT -> copy(retraitAmount = retraitAmount + tx.amount, retraitCount = retraitCount + 1)
    TxType.CREDIT -> copy(fahanaAmount = fahanaAmount + tx.amount, fahanaCount = fahanaCount + 1)
    TxType.JIRAMA -> copy(faktioraAmount = faktioraAmount + tx.amount, faktioraCount = faktioraCount + 1)
    TxType.TRANSFERT -> if (tx.isIncomingTransfer()) {
        copy(transferInAmount = transferInAmount + tx.amount, transferInCount = transferInCount + 1)
    } else {
        copy(transferOutAmount = transferOutAmount + tx.amount, transferOutCount = transferOutCount + 1)
    }
}

private fun txSortKey(tx: CashTransaction): String =
    "${tx.dateKey}|${tx.smsTime.orEmpty().padStart(5, '0')}|${tx.createdAt?.seconds ?: 0L}"

fun computeBalances(
    account: UserAccount?,
    transactions: List<CashTransaction>,
    todayKey: String = todayDateKey()
): WalletBalances {
    val openingCash = account?.openingCash ?: 0L
    val openingMvola = account?.openingMvola ?: 0L
    val openingOrange = account?.openingOrange ?: 0L
    val openingAirtel = account?.openingAirtel ?: 0L

    var cash = openingCash
    var mvolaDelta = 0L
    var orangeDelta = 0L
    var airtelDelta = 0L
    var todayCommission = 0L
    var totalCommission = 0L
    var todayCount = 0
    var todayInflow = 0L
    var todayOutflow = 0L
    var pendingFraisCount = 0

    var allCategories = CategorySummary()
    var todayCategories = CategorySummary()

    var latestMvolaKey = ""
    var latestMvolaBal: Long? = null
    var latestOrangeKey = ""
    var latestOrangeBal: Long? = null
    var latestAirtelKey = ""
    var latestAirtelBal: Long? = null

    for (tx in transactions) {
        val op = tx.parsedOperator
        val type = tx.parsedType
        val isToday = tx.dateKey == todayKey
        val incomingTransfer = tx.isIncomingTransfer()

        if (tx.needsFraisReview()) pendingFraisCount++

        allCategories = allCategories.add(tx)
        if (isToday) todayCategories = todayCategories.add(tx)

        if (op == CashOperator.CASH) {
            cash += if (type == TxType.RETRAIT) -tx.amount else tx.amount
        } else {
            val cashMult = if (incomingTransfer) -1L else type.cashMultiplier
            val floatMult = if (incomingTransfer) +1L else type.floatMultiplier
            cash += cashMult * tx.amount
            val floatDelta = floatMult * tx.amount
            when (op) {
                CashOperator.MVOLA -> mvolaDelta += floatDelta
                CashOperator.ORANGE -> orangeDelta += floatDelta
                CashOperator.AIRTEL -> airtelDelta += floatDelta
                CashOperator.CASH -> Unit
            }

            val bal = tx.balanceAfter
            if (bal != null && bal >= 0L) {
                val key = txSortKey(tx)
                when (op) {
                    CashOperator.MVOLA -> if (key >= latestMvolaKey) {
                        latestMvolaKey = key
                        latestMvolaBal = bal
                    }
                    CashOperator.ORANGE -> if (key >= latestOrangeKey) {
                        latestOrangeKey = key
                        latestOrangeBal = bal
                    }
                    CashOperator.AIRTEL -> if (key >= latestAirtelKey) {
                        latestAirtelKey = key
                        latestAirtelBal = bal
                    }
                    CashOperator.CASH -> Unit
                }
            }
        }

        totalCommission += tx.commission
        if (isToday) {
            todayCommission += tx.commission
            todayCount += 1
            val effectiveCashMult = if (incomingTransfer) -1L else type.cashMultiplier
            if (effectiveCashMult > 0L) todayInflow += tx.amount else todayOutflow += tx.amount
        }
    }

    val useSmsMvola = openingMvola == 0L && latestMvolaBal != null
    val useSmsOrange = openingOrange == 0L && latestOrangeBal != null
    val useSmsAirtel = openingAirtel == 0L && latestAirtelBal != null

    val finalMvola = if (useSmsMvola) latestMvolaBal!! else openingMvola + mvolaDelta
    val finalOrange = if (useSmsOrange) latestOrangeBal!! else openingOrange + orangeDelta
    val finalAirtel = if (useSmsAirtel) latestAirtelBal!! else openingAirtel + airtelDelta

    return WalletBalances(
        cash = cash,
        mvola = finalMvola,
        orange = finalOrange,
        airtel = finalAirtel,
        todayCommission = todayCommission,
        totalCommission = totalCommission,
        todayCount = todayCount,
        todayInflow = todayInflow,
        todayOutflow = todayOutflow,
        usingSmsMvola = useSmsMvola,
        usingSmsOrange = useSmsOrange,
        usingSmsAirtel = useSmsAirtel,
        pendingFraisCount = pendingFraisCount,
        allCategories = allCategories,
        todayCategories = todayCategories,
    )
}
