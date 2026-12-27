package com.tsenakely.keygen

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import kotlinx.coroutines.launch

private val KeygenColors =
  lightColorScheme(
    primary = Color(0xFF06986B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF034B35),
    secondary = Color(0xFF0F766E),
    background = Color(0xFFF3FBF7),
    surface = Color.White,
    surfaceContainerLow = Color(0xFFF8FCFA),
    onSurface = Color(0xFF0F241A),
    onSurfaceVariant = Color(0xFF4B6358),
    outlineVariant = Color(0xFFD5E7DD),
    error = Color(0xFFDC2626),
  )

enum class KeygenPlan(val code: String, val labelMg: String, val subtitleMg: String) {
  ONE_MONTH("1V", "1 Volana", "30 andro"),
  THREE_MONTHS("3V", "3 Volana", "90 andro"),
  ONE_YEAR("1T", "1 Taona", "365 andro"),
  LIFETIME("MK", "Mandrakizay", "Tsy tapitra"),
}

data class GeneratedKeyRecord(
  val key: String,
  val plan: KeygenPlan,
  val maxUses: Int,
  val targetIdLabel: String,
)

private object KeygenCrypto {
  private const val SECRET_SALT = "TSENAKELY2026"
  private const val MULTI3_TARGET = "MULTI3"
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val rng = SecureRandom()

  fun normalizeDeviceId(raw: String): String =
    raw.trim().uppercase(Locale.US).filter { it.isLetterOrDigit() }

  fun computeSignature(tierAndUses: String, targetId: String, nonce: String): String {
    val payload =
      "TSN-KEY-V3:${tierAndUses.uppercase(Locale.US)}:${targetId.uppercase(Locale.US)}:${nonce.uppercase(Locale.US)}:$SECRET_SALT"
    val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02X".format(it) }.take(6)
  }

  fun generate(plan: KeygenPlan, maxUses: Int, rawDeviceId: String): GeneratedKeyRecord {
    val uses = if (maxUses >= 3) 3 else 1
    val cleanId = normalizeDeviceId(rawDeviceId)
    val target =
      if (cleanId.isNotBlank()) cleanId
      else {
        require(uses >= 3) { "Mila ID Mpanjifa ny kaody indray ampiasaina (1)" }
        MULTI3_TARGET
      }
    val nonce =
      buildString(4) {
        repeat(4) { append(ALPHABET[rng.nextInt(ALPHABET.length)]) }
      }
    val tierAndUses = "${plan.code}$uses"
    val sig = computeSignature(tierAndUses, target, nonce)
    return GeneratedKeyRecord(
      key = "TSN-$tierAndUses-$nonce-$sig",
      plan = plan,
      maxUses = uses,
      targetIdLabel = if (cleanId.isNotBlank()) cleanId else "Fitaovana 3 (Rehetra)",
    )
  }

