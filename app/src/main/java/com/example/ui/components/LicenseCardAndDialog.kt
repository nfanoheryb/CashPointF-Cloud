package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    licenseRecord: LicenseRecord?,
    onOpenLicenseDialog: () -> Unit,
    onNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status = remember(licenseRecord) { LicenseManager.computeStatus(licenseRecord) }
    val normalizedId = LicenseManager.normalizeAccountId(accountId).ifBlank { "---" }

    val (iconTint, statusSummary, expiryLine) = when (status) {
        is LicenseStatus.Active -> Triple(
            PositiveGreen,
            "Lisansa mavitrika: ${status.record.planLabel} (${status.remainingText})",
            "Tapitra amin'ny: ${status.expiresText}",
        )
        is LicenseStatus.Expired -> Triple(
            MaterialTheme.colorScheme.error,
            "Tapitra ny lisansa (${status.record.planLabel})",
            "Tapitra tamin'ny: ${status.expiredText}",
        )
        LicenseStatus.TrialOrUnactivated -> Triple(
            EmeraldDeep,
            "Mode andrana (mifamatotra amin'ny Gmail)",
            "Mitambatra amin'ny kaonty Gmail rehefa voasoratra.",
        )
    }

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
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Lisansa & Hidiny Offline",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = statusSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status is LicenseStatus.Expired) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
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

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Text(
                text = "Hampiditra Lakile Lisansa",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        keyInput = it.take(200)
                        errorText = null
                    },
                    label = { Text("Lakile (CPF1-...) na Lien") },
                    singleLine = true,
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
}
