package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import com.example.BuildConfig
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhonelinkOff
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AppLockStore
import com.example.data.CashTransaction
import com.example.data.DeviceSession
import com.example.data.ExportUtils
import com.example.data.LicenseRecord
import com.example.data.LicenseStatus
import com.example.data.TariffConfig
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.data.todayDateKey
import com.example.ui.components.LicenseKeyDialog
import com.example.ui.components.LicenseSettingsCard
import com.example.ui.components.formatDateTime
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.MonoIdStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SUPPORT_PHONE_DISPLAY = "0331602733"
private const val SUPPORT_PHONE_INTL = "+261331602733"
private const val SUPPORT_WHATSAPP_URL = "https://wa.me/261331602733"

@Composable
fun SettingsScreen(
    account: UserAccount?,
    currentDeviceId: String,
    activeDevicesState: UiState<List<DeviceSession>>,
    transactions: List<CashTransaction>,
    tariffConfig: TariffConfig,
    licenseStatus: LicenseStatus,
    isBusy: Boolean,
    onCopyIdNotice: (String) -> Unit,
    onActivateLicense: (rawKeyOrLink: String, onResult: (Result<LicenseRecord>) -> Unit) -> Unit,
    onUpdateShopAndOpenings: (
        shopName: String,
        openingCash: Long,
        openingMvola: Long,
        openingAirtel: Long,
        openingOrange: Long,
        onDone: () -> Unit,
    ) -> Unit,
    onChangePassword: (oldPass: String, newPass: String, confirmPass: String, onDone: () -> Unit) -> Unit,
    onDisconnectOtherDevice: (String) -> Unit,
    onOpenSmsImport: () -> Unit,
    onOpenTariffTable: () -> Unit,
    onRestoreBackupJson: (String) -> Unit,
    onClearCloudData: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appLockStore = remember(context) { AppLockStore(context) }
    var isPinLockEnabled by remember { mutableStateOf(appLockStore.isLockEnabled()) }
    var showEditShopDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var showClearCloudDialog by remember { mutableStateOf(false) }
    var generatedRecoveryCode by remember { mutableStateOf<String?>(null) }

    val devicesList = (activeDevicesState as? UiState.Success)?.data ?: emptyList()

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val json = ExportUtils.buildBackupJson(account, transactions, tariffConfig)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("Tsy afaka manoratra rakitra.")
                    }.isSuccess
                }
                onCopyIdNotice(
                    if (ok) "Voatahiry ny tahiry JSON!" else "Tsy voatahiry ny rakitra JSON."
                )
            }
        }
    }

    val openJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.bufferedReader(Charsets.UTF_8).readText()
                        }
                    }.getOrNull()
                }
                if (content.isNullOrBlank()) {
                    onCopyIdNotice("Tsy voavaky ny rakitra JSON.")
                } else {
                    onRestoreBackupJson(content)
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Paramètres & Tahiry",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Account & Linked ID Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account?.shopName ?: "CashPointF Cloud",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = account?.gmail ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Store,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "ID Kaonty mifamatotra cloud",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = account?.accountId ?: "---",
                                style = MonoIdStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                val id = account?.accountId.orEmpty()
                                if (id.isNotEmpty()) {
                                    val cb = context.getSystemService(ClipboardManager::class.java)
                                    cb?.setPrimaryClip(ClipData.newPlainText("CashPointF ID", id))
                                    onCopyIdNotice("Nadika ny ID: $id")
                                }
                            },
                            modifier = Modifier.testTag("copy_account_id_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Adikao ny ID",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showEditShopDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("edit_shop_button")
                        ) {
                            Text("Hanova solde")
                        }
                        OutlinedButton(
                            onClick = { showPasswordDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("change_password_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tenimiafina")
                        }
                    }
                }
            }
        }

        // 2-Device Limit Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Finday mifandray (${devicesList.size}/2)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Finday 2 ihany no mahazo miditra indray mandeha",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (devicesList.isEmpty()) {
                        Text(
                            text = "Tsy misy finday hita.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        devicesList.forEach { device ->
                            val isThisPhone = device.id == currentDeviceId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isThisPhone) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isThisPhone) "${device.deviceName} (Ity)" else device.deviceName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Farany nampiasaina: ${formatDateTime(device.lastSeenAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!isThisPhone) {
                                        IconButton(
                                            onClick = { onDisconnectOtherDevice(device.id) },
                                            modifier = Modifier.testTag("disconnect_device_${device.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PhonelinkOff,
                                                contentDescription = "Esory ity finday ity",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Rehefa misokatra ny finday fahatelo dia maty/mikatona ho azy ilay finday voalohany.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Gmail-linked License Card ("Lisansa & Hidiny Offline")
        item {
            LicenseSettingsCard(
                accountId = account?.accountId.orEmpty(),
                gmail = account?.gmail.orEmpty(),
                licenseStatus = licenseStatus,
                onOpenLicenseDialog = { showLicenseDialog = true },
                onNotice = onCopyIdNotice,
            )
        }

        // Tools Card (SMS & Tariff Tables)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tabilao sarany & Fitaovana",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onOpenSmsImport,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_open_sms_button")
                        ) {
                            Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hamaky SMS")
                        }
                        OutlinedButton(
                            onClick = onOpenTariffTable,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_open_tariff_button")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hanova Tarifa", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Hidiny & Fiarovana (Offline) — 4-digit PIN lock + CPF Recovery/Keygen Code
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = EmeraldDeep,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Hidiny & Fiarovana (Offline)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = if (isPinLockEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = if (isPinLockEnabled) "Mandeha" else "Tsy mandeha",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPinLockEnabled) EmeraldDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Hidio amin'ny kaody 4 isa ny CashPointF Cloud (miasa offline). Misokatra koa amin'ny kaody famonjena CPF na hidin'ny finday.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!isPinLockEnabled) {
                        Button(
                            onClick = { showPinSetupDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_enable_pin_lock_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Asio kaody hidiny (4 isa)")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showPinSetupDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_change_pin_button")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Hanova PIN", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val code = withContext(Dispatchers.Default) {
                                            appLockStore.regenerateRecoveryCode()
                                        }
                                        generatedRecoveryCode = code
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_new_recovery_code_button")
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Keygen", maxLines = 1)
                            }
                        }
                        TextButton(
                            onClick = { showDisablePinDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_disable_pin_button")
                        ) {
                            Icon(
                                Icons.Filled.LockOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Esory ny hidiny", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Tahiry & Famindrana Finday (CSV / JSON Backup & Restore)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Tahiry & Famindrana Finday",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Zarao CSV na tehirizo/ampidiro ny rakitra tahiry JSON (tsy mila alalana storage).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                saveJsonLauncher.launch("cashpointf_tahiry_${todayDateKey()}.json")
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_save_json_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tahirizo", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { ExportUtils.shareCsv(context, transactions, "CashPointF") },
                            enabled = transactions.isNotEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_share_csv_button")
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CSV", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = { openJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("backup_restore_json_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Hampiditra Tahiry (JSON)")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    OutlinedButton(
                        onClick = { showClearCloudDialog = true },
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_cloud_data_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Fafao ny tahiry ao amin'ny Gmail", maxLines = 1)
                    }
                }
            }
        }

        // Support Contact Card ("Antsoy mpikarakara 0331602733")
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Antsoy mpikarakara",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$SUPPORT_PHONE_DISPLAY  ·  WhatsApp: $SUPPORT_PHONE_INTL",
                        style = MonoIdStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(SUPPORT_WHATSAPP_URL))
                                    )
                                }.onFailure {
                                    onCopyIdNotice("Tsy hita ny WhatsApp. Laharana: $SUPPORT_PHONE_DISPLAY")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("support_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$SUPPORT_PHONE_INTL"))
                                    )
                                }.onFailure {
                                    onCopyIdNotice("Laharana: $SUPPORT_PHONE_DISPLAY")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("support_call_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Antsoy")
                        }
                    }
                }
            }
        }

        // Sign Out Button
        item {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Hivoaka amin'ity finday ity", style = MaterialTheme.typography.titleMedium)
            }
        }

        // Version Footer
        item {
            Text(
                text = "CashPointF Cloud • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .testTag("app_version_label"),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }

    if (showClearCloudDialog) {
        AlertDialog(
            onDismissRequest = { showClearCloudDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteSweep,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Hamafa ny tahiry ao amin'ny Gmail?") },
            text = {
                Text(
                    "Hofafana tanteraka ny fifanakalozana (${transactions.size}) sy ny famaranana rehetra ao amin'ny kaonty ${account?.gmail.orEmpty().ifBlank { "Gmail" }}.\n\n" +
                        "Tsy voafafa ny ID, tenimiafina, tarifa ary lisansa. Soso-kevitra: tehirizo JSON aloha raha mbola ilaina."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCloudDialog = false
                        onClearCloudData()
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_cloud_data_button")
                ) {
                    Text("Fafao avokoa")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearCloudDialog = false },
                    modifier = Modifier.testTag("cancel_clear_cloud_data_button")
                ) {
                    Text("Aoka ihany")
                }
            }
        )
    }

    if (showEditShopDialog && account != null) {
        var shop by remember { mutableStateOf(account.shopName) }
        var cash by remember { mutableStateOf(account.openingCash.toString()) }
        var mvola by remember { mutableStateOf(account.openingMvola.toString()) }
        var orange by remember { mutableStateOf(account.openingOrange.toString()) }
        var airtel by remember { mutableStateOf(account.openingAirtel.toString()) }

        AlertDialog(
            onDismissRequest = { showEditShopDialog = false },
            title = { Text("Hanova Cash Point & Solde") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shop,
                        onValueChange = { shop = it.take(80) },
                        label = { Text("Anaran'ny Cash Point") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cash,
                        onValueChange = { cash = it.filter(Char::isDigit).take(10) },
                        label = { Text("Cash fanombohana (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mvola,
                        onValueChange = { mvola = it.filter(Char::isDigit).take(10) },
                        label = { Text("MVola fanombohana (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = orange,
                        onValueChange = { orange = it.filter(Char::isDigit).take(10) },
                        label = { Text("Orange fanombohana (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = airtel,
                        onValueChange = { airtel = it.filter(Char::isDigit).take(10) },
                        label = { Text("Airtel fanombohana (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isBusy,
                    onClick = {
                        onUpdateShopAndOpenings(
                            shop,
                            cash.toLongOrNull() ?: 0L,
                            mvola.toLongOrNull() ?: 0L,
                            airtel.toLongOrNull() ?: 0L,
                            orange.toLongOrNull() ?: 0L,
                        ) { showEditShopDialog = false }
                    }
                ) { Text("Tehirizo") }
            },
            dismissButton = {
                TextButton(onClick = { showEditShopDialog = false }) { Text("Aoka ihany") }
            }
        )
    }

    if (showPasswordDialog) {
        var oldPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confirmPass by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Hanova tenimiafina") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oldPass,
                        onValueChange = { oldPass = it },
                        label = { Text("Tenimiafina taloha") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it },
                        label = { Text("Vaovao (farafahakeliny 6)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it },
                        label = { Text("Hamafiso ny vaovao") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isBusy,
                    onClick = {
                        onChangePassword(oldPass, newPass, confirmPass) {
                            showPasswordDialog = false
                        }
                    }
                ) { Text("Ovao") }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) { Text("Aoka ihany") }
            }
        )
    }

    if (showPinSetupDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text(if (isPinLockEnabled) "Hanova kaody hidiny (4 isa)" else "Asio kaody hidiny (4 isa)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Rehefa voatahiry dia hisy kaody famonjena CPF (Keygen) avoaka indray mandeha ho fitahirizana.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it.filter(Char::isDigit).take(4)
                            pinError = null
                        },
                        label = { Text("Kaody hidiny (4 isa)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_setup_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            confirmPin = it.filter(Char::isDigit).take(4)
                            pinError = null
                        },
                        label = { Text("Hamafiso ny kaody (4 isa)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = pinError != null,
                        supportingText = pinError?.let { { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_setup_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                    onClick = {
                        when {
                            newPin.length != 4 -> pinError = "Isa 4 no ilaina."
                            newPin != confirmPin -> pinError = "Tsy mitovy ireo kaody roa."
                            else -> {
                                scope.launch {
                                    val code = withContext(Dispatchers.Default) {
                                        appLockStore.enableOrUpdatePin(newPin)
                                    }
                                    isPinLockEnabled = true
                                    showPinSetupDialog = false
                                    generatedRecoveryCode = code
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("pin_setup_save_button")
                ) {
                    Text("Tehirizo")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) { Text("Aoka ihany") }
            }
        )
    }

    if (showDisablePinDialog) {
        var currentPinOrKey by remember { mutableStateOf("") }
        var disableError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showDisablePinDialog = false },
            title = { Text("Esory ny hidiny") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ampidiro ny kaody PIN (4 isa) na kaody famonjena CPF hanesorana ny hidiny.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = currentPinOrKey,
                        onValueChange = {
                            currentPinOrKey = it.take(16)
                            disableError = null
                        },
                        label = { Text("PIN na Kaody famonjena") },
                        singleLine = true,
                        isError = disableError != null,
                        supportingText = disableError?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.Default) {
                                appLockStore.verifyPin(currentPinOrKey) ||
                                    appLockStore.verifyRecoveryCode(currentPinOrKey)
                            }
                            if (ok) {
                                appLockStore.disableLock()
                                isPinLockEnabled = false
                                showDisablePinDialog = false
                                onCopyIdNotice("Nesorina ny hidin'ny app.")
                            } else {
                                disableError = "Diso ny PIN na ny kaody famonjena."
                            }
                        }
                    }
                ) {
                    Text("Esory")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisablePinDialog = false }) { Text("Aoka ihany") }
            }
        )
    }

    val recoveryToDisplay = generatedRecoveryCode
    if (recoveryToDisplay != null) {
        AlertDialog(
            onDismissRequest = { generatedRecoveryCode = null },
            title = { Text("Kaody famonjena (Keygen)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Tehirizo tsara ity kaody ity! Ampiasaina raha adino ny kaody hidiny 4 isa (miasa offline).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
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
                                text = recoveryToDisplay,
                                style = MonoIdStyle.copy(fontWeight = FontWeight.Bold),
                                color = EmeraldDeep
                            )
                            IconButton(
                                onClick = {
                                    val cb = context.getSystemService(ClipboardManager::class.java)
                                    cb?.setPrimaryClip(ClipData.newPlainText("CPF Recovery", recoveryToDisplay))
                                    onCopyIdNotice("Nadika ny kaody famonjena: $recoveryToDisplay")
                                },
                                modifier = Modifier.testTag("copy_recovery_code_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Adikao", tint = EmeraldDeep)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { generatedRecoveryCode = null },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep)
                ) {
                    Text("Voatahiry")
                }
            }
        )
    }

    if (showLicenseDialog) {
        LicenseKeyDialog(
            accountId = account?.accountId.orEmpty(),
            gmail = account?.gmail.orEmpty(),
            isBusy = isBusy,
            onActivate = onActivateLicense,
            onNotice = onCopyIdNotice,
            onDismiss = { showLicenseDialog = false },
        )
    }
}
