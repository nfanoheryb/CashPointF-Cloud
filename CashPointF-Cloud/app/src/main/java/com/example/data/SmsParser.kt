package com.example.data

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class ParsedSmsTransaction(
    val uniqueKey: String,
    val operator: CashOperator,
    val txType: TxType,
    val dateKey: String,
    val smsTime: String,
    val customerName: String,
    val customerPhone: String,
    val customerRef: String,
    val amount: Long,
    val commission: Long,
    val frais: Long,
    val balanceAfter: Long?,
    val smsRef: String,
    val directionLabel: String,
    val sender: String,
    val rawBody: String,
    val timestampMillis: Long,
    val isCashIn: Boolean,
    val needsFraisReview: Boolean = false,
)

/**
 * High-speed pure-Kotlin SMS parser supporting all real MVola, Orange Money, Airtel Money,
 * Crédit (fahana), Transfert (miditra/mivoaka), and JIRAMA (faktiora) formats.
 *
 * All Regex patterns and SimpleDateFormats are pre-compiled once so scanning 2000+ SMS stays fast.
 */
object SmsParser {

    private val whitespaceRegex = Regex("\\s+")
    private val refCleanupRegex = Regex("[.,;:\\s]+$")
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val dateKeyRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val transIdTimeRegex = Regex("[A-Z]{2}\\d{6}\\.(\\d{2})(\\d{2})\\.")
    private val transIdDateRegex = Regex("[A-Z]{2}(\\d{2})(\\d{2})(\\d{2})\\.")

    private val balancePatterns = listOf(
        Regex("(?:Nouveau\\s+)?[Ss]olde\\s*(?:MVola)?\\s*(?:est)?\\s*:?\\s*(?:Ar\\s*)?(\\d+(?:[\\s.,]\\d+)*)\\s*(?:Ar)?(?=\\.|\\s*(?:Trans|Ref|ID|Id|Frais|Orange|Vous|$))", RegexOption.IGNORE_CASE),
        Regex("Votre\\s+solde\\s+est\\s*:?\\s*Ar\\s*(\\d+(?:[\\s.,]\\d+)*)", RegexOption.IGNORE_CASE),
        Regex("Solde\\s*:?\\s*Ar\\s*(\\d+(?:[\\s.,]\\d+)*)", RegexOption.IGNORE_CASE),
        Regex("Solde\\s*:?\\s*(\\d+(?:[\\s.,]\\d+)*)\\s*Ar", RegexOption.IGNORE_CASE),
    )

    private val bonusPatterns = listOf(
        Regex("Commis+ion\\s*:?\\s*(?:Ar\\s*)?(\\d+(?:[\\s.,]\\d+)*)\\s*(?:Ar)?(?=\\.|\\s|$)", RegexOption.IGNORE_CASE),
        Regex("Bonus\\s*:?\\s*(\\d+(?:[\\s.,]\\d+)*)\\s*Ar", RegexOption.IGNORE_CASE),
        Regex("avec\\s+commis+ion\\s*(\\d+(?:[\\s.,]\\d+)*)\\s*Ar", RegexOption.IGNORE_CASE),
    )

    private val fraisRegex = Regex(
        "Frais\\s*:?\\s*(?:Ar\\s*)?(\\d+(?:[\\s.,]\\d+)*)\\s*(?:Ar)?(?=\\.|,|;|:|\\s|$)",
        RegexOption.IGNORE_CASE
    )

