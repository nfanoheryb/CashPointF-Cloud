package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CashTransaction
import com.example.data.TariffConfig
import com.example.data.TariffTables
import com.example.data.TxType
import com.example.data.displayCategoryLabel
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen

@Composable
fun FraisVerificationDialog(
    transaction: CashTransaction,
    queuePosition: Int,
    queueTotal: Int,
    tariffConfig: TariffConfig,
    isBusy: Boolean,
    onConfirm: (frais: Long) -> Unit,
    onEditFull: () -> Unit,
    onDismiss: () -> Unit,
) {
    val initialFrais = transaction.frais ?: 0L
    var hasFrais by remember(transaction.id) { mutableStateOf(initialFrais > 0L) }
    var fraisText by remember(transaction.id) {
        mutableStateOf(if (initialFrais > 0L) initialFrais.toString() else "")
    }

    val effectiveFrais = if (hasFrais) (fraisText.toLongOrNull() ?: 0L) else 0L
    val isDepot = transaction.parsedType == TxType.DEPOT
    val swTier = remember(transaction.amount, tariffConfig.sendWithdrawTiers) {
        TariffTables.findSendWithdrawTier(transaction.amount, tariffConfig.sendWithdrawTiers)
    }
    val sendWithdrawFee = if (isDepot) (swTier?.sendAndWithdrawFee ?: 0L) else 0L
    val withdrawFee = if (isDepot) (swTier?.withdrawFee ?: 0L) else 0L
    val bonus = transaction.commission
    val profit = TariffTables.computeInternalProfit(
        operator = transaction.parsedOperator,
        txType = transaction.parsedType,
        amount = transaction.amount,
        commissionOrBonus = bonus,
        frais = effectiveFrais,
        tariffConfig = tariffConfig,
        applyFeeTable = hasFrais && effectiveFrais > 0L,
    )

    val title = when {
        isDepot -> "Hamarino Dépôt ${transaction.parsedOperator.label}"
        else -> "Hamarino ${transaction.displayCategoryLabel()}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(PositiveGreen.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = "Hamarino",
                            tint = EmeraldDeep,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (queueTotal > 1) {
                            Text(
                                text = "Laharan'ny fanamarinana: $queuePosition / $queueTotal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Customer + Amount summary
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = listOfNotNull(
                            transaction.customerRef.takeIf(String::isNotBlank),
                            transaction.smsRef?.takeIf(String::isNotBlank)
                        ).joinToString(" • ").ifBlank { transaction.parsedOperator.label },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Vola: ${formatAriary(transaction.amount)} • Bonus: ${formatAriary(bonus)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Toggle: Tsisy (0 Ar) vs Vola miala (Sarany)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (!hasFrais) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        border = BorderStroke(
                            1.2.dp,
                            if (!hasFrais) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                hasFrais = false
                                fraisText = ""
                            }
                            .testTag("frais_toggle_none")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Tsisy (0 Ar)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (!hasFrais) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (hasFrais) Color(0xFFFEF3C7) else Color.Transparent,
                        border = BorderStroke(
                            1.2.dp,
                            if (hasFrais) Color(0xFFD97706) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { hasFrais = true }
                            .testTag("frais_toggle_present")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Vola miala (Sarany)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hasFrais) Color(0xFF92400E) else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Editable Sarany Input
                OutlinedTextField(
                    value = fraisText,
                    onValueChange = { raw ->
                        val digits = raw.filter(Char::isDigit).take(9)
                        fraisText = digits
                        if ((digits.toLongOrNull() ?: 0L) > 0L) {
                            hasFrais = true
                        }
                    },
                    label = { Text("Vola miala / Alain'ny operatera (Ar)") },
                    placeholder = { Text("0") },
                    suffix = { Text("Ar") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("frais_verify_input")
                )

                // Breakdown Box (zero spreadsheet column letters)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasFrais) {
                            Text(
                                text = "Tsisy (0 Ar) → Tsy miasa ny tabilao, ny Bonus no azo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            if (isDepot) {
                                FeeBreakdownLine("Mandefa/maka", formatAriary(sendWithdrawFee))
                                FeeBreakdownLine("Vidiny maka", formatAriary(withdrawFee))
                            }
                            FeeBreakdownLine("Vola miala (Sarany)", formatAriary(effectiveFrais))
                            FeeBreakdownLine("Bonus", formatAriary(bonus))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Tombony",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatAriary(profit, showSign = profit < 0L),
                                style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (profit >= 0L) PositiveGreen else NegativeRed
                            )
                        }
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onEditFull,
                        modifier = Modifier.testTag("frais_verify_edit_full")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hanova")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("frais_verify_cancel")
                        ) {
                            Text("Aoka ihany")
                        }
                        Button(
                            onClick = { onConfirm(effectiveFrais) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("frais_verify_confirm")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Hamarino")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeeBreakdownLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MonoAmountSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
