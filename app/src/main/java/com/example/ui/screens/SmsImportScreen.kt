package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CashOperator
import com.example.data.CashTransaction
import com.example.data.ParsedSmsTransaction
import com.example.data.SmsParser
import com.example.data.SmsReader
import com.example.data.TariffConfig
import com.example.data.TariffTables
import com.example.ui.components.OperatorBadge
import com.example.ui.components.formatAriary
import com.example.ui.theme.MonoAmountSmall
import com.example.ui.theme.NegativeRed
import com.example.ui.theme.PositiveGreen
import kotlinx.coroutines.launch

private enum class SmsDaysRange(val label: String, val days: Int?) {
    TODAY("Anio", 1),
    WEEK("7 andro", 7),
    MONTH("30 andro", 30),
    ALL("Rehetra", null),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmsImportScreen(
    existingTransactions: List<CashTransaction>,
    tariffConfig: TariffConfig,
    isBusy: Boolean,
    startWithPasteExpanded: Boolean = false,
    onImportSelected: (List<ParsedSmsTransaction>) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    var selectedRange by remember { mutableStateOf(SmsDaysRange.MONTH) }
    var selectedOp by remember { mutableStateOf<CashOperator?>(null) }
    var onlyNeedsReview by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var scanProgressText by remember { mutableStateOf("") }
    var scanError by remember { mutableStateOf<String?>(null) }
    var scannedItems by remember { mutableStateOf<List<ParsedSmsTransaction>>(emptyList()) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    var showPasteBox by remember(startWithPasteExpanded) { mutableStateOf(startWithPasteExpanded) }
    var pasteText by remember { mutableStateOf("") }
    var pasteMessage by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<ParsedSmsTransaction?>(null) }

    val existingRefs = remember(existingTransactions) {
        existingTransactions.mapNotNull { it.smsRef?.trim()?.uppercase()?.takeIf(String::isNotEmpty) }.toSet()
    }

    fun isAlreadySaved(item: ParsedSmsTransaction): Boolean {
        val ref = item.smsRef.trim().uppercase()
        return ref.isNotEmpty() && ref in existingRefs
    }

    fun runScan(range: SmsDaysRange) {
        if (!hasPermission) return
        scope.launch {
            scanning = true
            scanProgressText = "Mamaky SMS..."
            scanError = null
            val res = SmsReader.readInboxTransactions(
                context = context,
                sinceDays = range.days,
                maxMessages = 2500,
                onProgress = { _, found ->
                    scanProgressText = "Mamaky SMS... ($found hita)"
                }
            )
            scanning = false
            res.fold(
                onSuccess = { list ->
                    scannedItems = list
                    selectedKeys = list
                        .filterNot { isAlreadySaved(it) }
                        .map { it.uniqueKey }
                        .toSet()
                },
                onFailure = { err ->
                    scanError = err.localizedMessage ?: "Tsy afaka namaky SMS."
                }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.READ_SMS] == true
        hasPermission = granted
        if (granted) {
            permissionDeniedOnce = false
            runScan(selectedRange)
        } else {
            permissionDeniedOnce = true
        }
    }

    LaunchedEffect(hasPermission, selectedRange) {
        if (hasPermission) {
            runScan(selectedRange)
        }
    }

    val visibleItems = remember(scannedItems, selectedOp, onlyNeedsReview) {
        scannedItems.filter {
            (selectedOp == null || it.operator == selectedOp) &&
                (!onlyNeedsReview || it.needsFraisReview)
        }
    }
    val newSelectedItems = remember(visibleItems, selectedKeys, existingRefs) {
        visibleItems.filter { it.uniqueKey in selectedKeys && !isAlreadySaved(it) }
    }
    val reviewCount = remember(scannedItems, existingRefs) {
        scannedItems.count { it.needsFraisReview && !isAlreadySaved(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hamaky SMS") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("sms_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Hiverina")
                    }
                },
                actions = {
                    if (hasPermission) {
                        IconButton(
                            onClick = { runScan(selectedRange) },
                            enabled = !scanning,
                            modifier = Modifier.testTag("sms_refresh_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Havaozy ny SMS")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (newSelectedItems.isNotEmpty()) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${newSelectedItems.size} SMS vaovao voafidy",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val pendingSel = newSelectedItems.count { it.needsFraisReview }
                            Text(
                                text = if (pendingSel > 0) "$pendingSel mila ahitsy sarany (tsindrio ny penina)"
                                else "Tehirizo ao amin'ny cloud",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (pendingSel > 0) Color(0xFFB45309)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onImportSelected(newSelectedItems) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sms_import_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Hampiditra")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Permission prompt card if not granted
            if (!hasPermission) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Sms,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Alalana hamaky SMS",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Hamaky MVola, Orange, Airtel, Fahana & Faktiora ho azy",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (permissionDeniedOnce) {
                                Text(
                                    text = "Raha nosakanana ny alalana dia sokafy Settings → Apps → CashPointF Cloud → Permissions → SMS → Allow.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_SMS,
                                            Manifest.permission.RECEIVE_SMS,
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("sms_grant_permission_button")
                            ) {
                                Text("Omeo alalana hamaky SMS")
                            }
                        }
                    }
                }
            }

            // Paste SMS manual parser card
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPasteBox = !showPasteBox },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Coller SMS (natao kopia)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(onClick = { showPasteBox = !showPasteBox }) {
                                Text(if (showPasteBox) "Hidio" else "Sokafy")
                            }
                        }

                        AnimatedVisibility(visible = showPasteBox) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = pasteText,
                                    onValueChange = {
                                        pasteText = it
                                        pasteMessage = null
                                    },
                                    label = { Text("Apetaho eto ny SMS (MVola, Orange, Airtel, JIRAMA)") },
                                    minLines = 3,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("sms_paste_input")
                                )
                                pasteMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val parsed = SmsParser.parse("", pasteText)
                                        if (parsed == null) {
                                            pasteMessage = "Tsy fantatra ny endrik'io SMS io. Hamarino fa feno ny hafatra."
                                        } else {
                                            scannedItems = listOf(parsed) + scannedItems.filterNot { it.uniqueKey == parsed.uniqueKey }
                                            if (!isAlreadySaved(parsed)) {
                                                selectedKeys = selectedKeys + parsed.uniqueKey
                                            }
                                            pasteText = ""
                                            pasteMessage = if (parsed.needsFraisReview) {
                                                "Voavaky: ${parsed.directionLabel} — ahitsio ny sarany vao tehirizina!"
                                            } else {
                                                "Voavaky: ${parsed.directionLabel} — ${formatAriary(parsed.amount)}"
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("sms_parse_paste_button")
                                ) {
                                    Text("Vakio ity SMS ity")
                                }
                            }
                        }
                    }
                }
            }

            // Date range filter chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SmsDaysRange.entries) { range ->
                        FilterChip(
                            selected = selectedRange == range,
                            onClick = { selectedRange = range },
                            label = { Text(range.label) },
                            modifier = Modifier.testTag("sms_range_${range.name.lowercase()}")
                        )
                    }
                }
            }

            // Operator + Needs Review filter chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedOp == null && !onlyNeedsReview,
                            onClick = {
                                selectedOp = null
                                onlyNeedsReview = false
                            },
                            label = { Text("Rehetra") }
                        )
                    }
                    if (reviewCount > 0) {
                        item {
                            FilterChip(
                                selected = onlyNeedsReview,
                                onClick = { onlyNeedsReview = !onlyNeedsReview },
                                label = { Text("Mila ahitsy ($reviewCount)") },
                                modifier = Modifier.testTag("sms_filter_needs_review")
                            )
                        }
                    }
                    items(listOf(CashOperator.MVOLA, CashOperator.ORANGE, CashOperator.AIRTEL)) { op ->
                        FilterChip(
                            selected = selectedOp == op,
                            onClick = { selectedOp = if (selectedOp == op) null else op },
                            label = { Text(op.label) }
                        )
                    }
                }
            }

            // Select All / Summary row
            if (visibleItems.isNotEmpty()) {
                item {
                    val newCount = visibleItems.count { !isAlreadySaved(it) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${visibleItems.size} SMS hita ($newCount vaovao)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (newCount > 0) {
                            TextButton(
                                onClick = {
                                    val newKeys = visibleItems.filterNot { isAlreadySaved(it) }.map { it.uniqueKey }.toSet()
                                    val allSelected = newKeys.all { it in selectedKeys }
                                    selectedKeys = if (allSelected) selectedKeys - newKeys else selectedKeys + newKeys
                                }
                            ) {
                                val allSelected = visibleItems.filterNot { isAlreadySaved(it) }.all { it.uniqueKey in selectedKeys }
                                Text(if (allSelected) "Esory daholo" else "Fidio daholo")
                            }
                        }
                    }
                }
            }

            scanError?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (scanning) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(scanProgressText.ifBlank { "Mamaky SMS..." }, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else if (visibleItems.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sms,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (hasPermission) "Tsy misy SMS fifanakalozana hita" else "Mila alalana hamaky SMS aloha",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (hasPermission) "Andramo ny safidy « Rehetra » na apetaho ny SMS natao kopia."
                                else "Tsindrio « Omeo alalana hamaky SMS » eo ambony na ampidiro amin'ny kopia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(visibleItems, key = { it.uniqueKey }) { item ->
                    val saved = isAlreadySaved(item)
                    val checked = !saved && item.uniqueKey in selectedKeys
                    ParsedSmsRowCard(
                        item = item,
                        alreadySaved = saved,
                        checked = checked,
                        onEditFrais = { editingItem = item },
                        onToggle = {
                            if (!saved) {
                                selectedKeys = if (checked) {
                                    selectedKeys - item.uniqueKey
                                } else {
                                    selectedKeys + item.uniqueKey
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    editingItem?.let { current ->
        var fraisText by remember(current.uniqueKey) { mutableStateOf(current.frais.toString()) }
        var commText by remember(current.uniqueKey) { mutableStateOf(current.commission.toString()) }
        val previewFrais = fraisText.toLongOrNull() ?: 0L
        val previewComm = commText.toLongOrNull() ?: 0L
        val previewProfit = TariffTables.computeInternalProfit(
            operator = current.operator,
            txType = current.txType,
            amount = current.amount,
            commissionOrBonus = previewComm,
            frais = previewFrais,
            tariffConfig = tariffConfig,
        )

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text("Ahitsy ny Sarany (Frais)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${current.directionLabel} · ${formatAriary(current.amount)}\n${current.customerRef}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = fraisText,
                        onValueChange = { fraisText = it.filter(Char::isDigit).take(8) },
                        label = { Text("Sarany / Frais (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_edit_frais_input")
                    )
                    OutlinedTextField(
                        value = commText,
                        onValueChange = { commText = it.filter(Char::isDigit).take(8) },
                        label = { Text("Vaomiera / Bonus (Ar)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sms_edit_commission_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tombony kajy:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatAriary(previewProfit),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = current.copy(
                            frais = previewFrais,
                            commission = previewComm,
                            needsFraisReview = false,
                        )
                        scannedItems = scannedItems.map {
                            if (it.uniqueKey == current.uniqueKey) updated else it
                        }
                        if (!isAlreadySaved(updated)) {
                            selectedKeys = selectedKeys + updated.uniqueKey
                        }
                        editingItem = null
                    },
                    modifier = Modifier.testTag("sms_edit_frais_save_button")
                ) {
                    Text("Vita & Tehirizo")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) {
                    Text("Aoka ihany")
                }
            }
        )
    }
}

@Composable
private fun ParsedSmsRowCard(
    item: ParsedSmsTransaction,
    alreadySaved: Boolean,
    checked: Boolean,
    onEditFrais: () -> Unit,
    onToggle: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (alreadySaved) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (checked) 1.5.dp else 1.dp,
            color = when {
                item.needsFraisReview && !alreadySaved -> Color(0xFFD97706)
                checked -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !alreadySaved, onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (alreadySaved) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Efa voatahiry",
                        tint = PositiveGreen
                    )
                }
            } else {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggle() }
                )
            }

            OperatorBadge(operator = item.operator)
            Spacer(Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.directionLabel} · ${item.smsTime}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.customerRef,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    add(item.dateKey)
                    if (item.smsRef.isNotBlank()) add("Ref: ${item.smsRef}")
                    item.balanceAfter?.let { add("Ambimbola: ${formatAriary(it)}") }
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Clear status badge: Vita / Ahitsy sarany / Sarany X Ar
                Spacer(Modifier.height(3.dp))
                when {
                    alreadySaved -> {
                        Text(
                            text = "Efa voatahiry",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = PositiveGreen
                        )
                    }
                    item.needsFraisReview -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFFFEF3C7)
                        ) {
                            Text(
                                text = "Ahitsy sarany",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFFB45309),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    item.frais > 0L -> {
                        Text(
                            text = "Sarany: ${formatAriary(item.frais)} · Vita",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = PositiveGreen
                        )
                    }
                    else -> {
                        Text(
                            text = "Vita",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = PositiveGreen
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatAriary(if (item.isCashIn) item.amount else -item.amount, showSign = true),
                    style = MonoAmountSmall,
                    color = if (item.isCashIn) PositiveGreen else NegativeRed
                )
                if (item.commission > 0L) {
                    Text(
                        text = "+${formatAriary(item.commission)} vaom.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (!alreadySaved) {
                    IconButton(
                        onClick = onEditFrais,
                        modifier = Modifier.testTag("sms_edit_frais_btn_${item.uniqueKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Ahitsy sarany",
                            tint = if (item.needsFraisReview) Color(0xFFB45309) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
