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
    val yesterdayCommission: Long = 0L,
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

const val SYNC_FLAG_FRAIS_VERIFIED = 4L

fun CashTransaction.isIncomingTransfer(): Boolean =
    parsedType == TxType.TRANSFERT &&
        note?.contains("azo", ignoreCase = true) == true

fun CashTransaction.needsFraisReview(): Boolean {
    if (internalSyncFlag == SYNC_FLAG_FRAIS_VERIFIED) return false
    val op = parsedOperator
    val type = parsedType
    val currentFrais = frais ?: 0L
    return currentFrais == 0L && (
        ((op == CashOperator.ORANGE || op == CashOperator.AIRTEL) && type == TxType.DEPOT) ||
            type == TxType.TRANSFERT
        )
}

/**
 * Effective profit ("Tombony") for a transaction:
 * - For dépôt with frais > 0 (MVola, Orange, Airtel), uses internalNetDelta (tariff table formula).
 * - For dépôt without frais (0 Ar / Tsisy), the tariff table is NOT applied so only Bonus counts.
 */
fun CashTransaction.effectiveProfit(): Long {
    if (parsedType == TxType.DEPOT && (frais ?: 0L) == 0L) {
        return commission
    }
    return internalNetDelta ?: commission
}

fun CashTransaction.displayCategoryLabel(): String = when (parsedType) {
    TxType.DEPOT -> "Dépôt"
    TxType.RETRAIT -> "Retrait"
    TxType.CREDIT -> "Fahana"
    TxType.JIRAMA -> "Faktiora"
    TxType.TRANSFERT -> if (isIncomingTransfer()) "Afindra Miditra" else "Afindra Mivoaka"
}

private val SENDER_PHONE_REGEX = Regex("""(?i)\bMandefa:\s*([^·|\n]+)""")

fun extractSenderPhone(note: String?): String {
    if (note.isNullOrBlank()) return ""
    return SENDER_PHONE_REGEX.find(note)?.groupValues?.getOrNull(1)?.trim().orEmpty()
}

fun stripSenderPhone(note: String?): String {
    if (note.isNullOrBlank()) return ""
    return note
        .replace(SENDER_PHONE_REGEX, "")
        .split('·')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" · ")
}

fun buildTransactionNote(
    isTransfer: Boolean,
    isTransferIn: Boolean,
    senderPhone: String,
    rawNote: String,
): String? {
    val cleanBase = stripSenderPhone(rawNote)
    val parts = mutableListOf<String>()
    if (isTransfer) {
        val base = when {
            isTransferIn && !cleanBase.contains("azo", ignoreCase = true) ->
                if (cleanBase.isBlank() ||
                    cleanBase.equals("Afindra Mivoaka", ignoreCase = true) ||
                    cleanBase.equals("Afindra Miditra", ignoreCase = true)
                ) "Afindra Miditra (azo)" else "Afindra Miditra (azo) · $cleanBase"
            !isTransferIn && (cleanBase.contains("azo", ignoreCase = true) || cleanBase.contains("Miditra", ignoreCase = true)) ->
                "Afindra Mivoaka"
            cleanBase.isNotBlank() -> cleanBase
            isTransferIn -> "Afindra Miditra (azo)"
            else -> "Afindra Mivoaka"
        }
        parts.add(base)
    } else if (cleanBase.isNotBlank()) {
        parts.add(cleanBase)
    }
    val trimmedSender = senderPhone.trim().take(32)
    if (trimmedSender.isNotEmpty()) {
        parts.add("Mandefa: $trimmedSender")
    }
    return parts.joinToString(" · ").take(160).takeIf { it.isNotBlank() }
}

fun todayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date())
}

fun yesterdayDateKey(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date(System.currentTimeMillis() - 86_400_000L))
}

fun dateKeyFromMillis(millis: Long): String {
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    cal.timeInMillis = millis
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        cal.get(java.util.Calendar.YEAR),
        cal.get(java.util.Calendar.MONTH) + 1,
        cal.get(java.util.Calendar.DAY_OF_MONTH),
    )
}

