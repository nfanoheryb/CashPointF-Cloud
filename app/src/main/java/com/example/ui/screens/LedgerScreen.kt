package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.UiState
import com.example.data.todayDateKey
import com.example.data.yesterdayDateKey
import com.example.ui.components.EmptyTransactionsPlaceholder
import com.example.ui.components.TransactionRowCard
import com.example.ui.components.formatAriary
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen

private enum class DateScope(val label: String) {
    TODAY("Anio"),
    YESTERDAY("Omaly"),
    ALL("Rehetra")
}

@Composable
fun LedgerScreen(
    transactionsState: UiState<List<CashTransaction>>,
    onTransactionClick: (CashTransaction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedOperator by remember { mutableStateOf<CashOperator?>(null) }
    var dateScope by remember { mutableStateOf(DateScope.ALL) }

    val todayKey = remember { todayDateKey() }
    val yesterdayKey = remember { yesterdayDateKey() }

    val filteredList = remember(transactionsState, searchQuery, selectedOperator, dateScope) {
        val all = (transactionsState as? UiState.Success)?.data ?: emptyList()
        all.filter { tx ->
            val matchesDate = when (dateScope) {
                DateScope.TODAY -> tx.dateKey == todayKey
                DateScope.YESTERDAY -> tx.dateKey == yesterdayKey
                DateScope.ALL -> true
            }
            val matchesOp = selectedOperator == null || tx.parsedOperator == selectedOperator
            val q = searchQuery.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                tx.customerRef.lowercase().contains(q) ||
                tx.smsRef.orEmpty().lowercase().contains(q) ||
                tx.note.orEmpty().lowercase().contains(q) ||
                tx.parsedOperator.label.lowercase().contains(q) ||
                tx.parsedType.label.lowercase().contains(q)
            matchesDate && matchesOp && matchesSearch
        }
    }

    val totalIn = remember(filteredList) {
        filteredList.filter { tx ->
            val incomingTransfer = tx.parsedType == com.example.data.TxType.TRANSFERT &&
                tx.note?.contains("azo", ignoreCase = true) == true
            if (incomingTransfer) false else tx.parsedType.cashMultiplier > 0L
        }.sumOf { it.amount }
    }
    val totalOut = remember(filteredList) {
        filteredList.filter { tx ->
            val incomingTransfer = tx.parsedType == com.example.data.TxType.TRANSFERT &&
                tx.note?.contains("azo", ignoreCase = true) == true
            if (incomingTransfer) true else tx.parsedType.cashMultiplier < 0L
        }.sumOf { it.amount }
    }
    val totalComm = remember(filteredList) {
        filteredList.sumOf { it.commission }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Lisitry ny fifanakalozana",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Karohy laharana, mpanjifa, ref SMS...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Fafao ny fikarohana")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ledger_search_input")
            )
        }

        // Date Scope Chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DateScope.entries.forEach { scope ->
                    FilterChip(
                        selected = dateScope == scope,
                        onClick = { dateScope = scope },
                        label = { Text(scope.label) },
                        modifier = Modifier.testTag("date_scope_${scope.name.lowercase()}")
                    )
                }
            }
        }

        // Operator Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedOperator == null,
                        onClick = { selectedOperator = null },
                        label = { Text("Rehetra") },
                        modifier = Modifier.testTag("op_filter_all")
                    )
                }
                items(CashOperator.entries) { op ->
                    FilterChip(
                        selected = selectedOperator == op,
                        onClick = { selectedOperator = if (selectedOperator == op) null else op },
                        label = { Text(op.label) },
                        modifier = Modifier.testTag("op_filter_${op.name.lowercase()}")
                    )
                }
            }
        }

        // Summary Strip (In / Out / Commission)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Miditra", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatAriary(totalIn), style = MonoAmountSmall, color = PositiveGreen)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Mivoaka", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatAriary(totalOut), style = MonoAmountSmall, color = NegativeRed)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Vaomiera", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatAriary(totalComm), style = MonoAmountSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }

        when (transactionsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = transactionsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (filteredList.isEmpty()) {
                    item { EmptyTransactionsPlaceholder() }
                } else {
                    items(filteredList, key = { it.id }) { tx ->
                        TransactionRowCard(
                            transaction = tx,
                            onClick = { onTransactionClick(tx) }
                        )
                    }
                }
            }
        }
    }
}
