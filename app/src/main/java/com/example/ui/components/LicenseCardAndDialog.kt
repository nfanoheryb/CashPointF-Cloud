package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.LicenseManager
import com.example.data.LicensePlan
import com.example.data.LicenseRecord
import com.example.data.LicenseStatus
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.MonoIdStyle
import com.example.ui.theme.PositiveGreen

@Composable
fun LicenseSettingsCard(
    accountId: String,
    gmail: String,
    licenseStatus: LicenseStatus,
    onOpenLicenseDialog: () -> Unit,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showQrDialog by remember { mutableStateOf(false) }
    val normalizedId = LicenseManager.normalizeAccountId(accountId).ifBlank { "---" }

    val activeKey = when (licenseStatus) {
        is LicenseStatus.Active -> licenseStatus.record.licenseKey
        is LicenseStatus.Expired -> licenseStatus.record.licenseKey
        else -> null
    }

    val (icon, iconTint, statusSummary, expiryLine) = when (licenseStatus) {
        is LicenseStatus.Active -> Quadruple(
            Icons.Filled.VerifiedUser,
            PositiveGreen,
            "Lisansa mavitrika: ${licenseStatus.record.planLabel} (${licenseStatus.remainingText})",
            "Tapitra amin'ny: ${licenseStatus.expiresText}",
        )
        is LicenseStatus.TrialActive -> Quadruple(
            Icons.Filled.Schedule,
            Color(0xFFD97706),
            "Andrana maimaim-poana (10 andro) · ${licenseStatus.remainingText}",
            "Tapitra amin'ny: ${licenseStatus.expiresText}",
        )
        is LicenseStatus.TrialExpired -> Quadruple(
            Icons.Filled.Lock,
            MaterialTheme.colorScheme.error,
            "Tapitra ny andrana 10 andro",
            "Tapitra tamin'ny: ${licenseStatus.expiredText}",
        )
        is LicenseStatus.Expired -> Quadruple(
            Icons.Filled.Lock,
            MaterialTheme.colorScheme.error,
            "Tapitra ny lisansa (${licenseStatus.record.planLabel})",
            "Tapitra tamin'ny: ${licenseStatus.expiredText}",
        )
    }

    val isExpired = licenseStatus is LicenseStatus.Expired || licenseStatus is LicenseStatus.TrialExpired

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lisansa & Hidiny Offline",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier.testTag("license_card_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = "Asehoy ny QR Code",
                        tint = EmeraldDeep,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ID Kaonty (Gmail):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = normalizedId,
                            style = MonoIdStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = expiryLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            if (normalizedId != "---") {
                                val cb = context.getSystemService(ClipboardManager::class.java)
                                cb?.setPrimaryClip(ClipData.newPlainText("CashPointF ID", normalizedId))
                                onNotice("Nadika ny ID: $normalizedId")
                            }
                        },
                        modifier = Modifier.testTag("license_copy_id_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Adikao ny ID",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenLicenseDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("license_open_key_dialog_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Lakile", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val url = LicenseManager.buildWhatsAppRequestUrl(
                            accountId = normalizedId,
                            gmail = gmail,
                            plan = LicensePlan.MONTH_1,
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            onNotice("Tsy hita ny WhatsApp. Laharana: 0331602733")
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("license_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("WhatsApp", maxLines = 1)
                }
            }
        }
    }

    if (showQrDialog) {
        LicenseQrDialog(
            accountId = normalizedId,
            gmail = gmail,
            selectedPlan = LicensePlan.MONTH_1,
            activeLicenseKey = activeKey,
            onNotice = onNotice,
            onDismiss = { showQrDialog = false },
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LicenseQrDialog(
    accountId: String,
    gmail: String,
    selectedPlan: LicensePlan,
    activeLicenseKey: String? = null,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember {
        mutableStateOf(if (!activeLicenseKey.isNullOrBlank()) 2 else 0)
    }
    val normalizedId = LicenseManager.normalizeAccountId(accountId).ifBlank { "---" }

    val qrContent = remember(selectedTab, normalizedId, gmail, selectedPlan, activeLicenseKey) {
        when {
            selectedTab == 2 && !activeLicenseKey.isNullOrBlank() ->
                LicenseManager.buildActivationLink(activeLicenseKey)
            selectedTab == 1 ->
                LicenseManager.buildWhatsAppRequestUrl(normalizedId, gmail, selectedPlan)
            else ->
                LicenseManager.APK_DOWNLOAD_URL
        }
    }

    val shareText = remember(selectedTab, normalizedId, qrContent) {
        when (selectedTab) {
            0 -> LicenseManager.buildShareIdWithApkText(normalizedId)
            1 -> "CashPointF Cloud\n• ID Kaonty: $normalizedId\n• Rohy WhatsApp: $qrContent"
            else -> "CashPointF Cloud\n• ID Kaonty: $normalizedId\n• Rohy Lakile: $qrContent"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "QR Code & Rohy (ID)",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Rohy APK") },
                        modifier = Modifier.testTag("qr_tab_apk")
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("WhatsApp / ID") },
                        modifier = Modifier.testTag("qr_tab_whatsapp")
                    )
                    if (!activeLicenseKey.isNullOrBlank()) {
                        FilterChip(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            label = { Text("Rohy Lakile") },
                            modifier = Modifier.testTag("qr_tab_activation")
                        )
                    }
                }

                QrCodeView(
                    content = qrContent,
                    size = 210.dp,
                    description = "QR Code CashPointF Cloud",
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ID Kaonty: $normalizedId",
                            style = MonoIdStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when (selectedTab) {
                                0 -> "Scan-o raha hisintona ny CashPointF Cloud APK farany."
                                1 -> "Scan-o raha hangataka lisansa ho an'ny $normalizedId (${selectedPlan.chipLabel})."
                                else -> "Rohy fampidirana lisansa mivantana."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(ClipboardManager::class.java)
                            cb?.setPrimaryClip(ClipData.newPlainText("CashPointF Link", shareText))
                            onNotice("Nadika ny rohy sy ID!")
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_copy_link_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Adikao", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Zarao ny rohy CashPointF Cloud"))
                            }.onFailure {
                                onNotice("Tsy nahomby ny fizarana rohy.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("qr_share_link_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Zarao", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Hikatona")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LicenseKeyDialog(
    accountId: String,
    gmail: String,
    isBusy: Boolean,
    onActivate: (rawInput: String, onResult: (Result<LicenseRecord>) -> Unit) -> Unit,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val normalizedId = LicenseManager.normalizeAccountId(accountId).ifBlank { "---" }
    var selectedPlan by remember { mutableStateOf(LicensePlan.MONTH_1) }
    var keyInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Text(
                text = "Hampiditra Lakile Lisansa",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ID Kaonty (Gmail)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = normalizedId,
                            style = MonoIdStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { showQrDialog = true },
                        modifier = Modifier.testTag("license_dialog_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = "QR Code",
                            tint = EmeraldDeep
                        )
                    }
                    IconButton(
                        onClick = {
                            if (normalizedId != "---") {
                                val cb = context.getSystemService(ClipboardManager::class.java)
                                cb?.setPrimaryClip(ClipData.newPlainText("CashPointF ID", normalizedId))
                                onNotice("Nadika ny ID: $normalizedId")
                            }
                        },
                        modifier = Modifier.testTag("license_dialog_copy_id_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Adikao ny ID",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LicensePlan.entries.forEach { plan ->
                        val selected = selectedPlan == plan
                        FilterChip(
                            selected = selected,
                            onClick = { selectedPlan = plan },
                            label = { Text(plan.chipLabel, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFFF3E0),
                                selectedLabelColor = Color(0xFF92400E),
                            ),
                            modifier = Modifier.testTag("license_plan_chip_${plan.code}")
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val url = LicenseManager.buildWhatsAppRequestUrl(
                            accountId = normalizedId,
                            gmail = gmail,
                            plan = selectedPlan,
                        )
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            onNotice("Tsy hita ny WhatsApp. Laharana: 0331602733")
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("license_request_whatsapp_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Hangataka amin'ny WhatsApp (Lien)")
                }

                OutlinedButton(
                    onClick = {
                        val cb = context.getSystemService(ClipboardManager::class.java)
                        val clip = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clip.isBlank()) {
                            errorText = "Foana ny Presse-papier."
                        } else {
                            val extracted = LicenseManager.extractLicenseKey(clip)
                            keyInput = extracted ?: clip.trim()
                            errorText = null
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("license_paste_clipboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Apetaho avy amin'ny Presse-papier")
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = {
                        keyInput = it.take(600)
                        errorText = null
                    },
                    label = { Text("Lakile (CPF1. / CPF1-) na Lien") },
                    singleLine = false,
                    maxLines = 4,
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("license_key_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && keyInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                shape = RoundedCornerShape(50.dp),
                onClick = {
                    onActivate(keyInput) { result ->
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { err ->
                                errorText = err.localizedMessage ?: "Diso ny lakile lisansa."
                            }
                        )
                    }
                },
                modifier = Modifier.testTag("license_apply_button")
            ) {
                Text("Ampiasaina")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isBusy,
                onClick = onDismiss,
                modifier = Modifier.testTag("license_cancel_button")
            ) {
                Text("Aoka ihany")
            }
        }
    )

    if (showQrDialog) {
        LicenseQrDialog(
            accountId = normalizedId,
            gmail = gmail,
            selectedPlan = selectedPlan,
            activeLicenseKey = LicenseManager.extractLicenseKey(keyInput),
            onNotice = onNotice,
            onDismiss = { showQrDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LicenseExpiredGate(
    accountId: String,
    gmail: String,
    licenseStatus: LicenseStatus,
    isBusy: Boolean,
    onActivate: (rawInput: String, onResult: (Result<LicenseRecord>) -> Unit) -> Unit,
    onNotice: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val normalizedId = LicenseManager.normalizeAccountId(accountId).ifBlank { "---" }
    var selectedPlan by remember { mutableStateOf(LicensePlan.MONTH_1) }
    var keyInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showQrDialog by remember { mutableStateOf(false) }

    val headline = when (licenseStatus) {
        is LicenseStatus.TrialExpired -> "Tapitra ny andrana 10 andro"
        is LicenseStatus.Expired -> "Tapitra ny lisansa"
        else -> "Ilaina ny lisansa"
    }
    val subline = when (licenseStatus) {
        is LicenseStatus.TrialExpired -> "Tapitra tamin'ny ${licenseStatus.expiredText}. Ampidiro ny lakile lisansa hanohizana (voatahiry tsara ny angonanao rehetra)."
        is LicenseStatus.Expired -> "Tapitra tamin'ny ${licenseStatus.expiredText}. Havaozy ny lisansa amin'ny WhatsApp na ampidiro lakile vaovao."
        else -> "Ampidiro ny lakile lisansa mifamatotra amin'ny Gmail-nao."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ID Kaonty (Gmail)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = normalizedId,
                                style = MonoIdStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { showQrDialog = true }) {
                            Icon(Icons.Filled.QrCode2, contentDescription = "QR Code", tint = EmeraldDeep)
                        }
                        IconButton(
                            onClick = {
                                if (normalizedId != "---") {
                                    val cb = context.getSystemService(ClipboardManager::class.java)
                                    cb?.setPrimaryClip(ClipData.newPlainText("CashPointF ID", normalizedId))
                                    onNotice("Nadika ny ID: $normalizedId")
                                }
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Adikao ny ID")
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LicensePlan.entries.forEach { plan ->
                        FilterChip(
                            selected = selectedPlan == plan,
                            onClick = { selectedPlan = plan },
                            label = { Text(plan.chipLabel, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFFFF3E0),
                                selectedLabelColor = Color(0xFF92400E),
                            ),
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        val url = LicenseManager.buildWhatsAppRequestUrl(normalizedId, gmail, selectedPlan)
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }.onFailure {
                            onNotice("Tsy hita ny WhatsApp. Laharana: 0331602733")
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gate_whatsapp_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Hangataka amin'ny WhatsApp (Lien)")
                }

                OutlinedButton(
                    onClick = {
                        val cb = context.getSystemService(ClipboardManager::class.java)
                        val clip = cb?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clip.isBlank()) {
                            errorText = "Foana ny Presse-papier."
                        } else {
                            keyInput = LicenseManager.extractLicenseKey(clip) ?: clip.trim()
                            errorText = null
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apetaho avy amin'ny Presse-papier")
                }

                OutlinedTextField(
                    value = keyInput,
                    onValueChange = {
                        keyInput = it.take(600)
                        errorText = null
                    },
                    label = { Text("Lakile (CPF1. / CPF1-) na Lien") },
                    singleLine = false,
                    maxLines = 4,
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gate_license_key_input"),
                )

                Button(
                    enabled = !isBusy && keyInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                    shape = RoundedCornerShape(50.dp),
                    onClick = {
                        onActivate(keyInput) { result ->
                            result.onFailure { err ->
                                errorText = err.localizedMessage ?: "Diso ny lakile lisansa."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("gate_license_apply_button"),
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ampiasaina")
                }

                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("gate_sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Hivoaka / Hanova Gmail")
                }
            }
        }
    }

    if (showQrDialog) {
        LicenseQrDialog(
            accountId = normalizedId,
            gmail = gmail,
            selectedPlan = selectedPlan,
            activeLicenseKey = LicenseManager.extractLicenseKey(keyInput),
            onNotice = onNotice,
            onDismiss = { showQrDialog = false },
        )
    }
}