  fun verify(rawKey: String, rawDeviceId: String): String {
    val clean = rawKey.trim().uppercase(Locale.US)
    val parts = clean.split("-")
    if (parts.size != 4 || parts[0] != "TSN" || parts[1].length != 3 || parts[2].length != 4) {
      return "Endrika tsy mety (TSN-XXXX-XXXX-XXXXXX)"
    }
    val tierCode = parts[1].substring(0, 2)
    val usesChar = parts[1][2]
    val plan = KeygenPlan.entries.firstOrNull { it.code == tierCode }
      ?: return "Tolotra tsy fantatra"
    if (usesChar != '1' && usesChar != '3') return "Isan'ny fampiasana tsy mety"

    val cleanId = normalizeDeviceId(rawDeviceId)
    val matchDevice = cleanId.isNotBlank() && parts[3] == computeSignature(parts[1], cleanId, parts[2])
    val matchMulti = usesChar == '3' && parts[3] == computeSignature(parts[1], MULTI3_TARGET, parts[2])
    val usesTxt = if (usesChar == '3') "Azo ampiasaina 3" else "Indray ampiasaina"

    return when {
      matchDevice -> "MANANKERY: ${plan.labelMg} • $usesTxt • ID: $cleanId"
      matchMulti -> "MANANKERY: ${plan.labelMg} • Fitaovana 3 (Rehetra)"
      cleanId.isBlank() && usesChar == '1' -> "Ampidiro ny ID Mpanjifa hanamarinana ity kaody ity"
      else -> "Kaody diso na tsy mifanaraka amin'io ID Mpanjifa io"
    }
  }
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MaterialTheme(colorScheme = KeygenColors) {
        KeygenScreen()
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeygenScreen() {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val snackbarHostState = remember { SnackbarHostState() }

  var customerId by remember { mutableStateOf("") }
  var selectedPlan by remember { mutableStateOf(KeygenPlan.ONE_MONTH) }
  var selectedUses by remember { mutableIntStateOf(1) }
  var keyCount by remember { mutableIntStateOf(1) }
  val generatedKeys = remember { mutableStateListOf<GeneratedKeyRecord>() }

  var verifyKeyInput by remember { mutableStateOf("") }
  var verifyIdInput by remember { mutableStateOf("") }

  fun showToast(msg: String) {
    scope.launch { snackbarHostState.showSnackbar(msg) }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Header banner
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = MaterialTheme.colorScheme.primary,
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = Color(0xFFFDE047),
                modifier = Modifier.size(28.dp),
              )
              Text(
                text = "Tsenakely Keygen",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
            }
            Text(
              text = "Mpamorona kaody lisansa 100% Offline • Tsy mila internet",
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.9f),
            )
          }
        }

        // Generator card
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Text(
              text = "1. ID Mpanjifa (Avy amin'ny findain'ny mpanjifa)",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
              value = customerId,
              onValueChange = { customerId = KeygenCrypto.normalizeDeviceId(it).take(10) },
              label = {
                Text(
                  if (selectedUses == 1) "ID Mpanjifa * (Ohatra: K7M9P2)"
                  else "ID Mpanjifa (tsy voatery raha 3 fitaovana)"
                )
              },
              singleLine = true,
              trailingIcon = {
                TextButton(
                  onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    val clean = KeygenCrypto.normalizeDeviceId(clip).take(10)
                    if (clean.isNotBlank()) {
                      customerId = clean
                    } else {
                      showToast("Tsy misy ID ao amin'ny presse-papier")
                    }
                  }
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Apetaka ID",
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Apetaka")
                }
              },
              modifier = Modifier.fillMaxWidth(),
            )

            Text(
              text = "2. Safidio ny Tolotra",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )

            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KeygenPlan.entries.forEach { plan ->
                FilterChip(
                  selected = selectedPlan == plan,
                  onClick = { selectedPlan = plan },
                  label = { Text("${plan.labelMg} (${plan.subtitleMg})") },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
              }
            }

            Text(
              text = "3. Isan'ny Fampiasana",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = selectedUses == 1,
                onClick = { selectedUses = 1 },
                label = { Text("1 (Voahidy amin'ny ID)") },
                modifier = Modifier.weight(1f),
              )
              FilterChip(
                selected = selectedUses == 3,
                onClick = { selectedUses = 3 },
                label = { Text("3 (Azo ampiasaina 3)") },
                modifier = Modifier.weight(1f),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Isan'ny kaody:", style = MaterialTheme.typography.bodyMedium)
              listOf(1, 3, 5).forEach { cnt ->
                FilterChip(
                  selected = keyCount == cnt,
                  onClick = { keyCount = cnt },
                  label = { Text("$cnt") },
                )
              }
            }

            val canGenerate =
              selectedUses >= 3 || KeygenCrypto.normalizeDeviceId(customerId).isNotBlank()

            Button(
              onClick = {
                generatedKeys.clear()
                repeat(keyCount) {
                  generatedKeys.add(KeygenCrypto.generate(selectedPlan, selectedUses, customerId))
                }
              },
              enabled = canGenerate,
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
              modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
              Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Hamorona Kaody Lisansa")
            }

            if (!canGenerate) {
              Text(
                text = "Ampidiro aloha ny ID Mpanjifa raha hanao kaody indray ampiasaina (1).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }

        // Results
        if (generatedKeys.isNotEmpty()) {
          Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = "Kaody Voaforona (${generatedKeys.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              generatedKeys.forEach { rec ->
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = rec.key,
                      style = MaterialTheme.typography.titleLarge,
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = "${rec.plan.labelMg} • ${if (rec.maxUses >= 3) "Azo ampiasaina 3" else "Indray ampiasaina"} • ID: ${rec.targetIdLabel}",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedButton(
                        onClick = {
                          clipboard.setText(AnnotatedString(rec.key))
                          showToast("Nadika: ${rec.key}")
                        },
                        modifier = Modifier.weight(1f).height(44.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.ContentCopy,
                          contentDescription = null,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Adika")
                      }
                      Button(
                        onClick = {
                          val usesText =
                            if (rec.maxUses >= 3) "Azo ampiasaina 3" else "Indray ampiasaina"
                          val msg =
                            "Lisansa Tsenakely (${rec.plan.labelMg} - $usesText)\nID Mpanjifa: ${rec.targetIdLabel}\nKaody: ${rec.key}"
                          val waIntent =
                            Intent(
                              Intent.ACTION_VIEW,
                              Uri.parse("https://wa.me/?text=${Uri.encode(msg)}"),
                            )
                          try {
                            context.startActivity(waIntent)
                          } catch (_: Exception) {
                            val share =
                              Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, msg)
                              }
                            context.startActivity(Intent.createChooser(share, "Alefa ny kaody"))
                          }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f).height(44.dp),
                      ) {
                        Icon(
                          imageVector = Icons.AutoMirrored.Rounded.Chat,
                          contentDescription = null,
                          tint = Color.White,
                          modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Alefa", color = Color.White)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Offline verifier
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Fanamarinana Kaody",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            OutlinedTextField(
              value = verifyKeyInput,
              onValueChange = { verifyKeyInput = it.uppercase(Locale.US) },
              label = { Text("Kaody (TSN-...)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
              value = verifyIdInput,
              onValueChange = { verifyIdInput = KeygenCrypto.normalizeDeviceId(it).take(10) },
              label = { Text("ID Mpanjifa (raha voahidy amin'ny ID)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            if (verifyKeyInput.isNotBlank()) {
              val status = KeygenCrypto.verify(verifyKeyInput, verifyIdInput)
              val isValid = status.startsWith("MANANKERY")
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (isValid) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Text(
                  text = status,
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (isValid) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                )
              }
            }
          }
        }
      }
    }
  }
}
