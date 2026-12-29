package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.TariffConfig
import com.example.data.TariffTables
import com.example.data.TxType
import com.example.data.buildTransactionNote
import com.example.data.extractSenderPhone
import com.example.data.isIncomingTransfer
import com.example.data.stripSenderPhone
import com.example.data.todayDateKey
import com.example.ui.components.formatAriary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    editingTx: CashTransaction?,
    initialType: TxType,
    tariffConfig: TariffConfig,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        txId: String?,
        dateKey: String,
        operator: CashOperator,
        txType: TxType,
        customerRef: String,
        amount: Long,
        commission: Long,
        frais: Long,
        note: String?,
        smsRef: String?,
        smsTime: String?,
        balanceAfter: Long?,
    ) -> Unit,
    onDelete: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedOp by remember(editingTx) { mutableStateOf(editingTx?.parsedOperator ?: CashOperator.MVOLA) }
    var selectedType by remember(editingTx, initialType) { mutableStateOf(editingTx?.parsedType ?: initialType) }
    var isTransferIn by remember(editingTx) { mutableStateOf(editingTx?.isIncomingTransfer() == true) }
    var dateKey by remember(editingTx) { mutableStateOf(editingTx?.dateKey ?: todayDateKey()) }
    var customerRef by remember(editingTx) { mutableStateOf(editingTx?.customerRef ?: "") }
    var senderPhone by remember(editingTx) { mutableStateOf(extractSenderPhone(editingTx?.note)) }
    var amountText by remember(editingTx) { mutableStateOf(editingTx?.amount?.takeIf { it > 0L }?.toString() ?: "") }
    var commissionText by remember(editingTx) { mutableStateOf(editingTx?.commission?.toString() ?: "") }
    var fraisText by remember(editingTx) { mutableStateOf((editingTx?.frais ?: 0L).toString()) }
    var smsRef by remember(editingTx) { mutableStateOf(editingTx?.smsRef ?: "") }
    var note by remember(editingTx) { mutableStateOf(stripSenderPhone(editingTx?.note)) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedAmount = amountText.toLongOrNull() ?: 0L
    val parsedComm = commissionText.toLongOrNull() ?: 0L
    val parsedFrais = fraisText.toLongOrNull() ?: 0L
    val showFraisHint = parsedFrais == 0L && (
        ((selectedOp == CashOperator.ORANGE || selectedOp == CashOperator.AIRTEL) && selectedType == TxType.DEPOT) ||
            selectedType == TxType.TRANSFERT
        )
    val computedProfit = remember(selectedOp, selectedType, parsedAmount, parsedComm, parsedFrais, tariffConfig) {
        if (parsedAmount > 0L) {
            TariffTables.computeInternalProfit(
                operator = selectedOp,
                txType = selectedType,
                amount = parsedAmount,
                commissionOrBonus = parsedComm,
                frais = parsedFrais,
                tariffConfig = tariffConfig,
            )
        } else 0L
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingTx == null) "Hanampy fifanakalozana" else "Hanova fifanakalozana",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (editingTx != null) {
                    TextButton(
                        onClick = { onDelete(editingTx.id) },
                        enabled = !isBusy,
                        modifier = Modifier.testTag("delete_tx_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Fafao", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fafao", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Operator Selector
            Text("Mpandraharaha", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CashOperator.entries.forEach { op ->
                    FilterChip(
                        selected = selectedOp == op,
                        onClick = { selectedOp = op },
                        label = { Text(op.label, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Type Selector (FlowRow keeps all 5 types visible without clipping Dépôt)
            Text("Karazany", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                TxType.entries.forEach { type ->
                    val label = when (type) {
                        TxType.CREDIT -> "Fahana"
                        TxType.JIRAMA -> "Faktiora"
                        TxType.TRANSFERT -> "Afindra"
                        else -> type.label
                    }
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(label, maxLines = 1) },
                    )
                }
            }

            // Expandable Afindra choices (direction + sender number) revealed only when Afindra is selected
            AnimatedVisibility(
                visible = selectedType == TxType.TRANSFERT,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Safidy Afindra",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = isTransferIn,
                                onClick = {
                                    isTransferIn = true
                                    if (note.isBlank() || note.contains("Mivoaka", ignoreCase = true) || note.contains("nalefa", ignoreCase = true)) {
                                        note = "Afindra Miditra (azo)"
                                    }
                                },
                                label = { Text("Afindra Miditra (azo)", maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tx_transfer_in_chip")
                            )
                            FilterChip(
                                selected = !isTransferIn,
                                onClick = {
                                    isTransferIn = false
                                    if (note.isBlank() || note.contains("azo", ignoreCase = true) || note.contains("Miditra", ignoreCase = true)) {
                                        note = "Afindra Mivoaka"
                                    }
                                },
                                label = { Text("Afindra Mivoaka", maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tx_transfer_out_chip")
                            )
                        }
                        OutlinedTextField(
                            value = senderPhone,
                            onValueChange = { senderPhone = it.take(32) },
                            label = { Text("Laharana mandefa (tsy voatery)") },
                            placeholder = { Text("ohatra: 034 12 345 67") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tx_sender_phone_input")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = customerRef,
                onValueChange = { customerRef = it.take(60) },
                label = {
                    Text(
                        if (selectedType == TxType.TRANSFERT && !isTransferIn) {
                            "Laharana mandray / anaran'ny mpanjifa"
                        } else {
                            "Laharana na anaran'ny mpanjifa"
                        }
                    )
                },
                placeholder = { Text("ohatra: 034 12 345 67") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_customer_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Vola (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("tx_amount_input")
                )
                OutlinedTextField(
                    value = commissionText,
                    onValueChange = { commissionText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Vaomiera") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("tx_commission_input")
                )
                OutlinedTextField(
                    value = fraisText,
                    onValueChange = { fraisText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Sarany") },
                    isError = showFraisHint,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("tx_frais_input")
                )
            }

            if (showFraisHint) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hamarino na ampidiro ny Sarany (Frais) alohan'ny hitahirizana ity fifanakalozana ity.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB45309),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Live internal profit preview (clean Malagasy label, zero column letters)
            if (parsedAmount > 0L && (selectedType == TxType.DEPOT || selectedType == TxType.JIRAMA || selectedType == TxType.TRANSFERT)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tombony kajy",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = formatAriary(computedProfit),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Quick Ariary Amount Chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5_000L, 10_000L, 20_000L, 50_000L).forEach { preset ->
                    OutlinedButton(
                        onClick = { amountText = preset.toString() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text("${preset / 1000}k", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = smsRef,
                    onValueChange = { smsRef = it.take(60) },
                    label = { Text("Ref SMS (tsy voatery)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = dateKey,
                    onValueChange = { dateKey = it.take(10) },
                    label = { Text("Daty") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(160) },
                label = { Text("Fanamarihana (tsy voatery)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            validationError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val amount = amountText.toLongOrNull() ?: 0L
                    val commission = commissionText.toLongOrNull() ?: 0L
                    val frais = fraisText.toLongOrNull() ?: 0L
                    if (amount <= 0L) {
                        validationError = "Ampidiro azafady ny vola mihoatra ny 0 Ar."
                        return@Button
                    }
                    if (!dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                        validationError = "Ny endriky ny daty dia YYYY-MM-DD."
                        return@Button
                    }
                    val finalNote = buildTransactionNote(
                        isTransfer = selectedType == TxType.TRANSFERT,
                        isTransferIn = isTransferIn,
                        senderPhone = if (selectedType == TxType.TRANSFERT) senderPhone else "",
                        rawNote = note,
                    )
                    validationError = null
                    onSave(
                        editingTx?.id,
                        dateKey,
                        selectedOp,
                        selectedType,
                        customerRef,
                        amount,
                        commission,
                        frais,
                        finalNote,
                        smsRef.takeIf { it.isNotBlank() },
                        editingTx?.smsTime,
                        editingTx?.balanceAfter,
                    )
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_tx_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Tehirizo", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
