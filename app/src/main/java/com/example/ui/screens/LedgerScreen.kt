package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.ExportUtils
import com.example.data.TxType
import com.example.data.UiState
import com.example.data.dateKeyFromMillis
import com.example.data.displayCategoryLabel
import com.example.data.effectiveProfit
import com.example.data.formatDateKeyShort
import com.example.data.isIncomingTransfer
import com.example.data.needsFraisReview
import com.example.data.todayDateKey
import com.example.data.yesterdayDateKey
import com.example.ui.components.EmptyTransactionsPlaceholder
import com.example.ui.components.TransactionRowCard
import com.example.ui.components.formatAriary
import com.example.ui.components.operatorStyle
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen

private enum class DateScope(val label: String) {
    TODAY("Anio"),
    YESTERDAY("Omaly"),
    CUSTOM("Daty manokana"),
    ALL("Rehetra")
}

private enum class LedgerTypeFilter(val label: String) {
    ALL("Rehetra"),
    DEPOT("Dépôt"),
    RETRAIT("Retrait"),
    FAHANA("Fahana"),
    FAKTIORA("Faktiora"),
    TRANSFER_IN("Afindra Miditra"),
    TRANSFER_OUT("Afindra Mivoaka"),
    NEEDS_FRAIS("Mila sarany"),
}

private enum class LedgerViewMode(val label: String) {
    TABLE("Tabilao"),
    CARDS("Karitra"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    transactionsState: UiState<List<CashTransaction>>,
    initialNeedsFraisOnly: Boolean = false,
    onOpenPasteSms: () -> Unit,
    onTransactionClick: (CashTransaction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedOperator by remember { mutableStateOf<CashOperator?>(null) }
    var dateScope by remember { mutableStateOf(DateScope.ALL) }
    var customDateKey by remember { mutableStateOf<String?>(null) }
    var showDateMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var typeFilter by remember(initialNeedsFraisOnly) {
        mutableStateOf(if (initialNeedsFraisOnly) LedgerTypeFilter.NEEDS_FRAIS else LedgerTypeFilter.ALL)
    }
    var viewMode by remember { mutableStateOf(LedgerViewMode.TABLE) }

    val todayKey = remember { todayDateKey() }
    val yesterdayKey = remember { yesterdayDateKey() }

    val allItems = (transactionsState as? UiState.Success)?.data ?: emptyList()

    val filteredList = remember(allItems, searchQuery, selectedOperator, dateScope, customDateKey, typeFilter, todayKey, yesterdayKey) {
        val q = searchQuery.trim().lowercase()
        allItems.filter { tx ->
            val matchesDate = when (dateScope) {
                DateScope.TODAY -> tx.dateKey == todayKey
                DateScope.YESTERDAY -> tx.dateKey == yesterdayKey
                DateScope.CUSTOM -> customDateKey == null || tx.dateKey == customDateKey
                DateScope.ALL -> true
            }
            val matchesOp = selectedOperator == null || tx.parsedOperator == selectedOperator
            val matchesType = when (typeFilter) {
                LedgerTypeFilter.ALL -> true
                LedgerTypeFilter.DEPOT -> tx.parsedType == TxType.DEPOT
                LedgerTypeFilter.RETRAIT -> tx.parsedType == TxType.RETRAIT
                LedgerTypeFilter.FAHANA -> tx.parsedType == TxType.CREDIT
                LedgerTypeFilter.FAKTIORA -> tx.parsedType == TxType.JIRAMA
                LedgerTypeFilter.TRANSFER_IN -> tx.isIncomingTransfer()
                LedgerTypeFilter.TRANSFER_OUT -> tx.parsedType == TxType.TRANSFERT && !tx.isIncomingTransfer()
                LedgerTypeFilter.NEEDS_FRAIS -> tx.needsFraisReview()
            }
            val matchesSearch = q.isEmpty() ||
                tx.customerRef.lowercase().contains(q) ||
                tx.smsRef.orEmpty().lowercase().contains(q) ||
                tx.note.orEmpty().lowercase().contains(q) ||
                tx.parsedOperator.label.lowercase().contains(q) ||
                tx.displayCategoryLabel().lowercase().contains(q)
            matchesDate && matchesOp && matchesType && matchesSearch
        }
    }

    val (totalIn, totalOut, totalComm, totalVolume) = remember(filteredList) {
        var inSum = 0L
        var outSum = 0L
        var commSum = 0L
        var volSum = 0L
        for (tx in filteredList) {
            val isCashIn = if (tx.isIncomingTransfer()) false else tx.parsedType.cashMultiplier > 0L
            if (isCashIn) inSum += tx.amount else outSum += tx.amount
            commSum += tx.effectiveProfit()
            volSum += tx.amount
        }
        LedgerTotals(inSum, outSum, commSum, volSum)
    }

    val tableHScroll = rememberScrollState()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(if (viewMode == LedgerViewMode.TABLE) 0.dp else 10.dp)
    ) {
        // Header with Paste SMS & CSV Export buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tabilao",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredList.size} amin'ny ${allItems.size} voatahiry",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenPasteSms,
                            modifier = Modifier.testTag("ledger_paste_sms_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentPaste,
                                contentDescription = "Coller SMS",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = { ExportUtils.shareCsv(context, filteredList, "Tabilao") },
                            enabled = filteredList.isNotEmpty(),
                            modifier = Modifier.testTag("ledger_export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Zarao CSV",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Search Bar + Daty Dropdown (matching old CashPointF screenshot)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Hitady anarana, ref...") },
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
                        .weight(1f)
                        .testTag("ledger_search_input")
                )

                Box {
                    val isFiltered = dateScope != DateScope.ALL
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isFiltered) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isFiltered) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showDateMenu = true }
                            .testTag("ledger_date_menu_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CalendarToday,
                                contentDescription = "Daty",
                                tint = if (isFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (dateScope) {
                                    DateScope.ALL -> "Daty"
                                    DateScope.TODAY -> "Anio"
                                    DateScope.YESTERDAY -> "Omaly"
                                    DateScope.CUSTOM -> customDateKey?.let { formatDateKeyShort(it).take(5) } ?: "Daty"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showDateMenu,
                        onDismissRequest = { showDateMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Anio") },
                            leadingIcon = { Icon(Icons.Filled.CalendarToday, contentDescription = null) },
                            onClick = {
                                dateScope = DateScope.TODAY
                                customDateKey = null
                                showDateMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Omaly") },
                            leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                            onClick = {
                                dateScope = DateScope.YESTERDAY
                                customDateKey = null
                                showDateMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Hisafidy amin'ny kalandrie") },
                            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                            onClick = {
                                showDateMenu = false
                                showDatePicker = true
                            }
                        )
                        if (dateScope != DateScope.ALL) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Asehoy daholo (Rehetra)") },
                                leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                                onClick = {
                                    dateScope = DateScope.ALL
                                    customDateKey = null
                                    showDateMenu = false
                                }
                            )
                        }
                    }
                }
            }
        }

