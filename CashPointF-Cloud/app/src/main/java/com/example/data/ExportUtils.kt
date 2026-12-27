package com.example.data

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

object ExportUtils {

    private fun csvEscape(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(',') || cleaned.contains('"') || cleaned.contains(';')) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }

    /**
     * Builds a clean CSV containing ONLY user-visible CashPoint columns.
     * Internal cloud reconciliation fields / spreadsheet letters are intentionally excluded.
     */
    fun buildTransactionsCsv(transactions: List<CashTransaction>): String {
        val sb = StringBuilder()
        sb.appendLine("Mpandraharaha,Karazany,Ref SMS,Mpanjifa,Daty,Ora,Vola (Ar),Sarany (Ar),Vaomiera (Ar),Ambimbola (Ar),Fanamarihana")
        for (tx in transactions) {
            val row = listOf(
                tx.parsedOperator.label,
                tx.displayCategoryLabel(),
                tx.smsRef.orEmpty(),
                tx.customerRef,
                tx.dateKey,
                tx.smsTime.orEmpty(),
                tx.amount.toString(),
                (tx.frais ?: 0L).toString(),
                tx.commission.toString(),
                tx.balanceAfter?.toString().orEmpty(),
                tx.note.orEmpty(),
            ).joinToString(",") { csvEscape(it) }
            sb.appendLine(row)
        }
        return sb.toString()
    }

    fun shareCsv(context: Context, transactions: List<CashTransaction>, title: String = "CashPointF CSV") {
        val csv = buildTransactionsCsv(transactions)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "CashPointF Cloud - $title")
            putExtra(Intent.EXTRA_TEXT, csv)
        }
        context.startActivity(Intent.createChooser(intent, "Zarao ny CSV"))
    }

    fun buildBackupJson(
        account: UserAccount?,
        transactions: List<CashTransaction>,
        tariffs: TariffConfig,
    ): String {
        val root = JSONObject()
        root.put("app", "CashPointF Cloud")
        root.put("version", 2)
        root.put("exportedAt", todayDateKey())
        if (account != null) {
            root.put("shopName", account.shopName)
            root.put("accountId", account.accountId)
        }

        val txArray = JSONArray()
        for (tx in transactions) {
            val obj = JSONObject()
            obj.put("dateKey", tx.dateKey)
            obj.put("operator", tx.operator)
            obj.put("txType", tx.txType)
            obj.put("customerRef", tx.customerRef)
            obj.put("amount", tx.amount)
            obj.put("commission", tx.commission)
            obj.put("frais", tx.frais ?: 0L)
            obj.put("smsRef", tx.smsRef.orEmpty())
            obj.put("smsTime", tx.smsTime.orEmpty())
            obj.put("note", tx.note.orEmpty())
            tx.balanceAfter?.let { obj.put("balanceAfter", it) }
            txArray.put(obj)
        }
        root.put("transactions", txArray)

        val swArray = JSONArray()
        for (tier in tariffs.sendWithdrawTiers) {
            swArray.put(
                JSONObject()
                    .put("minAmount", tier.minAmount)
                    .put("maxAmount", tier.maxAmount)
                    .put("sendAndWithdrawFee", tier.sendAndWithdrawFee)
                    .put("withdrawFee", tier.withdrawFee)
            )
        }
        root.put("sendWithdrawTiers", swArray)

        val jiramaArray = JSONArray()
        for (tier in tariffs.jiramaTiers) {
            jiramaArray.put(
                JSONObject()
                    .put("minAmount", tier.minAmount)
                    .put("maxAmount", tier.maxAmount)
                    .put("bonus", tier.bonus)
                    .put("costFee", tier.costFee)
                    .put("customerPrice", tier.customerPrice)
            )
        }
        root.put("jiramaTiers", jiramaArray)
        return root.toString(2)
    }

    data class ParsedBackup(
        val transactions: List<ParsedSmsTransaction>,
        val tariffs: TariffConfig?,
    )

    fun parseBackupJson(rawJson: String): Result<ParsedBackup> = runCatching {
        val root = JSONObject(rawJson)
        val parsedTx = mutableListOf<ParsedSmsTransaction>()
        val txArray = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            val op = CashOperator.fromRaw(obj.optString("operator", CashOperator.MVOLA.name))
            val type = TxType.fromRaw(obj.optString("txType", TxType.DEPOT.name))
            val amount = obj.optLong("amount", 0L)
            if (amount <= 0L) continue
            val dateKey = obj.optString("dateKey", todayDateKey()).ifBlank { todayDateKey() }
            val smsTime = obj.optString("smsTime", "").ifBlank { "00:00" }
            val smsRef = obj.optString("smsRef", "")
            val note = obj.optString("note", type.label).ifBlank { type.label }
            val customerRef = obj.optString("customerRef", "Mpanjifa")
            val commission = obj.optLong("commission", 0L).coerceAtLeast(0L)
            val frais = obj.optLong("frais", 0L).coerceAtLeast(0L)
            val balanceAfter = if (obj.has("balanceAfter") && !obj.isNull("balanceAfter")) {
                obj.optLong("balanceAfter")
            } else null
            val isIncomingTransfer = type == TxType.TRANSFERT &&
                note.contains("azo", ignoreCase = true)
            val isCashIn = if (isIncomingTransfer) false else type.cashMultiplier > 0L
            val uniqueKey = if (smsRef.isNotBlank()) {
                "${op.name}_$smsRef"
            } else {
                "${op.name}_${dateKey}_${amount}_${customerRef.hashCode()}"
            }
            parsedTx += ParsedSmsTransaction(
                uniqueKey = uniqueKey,
                operator = op,
                txType = type,
                dateKey = dateKey,
                smsTime = smsTime,
                customerName = customerRef,
                customerPhone = "",
                customerRef = customerRef,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balanceAfter,
                smsRef = smsRef,
                directionLabel = note,
                sender = op.label,
                rawBody = "",
                timestampMillis = System.currentTimeMillis() - i,
                isCashIn = isCashIn,
                needsFraisReview = frais == 0L && (
                    ((op == CashOperator.ORANGE || op == CashOperator.AIRTEL) && type == TxType.DEPOT) ||
                        type == TxType.TRANSFERT
                    ),
            )
        }

        val tariffs = if (root.has("sendWithdrawTiers") || root.has("jiramaTiers")) {
            val swList = mutableListOf<SendWithdrawTier>()
            val swArr = root.optJSONArray("sendWithdrawTiers")
            if (swArr != null) {
                for (i in 0 until swArr.length()) {
                    val o = swArr.getJSONObject(i)
                    swList += SendWithdrawTier(
                        minAmount = o.optLong("minAmount", 0L),
                        maxAmount = o.optLong("maxAmount", 0L),
                        sendAndWithdrawFee = o.optLong("sendAndWithdrawFee", 0L),
                        withdrawFee = o.optLong("withdrawFee", 0L),
                    )
                }
            }
            val jList = mutableListOf<JiramaTier>()
            val jArr = root.optJSONArray("jiramaTiers")
            if (jArr != null) {
                for (i in 0 until jArr.length()) {
                    val o = jArr.getJSONObject(i)
                    jList += JiramaTier(
                        minAmount = o.optLong("minAmount", 0L),
                        maxAmount = o.optLong("maxAmount", 0L),
                        bonus = o.optLong("bonus", 0L),
                        costFee = o.optLong("costFee", 500L),
                        customerPrice = o.optLong("customerPrice", 600L),
                    )
                }
            }
            TariffConfig(
                sendWithdrawTiers = swList.ifEmpty { TariffTables.sendWithdrawTiers },
                jiramaTiers = jList.ifEmpty { TariffTables.jiramaTiers },
            )
        } else null

        ParsedBackup(transactions = parsedTx, tariffs = tariffs)
    }
}
