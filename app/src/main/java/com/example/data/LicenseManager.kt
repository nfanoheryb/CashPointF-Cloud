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
    data object TrialOrUnactivated : LicenseStatus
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
    private const val HMAC_ALGORITHM = "HmacSHA256"

    // Verifier seed used to validate signed CPF1 offline keys bound to a Gmail accountId.
    // For full asymmetric server-side signing in future releases, replace with an ECDSA public key verifier.
    private const val OFFLINE_VERIFIER_TAG = "CPF-CLOUD-V1-LICENSE-SIG-2026"

    private val licenseKeyRegex = Regex(
        """CPF1-(1M|3M|1Y|LT)-(\d{8}|PERM)-([A-F0-9]{12})""",
        RegexOption.IGNORE_CASE
    )

    fun normalizeAccountId(raw: String): String =
        raw.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9\\-]"), "")

    fun extractLicenseKey(rawInput: String): String? {
        val cleaned = rawInput.trim().uppercase(Locale.ROOT)
        return licenseKeyRegex.find(cleaned)?.value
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

    fun verifyAndBuildRecord(
        userId: String,
        accountId: String,
        rawInput: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Result<LicenseRecord> {
        val normalizedId = normalizeAccountId(accountId)
        if (normalizedId.length < 4) {
            return Result.failure(IllegalArgumentException("Tsy hita ny ID Kaonty."))
        }
        val key = extractLicenseKey(rawInput)
            ?: return Result.failure(
                IllegalArgumentException("Tsy mety ny endriky ny lakile (tokony ho CPF1-...).")
            )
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

    fun computeStatus(
        record: LicenseRecord?,
        nowMs: Long = System.currentTimeMillis(),
    ): LicenseStatus {
        if (record == null || record.licenseKey.isBlank()) {
            return LicenseStatus.TrialOrUnactivated
        }
        if (record.permanent) {
            return LicenseStatus.Active(
                record = record,
                remainingText = "Mandrakizay",
                expiresText = "Tsy misy fahataperana",
            )
        }
        if (record.expiresAtMs <= 0L) {
            return LicenseStatus.TrialOrUnactivated
        }
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US)
        val formattedExpiry = dateFmt.format(Date(record.expiresAtMs))
        val remainingMs = record.expiresAtMs - nowMs
        if (remainingMs <= 0L) {
            return LicenseStatus.Expired(record = record, expiredText = formattedExpiry)
        }
        val totalHours = remainingMs / 3_600_000L
        val days = totalHours / 24L
        val hours = totalHours % 24L
        val remainingLabel = when {
            days > 0L -> "Sisa $days andro ${hours}h"
            totalHours > 0L -> "Sisa ${totalHours}h"
            else -> "Sisa < 1h"
        }
        return LicenseStatus.Active(
            record = record,
            remainingText = remainingLabel,
            expiresText = formattedExpiry,
        )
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