        if (dateScope != DateScope.ALL) {
            item {
                val activeLabel = when (dateScope) {
                    DateScope.TODAY -> "Anio (${formatDateKeyShort(todayKey)})"
                    DateScope.YESTERDAY -> "Omaly (${formatDateKeyShort(yesterdayKey)})"
                    DateScope.CUSTOM -> formatDateKeyShort(customDateKey.orEmpty())
                    DateScope.ALL -> ""
                }
                FilterChip(
                    selected = true,
                    onClick = {
                        dateScope = DateScope.ALL
                        customDateKey = null
                    },
                    label = { Text("Daty: $activeLabel") },
                    trailingIcon = {
                        Icon(Icons.Filled.Close, contentDescription = "Fafao ny daty", modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("active_date_filter_chip")
                )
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

        // Type Filter Chips (Rehetra / Dépôt / Retrait / Fahana / Faktiora / Afindra Miditra / Afindra Mivoaka / Mila sarany)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LedgerTypeFilter.entries) { filter ->
                    FilterChip(
                        selected = typeFilter == filter,
                        onClick = { typeFilter = if (typeFilter == filter) LedgerTypeFilter.ALL else filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("type_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        // Segmented Toggle: Tabilao / Karitra
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    LedgerViewMode.entries.forEach { mode ->
                        val active = viewMode == mode
                        Surface(
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { viewMode = mode }
                                .testTag("view_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (mode == LedgerViewMode.TABLE) Icons.Filled.TableChart else Icons.AutoMirrored.Filled.ViewList,
                                    contentDescription = mode.label,
                                    tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Summary Strip (Miditra / Mivoaka / Vaomiera)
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
                        Text("Tombony", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatAriary(totalComm, showSign = totalComm < 0L), style = MonoAmountSmall, color = if (totalComm >= 0L) MaterialTheme.colorScheme.secondary else NegativeRed)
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
                } else if (viewMode == LedgerViewMode.TABLE) {
                    item(key = "table_header") {
                        Spacer(Modifier.size(8.dp))
                        TableHeaderRow(hScroll = tableHScroll)
                    }
                    itemsIndexed(
                        items = filteredList,
                        key = { _, tx -> tx.id },
                        contentType = { _, _ -> "table_row" }
                    ) { idx, tx ->
                        TableDataRow(
                            index = idx,
                            tx = tx,
                            hScroll = tableHScroll,
                            onClick = { onTransactionClick(tx) }
                        )
                    }
                    item(key = "table_footer") {
                        TableFooterRow(
                            itemCount = filteredList.size,
                            totalVolume = totalVolume,
                            totalCommission = totalComm,
                        )
                    }
                } else {
                    items(filteredList, key = { it.id }) { tx ->
                        TransactionRowCard(
                            transaction = tx,
                            onClick = { onTransactionClick(tx) }
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "TOTALY (${filteredList.size})",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = formatAriary(totalVolume),
                                    style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            customDateKey = dateKeyFromMillis(millis)
                            dateScope = DateScope.CUSTOM
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Ekena")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Hanakatona")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private data class LedgerTotals(
    val totalIn: Long,
    val totalOut: Long,
    val totalComm: Long,
    val totalVolume: Long,
)

@Composable
private fun TableHeaderRow(
    hScroll: androidx.compose.foundation.ScrollState,
) {
    Surface(
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(hScroll)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TableHeaderCell("Mpandraharaha", 102)
            TableHeaderCell("Karazany", 118)
            TableHeaderCell("ID (Ref)", 148)
            TableHeaderCell("Mpanjifa", 140)
            TableHeaderCell("Daty", 96)
            TableHeaderCell("Vola", 106)
            TableHeaderCell("Sarany", 84)
            TableHeaderCell("Tombony", 92)
            TableHeaderCell("Ambimbola", 110)
        }
    }
}

@Composable
private fun TableDataRow(
    index: Int,
    tx: CashTransaction,
    hScroll: androidx.compose.foundation.ScrollState,
    onClick: () -> Unit,
) {
    val (_, bg, textCol) = operatorStyle(tx.parsedOperator)
    val rowBg = if (index % 2 == 0) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    val typeColor = when (tx.parsedType) {
        TxType.DEPOT -> PositiveGreen
        TxType.RETRAIT -> Color(0xFFD97706)
        TxType.CREDIT -> Color(0xFF0284C7)
        TxType.JIRAMA -> Color(0xFF7C3AED)
        TxType.TRANSFERT -> if (tx.isIncomingTransfer()) Color(0xFF0F766E) else NegativeRed
    }
    val needsFrais = tx.needsFraisReview()
    val profit = tx.effectiveProfit()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(hScroll)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.width(102.dp)) {
                Text(
                    text = tx.parsedOperator.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = textCol,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Box(modifier = Modifier.width(118.dp)) {
                Text(
                    text = tx.displayCategoryLabel(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = typeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(typeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            TableBodyCell(tx.smsRef.orEmpty().ifBlank { "—" }, 148)
            val senderPhone = com.example.data.extractSenderPhone(tx.note)
            if (senderPhone.isNotEmpty()) {
                Column(modifier = Modifier.width(140.dp)) {
                    Text(
                        text = tx.customerRef.ifBlank { "Mpanjifa" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Mandefa: $senderPhone",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                TableBodyCell(tx.customerRef.ifBlank { "Mpanjifa" }, 140)
            }
            TableBodyCell(
                listOfNotNull(tx.dateKey.takeLast(5), tx.smsTime?.takeIf(String::isNotBlank)).joinToString(" "),
                96
            )
            TableBodyCell(formatAriary(tx.amount), 106, bold = true)
            Box(modifier = Modifier.width(84.dp)) {
                if (needsFrais) {
                    Text(
                        text = "Ahitsy",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFB45309)
                    )
                } else {
                    Text(
                        text = formatAriary(tx.frais ?: 0L),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            TableBodyCell(formatAriary(profit, showSign = profit < 0L), 92)
            TableBodyCell(tx.balanceAfter?.let { formatAriary(it) } ?: "—", 110)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
    }
}

@Composable
private fun TableFooterRow(
    itemCount: Int,
    totalVolume: Long,
    totalCommission: Long,
) {
    Surface(
        shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TOTALY ($itemCount)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = formatAriary(totalVolume),
                    style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatAriary(totalCommission, showSign = true),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (totalCommission >= 0L) PositiveGreen else NegativeRed
                )
            }
        }
    }
}

@Composable
private fun TableHeaderCell(label: String, widthDp: Int) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(end = 8.dp)
    )
}

@Composable
private fun TableBodyCell(text: String, widthDp: Int, bold: Boolean = false) {
    Text(
        text = text,
        style = if (bold) {
            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
        } else {
            MaterialTheme.typography.bodySmall
        },
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(widthDp.dp)
            .padding(end = 8.dp)
    )
}
