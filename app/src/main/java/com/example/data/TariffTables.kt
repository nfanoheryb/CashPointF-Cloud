package com.example.data

/**
 * Exact fee & tariff tables provided by the user's CashPointF sheet.
 * Internal spreadsheet column letters are intentionally NEVER exposed in the UI.
 * Both tables are customizable from Settings and synced in real time via Firestore.
 */
data class SendWithdrawTier(
    val minAmount: Long = 0L,
    val maxAmount: Long = 0L,
    val sendAndWithdrawFee: Long = 0L,
    val withdrawFee: Long = 0L,
)

data class JiramaTier(
    val minAmount: Long = 0L,
    val maxAmount: Long = 0L,
    val bonus: Long = 0L,
    val costFee: Long = 500L,
    val customerPrice: Long = 600L,
) {
    /** Exact profit formula from user's sheet: customerPrice - costFee + bonus */
    val profit: Long
        get() = customerPrice - costFee + bonus
}

data class TariffConfig(
    val sendWithdrawTiers: List<SendWithdrawTier> = TariffTables.sendWithdrawTiers,
    val jiramaTiers: List<JiramaTier> = TariffTables.jiramaTiers,
)

object TariffTables {

    val sendWithdrawTiers: List<SendWithdrawTier> = listOf(
        SendWithdrawTier(100L, 1_000L, 500L, 150L),
        SendWithdrawTier(1_000L, 5_150L, 500L, 150L),
        SendWithdrawTier(5_200L, 10_300L, 800L, 275L),
        SendWithdrawTier(10_400L, 20_600L, 1_500L, 550L),
        SendWithdrawTier(20_700L, 25_000L, 1_700L, 650L),
        SendWithdrawTier(25_001L, 50_000L, 2_600L, 1_300L),
        SendWithdrawTier(50_001L, 100_000L, 3_400L, 1_900L),
        SendWithdrawTier(101_900L, 250_000L, 5_800L, 3_400L),
        SendWithdrawTier(250_000L, 505_000L, 7_800L, 4_700L),
        SendWithdrawTier(506_000L, 1_009_000L, 13_000L, 8_800L),
        SendWithdrawTier(1_009_500L, 2_014_700L, 21_000L, 14_700L),
        SendWithdrawTier(2_015_000L, 3_020_000L, 31_000L, 19_600L),
        SendWithdrawTier(3_021_000L, 4_002_500L, 37_000L, 24_500L),
        SendWithdrawTier(4_030_000L, 5_030_000L, 45_000L, 29_400L),
    )

    val jiramaTiers: List<JiramaTier> = listOf(
        JiramaTier(100L, 1_000L, 8L, 500L, 600L),
        JiramaTier(1_000L, 5_150L, 67L, 500L, 600L),
        JiramaTier(5_200L, 10_300L, 142L, 500L, 600L),
        JiramaTier(10_400L, 20_600L, 208L, 500L, 600L),
        JiramaTier(20_700L, 25_000L, 208L, 500L, 600L),
        JiramaTier(25_001L, 50_000L, 292L, 500L, 600L),
        JiramaTier(50_001L, 100_000L, 333L, 500L, 600L),
        JiramaTier(101_900L, 250_000L, 667L, 500L, 600L),
        JiramaTier(250_000L, 505_000L, 667L, 500L, 600L),
        JiramaTier(506_000L, 1_009_000L, 913L, 500L, 600L),
        JiramaTier(1_009_500L, 2_014_700L, 1_458L, 500L, 600L),
    )

    fun defaultConfig(): TariffConfig = TariffConfig(
        sendWithdrawTiers = sendWithdrawTiers,
        jiramaTiers = jiramaTiers,
    )

    fun findSendWithdrawTier(
        amount: Long,
        tiers: List<SendWithdrawTier> = sendWithdrawTiers,
    ): SendWithdrawTier? {
        if (amount <= 0L || tiers.isEmpty()) return null
        val sorted = tiers.sortedBy { it.minAmount }
        return sorted.firstOrNull { amount in it.minAmount..it.maxAmount }
            ?: sorted.firstOrNull { amount <= it.maxAmount }
            ?: sorted.lastOrNull()
    }

    fun findJiramaTier(
        amount: Long,
        tiers: List<JiramaTier> = jiramaTiers,
    ): JiramaTier? {
        if (amount <= 0L || tiers.isEmpty()) return null
        val sorted = tiers.sortedBy { it.minAmount }
        return sorted.firstOrNull { amount in it.minAmount..it.maxAmount }
            ?: sorted.firstOrNull { amount <= it.maxAmount }
            ?: sorted.lastOrNull()
    }

    /**
     * Hidden internal reconciliation calculation saved to cloud ONLY (never shown on main ledger).
     * Matches user's sheet example:
     *  - MVola Dépôt (31 300 Ar, Bonus 292, Frais 500) -> 2600 - 1300 - 500 + 292 = 1092
     *  - JIRAMA (1 000..5 150 Ar, Bonus 67) -> 600 - 500 + 67 = 167
     */
    fun computeInternalProfit(
        operator: CashOperator,
        txType: TxType,
        amount: Long,
        commissionOrBonus: Long,
        frais: Long,
        tariffConfig: TariffConfig = defaultConfig(),
        applyFeeTable: Boolean = (operator == CashOperator.MVOLA || frais > 0L),
    ): Long = when {
        txType == TxType.JIRAMA -> {
            val tier = findJiramaTier(amount, tariffConfig.jiramaTiers)
            if (tier != null) {
                val effectiveBonus = if (commissionOrBonus > 0L) commissionOrBonus else tier.bonus
                tier.customerPrice - tier.costFee + effectiveBonus
            } else {
                commissionOrBonus
            }
        }
        txType == TxType.DEPOT -> {
            if (!applyFeeTable) {
                commissionOrBonus
            } else {
                val tier = findSendWithdrawTier(amount, tariffConfig.sendWithdrawTiers)
                if (tier != null) {
                    tier.sendAndWithdrawFee - tier.withdrawFee - frais + commissionOrBonus
                } else {
                    commissionOrBonus - frais
                }
            }
        }
        else -> if (applyFeeTable) commissionOrBonus - frais else commissionOrBonus
    }
}
