package com.example.data

import android.content.Context
import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class LicensePlan(
    val code: String,
    val chipLabel: String,
    val displayLabel: String,
    val durationDays: Int?,
) {
    MONTH_1("1M", "1 Volana", "1 Volana (30 andro)", 30),
    MONTH_3("3M", "3 Volana", "3 Volana (90 andro)", 90),
    MONTH_6("6M", "6 Volana", "6 Volana (180 andro)", 180),
    YEAR_1("1Y", "1 Taona", "1 Taona (365 andro)", 365),
    LIFETIME("LT", "Mandrakizay", "Mandrakizay", null);

    companion object {
        fun fromCode(code: String): LicensePlan? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
    }
}

@Keep
@IgnoreExtraProperties
data class LicenseRecord(
    val userId: String = "",
    val accountId: String = "",
    val licenseKey: String = "",
    val planCode: String = "",
    val planLabel: String = "",
    val activatedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val permanent: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

sealed interface LicenseStatus {
    data class TrialActive(
        val trialExpiresAtMs: Long,
        val remainingText: String,
        val expiresText: String,
    ) : LicenseStatus

    data class TrialExpired(
        val trialExpiredAtMs: Long,
        val expiredText: String,
    ) : LicenseStatus

    data class Active(
        val record: LicenseRecord,
        val remainingText: String,
        val expiresText: String,
    ) : LicenseStatus

    data class Expired(
        val record: LicenseRecord,
        val expiredText: String,
    ) : LicenseStatus
}

object LicenseManager {
    const val SUPPORT_WHATSAPP_DIGITS = "261331602733"
    const val APK_DOWNLOAD_URL =
        "https://github.com/nfanoheryb/CashPointF-Cloud-Download/releases/latest/download/CashPointF-Cloud.apk"
    const val TRIAL_DURATION_DAYS = 10L
    const val TRIAL_DURATION_MS = TRIAL_DURATION_DAYS * 24L * 3_600_000L
    private const val HMAC_ALGORITHM = "HmacSHA256"

    fun buildShareIdWithApkText(accountId: String): String {
        val idDisplay = normalizeAccountId(accountId).ifBlank { "---" }
        return "CashPointF Cloud\n• ID Kaonty: $idDisplay\n• Rohy APK: $APK_DOWNLOAD_URL"
    }

    // Pinned Ed25519 public key from CPF Sign (FP: 8A92:7FF7:AB86:3429).
    const val PINNED_ED25519_PUBLIC_KEY_B64 = "gUSsuOK48cqaFldUp-nlsZYFxHQlOYV7HSFXpFl1-hU"
    private val pinnedEd25519PublicKeyBytes: ByteArray by lazy {
        Ed25519Verifier.decodeBase64Url(PINNED_ED25519_PUBLIC_KEY_B64)
            ?: error("Invalid pinned Ed25519 public key")
    }

    // Shared offline verifier seed for legacy CPF1- keys.
    private const val OFFLINE_VERIFIER_TAG = "CPF-CLOUD-V1-LICENSE-SIG-2026"

    // Case-sensitive Ed25519 JWS-like token emitted by CPF Sign.
    private val ed25519TokenRegex = Regex("""CPF1\.[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{40,}""")

    // Legacy uppercase HMAC token format.
    private val licenseKeyRegex = Regex(
        """CPF1-(1M|3M|6M|1Y|LT)-(\d{8}|PERM)-([A-F0-9]{12})""",
        RegexOption.IGNORE_CASE
    )

    private data class VerifiedTokenPayload(
        val app: String,
        val id: String,
        val email: String,
        val days: Int,
        val expSec: Long,
        val iatSec: Long,
        val keyId: String,
        val permanent: Boolean,
    )

    fun normalizeAccountId(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9\\-]"), "")

    fun extractLicenseKey(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        // 1. Direct case-sensitive match for CPF1.<payload>.<sig>
        ed25519TokenRegex.find(trimmed)?.value?.let { return it }

        // 2. Fallback for wrapped multi-line pastes (e.g. from WhatsApp / dialogs)
        if (trimmed.contains("CPF1.")) {
            val collapsed = trimmed.replace(Regex("\\s+"), "")
            ed25519TokenRegex.find(collapsed)?.value?.let { return it }
        }

        // 3. Legacy CPF1-(1M|3M|6M|1Y|LT)-... format
        val upper = trimmed.uppercase(Locale.ROOT)
        return licenseKeyRegex.find(upper)?.value
    }

    fun buildActivationLink(key: String): String {
        val extracted = extractLicenseKey(key) ?: key.trim()
        return if (extracted.startsWith("CPF1.")) {
            "cashpointf://activate?key=${Uri.encode(extracted)}"
        } else {
            "cashpointf://activate?key=${extracted.uppercase(Locale.ROOT)}"
        }
    }

    fun computeExpectedSignature(
        accountId: String,
        planCode: String,
        expiryToken: String,
    ): String {
        val normalizedId = normalizeAccountId(accountId)
        val payload = "$normalizedId|${planCode.uppercase(Locale.ROOT)}|${expiryToken.uppercase(Locale.ROOT)}"
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(OFFLINE_VERIFIER_TAG.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            hex.append(String.format(Locale.ROOT, "%02X", b))
        }
        return hex.substring(0, 12)
    }

    fun verifySignatureOnly(
        accountId: String,
        rawInput: String,
        userEmail: String = "",
    ): Boolean {
        val normalizedId = normalizeAccountId(accountId)
        if (normalizedId.length < 4) return false
        val key = extractLicenseKey(rawInput) ?: return false

        if (key.startsWith("CPF1.")) {
            val payload = verifyEd25519Token(key) ?: return false
            if (payload.app.isNotBlank() && !payload.app.equals("CashPointF", ignoreCase = true)) return false
            if (normalizeAccountId(payload.id) != normalizedId) return false
            val expectedMail = userEmail.trim()
            if (expectedMail.isNotBlank() && payload.email.isNotBlank() &&
                !payload.email.trim().equals(expectedMail, ignoreCase = true)
            ) {
                return false
            }
            return true
        }

        val match = licenseKeyRegex.matchEntire(key) ?: return false
        val planCode = match.groupValues[1].uppercase(Locale.ROOT)
        val expiryToken = match.groupValues[2].uppercase(Locale.ROOT)
        val providedSig = match.groupValues[3].uppercase(Locale.ROOT)
        val expectedSig = computeExpectedSignature(normalizedId, planCode, expiryToken)
        return MessageDigest.isEqual(
            expectedSig.toByteArray(Charsets.UTF_8),
            providedSig.toByteArray(Charsets.UTF_8)
        )
    }

    fun verifyAndBuildRecord(
        userId: String,
        accountId: String,
        rawInput: String,
        nowMs: Long = System.currentTimeMillis(),
        userEmail: String = "",
    ): Result<LicenseRecord> {
        val normalizedId = normalizeAccountId(accountId)
        if (normalizedId.length < 4) {
            return Result.failure(IllegalArgumentException("Tsy hita ny ID Kaonty."))
        }
        val key = extractLicenseKey(rawInput)
            ?: return Result.failure(
                IllegalArgumentException("Tsy mety ny endriky ny lakile (tokony ho CPF1. na CPF1-).")
            )

        if (key.startsWith("CPF1.")) {
            return verifyAndBuildEd25519Record(
                userId = userId,
                normalizedAccountId = normalizedId,
                token = key,
                nowMs = nowMs,
                userEmail = userEmail,
            )
        }

        val match = licenseKeyRegex.matchEntire(key)
            ?: return Result.failure(IllegalArgumentException("Diso ny lakile lisansa."))

        val planCode = match.groupValues[1].uppercase(Locale.ROOT)
        val expiryToken = match.groupValues[2].uppercase(Locale.ROOT)
        val providedSig = match.groupValues[3].uppercase(Locale.ROOT)

        val plan = LicensePlan.fromCode(planCode)
            ?: return Result.failure(IllegalArgumentException("Tsy fantatra ny karazana lisansa."))

        val expectedSig = computeExpectedSignature(normalizedId, planCode, expiryToken)
        val validSig = MessageDigest.isEqual(
            expectedSig.toByteArray(Charsets.UTF_8),
            providedSig.toByteArray(Charsets.UTF_8)
        )
        if (!validSig) {
            return Result.failure(
                IllegalArgumentException("Tsy mifanaraka amin'ity ID Kaonty ity ($normalizedId) io lakile io.")
            )
        }

        val isPermanent = plan == LicensePlan.LIFETIME || expiryToken == "PERM"
        val expiresAtMs = if (isPermanent) {
            0L
        } else {
            val parsed = parseExpiryEndOfDayMs(expiryToken)
                ?: return Result.failure(IllegalArgumentException("Diso ny daty fahataperan'ny lisansa."))
            if (parsed < nowMs) {
                return Result.failure(IllegalArgumentException("Efa tapitra io lakile lisansa io."))
            }
            parsed
        }

        return Result.success(
            LicenseRecord(
                userId = userId,
                accountId = normalizedId,
                licenseKey = key,
                planCode = plan.code,
                planLabel = plan.displayLabel,
                activatedAtMs = nowMs,
                expiresAtMs = expiresAtMs,
                permanent = isPermanent,
            )
        )
    }

    private fun verifyAndBuildEd25519Record(
        userId: String,
        normalizedAccountId: String,
        token: String,
        nowMs: Long,
        userEmail: String,
    ): Result<LicenseRecord> {
        val parts = token.split('.')
        if (parts.size != 3 || parts[0] != "CPF1") {
            return Result.failure(IllegalArgumentException("Tsy mety ny endriky ny lakile CPF1."))
        }
        val payloadB64 = parts[1]
        val sigB64 = parts[2]
        val sigBytes = Ed25519Verifier.decodeBase64Url(sigB64)
            ?: return Result.failure(IllegalArgumentException("Diso ny sonia ao anatin'ny lakile."))
        if (sigBytes.size != 64) {
            return Result.failure(
                IllegalArgumentException("Tsy feno na tapaka ny lakile lisansa (mila copier-na manontolo).")
            )
        }
        val payloadBytes = Ed25519Verifier.decodeBase64Url(payloadB64)
            ?: return Result.failure(IllegalArgumentException("Tsy azo vakina ny votoatin'ny lakile."))

        val payload = verifyEd25519Token(token)
            ?: return Result.failure(
                IllegalArgumentException("Diso ny sonia Ed25519 na tsy lakile avy amin'ny CPF Sign io.")
            )

        if (payload.app.isNotBlank() && !payload.app.equals("CashPointF", ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("Tsy natao ho an'ny CashPointF Cloud io lakile io (${payload.app}).")
            )
        }
        if (payload.keyId.isNotBlank() && payload.keyId != PINNED_ED25519_PUBLIC_KEY_B64) {
            return Result.failure(
                IllegalArgumentException("Tsy mifanaraka ny Key ID amin'ny lakile.")
            )
        }
        val tokenId = normalizeAccountId(payload.id)
        if (tokenId.isBlank() || tokenId != normalizedAccountId) {
            return Result.failure(
                IllegalArgumentException("Tsy mifanaraka amin'ity ID Kaonty ity ($normalizedAccountId) io lakile io.")
            )
        }
        val cleanUserEmail = userEmail.trim()
        val cleanTokenEmail = payload.email.trim()
        if (cleanUserEmail.isNotBlank() && cleanTokenEmail.isNotBlank() &&
            !cleanTokenEmail.equals(cleanUserEmail, ignoreCase = true)
        ) {
            return Result.failure(
                IllegalArgumentException("Ho an'ny Gmail $cleanTokenEmail io lakile io fa tsy $cleanUserEmail.")
            )
        }

        val isPermanent = payload.permanent
        val expiresAtMs = if (isPermanent) {
            0L
        } else {
            if (payload.expSec <= 0L) {
                return Result.failure(IllegalArgumentException("Tsy misy daty fahataperana ao anatin'ny lakile."))
            }
            val ms = payload.expSec * 1000L
            if (ms < nowMs) {
                return Result.failure(IllegalArgumentException("Efa tapitra io lakile lisansa io."))
            }
            ms
        }

        val plan = mapDaysToPlan(payload.days, isPermanent)
        val label = when {
            isPermanent -> LicensePlan.LIFETIME.displayLabel
            payload.days == 30 -> LicensePlan.MONTH_1.displayLabel
            payload.days == 90 -> LicensePlan.MONTH_3.displayLabel
            payload.days == 180 -> LicensePlan.MONTH_6.displayLabel
            payload.days == 365 -> LicensePlan.YEAR_1.displayLabel
            payload.days > 0 -> "${plan.chipLabel} (${payload.days} andro)"
            else -> plan.displayLabel
        }

        // Reject excessively long tokens to stay inside Firestore rule limits.
        if (token.length > 512 || payloadBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Lava loatra ny lakile lisansa."))
        }

        return Result.success(
            LicenseRecord(
                userId = userId,
                accountId = normalizedAccountId,
                licenseKey = token,
                planCode = plan.code,
                planLabel = label,
                activatedAtMs = nowMs,
                expiresAtMs = expiresAtMs,
                permanent = isPermanent,
            )
        )
    }

    private fun verifyEd25519Token(token: String): VerifiedTokenPayload? {
        val parts = token.split('.')
        if (parts.size != 3 || parts[0] != "CPF1") return null
        val payloadB64 = parts[1]
        val sigBytes = Ed25519Verifier.decodeBase64Url(parts[2]) ?: return null
        if (sigBytes.size != 64) return null
        val payloadBytes = Ed25519Verifier.decodeBase64Url(payloadB64) ?: return null
        if (payloadBytes.isEmpty()) return null

        val pub = pinnedEd25519PublicKeyBytes
        val signedValid =
            Ed25519Verifier.verify(pub, "CPF1.$payloadB64".toByteArray(Charsets.UTF_8), sigBytes) ||
                Ed25519Verifier.verify(pub, payloadB64.toByteArray(Charsets.UTF_8), sigBytes) ||
                Ed25519Verifier.verify(pub, payloadBytes, sigBytes)
        if (!signedValid) return null

        val fields = parseFlatJsonObject(String(payloadBytes, Charsets.UTF_8)) ?: return null
        return VerifiedTokenPayload(
            app = fields["app"]?.toString().orEmpty(),
            id = fields["id"]?.toString().orEmpty(),
            email = fields["email"]?.toString().orEmpty(),
            days = (fields["days"] as? Number)?.toInt() ?: 0,
            expSec = (fields["exp"] as? Number)?.toLong() ?: 0L,
            iatSec = (fields["iat"] as? Number)?.toLong() ?: 0L,
            keyId = fields["keyId"]?.toString().orEmpty(),
            permanent = (fields["permanent"] as? Boolean) ?: false,
        )
    }

    private fun mapDaysToPlan(days: Int, permanent: Boolean): LicensePlan = when {
        permanent -> LicensePlan.LIFETIME
        days in 1..45 -> LicensePlan.MONTH_1
        days in 46..120 -> LicensePlan.MONTH_3
        days in 121..240 -> LicensePlan.MONTH_6
        else -> LicensePlan.YEAR_1
    }

    /**
     * Minimal zero-dependency flat JSON object parser so license verification works
     * identically on Android API 24+ and plain JVM unit tests (where org.json is stubbed).
     */
    internal fun parseFlatJsonObject(json: String): Map<String, Any?>? {
        val text = json.trim()
        if (text.length < 2 || text.first() != '{' || text.last() != '}') return null
        val result = LinkedHashMap<String, Any?>()
        var idx = 1

        fun skipWs() {
            while (idx < text.length && text[idx].isWhitespace()) idx++
        }

        fun parseString(): String? {
            if (idx >= text.length || text[idx] != '"') return null
            idx++
            val sb = StringBuilder()
            while (idx < text.length) {
                val ch = text[idx++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= text.length) return null
                        when (val esc = text[idx++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (idx + 4 > text.length) return null
                                val code = text.substring(idx, idx + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                idx += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            return null
        }

        skipWs()
        if (idx < text.length && text[idx] == '}') return result

        while (idx < text.length) {
            skipWs()
            val key = parseString() ?: return null
            skipWs()
            if (idx >= text.length || text[idx] != ':') return null
            idx++
            skipWs()
            if (idx >= text.length) return null

            val value: Any? = when {
                text[idx] == '"' -> parseString() ?: return null
                text.startsWith("true", idx) -> {
                    idx += 4
                    true
                }
                text.startsWith("false", idx) -> {
                    idx += 5
                    false
                }
                text.startsWith("null", idx) -> {
                    idx += 4
                    null
                }
                text[idx] == '-' || text[idx].isDigit() -> {
                    val start = idx
                    if (text[idx] == '-') idx++
                    while (idx < text.length && (text[idx].isDigit() || text[idx] == '.')) idx++
                    val numStr = text.substring(start, idx)
                    numStr.toLongOrNull() ?: numStr.toDoubleOrNull() ?: return null
                }
                else -> return null
            }
            result[key] = value
            skipWs()
            if (idx >= text.length) return null
            when (text[idx]) {
                ',' -> idx++
                '}' -> return result
                else -> return null
            }
        }
        return null
    }

    private fun parseExpiryEndOfDayMs(yyyyMmDd: String): Long? {
        if (!yyyyMmDd.matches(Regex("^\\d{8}$"))) return null
        val year = yyyyMmDd.substring(0, 4).toIntOrNull() ?: return null
        val month = yyyyMmDd.substring(4, 6).toIntOrNull() ?: return null
        val day = yyyyMmDd.substring(6, 8).toIntOrNull() ?: return null
        if (year !in 2024..2100 || month !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month - 1, day, 23, 59, 59)
        return cal.timeInMillis
    }

    fun formatRemaining(remainingMs: Long): String {
        val totalHours = remainingMs / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return when {
            days > 0L -> "Sisa $days andro ${hours}h"
            totalHours > 0L -> "Sisa ${totalHours}h"
            else -> "Sisa < 1h"
        }
    }

    fun formatDateTimeMs(ms: Long): String {
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
        return dateFmt.format(Date(ms))
    }

    fun computeStatus(
        record: LicenseRecord?,
        trialStartMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): LicenseStatus {
        if (record != null && record.licenseKey.isNotBlank()) {
            if (record.permanent) {
                return LicenseStatus.Active(
                    record = record,
                    remainingText = "Mandrakizay",
                    expiresText = "Tsy misy fahataperana",
                )
            }
            if (record.expiresAtMs > 0L) {
                val formattedExpiry = formatDateTimeMs(record.expiresAtMs)
                val remainingMs = record.expiresAtMs - nowMs
                return if (remainingMs <= 0L) {
                    LicenseStatus.Expired(record = record, expiredText = formattedExpiry)
                } else {
                    LicenseStatus.Active(
                        record = record,
                        remainingText = formatRemaining(remainingMs),
                        expiresText = formattedExpiry,
                    )
                }
            }
        }

        val effectiveStart = if (trialStartMs > 0L) trialStartMs else nowMs
        val trialEndMs = effectiveStart + TRIAL_DURATION_MS
        val formattedEnd = formatDateTimeMs(trialEndMs)
        val remainingMs = trialEndMs - nowMs
        return if (remainingMs > 0L) {
            LicenseStatus.TrialActive(
                trialExpiresAtMs = trialEndMs,
                remainingText = formatRemaining(remainingMs),
                expiresText = formattedEnd,
            )
        } else {
            LicenseStatus.TrialExpired(
                trialExpiredAtMs = trialEndMs,
                expiredText = formattedEnd,
            )
        }
    }

    fun buildWhatsAppRequestUrl(
        accountId: String,
        gmail: String,
        plan: LicensePlan,
    ): String {
        val idDisplay = normalizeAccountId(accountId).ifBlank { "---" }
        val mailDisplay = gmail.trim().ifBlank { "---" }
        val msg = buildString {
            append("Salama tompoko, mangataka lakile lisansa CashPointF Cloud aho.\n")
            append("• ID Kaonty: $idDisplay\n")
            append("• Gmail: $mailDisplay\n")
            append("• Faharetany: ${plan.displayLabel}")
        }
        return "https://wa.me/$SUPPORT_WHATSAPP_DIGITS?text=${Uri.encode(msg)}"
    }
}

class LicenseStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    fun getOrInitTrialStartMs(
        userId: String,
        accountCreatedAtMs: Long? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        if (userId.isBlank()) return nowMs
        val k = key(userId, "trialStartMs")
        val saved = prefs.getLong(k, 0L)
        val validAccountCreated = accountCreatedAtMs?.takeIf { it > 1_577_836_800_000L && it <= nowMs + 86_400_000L }
        val resolved = when {
            saved > 0L && validAccountCreated != null -> minOf(saved, validAccountCreated)
            saved > 0L -> saved
            validAccountCreated != null -> validAccountCreated
            else -> nowMs
        }
        if (resolved != saved) {
            prefs.edit().putLong(k, resolved).apply()
        }
        return resolved
    }

    fun save(userId: String, record: LicenseRecord) {
        if (userId.isBlank()) return
        prefs.edit()
            .putString(key(userId, "accountId"), record.accountId)
            .putString(key(userId, "licenseKey"), record.licenseKey)
            .putString(key(userId, "planCode"), record.planCode)
            .putString(key(userId, "planLabel"), record.planLabel)
            .putLong(key(userId, "activatedAtMs"), record.activatedAtMs)
            .putLong(key(userId, "expiresAtMs"), record.expiresAtMs)
            .putBoolean(key(userId, "permanent"), record.permanent)
            .apply()
    }

    fun load(userId: String): LicenseRecord? {
        if (userId.isBlank()) return null
        val licenseKey = prefs.getString(key(userId, "licenseKey"), null)
            ?.takeIf { it.isNotBlank() } ?: return null
        return LicenseRecord(
            userId = userId,
            accountId = prefs.getString(key(userId, "accountId"), "").orEmpty(),
            licenseKey = licenseKey,
            planCode = prefs.getString(key(userId, "planCode"), "").orEmpty(),
            planLabel = prefs.getString(key(userId, "planLabel"), "").orEmpty(),
            activatedAtMs = prefs.getLong(key(userId, "activatedAtMs"), 0L),
            expiresAtMs = prefs.getLong(key(userId, "expiresAtMs"), 0L),
            permanent = prefs.getBoolean(key(userId, "permanent"), false),
        )
    }

    private fun key(userId: String, field: String): String = "lic_${userId}_$field"

    companion object {
        private const val PREFS_NAME = "cashpointf_license_v1"
    }
}