    private val refPatterns = listOf(
        Regex("Trans\\s*ID\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
        Regex("TransId\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
        Regex("Ref\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
        Regex("\\bID\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
    )

    // Pre-compiled MVola patterns
    private val mvolaDepotRegex = Regex(
        "Vous avez credite\\s+(.+?)\\s*\\((\\d{8,12})\\)\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
        RegexOption.IGNORE_CASE
    )
    private val mvolaCreditRegex = Regex(
        "Achat de credit\\s+(?:YAS|Telma|MVola)?\\s*reussi\\s*:?\\s*([\\d\\s.,]+?)\\s*Ar\\s+pour\\s+(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )
    private val mvolaJiramaRegex = Regex(
        "([\\d\\s.,]+?)\\s*Ar\\s+envoye\\s+a\\s+JIRAMA\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
        RegexOption.IGNORE_CASE
    )
    private val mvolaTransferOutRegex = Regex(
        "([\\d\\s.,]+?)\\s*Ar\\s+envoye\\s+a\\s+(.+?)\\s+(\\d{8,12})\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
        RegexOption.IGNORE_CASE
    )
    private val mvolaRecuRegex = Regex(
        "([\\d\\s.,]+?)\\s*Ar\\s+recu\\s+de\\s+(.+?)\\s+(\\d{8,12})\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
        RegexOption.IGNORE_CASE
    )

    // Pre-compiled Orange Money patterns
    private val orangeJiramaRegex = Regex(
        "Paiement\\s+JIRAMA\\s+reussi.*?Numero\\s*:?\\s*(\\d+).*?de\\s+([\\d\\s.,]+?)\\s*Ar(?:\\s*Nom\\s*:?\\s*([^.\\n]+))?",
        RegexOption.IGNORE_CASE
    )
    private val orangeDepotNamedRegex = Regex(
        "Depot\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+pour\\s+(.+?)\\s*\\((\\d{8,12})\\)\\s*reussi",
        RegexOption.IGNORE_CASE
    )
    private val orangeDepotPhoneRegex = Regex(
        "Depot\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+vers\\s+(?:le\\s+)?(\\d{8,12})\\s*reussi",
        RegexOption.IGNORE_CASE
    )
    private val orangeRetraitRegex = Regex(
        "Retrait\\s+de\\s+(\\d{8,12})\\s+reussi\\.\\s*Montant\\s*:?\\s*([\\d\\s.,]+?)\\s*Ar",
        RegexOption.IGNORE_CASE
    )
    private val orangeTransferOutRegex = Regex(
        "Votre\\s+transfert\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+vers\\s+(\\d{8,12})\\s+est\\s+reussi",
        RegexOption.IGNORE_CASE
    )
    private val orangeTransferInRegex = Regex(
        "Vous\\s+avez\\s+recu\\s+un\\s+transfert\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+venant\\s+du\\s+(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )
    private val orangeCreditRegex = Regex(
        "Votre\\s+achat\\s+de\\s+credit\\s+Orange\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+est\\s+reussi",
        RegexOption.IGNORE_CASE
    )

    // Pre-compiled Airtel Money patterns
    private val airtelDepotRegex = Regex(
        "Depot\\s+de\\s+Ar\\s*([\\d\\s.,]+?)\\s+pour\\s+(.+?)\\s*\\*?(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )
    private val airtelRetraitRegex = Regex(
        "Vous\\s+avez\\s+recu\\s+([\\d\\s.,]+?)\\s*Ar\\s+de\\s+\\*?(\\d{8,12})\\s+avec\\s+commis+ion",
        RegexOption.IGNORE_CASE
    )
    private val airtelTransferOutRegex = Regex(
        "Vous\\s+avez\\s+transfere\\s+Ar\\s*([\\d\\s.,]+?)\\s+au\\s+\\*?(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )
    private val airtelTransferInRegex = Regex(
        "Vous\\s+avez\\s+recu\\s+Ar\\s*([\\d\\s.,]+?)\\s+du\\s+\\*?(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )
    private val airtelCreditRegex = Regex(
        "Recharge\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+envoyee\\s+au\\s+\\*?(\\d{8,12})",
        RegexOption.IGNORE_CASE
    )

    private val dateKeyFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val timeFmt = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.US)
    }

    /** Ultra-fast check to skip non-financial SMS before running any regex or normalization. */
    fun mightBeTransactionSms(sender: String, body: String): Boolean {
        if (body.length < 18) return false
        val lower = body.lowercase(Locale.ROOT)
        if (!lower.contains("ar") && !lower.contains("jirama") && !lower.contains("credit")) return false
        val senderLower = sender.lowercase(Locale.ROOT)
        return lower.contains("solde") ||
            lower.contains("mvola") ||
            lower.contains("orange") ||
            lower.contains("airtel") ||
            lower.contains("credite") ||
            lower.contains("crédité") ||
            lower.contains("depot") ||
            lower.contains("dépôt") ||
            lower.contains("retrait") ||
            lower.contains("transfert") ||
            lower.contains("transfere") ||
            lower.contains("transféré") ||
            lower.contains("recharge") ||
            lower.contains("jirama") ||
            lower.contains("reussi") ||
            lower.contains("réussi") ||
            senderLower.contains("mvola") ||
            senderLower.contains("orange") ||
            senderLower.contains("airtel") ||
            senderLower.contains("telma") ||
            senderLower.contains("yas")
    }

    private fun stripAccentsFast(input: String): String {
        var hasNonAscii = false
        for (i in input.indices) {
            if (input[i].code > 127) {
                hasNonAscii = true
                break
            }
        }
        if (!hasNonAscii) return input
        return Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(diacriticsRegex, "")
    }

    private fun normalizeSpaces(input: String): String {
        var needsReplace = false
        for (i in input.indices) {
            val ch = input[i]
            if (ch == '\n' || ch == '\r' || ch == '\t' ||
                ch == '\u00A0' || ch == '\u202F' || ch == '\u2007' ||
                ch == '\u2009' || ch == '\u200A' || ch == '\u2002' ||
                ch == '\u2003' || ch == '\u200B' || ch == '\uFEFF'
            ) {
                needsReplace = true
                break
            }
        }
        val normalized = if (!needsReplace) {
            input
        } else {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    '\u200B', '\uFEFF' -> Unit
                    '\n', '\r', '\t', '\u00A0', '\u202F', '\u2007',
                    '\u2009', '\u200A', '\u2002', '\u2003' -> sb.append(' ')
                    else -> sb.append(ch)
                }
            }
            sb.toString()
        }
        return normalized.replace(whitespaceRegex, " ").trim()
    }

    private fun parseAmount(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        // Remove all spaces (including Unicode spaces) and trailing punctuation
        val compact = buildString(raw.length) {
            for (c in raw) {
                when {
                    c in '0'..'9' || c == '.' || c == ',' -> append(c)
                }
            }
        }.trimEnd('.', ',')
        if (compact.isEmpty()) return 0L

        // Distinguish decimal separators (e.g. "8.0", "153.0", "12,50") from
        // thousands separators (e.g. "1.900", "1,000", "1.740.702")
        val lastSepIdx = maxOf(compact.lastIndexOf('.'), compact.lastIndexOf(','))
        if (lastSepIdx < 0) {
            return compact.toLongOrNull() ?: 0L
        }
        val digitsAfterLastSep = compact.length - lastSepIdx - 1
        val sepCount = compact.count { it == '.' || it == ',' }
        val isDecimal = digitsAfterLastSep in 1..2
        return if (isDecimal) {
            val integerPart = compact.substring(0, lastSepIdx).filter(Char::isDigit)
            val fractionPart = compact.substring(lastSepIdx + 1).filter(Char::isDigit)
            "$integerPart.$fractionPart".toDoubleOrNull()?.roundToLong() ?: 0L
        } else if (sepCount >= 1 && digitsAfterLastSep == 3) {
            compact.filter(Char::isDigit).toLongOrNull() ?: 0L
        } else {
            compact.filter(Char::isDigit).toLongOrNull() ?: 0L
        }
    }

    private fun parseNullableAmount(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val parsed = parseAmount(raw)
        return if (raw.any(Char::isDigit)) parsed else null
    }

    private fun formatDateKey(millis: Long): String =
        dateKeyFmt.get()!!.format(Date(millis))

    private fun formatTime(millis: Long): String =
        timeFmt.get()!!.format(Date(millis))

    private fun parseSmsDateToKey(ddMmYy: String?, fallbackMillis: Long): String {
        if (ddMmYy.isNullOrBlank()) return formatDateKey(fallbackMillis)
        val parts = ddMmYy.trim().split("/")
        if (parts.size != 3) return formatDateKey(fallbackMillis)
        val day = parts[0].padStart(2, '0')
        val month = parts[1].padStart(2, '0')
        val yearRaw = parts[2]
        val year = if (yearRaw.length == 2) "20$yearRaw" else yearRaw
        val candidate = "$year-$month-$day"
        return if (candidate.matches(dateKeyRegex)) candidate else formatDateKey(fallbackMillis)
    }

    private fun parseTimeFromTransId(transId: String?): String? {
        if (transId.isNullOrBlank()) return null
        val m = transIdTimeRegex.find(transId) ?: return null
        return "${m.groupValues[1]}:${m.groupValues[2]}"
    }

    private fun parseDateFromTransId(transId: String?, fallbackMillis: Long): String {
        if (transId.isNullOrBlank()) return formatDateKey(fallbackMillis)
        val m = transIdDateRegex.find(transId) ?: return formatDateKey(fallbackMillis)
        return "20${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
    }

    private fun cleanRef(raw: String?): String =
        raw?.trim()?.replace(refCleanupRegex, "")?.take(60).orEmpty()

    private fun buildCustomerRef(name: String, phone: String): String {
        val cleanName = name.trim().replace(whitespaceRegex, " ")
        val cleanPhone = phone.trim().replace(whitespaceRegex, "")
        return when {
            cleanName.isNotEmpty() && cleanPhone.isNotEmpty() -> "$cleanName ($cleanPhone)"
            cleanPhone.isNotEmpty() -> cleanPhone
            cleanName.isNotEmpty() -> cleanName
            else -> "Mpanjifa"
        }.take(60)
    }

    private fun extractBalance(text: String): Long? {
        for (p in balancePatterns) {
            val match = p.find(text) ?: continue
            val parsed = parseNullableAmount(match.groupValues[1])
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractBonusOrCommission(text: String): Long {
        for (p in bonusPatterns) {
            val match = p.find(text) ?: continue
            val value = parseAmount(match.groupValues[1])
            if (value >= 0L) return value
        }
        return 0L
    }

    private fun extractFrais(text: String): Long {
        val match = fraisRegex.find(text) ?: return 0L
        return parseAmount(match.groupValues[1]).coerceAtLeast(0L)
    }

    private fun extractRef(text: String): String {
        for (p in refPatterns) {
            val match = p.find(text) ?: continue
            val candidate = cleanRef(match.groupValues[1])
            if (candidate.length >= 4) return candidate
        }
        return ""
    }

    private fun buildUniqueKey(op: CashOperator, amount: Long, ref: String, tsMillis: Long): String =
        if (ref.isNotBlank()) "${op.name}_$ref" else "${op.name}_${amount}_$tsMillis"

    fun parse(
        sender: String,
        body: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ): ParsedSmsTransaction? {
        if (!mightBeTransactionSms(sender, body)) return null
        val cleanBody = normalizeSpaces(body)
        val norm = stripAccentsFast(cleanBody)
        val lower = norm.lowercase(Locale.ROOT)
        val senderLower = sender.lowercase(Locale.ROOT)

        // 1. MVola / YAS
        if (
            lower.contains("mvola") ||
            lower.contains("vous avez credite") ||
            lower.contains("achat de credit yas") ||
            lower.contains("envoye a jirama") ||
            senderLower.contains("mvola") ||
            senderLower.contains("telma") ||
            senderLower.contains("yas") ||
            (lower.contains(" ref") && lower.contains(" ar ") && lower.contains("solde"))
        ) {
            parseMvola(sender, cleanBody, norm, timestampMillis)?.let { return it }
        }

        // 2. Orange Money
        if (
            lower.contains("orange") ||
            lower.contains("paiement jirama reussi") ||
            lower.contains("nouveau solde") ||
            lower.contains("trans id") ||
            lower.contains("transid") ||
            senderLower.contains("orange")
        ) {
            parseOrange(sender, cleanBody, norm, timestampMillis)?.let { return it }
        }

        // 3. Airtel Money
        if (
            lower.contains("airtel") ||
            lower.contains("depot de ar") ||
            lower.contains("recharge de ") ||
            lower.contains("vous avez transfere ar") ||
            lower.contains("avec commission") ||
            senderLower.contains("airtel")
        ) {
            parseAirtel(sender, cleanBody, norm, timestampMillis)?.let { return it }
        }

        // 4. Fallback cross-check (e.g., pasted SMS without sender header)
        return parseMvola(sender, cleanBody, norm, timestampMillis)
            ?: parseOrange(sender, cleanBody, norm, timestampMillis)
            ?: parseAirtel(sender, cleanBody, norm, timestampMillis)
    }

    private fun parseMvola(
        sender: String,
        rawBody: String,
        norm: String,
        tsMillis: Long,
    ): ParsedSmsTransaction? {
        val ref = extractRef(norm)
        val balance = extractBalance(norm)
        val bonus = extractBonusOrCommission(norm)
        val frais = extractFrais(norm)

        mvolaDepotRegex.find(norm)?.let { m ->
            val name = m.groupValues[1].trim()
            val phone = m.groupValues[2].trim()
            val amount = parseAmount(m.groupValues[3])
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.DEPOT,
                dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis),
                smsTime = m.groupValues[5],
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Dépôt MVola",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                // MVola dépôt is auto-complete ("tonga dia vita")
                needsFraisReview = false,
            )
        }

        mvolaCreditRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.CREDIT,
                dateKey = formatDateKey(tsMillis),
                smsTime = formatTime(tsMillis),
                customerName = "Crédit YAS",
                customerPhone = phone,
                customerRef = buildCustomerRef("YAS", phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Fahana YAS",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = false,
            )
        }

        mvolaJiramaRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val bonusFinal = if (bonus > 0L) bonus else (TariffTables.findJiramaTier(amount)?.bonus ?: 0L)
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.JIRAMA,
                dateKey = parseSmsDateToKey(m.groupValues[2], tsMillis),
                smsTime = m.groupValues[3],
                customerName = "JIRAMA",
                customerPhone = "",
                customerRef = "JIRAMA (MVola)",
                amount = amount,
                commission = bonusFinal,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Faktiora MVola",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = false,
            )
        }

        mvolaTransferOutRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.TRANSFERT,
                dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis),
                smsTime = m.groupValues[5],
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Afindra Mivoaka",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                // Transfer fees vary — allow review/editing when frais is 0
                needsFraisReview = frais == 0L,
            )
        }

        mvolaRecuRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            val hasRaison = norm.contains("Raison:", ignoreCase = true)
            val isTransferIn = hasRaison && bonus == 0L
            val type = if (isTransferIn) TxType.TRANSFERT else TxType.RETRAIT
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = type,
                dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis),
                smsTime = m.groupValues[5],
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = if (isTransferIn) "Afindra Miditra (azo)" else "Retrait MVola",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
                needsFraisReview = isTransferIn && frais == 0L,
            )
        }

        return null
    }

    private fun parseOrange(
        sender: String,
        rawBody: String,
        norm: String,
        tsMillis: Long,
    ): ParsedSmsTransaction? {
        val ref = extractRef(norm)
        val balance = extractBalance(norm)
        val commission = extractBonusOrCommission(norm)
        val frais = extractFrais(norm)
        val dateKey = parseDateFromTransId(ref, tsMillis)
        val time = parseTimeFromTransId(ref) ?: formatTime(tsMillis)

        orangeJiramaRegex.find(norm)?.let { m ->
            val numero = m.groupValues[1].trim()
            val amount = parseAmount(m.groupValues[2])
            val nom = m.groupValues[3].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.JIRAMA,
                dateKey = dateKey,
                smsTime = time,
                customerName = nom.ifBlank { "JIRAMA" },
                customerPhone = numero,
                customerRef = buildCustomerRef(nom.ifBlank { "JIRAMA" }, numero.takeLast(9)),
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Faktiora Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = false,
            )
        }

        orangeDepotNamedRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.DEPOT,
                dateKey = dateKey,
                smsTime = time,
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Dépôt Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                // Orange Money dépôt requires confirming/entering frais before marking done
                needsFraisReview = frais == 0L,
            )
        }

        orangeDepotPhoneRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.DEPOT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Dépôt Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = frais == 0L,
            )
        }

        orangeRetraitRegex.find(norm)?.let { m ->
            val phone = m.groupValues[1].trim()
            val amount = parseAmount(m.groupValues[2])
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.RETRAIT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Retrait Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
                needsFraisReview = false,
            )
        }

        orangeTransferOutRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.TRANSFERT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Afindra Mivoaka",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = frais == 0L,
            )
        }

        orangeTransferInRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.TRANSFERT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Afindra Miditra (azo)",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
                needsFraisReview = frais == 0L,
            )
        }

        orangeCreditRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.ORANGE, amount, ref, tsMillis),
                operator = CashOperator.ORANGE,
                txType = TxType.CREDIT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "Crédit Orange",
                customerPhone = "",
                customerRef = "Crédit Orange",
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Fahana Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = false,
            )
        }

        return null
    }

    private fun parseAirtel(
        sender: String,
        rawBody: String,
        norm: String,
        tsMillis: Long,
    ): ParsedSmsTransaction? {
        val ref = extractRef(norm)
        val balance = extractBalance(norm)
        val commission = extractBonusOrCommission(norm)
        val frais = extractFrais(norm)
        val dateKey = parseDateFromTransId(ref, tsMillis)
        val time = parseTimeFromTransId(ref) ?: formatTime(tsMillis)

        airtelDepotRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.AIRTEL, amount, ref, tsMillis),
                operator = CashOperator.AIRTEL,
                txType = TxType.DEPOT,
                dateKey = dateKey,
                smsTime = time,
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Dépôt Airtel",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                // Airtel Money dépôt requires confirming/entering frais before marking done
                needsFraisReview = frais == 0L,
            )
        }

        airtelRetraitRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.AIRTEL, amount, ref, tsMillis),
                operator = CashOperator.AIRTEL,
                txType = TxType.RETRAIT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Retrait Airtel",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
                needsFraisReview = false,
            )
        }

        airtelTransferOutRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.AIRTEL, amount, ref, tsMillis),
                operator = CashOperator.AIRTEL,
                txType = TxType.TRANSFERT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Afindra Mivoaka",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = frais == 0L,
            )
        }

        airtelTransferInRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.AIRTEL, amount, ref, tsMillis),
                operator = CashOperator.AIRTEL,
                txType = TxType.TRANSFERT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "",
                customerPhone = phone,
                customerRef = phone,
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Afindra Miditra (azo)",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
                needsFraisReview = frais == 0L,
            )
        }

        airtelCreditRegex.find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            val phone = m.groupValues[2].trim()
            if (amount <= 0L) return null
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.AIRTEL, amount, ref, tsMillis),
                operator = CashOperator.AIRTEL,
                txType = TxType.CREDIT,
                dateKey = dateKey,
                smsTime = time,
                customerName = "Crédit Airtel",
                customerPhone = phone,
                customerRef = buildCustomerRef("Airtel", phone),
                amount = amount,
                commission = commission,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Fahana Airtel",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
                needsFraisReview = false,
            )
        }

        return null
    }
}
