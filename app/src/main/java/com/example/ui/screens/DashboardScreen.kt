package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.data.UserAccount
import com.example.data.WalletBalances
import com.example.data.effectiveProfit
import com.example.data.formatDateKeyShort
import com.example.data.shiftDateKey
import com.example.data.todayDateKey
import com.example.data.yesterdayDateKey
import com.example.ui.components.CloudDeviceStatusPill
import com.example.ui.components.EmptyTransactionsPlaceholder
import com.example.ui.components.TransactionRowCard
import com.example.ui.components.formatAriary
import com.example.ui.components.operatorStyle
import com.example.ui.theme.AmberLight
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MonoAmountLarge
import com.example.ui.theme.MonoAmountMedium
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.MonoIdStyle
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen

@Composable
fun DashboardScreen(
    account: UserAccount?,
    balances: WalletBalances,
    activeDeviceCount: Int,
    transactionsState: UiState<List<CashTransaction>>,
    onQuickAdd: (TxType) -> Unit,
    onTransactionClick: (CashTransaction) -> Unit,
    onSeeAllClick: () -> Unit,
    onOpenSmsImport: () -> Unit,
    onOpenPasteSms: () -> Unit,
    onOpenTariffTable: () -> Unit,
    onStartPendingVerification: () -> Unit,
    onOpenPendingFrais: () -> Unit,
    isOnline: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val allTransactions = (transactionsState as? UiState.Success)?.data ?: emptyList()
    var showTodayCategories by remember { mutableStateOf(false) }
    var selectedDateKey by remember { mutableStateOf(todayDateKey()) }
    val todayKey = remember { todayDateKey() }
    val yesterdayKey = remember { yesterdayDateKey() }
    val dateLabel = remember(selectedDateKey, todayKey, yesterdayKey) {
        val prefix = when (selectedDateKey) {
            todayKey -> "Androany • "
            yesterdayKey -> "Omaly • "
            else -> ""
        }
        "$prefix${formatDateKeyShort(selectedDateKey)}"
    }
    val selectedDayTransactions = remember(allTransactions, selectedDateKey) {
        allTransactions.filter { it.dateKey == selectedDateKey }
    }
    val selectedDayCommission = remember(selectedDayTransactions) {
        selectedDayTransactions.sumOf { it.effectiveProfit() }
    }
    val cat = if (showTodayCategories) balances.todayCategories else balances.allCategories
    val hasSmsFloat = balances.usingSmsMvola || balances.usingSmsOrange || balances.usingSmsAirtel

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account?.shopName?.ifBlank { "CashPointF Cloud" } ?: "CashPointF Cloud",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "ID: ${account?.accountId ?: "---"}",
                        style = MonoIdStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                CloudDeviceStatusPill(
                    activeDeviceCount = activeDeviceCount,
                    isOnline = isOnline
                )
            }
        }

        // Date Switcher Pill (< Androany • dd/MM/yyyy >)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.material3.IconButton(
                        onClick = { selectedDateKey = shiftDateKey(selectedDateKey, -1) },
                        modifier = Modifier.testTag("dashboard_prev_day")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronLeft,
                            contentDescription = "Andro teo aloha",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    androidx.compose.material3.IconButton(
                        onClick = { selectedDateKey = shiftDateKey(selectedDateKey, +1) },
                        enabled = selectedDateKey < todayKey,
                        modifier = Modifier.testTag("dashboard_next_day")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Andro manaraka",
                            tint = if (selectedDateKey < todayKey) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                        )
                    }
                }
            }
        }

        // Pending Frais Review Banner (Orange/Airtel Dépôt & Afindra) matching old CashPointF flow
        if (balances.pendingFraisCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFFEF3C7).copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pending_frais_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = "Miandry fanamarinana",
                                tint = Color(0xFFEA580C),
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Fifanakalozana miandry fanamarinana (${balances.pendingFraisCount})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF1F2937)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Hamarino tsirairay raha nisy vola miala (sarany) na tsia alohan'ny firavana.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF4B5563)
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onStartPendingVerification,
                                shape = RoundedCornerShape(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pending_verify_now_button")
                            ) {
                                Text("Hamarino izao")
                            }
                            TextButton(
                                onClick = onOpenPendingFrais,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pending_see_all_button")
                            ) {
                                Text("Hijery rehetra", color = EmeraldDeep)
                            }
                        }
                    }
                }
            }
        }

        if (!isOnline) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_mode_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = "Mode offline",
                            tint = Color(0xFF92400E),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Mode offline — voatahiry eto amin'ny finday ary halefa cloud rehefa misy data.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFF78350F)
                        )
                    }
                }
            }
        }

        // Hero Balance Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(EmeraldDeep, EmeraldPrimary, EmeraldLight)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "TOTAL SOLDE (CAISSE + FLOAT)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            if (hasSmsFloat) {
                                Text(
                                    text = "Float avy amin'ny SMS farany",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberLight.copy(alpha = 0.9f)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = AmberLight,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${balances.todayCount} anio",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Text(
                        text = formatAriary(balances.totalBalance),
                        style = MonoAmountLarge,
                        color = Color.White,
                        maxLines = 1
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.18f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (selectedDateKey == todayKey) "Tombony anio" else "Tombony (${formatDateKeyShort(selectedDateKey).take(5)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = formatAriary(selectedDayCommission, showSign = true),
                                style = MonoAmountMedium,
                                color = AmberLight
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(28.dp)
                                .background(Color.White.copy(alpha = 0.2f))
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Omaly vs Anio",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "Omaly: ${formatAriary(balances.yesterdayCommission)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Operator Float Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WalletFloatCard(
                        operator = CashOperator.CASH,
                        amount = balances.cash,
                        subtitle = "Caisse espèces",
                        badgeText = null,
                        modifier = Modifier.weight(1f)
                    )
                    WalletFloatCard(
                        operator = CashOperator.MVOLA,
                        amount = balances.mvola,
                        subtitle = "Telma / MVola",
                        badgeText = if (balances.usingSmsMvola) "SMS" else null,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WalletFloatCard(
                        operator = CashOperator.ORANGE,
                        amount = balances.orange,
                        subtitle = "Orange Money",
                        badgeText = if (balances.usingSmsOrange) "SMS" else null,
                        modifier = Modifier.weight(1f)
                    )
                    WalletFloatCard(
                        operator = CashOperator.AIRTEL,
                        amount = balances.airtel,
                        subtitle = "Airtel Money",
                        badgeText = if (balances.usingSmsAirtel) "SMS" else null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 6 Category Summary Mini-Cards (from old CashpointF Topimaso)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Famintinana sokajy",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50.dp))
                            .clickable { showTodayCategories = !showTodayCategories }
                            .testTag("toggle_category_scope")
                    ) {
                        Text(
                            text = if (showTodayCategories) "Anio · Ovaovy" else "Rehetra · Ovaovy",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategorySummaryCard(
                        icon = Icons.Filled.ArrowUpward,
                        title = "Dépôt",
                        amount = cat.depotAmount,
                        count = cat.depotCount,
                        accent = PositiveGreen,
                        modifier = Modifier.weight(1f)
                    )
                    CategorySummaryCard(
                        icon = Icons.Filled.ArrowDownward,
                        title = "Retrait",
                        amount = cat.retraitAmount,
                        count = cat.retraitCount,
                        accent = Color(0xFFD97706),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategorySummaryCard(
                        icon = Icons.Filled.Bolt,
                        title = "Fahana",
                        amount = cat.fahanaAmount,
                        count = cat.fahanaCount,
                        accent = Color(0xFF0284C7),
                        modifier = Modifier.weight(1f)
                    )
                    CategorySummaryCard(
                        icon = Icons.Filled.Receipt,
                        title = "Faktiora",
                        amount = cat.faktioraAmount,
                        count = cat.faktioraCount,
                        accent = Color(0xFF7C3AED),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CategorySummaryCard(
                        icon = Icons.AutoMirrored.Filled.CallReceived,
                        title = "Afindra Miditra",
                        amount = cat.transferInAmount,
                        count = cat.transferInCount,
                        accent = Color(0xFF0F766E),
                        modifier = Modifier.weight(1f)
                    )
                    CategorySummaryCard(
                        icon = Icons.AutoMirrored.Filled.CallMade,
                        title = "Afindra Mivoaka",
                        amount = cat.transferOutAmount,
                        count = cat.transferOutCount,
                        accent = NegativeRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Old CashpointF Quick Strip: Coller SMS / SMS taloha / CSV
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenPasteSms,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("dashboard_paste_sms_button")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Coller SMS", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                FilledTonalButton(
                    onClick = onOpenSmsImport,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1.05f)
                        .height(48.dp)
                        .testTag("dashboard_old_sms_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SMS taloha", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { ExportUtils.shareCsv(context, allTransactions, "Topimaso") },
                    enabled = allTransactions.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(0.75f)
                        .height(48.dp)
                        .testTag("dashboard_csv_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = "Export CSV", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Quick Add Actions Row
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickActionTile(
                        icon = Icons.Filled.ArrowDownward,
                        label = "Dépôt",
                        tag = "quick_depot_button",
                        onClick = { onQuickAdd(TxType.DEPOT) }
                    )
                    QuickActionTile(
                        icon = Icons.Filled.ArrowUpward,
                        label = "Retrait",
                        tag = "quick_retrait_button",
                        onClick = { onQuickAdd(TxType.RETRAIT) }
                    )
                    QuickActionTile(
                        icon = Icons.Filled.SwapHoriz,
                        label = "Afindra",
                        tag = "quick_transfert_button",
                        onClick = { onQuickAdd(TxType.TRANSFERT) }
                    )
                    QuickActionTile(
                        icon = Icons.Filled.PhoneAndroid,
                        label = "Fahana",
                        tag = "quick_credit_button",
                        onClick = { onQuickAdd(TxType.CREDIT) }
                    )
                    QuickActionTile(
                        icon = Icons.Filled.Receipt,
                        label = "Faktiora",
                        tag = "quick_jirama_button",
                        onClick = { onQuickAdd(TxType.JIRAMA) }
                    )
                }
            }
        }

        // SMS Reader & Tariff Table Shortcut Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1.25f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenSmsImport)
                        .testTag("open_sms_import_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sms,
                                contentDescription = "Hamaky SMS",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hamaky SMS",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1
                            )
                            Text(
                                text = "MVola · Orange · Airtel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(0.95f)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenTariffTable)
                        .testTag("open_tariff_table_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TableChart,
                                contentDescription = "Tabilao Tarifa",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tarifa",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "Maka · JIRAMA",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fifanakalozana farany (${allTransactions.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onSeeAllClick,
                    modifier = Modifier.testTag("see_all_transactions_button")
                ) {
                    Text("Tabilao rehetra")
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        when (transactionsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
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
                val recent = transactionsState.data.take(10)
                if (recent.isEmpty()) {
                    item { EmptyTransactionsPlaceholder() }
                } else {
                    items(recent, key = { it.id }) { tx ->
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

@Composable
private fun CategorySummaryCard(
    icon: ImageVector,
    title: String,
    amount: Long,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatAriary(amount),
                style = MonoAmountSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count isa",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WalletFloatCard(
    operator: CashOperator,
    amount: Long,
    subtitle: String,
    badgeText: String?,
    modifier: Modifier = Modifier,
) {
    val (accent, bg, textCol) = operatorStyle(operator)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = operator.shortCode,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = textCol
                        )
                    }
                    Text(
                        text = operator.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = formatAriary(amount),
                style = MonoAmountMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent.copy(alpha = 0.35f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}
