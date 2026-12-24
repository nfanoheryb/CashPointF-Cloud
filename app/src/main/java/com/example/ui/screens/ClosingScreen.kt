package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.DailyClosing
import com.example.data.ExportUtils
import com.example.data.OperatorReportSummary
import com.example.data.ReportPeriod
import com.example.data.UiState
import com.example.data.WalletBalances
import com.example.data.computePeriodReport
import com.example.data.dateKeyFromMillis
import com.example.data.shiftAnchorDateKey
import com.example.data.todayDateKey
import com.example.ui.components.formatAriary
import com.example.ui.theme.AirtelBg
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.AirtelText
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MvolaBg
import com.example.ui.theme.MvolaText
import com.example.ui.theme.MvolaYellow
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.OrangeBg
import com.example.ui.theme.OrangeMoney
import com.example.ui.theme.OrangeText
import com.example.ui.theme.PositiveGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClosingScreen(
    balances: WalletBalances,
    transactions: List<CashTransaction>,
    closingsState: UiState<List<DailyClosing>>,
    isBusy: Boolean,
    onSaveClosing: (
        dateKey: String,
        countedCash: Long,
        countedMvola: Long,
        countedAirtel: Long,
        countedOrange: Long,
        totalCommission: Long,
        variance: Long,
        note: String?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dateKey = remember { todayDateKey() }

    var reportPeriod by remember { mutableStateOf(ReportPeriod.DAY) }
    var reportAnchorDateKey by remember { mutableStateOf(todayDateKey()) }
    var selectedOperator by remember { mutableStateOf<CashOperator?>(null) }
    var showReportDatePicker by remember { mutableStateOf(false) }

    val periodReport = remember(transactions, reportAnchorDateKey, reportPeriod, selectedOperator) {
        computePeriodReport(transactions, reportAnchorDateKey, reportPeriod, selectedOperator)
    }

    var cashText by remember { mutableStateOf(balances.cash.coerceAtLeast(0L).toString()) }
    var mvolaText by remember { mutableStateOf(balances.mvola.coerceAtLeast(0L).toString()) }
    var orangeText by remember { mutableStateOf(balances.orange.coerceAtLeast(0L).toString()) }
    var airtelText by remember { mutableStateOf(balances.airtel.coerceAtLeast(0L).toString()) }
    var note by remember { mutableStateOf("") }

    val countedCash = cashText.toLongOrNull() ?: 0L
    val countedMvola = mvolaText.toLongOrNull() ?: 0L
    val countedOrange = orangeText.toLongOrNull() ?: 0L
    val countedAirtel = airtelText.toLongOrNull() ?: 0L

    val countedTotal = countedCash + countedMvola + countedOrange + countedAirtel
    val variance = countedTotal - balances.totalBalance

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Tatitra & Famaranana",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Andro · Herinandro · Volana · Taona",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        cashText = balances.cash.coerceAtLeast(0L).toString()
                        mvolaText = balances.mvola.coerceAtLeast(0L).toString()
                        orangeText = balances.orange.coerceAtLeast(0L).toString()
                        airtelText = balances.airtel.coerceAtLeast(0L).toString()
                    },
                    modifier = Modifier.testTag("fill_expected_closing_button")
                ) {
                    Text("Ampifandraiso")
                }
            }
        }

        // Period Report Card (Andro / Herinandro / Volana / Taona)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tatitra araka ny fotoana",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = {
                                ExportUtils.shareCsv(
                                    context,
                                    periodReport.transactions,
                                    "Tatitra_${reportPeriod.label}_${selectedOperator?.label ?: "Rehetra"}"
                                )
                            },
                            enabled = periodReport.transactions.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("period_report_csv_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = "Zarao CSV", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }

                    // Segmented Tabs: Andro / Herinandro / Volana / Taona
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                            ReportPeriod.entries.forEach { period ->
                                val active = reportPeriod == period
                                Surface(
                                    color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { reportPeriod = period }
                                        .testTag("report_period_${period.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                                        Text(
                                            text = period.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Navigation bar (< Period Label Calendar >)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { reportAnchorDateKey = shiftAnchorDateKey(reportAnchorDateKey, reportPeriod, -1) },
                            modifier = Modifier.testTag("report_prev_period")
                        ) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = "Teo aloha")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showReportDatePicker = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Filled.CalendarMonth,
                                contentDescription = "Hisafidy daty",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = periodReport.periodLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { reportAnchorDateKey = shiftAnchorDateKey(reportAnchorDateKey, reportPeriod, +1) },
                            modifier = Modifier.testTag("report_next_period")
                        ) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = "Manaraka")
                        }
                    }

                    // Operator Filter Pills: Rehetra / MVola / Orange / Airtel
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val options: List<Pair<CashOperator?, String>> = listOf(
                            null to "Rehetra",
                            CashOperator.MVOLA to "MVola",
                            CashOperator.ORANGE to "Orange",
                            CashOperator.AIRTEL to "Airtel",
                        )
                        options.forEach { (op, label) ->
                            val isSelected = selectedOperator == op
                            val (bg, fg, borderColor) = when {
                                !isSelected -> Triple(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.onSurfaceVariant,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                )
                                op == CashOperator.MVOLA -> Triple(MvolaBg, MvolaText, MvolaYellow.copy(alpha = 0.7f))
                                op == CashOperator.ORANGE -> Triple(OrangeBg, OrangeText, OrangeMoney.copy(alpha = 0.7f))
                                op == CashOperator.AIRTEL -> Triple(AirtelBg, AirtelText, AirtelRed.copy(alpha = 0.65f))
                                else -> Triple(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.onPrimaryContainer,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bg,
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedOperator = op }
                                    .testTag("report_operator_${op?.name?.lowercase() ?: "all"}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Totals KPI row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportKpiBox(
                            label = "Fifanakalozana",
                            value = "${periodReport.totalCount} isa",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        ReportKpiBox(
                            label = "Vaomiera / Tombony",
                            value = formatAriary(periodReport.totalCommission),
                            color = PositiveGreen,
                            modifier = Modifier.weight(1.2f)
                        )
                        ReportKpiBox(
                            label = "Sarany (Vola miala)",
                            value = formatAriary(periodReport.totalFrais),
                            color = NegativeRed,
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    // Per-operator breakdown (MVola / Orange / Airtel) when viewing Rehetra
                    if (selectedOperator == null && periodReport.operatorSummaries.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Tatitra isaky ny opérateur",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            periodReport.operatorSummaries.forEach { summary ->
                                OperatorSummaryRow(
                                    summary = summary,
                                    onClick = { selectedOperator = summary.operator }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    // Category Breakdown
                    val cat = periodReport.categories
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ReportCategoryLine("Dépôt", cat.depotCount, cat.depotAmount, PositiveGreen)
                        ReportCategoryLine("Retrait", cat.retraitCount, cat.retraitAmount, Color(0xFFD97706))
                        ReportCategoryLine("Fahana", cat.fahanaCount, cat.fahanaAmount, Color(0xFF0284C7))
                        ReportCategoryLine("Faktiora", cat.faktioraCount, cat.faktioraAmount, Color(0xFF7C3AED))
                        ReportCategoryLine("Afindra Miditra", cat.transferInCount, cat.transferInAmount, Color(0xFF0F766E))
                        ReportCategoryLine("Afindra Mivoaka", cat.transferOutCount, cat.transferOutAmount, NegativeRed)
                    }
                }
            }
        }

        // Live Variance Card
        item {
            val isBalanced = variance == 0L
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = if (isBalanced) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(
                    1.dp,
                    if (isBalanced) PositiveGreen.copy(alpha = 0.35f) else NegativeRed.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (isBalanced) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (isBalanced) PositiveGreen else NegativeRed,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isBalanced) "Mifanaraka tsara (Écart 0 Ar)" else "Misy fahasamihafana (Écart)",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isBalanced) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = formatAriary(variance, showSign = true),
                            style = MonoAmountMedium,
                            color = if (isBalanced) PositiveGreen else NegativeRed
                        )
                        Text(
                            text = "Ara-taratasy: ${formatAriary(balances.totalBalance)} · Voaisa: ${formatAriary(countedTotal)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isBalanced) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        // Counted Input Form
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Ampidiro ny vola voaisa",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    ClosingFieldRow(
                        label = "Cash (Espèces)",
                        expected = balances.cash,
                        value = cashText,
                        onValueChange = { cashText = it.filter(Char::isDigit).take(10) }
                    )
                    ClosingFieldRow(
                        label = "MVola",
                        expected = balances.mvola,
                        value = mvolaText,
                        onValueChange = { mvolaText = it.filter(Char::isDigit).take(10) }
                    )
                    ClosingFieldRow(
                        label = "Orange Money",
                        expected = balances.orange,
                        value = orangeText,
                        onValueChange = { orangeText = it.filter(Char::isDigit).take(10) }
                    )
                    ClosingFieldRow(
                        label = "Airtel Money",
                        expected = balances.airtel,
                        value = airtelText,
                        onValueChange = { airtelText = it.filter(Char::isDigit).take(10) }
                    )

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(200) },
                        label = { Text("Fanamarihana (tsy voatery)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveClosing(
                                dateKey,
                                countedCash,
                                countedMvola,
                                countedAirtel,
                                countedOrange,
                                balances.todayCommission,
                                variance,
                                note.takeIf { it.isNotBlank() }
                            )
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_closing_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Tehirizo ny famaranana")
                        }
                    }
                }
            }
        }

        // Closing History
        item {
            Text(
                text = "Tantaran'ny famaranana",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        when (closingsState) {
            is UiState.Loading -> {
                item {
                    Text(
                        text = "Mamaky tantara...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            is UiState.Error -> {
                item {
                    Text(
                        text = closingsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            is UiState.Success -> {
                if (closingsState.data.isEmpty()) {
                    item {
                        Text(
                            text = "Tsy mbola misy famaranana voatahiry.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(closingsState.data, key = { it.dateKey }) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = item.dateKey,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Vaomiera: ${formatAriary(item.totalCommission)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    item.note?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val total = item.countedCash + item.countedMvola + item.countedAirtel + item.countedOrange
                                    Text(
                                        text = formatAriary(total),
                                        style = MonoAmountSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Écart: ${formatAriary(item.variance, showSign = true)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.variance == 0L) PositiveGreen else NegativeRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showReportDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            reportAnchorDateKey = dateKeyFromMillis(millis)
                        }
                        showReportDatePicker = false
                    }
                ) {
                    Text("Ekena")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDatePicker = false }) {
                    Text("Hanakatona")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun ReportKpiBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReportCategoryLine(
    label: String,
    count: Int,
    amount: Long,
    accent: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = accent
            )
            Text(
                text = "($count)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = formatAriary(amount),
            style = MonoAmountSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OperatorSummaryRow(
    summary: OperatorReportSummary,
    onClick: () -> Unit,
) {
    val (bg, fg, accent) = when (summary.operator) {
        CashOperator.MVOLA -> Triple(MvolaBg, MvolaText, MvolaYellow)
        CashOperator.ORANGE -> Triple(OrangeBg, OrangeText, OrangeMoney)
        CashOperator.AIRTEL -> Triple(AirtelBg, AirtelText, AirtelRed)
        CashOperator.CASH -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurface,
            MaterialTheme.colorScheme.primary,
        )
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("report_summary_${summary.operator.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = summary.operator.shortCode,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
                Column {
                    Text(
                        text = "${summary.operator.label} (${summary.count} isa)",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Volume: ${formatAriary(summary.volume)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatAriary(summary.commission),
                    style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                    color = PositiveGreen,
                    maxLines = 1
                )
                Text(
                    text = "Sarany: ${formatAriary(summary.frais)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (summary.frais > 0L) NegativeRed else fg.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ClosingFieldRow(
    label: String,
    expected: Long,
    value: String,
    onValueChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "Andrasana: ${formatAriary(expected)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            suffix = { Text("Ar") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1.1f)
        )
    }
}
