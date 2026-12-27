package com.example.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AppLockStore
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.MonoIdStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Suppress("DEPRECATION")
@Composable
fun AppLockGate(
    appLockStore: AppLockStore,
    onUnlocked: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enteredPin by remember { mutableStateOf("") }
    var isChecking by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val keyguardManager = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val deviceCredentialSupported = remember(keyguardManager) {
        keyguardManager?.isDeviceSecure == true
    }
    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onUnlocked()
        }
    }

    fun submitDigit(digit: String) {
        if (isChecking || enteredPin.length >= 4) return
        errorText = null
        val updated = enteredPin + digit
        enteredPin = updated
        if (updated.length == 4) {
            scope.launch {
                isChecking = true
                val ok = withContext(Dispatchers.Default) { appLockStore.verifyPin(updated) }
                isChecking = false
                if (ok) {
                    onUnlocked()
                } else {
                    enteredPin = ""
                    errorText = "Diso ny kaody. Andramo indray."
                }
            }
        }
    }

    fun launchDeviceUnlock() {
        val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
            "CashPointF Cloud",
            "Hamafiso amin'ny hidin'ny finday"
        )
        if (intent != null) {
            runCatching { deviceCredentialLauncher.launch(intent) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Hidiny Offline",
                    tint = EmeraldDeep,
                    modifier = Modifier.size(32.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "CashPointF Cloud",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ampidiro ny kaody hidiny (4 isa)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            // 4 PIN Dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { index ->
                    val filled = index < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                if (filled) EmeraldDeep else Color.Transparent
                            )
                            .border(
                                width = 2.dp,
                                color = if (errorText != null) MaterialTheme.colorScheme.error
                                else if (filled) EmeraldDeep
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                    )
                }
            }

            Box(modifier = Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                when {
                    isChecking -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    errorText != null -> Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            // Numeric Keypad
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { d ->
                            PinKeyButton(
                                label = d,
                                onClick = { submitDigit(d) },
                                tag = "pin_key_$d"
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (deviceCredentialSupported) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isChecking) { launchDeviceUnlock() }
                                .testTag("pin_device_unlock")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PhoneAndroid,
                                    contentDescription = "Vohay amin'ny hidin'ny finday",
                                    tint = EmeraldDeep,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.size(68.dp))
                    }

                    PinKeyButton(
                        label = "0",
                        onClick = { submitDigit("0") },
                        tag = "pin_key_0"
                    )

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isChecking && enteredPin.isNotEmpty()) {
                                errorText = null
                                enteredPin = enteredPin.dropLast(1)
                            }
                            .testTag("pin_backspace")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Fafao",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            TextButton(
                onClick = { showRecoveryDialog = true },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("pin_forgot_button")
            ) {
                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Adino ny kaody?")
            }
        }
    }

    if (showRecoveryDialog) {
        var codeInput by remember { mutableStateOf("") }
        var recoveryError by remember { mutableStateOf<String?>(null) }
        var verifying by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text("Kaody famonjena (Keygen)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ampidiro ilay kaody famonjena (ohatra: CPF-XXXX-XXXX) na sokafy amin'ny hidin'ny finday.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = it.uppercase().take(16)
                            recoveryError = null
                        },
                        label = { Text("Kaody famonjena") },
                        placeholder = { Text("CPF-XXXX-XXXX") },
                        textStyle = MonoIdStyle,
                        singleLine = true,
                        isError = recoveryError != null,
                        supportingText = recoveryError?.let { { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_code_input")
                    )
                    if (deviceCredentialSupported) {
                        OutlinedButton(
                            onClick = {
                                showRecoveryDialog = false
                                launchDeviceUnlock()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("recovery_device_unlock_button")
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hidim-pinday / Fingerprint")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !verifying && codeInput.length >= 8,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep),
                    onClick = {
                        scope.launch {
                            verifying = true
                            val ok = withContext(Dispatchers.Default) {
                                appLockStore.verifyRecoveryCode(codeInput)
                            }
                            verifying = false
                            if (ok) {
                                showRecoveryDialog = false
                                onUnlocked()
                            } else {
                                recoveryError = "Diso io kaody famonjena io."
                            }
                        }
                    },
                    modifier = Modifier.testTag("recovery_verify_button")
                ) {
                    Text("Vohay")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryDialog = false }) {
                    Text("Aoka ihany")
                }
            }
        )
    }
}

@Composable
private fun PinKeyButton(
    label: String,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