fun shiftDateKey(dateKey: String, days: Int): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val base = runCatching { parser.parse(dateKey) }.getOrNull() ?: Date()
    val cal = java.util.Calendar.getInstance()
    cal.time = base
    cal.add(java.util.Calendar.DAY_OF_MONTH, days)
    return parser.format(cal.time)
}

fun formatDateKeyShort(dateKey: String): String {
    val parts = dateKey.split("-")
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dateKey
}

enum class ReportPeriod(val label: String) {
    DAY("Andro"),
    WEEK("Herinandro"),
    MONTH("Volana"),
    YEAR("Taona"),
}

data class OperatorReportSummary(
    val operator: CashOperator,
    val count: Int = 0,
    val volume: Long = 0L,
    val commission: Long = 0L,
    val frais: Long = 0L,
)

data class PeriodReportData(
    val periodLabel: String,
    val transactions: List<CashTransaction>,
    val categories: CategorySummary,
    val totalVolume: Long,
    val totalCommission: Long,
    val totalFrais: Long,
    val totalCount: Int,
    val operatorSummaries: List<OperatorReportSummary> = emptyList(),
)

fun shiftAnchorDateKey(dateKey: String, period: ReportPeriod, step: Int): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val base = runCatching { parser.parse(dateKey) }.getOrNull() ?: Date()
    val cal = java.util.Calendar.getInstance()
    cal.time = base
    when (period) {
        ReportPeriod.DAY -> cal.add(java.util.Calendar.DAY_OF_MONTH, step)
        ReportPeriod.WEEK -> cal.add(java.util.Calendar.WEEK_OF_YEAR, step)
        ReportPeriod.MONTH -> cal.add(java.util.Calendar.MONTH, step)
        ReportPeriod.YEAR -> cal.add(java.util.Calendar.YEAR, step)
    }
    return parser.format(cal.time)
}

