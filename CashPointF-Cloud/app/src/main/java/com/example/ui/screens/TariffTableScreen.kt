package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.JiramaTier
import com.example.data.SendWithdrawTier
import com.example.data.TariffConfig
import com.example.data.TariffTables
import com.example.ui.components.formatAriary
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.PositiveGreen

private enum class TariffTab(val label: String) {
    SEND_WITHDRAW("Nalefa & Maka"),
    JIRAMA("Vidinjiro (JIRAMA)")
}

/**
 * Editable tariff settings screen displaying and updating both send/withdraw & JIRAMA fee tables.
 * Changes are synced in real time across both linked phones via Firestore.
 * Uses clean Malagasy column titles only — never exposes spreadsheet column letters (H..M, O..R).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TariffTableScreen(
    tariffConfig: TariffConfig,
    isBusy: Boolean,
    onSaveTariffs: (TariffConfig) -> Unit,
    onResetTariffs: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableStateOf(TariffTab.SEND_WITHDRAW) }
    var testAmountText by remember { mutableStateOf("") }
    val testAmount = testAmountText.toLongOrNull() ?: 0L

    var editingSendIndex by remember { mutableStateOf<Int?>(null) }
    var addingSendTier by remember { mutableStateOf(false) }

    var editingJiramaIndex by remember { mutableStateOf<Int?>(null) }
    var addingJiramaTier by remember { mutableStateOf(false) }

    var showResetConfirm by remember { mutableStateOf(false) }

    val matchedSendTier = remember(testAmount, tariffConfig.sendWithdrawTiers) {
        if (testAmount > 0L) TariffTables.findSendWithdrawTier(testAmount, tariffConfig.sendWithdrawTiers) else null
    }
    val matchedJiramaTier = remember(testAmount, tariffConfig.jiramaTiers) {
        if (testAmount > 0L) TariffTables.findJiramaTier(testAmount, tariffConfig.jiramaTiers) else null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tabilao Tarifa") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tariff_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Hiverina")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showResetConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("tariff_reset_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Avereno ny tarifa taloha")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (selectedTab == TariffTab.SEND_WITHDRAW) {
                        addingSendTier = true
                    } else {
                        addingJiramaTier = true
                    }
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Hanampy tsipika") },
                text = { Text("Hanampy") },
                modifier = Modifier.testTag("tariff_add_row_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Helper hint
            item {
                Text(
                    text = "Tsindrio ny tsipika iray raha hanova. Voatahiry ao amin'ny cloud ho an'ny finday 2.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Tab Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == TariffTab.SEND_WITHDRAW,
                        onClick = { selectedTab = TariffTab.SEND_WITHDRAW },
                        leadingIcon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                        label = { Text(TariffTab.SEND_WITHDRAW.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tariff_tab_send_withdraw")
                    )
                    FilterChip(
                        selected = selectedTab == TariffTab.JIRAMA,
                        onClick = { selectedTab = TariffTab.JIRAMA },
                        leadingIcon = { Icon(Icons.Filled.Bolt, contentDescription = null) },
                        label = { Text(TariffTab.JIRAMA.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tariff_tab_jirama")
                    )
                }
            }

            // Quick Lookup Input
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = testAmountText,
                            onValueChange = { testAmountText = it.filter(Char::isDigit).take(9) },
                            label = { Text("Kajy haingana — Vola (Ar)") },
                            placeholder = { Text("ohatra: 31300") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tariff_lookup_input")
                        )

                        if (selectedTab == TariffTab.SEND_WITHDRAW && matchedSendTier != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Mandefa & maka: ${formatAriary(matchedSendTier.sendAndWithdrawFee)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Maka: ${formatAriary(matchedSendTier.withdrawFee)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        } else if (selectedTab == TariffTab.JIRAMA && matchedJiramaTier != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Vidiny: ${formatAriary(matchedJiramaTier.customerPrice)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Tombony: +${formatAriary(matchedJiramaTier.profit)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = PositiveGreen
                                )
                            }
                        }
                    }
                }
            }

            if (selectedTab == TariffTab.SEND_WITHDRAW) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Ambany", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.05f))
                            Text("Ambony", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.05f))
                            Text("Mandefa & maka", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(1.2f))
                            Text("Maka", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.9f))
                            Spacer(Modifier.size(22.dp))
                        }
                    }
                }

                itemsIndexed(tariffConfig.sendWithdrawTiers) { index, tier ->
                    SendWithdrawRow(
                        tier = tier,
                        highlighted = tier == matchedSendTier,
                        onClick = { editingSendIndex = index }
                    )
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Elanelana (Ar)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1.5f))
                            Text("Bonus", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                            Text("Vidiny", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                            Text("Tombony", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                            Spacer(Modifier.size(22.dp))
                        }
                    }
                }

                itemsIndexed(tariffConfig.jiramaTiers) { index, tier ->
                    JiramaRow(
                        tier = tier,
                        highlighted = tier == matchedJiramaTier,
                        onClick = { editingJiramaIndex = index }
                    )
                }

                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Tombony = Vidiny − Fidirana + Bonus",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }

    // Edit / Add Send-Withdraw Dialog
    val sendDialogTier: SendWithdrawTier? = when {
        addingSendTier -> SendWithdrawTier(0L, 0L, 0L, 0L)
        editingSendIndex != null -> tariffConfig.sendWithdrawTiers.getOrNull(editingSendIndex!!)
        else -> null
    }
    if (sendDialogTier != null) {
        EditSendWithdrawDialog(
            initial = sendDialogTier,
            isNew = addingSendTier,
            isBusy = isBusy,
            onDismiss = {
                addingSendTier = false
                editingSendIndex = null
            },
            onSave = { updated ->
                val list = tariffConfig.sendWithdrawTiers.toMutableList()
                if (addingSendTier) {
                    list.add(updated)
                } else {
                    editingSendIndex?.let { idx ->
                        if (idx in list.indices) list[idx] = updated
                    }
                }
                onSaveTariffs(tariffConfig.copy(sendWithdrawTiers = list.sortedBy { it.minAmount }))
                addingSendTier = false
                editingSendIndex = null
            },
            onDelete = if (!addingSendTier && editingSendIndex != null) {
                {
                    val list = tariffConfig.sendWithdrawTiers.toMutableList()
                    val idx = editingSendIndex!!
                    if (idx in list.indices) list.removeAt(idx)
                    onSaveTariffs(tariffConfig.copy(sendWithdrawTiers = list))
                    editingSendIndex = null
                }
            } else null
        )
    }

    // Edit / Add JIRAMA Dialog
    val jiramaDialogTier: JiramaTier? = when {
        addingJiramaTier -> JiramaTier(0L, 0L, 0L, 500L, 600L)
        editingJiramaIndex != null -> tariffConfig.jiramaTiers.getOrNull(editingJiramaIndex!!)
        else -> null
    }
    if (jiramaDialogTier != null) {
        EditJiramaDialog(
            initial = jiramaDialogTier,
            isNew = addingJiramaTier,
            isBusy = isBusy,
            onDismiss = {
                addingJiramaTier = false
                editingJiramaIndex = null
            },
            onSave = { updated ->
                val list = tariffConfig.jiramaTiers.toMutableList()
                if (addingJiramaTier) {
                    list.add(updated)
                } else {
                    editingJiramaIndex?.let { idx ->
                        if (idx in list.indices) list[idx] = updated
                    }
                }
                onSaveTariffs(tariffConfig.copy(jiramaTiers = list.sortedBy { it.minAmount }))
                addingJiramaTier = false
                editingJiramaIndex = null
            },
            onDelete = if (!addingJiramaTier && editingJiramaIndex != null) {
                {
                    val list = tariffConfig.jiramaTiers.toMutableList()
                    val idx = editingJiramaIndex!!
                    if (idx in list.indices) list.removeAt(idx)
                    onSaveTariffs(tariffConfig.copy(jiramaTiers = list))
                    editingJiramaIndex = null
                }
            } else null
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Avereno ny tarifa taloha?") },
            text = { Text("Hiverina amin'ny tabilao fototra (avy amin'ny Excel-nao) ny Mandefa & Maka sy Vidinjiro JIRAMA.") },
            confirmButton = {
                TextButton(
                    enabled = !isBusy,
                    onClick = {
                        showResetConfirm = false
                        onResetTariffs()
                    }
                ) { Text("Avereno") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Aoka ihany") }
            }
        )
    }
}

@Composable
private fun SendWithdrawRow(
    tier: SendWithdrawTier,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatAriary(tier.minAmount).removeSuffix(" Ar"),
                style = MonoAmountSmall,
                modifier = Modifier.weight(1.05f)
            )
            Text(
                text = formatAriary(tier.maxAmount).removeSuffix(" Ar"),
                style = MonoAmountSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.05f)
            )
            Text(
                text = formatAriary(tier.sendAndWithdrawFee).removeSuffix(" Ar"),
                style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.2f)
            )
            Text(
                text = formatAriary(tier.withdrawFee).removeSuffix(" Ar"),
                style = MonoAmountSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.9f)
            )
            Spacer(Modifier.size(6.dp))
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Hanova",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun JiramaRow(
    tier: JiramaTier,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${formatAriary(tier.minAmount).removeSuffix(" Ar")} – ${formatAriary(tier.maxAmount).removeSuffix(" Ar")}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(1.5f)
                )
                Text(
                    text = formatAriary(tier.bonus).removeSuffix(" Ar"),
                    style = MonoAmountSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.75f)
                )
                Text(
                    text = formatAriary(tier.customerPrice).removeSuffix(" Ar"),
                    style = MonoAmountSmall,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.75f)
                )
                Text(
                    text = "+${formatAriary(tier.profit).removeSuffix(" Ar")}",
                    style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                    color = PositiveGreen,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f)
                )
                Spacer(Modifier.size(6.dp))
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Hanova",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.08f))
        }
    }
}

@Composable
private fun EditSendWithdrawDialog(
    initial: SendWithdrawTier,
    isNew: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (SendWithdrawTier) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var minText by remember(initial) { mutableStateOf(initial.minAmount.takeIf { it > 0L }?.toString() ?: "") }
    var maxText by remember(initial) { mutableStateOf(initial.maxAmount.takeIf { it > 0L }?.toString() ?: "") }
    var swText by remember(initial) { mutableStateOf(initial.sendAndWithdrawFee.takeIf { it > 0L }?.toString() ?: "") }
    var withdrawText by remember(initial) { mutableStateOf(initial.withdrawFee.takeIf { it > 0L }?.toString() ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Hanampy tarifa" else "Hanova tarifa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Ambany (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Ambony (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = swText,
                    onValueChange = { swText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Mandefa & maka (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = withdrawText,
                    onValueChange = { withdrawText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Vidiny maka (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy,
                onClick = {
                    val min = minText.toLongOrNull() ?: 0L
                    val max = maxText.toLongOrNull() ?: 0L
                    if (max <= 0L || max < min) {
                        error = "Hamarino fa ny Ambony ≥ Ambany."
                        return@TextButton
                    }
                    onSave(
                        SendWithdrawTier(
                            minAmount = min,
                            maxAmount = max,
                            sendAndWithdrawFee = swText.toLongOrNull() ?: 0L,
                            withdrawFee = withdrawText.toLongOrNull() ?: 0L,
                        )
                    )
                }
            ) { Text("Tehirizo") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(enabled = !isBusy, onClick = onDelete) {
                        Text("Fafao", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Aoka ihany") }
            }
        }
    )
}

@Composable
private fun EditJiramaDialog(
    initial: JiramaTier,
    isNew: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (JiramaTier) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var minText by remember(initial) { mutableStateOf(initial.minAmount.takeIf { it > 0L }?.toString() ?: "") }
    var maxText by remember(initial) { mutableStateOf(initial.maxAmount.takeIf { it > 0L }?.toString() ?: "") }
    var bonusText by remember(initial) { mutableStateOf(initial.bonus.toString()) }
    var costText by remember(initial) { mutableStateOf(initial.costFee.toString()) }
    var priceText by remember(initial) { mutableStateOf(initial.customerPrice.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    val previewProfit = (priceText.toLongOrNull() ?: 0L) -
        (costText.toLongOrNull() ?: 0L) +
        (bonusText.toLongOrNull() ?: 0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Hanampy tarifa JIRAMA" else "Hanova tarifa JIRAMA") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Ambany (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Ambony (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bonusText,
                    onValueChange = { bonusText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Bonus (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it.filter(Char::isDigit).take(8) },
                        label = { Text("Fidirana (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit).take(8) },
                        label = { Text("Vidiny (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Tombony kajy: +${formatAriary(previewProfit)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = PositiveGreen
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy,
                onClick = {
                    val min = minText.toLongOrNull() ?: 0L
                    val max = maxText.toLongOrNull() ?: 0L
                    if (max <= 0L || max < min) {
                        error = "Hamarino fa ny Ambony ≥ Ambany."
                        return@TextButton
                    }
                    onSave(
                        JiramaTier(
                            minAmount = min,
                            maxAmount = max,
                            bonus = bonusText.toLongOrNull() ?: 0L,
                            costFee = costText.toLongOrNull() ?: 0L,
                            customerPrice = priceText.toLongOrNull() ?: 0L,
                        )
                    )
                }
            ) { Text("Tehirizo") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(enabled = !isBusy, onClick = onDelete) {
                        Text("Fafao", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Aoka ihany") }
            }
        }
    )
}
