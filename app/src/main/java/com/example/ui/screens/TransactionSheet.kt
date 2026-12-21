package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.TxType
import com.example.data.todayDateKey

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    editingTx: CashTransaction?,
    initialType: TxType,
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
        note: String?,
        smsRef: String?,
    ) -> Unit,
    onDelete: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedOp by remember(editingTx) { mutableStateOf(editingTx?.parsedOperator ?: CashOperator.MVOLA) }
    var selectedType by remember(editingTx, initialType) { mutableStateOf(editingTx?.parsedType ?: initialType) }
    var dateKey by remember(editingTx) { mutableStateOf(editingTx?.dateKey ?: todayDateKey()) }
    var customerRef by remember(editingTx) { mutableStateOf(editingTx?.customerRef ?: "") }
    var amountText by remember(editingTx) { mutableStateOf(editingTx?.amount?.takeIf { it > 0L }?.toString() ?: "") }
    var commissionText by remember(editingTx) { mutableStateOf(editingTx?.commission?.toString() ?: "") }
    var smsRef by remember(editingTx) { mutableStateOf(editingTx?.smsRef ?: "") }
    var note by remember(editingTx) { mutableStateOf(editingTx?.note ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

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
            Text("Tambajotra", style = MaterialTheme.typography.labelLarge)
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

            // Type Selector
            Text("Karazany", style = MaterialTheme.typography.labelLarge)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(TxType.entries) { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.label, maxLines = 1) },
                    )
                }
            }

            OutlinedTextField(
                value = customerRef,
                onValueChange = { customerRef = it.take(60) },
                label = { Text("Laharana na anaran'ny mpanjifa") },
                placeholder = { Text("ohatra: 034 12 345 67") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_customer_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit).take(9) },
                    label = { Text("Vola (Ar)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("tx_amount_input")
                )
                OutlinedTextField(
                    value = commissionText,
                    onValueChange = { commissionText = it.filter(Char::isDigit).take(8) },
                    label = { Text("Vaomiera") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tx_commission_input")
                )
            }

            // Quick Ariary Amount Chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5_000L, 10_000L, 20_000L, 50_000L).forEach { preset ->
                    OutlinedButton(
                        onClick = {
                            amountText = preset.toString()
                            if (commissionText.isBlank()) {
                                commissionText = (preset / 100L).toString()
                            }
                        },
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
                    if (amount <= 0L) {
                        validationError = "Ampidiro azafady ny vola mihoatra ny 0 Ar."
                        return@Button
                    }
                    if (!dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                        validationError = "Ny endriky ny daty dia YYYY-MM-DD."
                        return@Button
                    }
                    validationError = null
                    onSave(
                        editingTx?.id,
                        dateKey,
                        selectedOp,
                        selectedType,
                        customerRef,
                        amount,
                        commission,
                        note.takeIf { it.isNotBlank() },
                        smsRef.takeIf { it.isNotBlank() },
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
                    Text("Tehirizo ao amin'ny cloud", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