fun computePeriodReport(
    transactions: List<CashTransaction>,
    anchorDateKey: String,
    period: ReportPeriod,
    operatorFilter: CashOperator? = null,
): PeriodReportData {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val anchorDate = runCatching { parser.parse(anchorDateKey) }.getOrNull() ?: Date()
    val anchorCal = java.util.Calendar.getInstance().apply {
        firstDayOfWeek = java.util.Calendar.MONDAY
        time = anchorDate
    }
    val todayKey = todayDateKey()
    val yesterdayKey = yesterdayDateKey()

    val (startKey, endKey, label) = when (period) {
        ReportPeriod.DAY -> {
            val prefix = when (anchorDateKey) {
                todayKey -> "Androany • "
                yesterdayKey -> "Omaly • "
                else -> ""
            }
            Triple(anchorDateKey, anchorDateKey, "$prefix${formatDateKeyShort(anchorDateKey)}")
        }
        ReportPeriod.WEEK -> {
            val startCal = (anchorCal.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY)
            }
            val endCal = (startCal.clone() as java.util.Calendar).apply {
                add(java.util.Calendar.DAY_OF_MONTH, 6)
            }
            val sk = parser.format(startCal.time)
            val ek = parser.format(endCal.time)
            val lbl = "${formatDateKeyShort(sk).take(5)} – ${formatDateKeyShort(ek)}"
            Triple(sk, ek, lbl)
        }
        ReportPeriod.MONTH -> {
            val year = anchorCal.get(java.util.Calendar.YEAR)
            val month = anchorCal.get(java.util.Calendar.MONTH) + 1
            val sk = String.format(Locale.US, "%04d-%02d-01", year, month)
            val maxDay = anchorCal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            val ek = String.format(Locale.US, "%04d-%02d-%02d", year, month, maxDay)
            val monthNames = arrayOf(
                "Janoary", "Febroary", "Martsa", "Aprily", "Mey", "Jona",
                "Jolay", "Aogositra", "Septambra", "Oktobra", "Novambra", "Desambra"
            )
            Triple(sk, ek, "${monthNames.getOrElse(month - 1) { "$month" }} $year")
        }
        ReportPeriod.YEAR -> {
            val year = anchorCal.get(java.util.Calendar.YEAR)
            Triple("$year-01-01", "$year-12-31", "Taona $year")
        }
    }

    val dateMatched = transactions.filter { it.dateKey in startKey..endKey }
    val trackedOperators = listOf(CashOperator.MVOLA, CashOperator.ORANGE, CashOperator.AIRTEL)
    val opCounts = IntArray(trackedOperators.size)
    val opVolumes = LongArray(trackedOperators.size)
    val opComms = LongArray(trackedOperators.size)
    val opFrais = LongArray(trackedOperators.size)

    val matched = if (operatorFilter == null) dateMatched else ArrayList(dateMatched.size)
    var cats = CategorySummary()
    var volume = 0L
    var comm = 0L
    var frais = 0L
    for (tx in dateMatched) {
        val op = tx.parsedOperator
        val txComm = tx.effectiveProfit()
        val txFrais = tx.frais ?: 0L
        val opIdx = when (op) {
            CashOperator.MVOLA -> 0
            CashOperator.ORANGE -> 1
            CashOperator.AIRTEL -> 2
            CashOperator.CASH -> -1
        }
        if (opIdx >= 0) {
            opCounts[opIdx] += 1
            opVolumes[opIdx] += tx.amount
            opComms[opIdx] += txComm
            opFrais[opIdx] += txFrais
        }
        if (operatorFilter == null || op == operatorFilter) {
            if (operatorFilter != null) {
                (matched as ArrayList<CashTransaction>).add(tx)
            }
            cats = cats.add(tx)
            volume += tx.amount
            comm += txComm
            frais += txFrais
        }
    }

    val summaries = trackedOperators.mapIndexed { idx, op ->
        OperatorReportSummary(
            operator = op,
            count = opCounts[idx],
            volume = opVolumes[idx],
            commission = opComms[idx],
            frais = opFrais[idx],
        )
    }

    return PeriodReportData(
        periodLabel = label,
        transactions = matched,
        categories = cats,
        totalVolume = volume,
        totalCommission = comm,
        totalFrais = frais,
        totalCount = matched.size,
        operatorSummaries = summaries,
    )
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
    var yesterdayCommission = 0L
    var totalCommission = 0L
    var todayCount = 0
    var todayInflow = 0L
    var todayOutflow = 0L
    var pendingFraisCount = 0
    val yesterdayKey = shiftDateKey(todayKey, -1)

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

        val profit = tx.effectiveProfit()
        totalCommission += profit
        if (tx.dateKey == yesterdayKey) {
            yesterdayCommission += profit
        }
        if (isToday) {
            todayCommission += profit
            todayCount += 1
            val effectiveCashMult = if (incomingTransfer) -1L else type.cashMultiplier
            if (effectiveCashMult > 0L) todayInflow += tx.amount else todayOutflow += tx.amount
        }
    }

    val useSmsMvola = openingMvola == 0L && latestMvolaBal != null
    val useSmsOrange = openingOrange == 0L && latestOrangeBal != null
    val useSmsAirtel = openingAirtel == 0L && latestAirtelBal != null

    val finalMvola = if (openingMvola == 0L && latestMvolaBal != null) latestMvolaBal else openingMvola + mvolaDelta
    val finalOrange = if (openingOrange == 0L && latestOrangeBal != null) latestOrangeBal else openingOrange + orangeDelta
    val finalAirtel = if (openingAirtel == 0L && latestAirtelBal != null) latestAirtelBal else openingAirtel + airtelDelta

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
        yesterdayCommission = yesterdayCommission,
        allCategories = allCategories,
        todayCategories = todayCategories,
    )
}
