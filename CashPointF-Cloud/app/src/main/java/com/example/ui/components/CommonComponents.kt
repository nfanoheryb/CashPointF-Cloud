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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.TxType
import com.example.data.displayCategoryLabel
import com.example.data.effectiveProfit
import com.example.data.isIncomingTransfer
import com.example.data.needsFraisReview
import com.example.ui.theme.AirtelBg
import com.example.ui.theme.AirtelRed
import com.example.ui.theme.AirtelText
import com.example.ui.theme.CashBg
import com.example.ui.theme.CashGreen
import com.example.ui.theme.CashText
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MonoIdStyle
import com.example.ui.theme.MvolaBg
import com.example.ui.theme.MvolaText
import com.example.ui.theme.MvolaYellow
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.OrangeBg
import com.example.ui.theme.OrangeMoney
import com.example.ui.theme.OrangeText
import com.example.ui.theme.PositiveGreen
import com.google.firebase.Timestamp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Locale

private val spaceGroupingSymbols = DecimalFormatSymbols(Locale.US).apply {
    groupingSeparator = ' '
}

private val ariaryFormatter = object : ThreadLocal<DecimalFormat>() {
    override fun initialValue(): DecimalFormat = DecimalFormat("#,##0", spaceGroupingSymbols)
}

private val shortTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.US)
}

private val dateTimeFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("dd/MM HH:mm", Locale.US)
}

fun formatAriary(amount: Long, showSign: Boolean = false): String {
    val formatter = ariaryFormatter.get()!!
    val prefix = when {
        showSign && amount > 0L -> "+"
        amount < 0L -> "-"
        else -> ""
    }
    return "$prefix${formatter.format(kotlin.math.abs(amount))} Ar"
}

fun formatShortTime(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "--:--"
    return shortTimeFormatter.get()!!.format(date)
}

fun formatDateTime(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "--"
    return dateTimeFormatter.get()!!.format(date)
}

fun operatorStyle(operator: CashOperator): Triple<Color, Color, Color> = when (operator) {
    CashOperator.MVOLA -> Triple(MvolaYellow, MvolaBg, MvolaText)
    CashOperator.ORANGE -> Triple(OrangeMoney, OrangeBg, OrangeText)
    CashOperator.AIRTEL -> Triple(AirtelRed, AirtelBg, AirtelText)
    CashOperator.CASH -> Triple(CashGreen, CashBg, CashText)
}

@Composable
fun OperatorBadge(operator: CashOperator, modifier: Modifier = Modifier) {
    val (accent, bg, textCol) = operatorStyle(operator)
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = operator.shortCode,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = textCol
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
    }
}

@Composable
fun CloudDeviceStatusPill(
    activeDeviceCount: Int,
    isOnline: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isOnline) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    } else {
        Color(0xFFFEF3C7)
    }
    val borderColor = if (isOnline) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
    } else {
        Color(0xFFD97706).copy(alpha = 0.5f)
    }
    val fgColor = if (isOnline) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        Color(0xFF92400E)
    }
    val iconColor = if (isOnline) MaterialTheme.colorScheme.primary else Color(0xFFB45309)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                contentDescription = if (isOnline) "Cloud sync" else "Offline mode",
                tint = iconColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isOnline) "Cloud" else "Offline",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor
            )
            Text(
                text = "·",
                color = fgColor.copy(alpha = 0.5f)
            )
            Icon(
                imageVector = Icons.Outlined.PhonelinkLock,
                contentDescription = "Finday mifandray",
                tint = iconColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "${activeDeviceCount.coerceIn(0, 2)}/2",
                style = MonoIdStyle,
                color = fgColor
            )
        }
    }
}

/**
 * Visible CashPointF transaction row showing ONLY core columns (Time, Operator, Type, Customer,
 * Amount, Commission, Note/Ref). Internal cloud fields remain strictly hidden from the screen.
 */
@Composable
fun TransactionRowCard(
    transaction: CashTransaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val op = transaction.parsedOperator
    val type = transaction.parsedType
    val isIncomingTransfer = transaction.isIncomingTransfer()
    val isCashIn = if (isIncomingTransfer) false else type.cashMultiplier > 0L
    val needsFrais = transaction.needsFraisReview()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tx_row_${transaction.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (needsFrais) Color(0xFFD97706).copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OperatorBadge(operator = op)

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${transaction.displayCategoryLabel()} · ${op.label}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = transaction.smsTime?.takeIf { it.isNotBlank() } ?: formatShortTime(transaction.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = transaction.customerRef.ifBlank { "Mpanjifa" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    transaction.smsRef?.takeIf { it.isNotBlank() }?.let { "Ref: $it" },
                    transaction.balanceAfter?.let { "Ambimbola: ${formatAriary(it)}" },
                    transaction.frais?.takeIf { it > 0L }?.let { "Sarany: ${formatAriary(it)}" },
                    transaction.note?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (needsFrais) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "Ahitsy sarany",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFFB45309),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatAriary(if (isCashIn) transaction.amount else -transaction.amount, showSign = true),
                    style = MonoAmountSmall,
                    color = if (isCashIn) PositiveGreen else NegativeRed
                )
                val profit = transaction.effectiveProfit()
                if (profit != 0L) {
                    Text(
                        text = "${formatAriary(profit, showSign = true)} tomb.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profit >= 0L) MaterialTheme.colorScheme.secondary else NegativeRed
                    )
                } else {
                    Text(
                        text = transaction.dateKey.takeLast(5),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyTransactionsPlaceholder(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = "Tsy misy fifanakalozana",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = "Tsy mbola misy fifanakalozana",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tsindrio ny bokotra « + Hanampy » raha hanoratra Dépôt, Retrait, Transfert na Crédit.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
