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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.DailyClosing
import com.example.data.UiState
import com.example.data.WalletBalances
import com.example.data.todayDateKey
import com.example.ui.components.formatAriary
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen

@Composable
fun ClosingScreen(
    balances: WalletBalances,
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
    val dateKey = remember { todayDateKey() }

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
                        text = "Famaranana (Clôture)",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Daty: $dateKey",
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
