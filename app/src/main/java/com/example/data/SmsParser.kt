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
)

/**
 * Pure-Kotlin SMS parser supporting all real MVola, Orange Money, Airtel Money,
 * Crédit (fahana), Transfert, and JIRAMA SMS formats from Madagascar operators.
 */
object SmsParser {

    private val whitespaceRegex = Regex("\\s+")
    private val refCleanupRegex = Regex("[.,;:\\s]+$")

    private fun stripAccents(input: String): String =
        Normalizer.normalize(input, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    private fun parseAmount(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw
            .replace(" ", "")
            .replace("\u00A0", "")
            .replace("\u202F", "")
            .replace(",", ".")
            .trim()
        return cleaned.toDoubleOrNull()?.roundToLong() ?: 0L
    }

    private fun parseNullableAmount(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val parsed = parseAmount(raw)
        return if (raw.any(Char::isDigit)) parsed else null
    }

    private fun formatDateKey(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

    private fun parseSmsDateToKey(ddMmYy: String?, fallbackMillis: Long): String {
        if (ddMmYy.isNullOrBlank()) return formatDateKey(fallbackMillis)
        val parts = ddMmYy.trim().split("/")
        if (parts.size != 3) return formatDateKey(fallbackMillis)
        val day = parts[0].padStart(2, '0')
        val month = parts[1].padStart(2, '0')
        val yearRaw = parts[2]
        val year = if (yearRaw.length == 2) "20$yearRaw" else yearRaw
        val candidate = "$year-$month-$day"
        return if (candidate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
            candidate
        } else {
            formatDateKey(fallbackMillis)
        }
    }

    private fun parseTimeFromTransId(transId: String?): String? {
        if (transId.isNullOrBlank()) return null
        val m = Regex("[A-Z]{2}\\d{6}\\.(\\d{2})(\\d{2})\\.").find(transId) ?: return null
        val hh = m.groupValues[1]
        val mm = m.groupValues[2]
        return "$hh:$mm"
    }

    private fun parseDateFromTransId(transId: String?, fallbackMillis: Long): String {
        if (transId.isNullOrBlank()) return formatDateKey(fallbackMillis)
        val m = Regex("[A-Z]{2}(\\d{2})(\\d{2})(\\d{2})\\.").find(transId) ?: return formatDateKey(fallbackMillis)
        val yy = m.groupValues[1]
        val mm = m.groupValues[2]
        val dd = m.groupValues[3]
        return "20$yy-$mm-$dd"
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
        val patterns = listOf(
            Regex("(?:Nouveau\\s+)?[Ss]olde\\s*(?:MVola)?\\s*(?:est)?\\s*:?\\s*(?:Ar\\s*)?([\\d\\s.,]+?)\\s*(?:Ar)?(?=\\.|\\s*(?:Trans|Ref|ID|Id|Frais|Orange|Vous|$))", RegexOption.IGNORE_CASE),
            Regex("Votre\\s+solde\\s+est\\s*:?\\s*Ar\\s*([\\d\\s.,]+)", RegexOption.IGNORE_CASE),
            Regex("Solde\\s*:?\\s*Ar\\s*([\\d\\s.,]+)", RegexOption.IGNORE_CASE),
            Regex("Solde\\s*:?\\s*([\\d][\\d\\s.,]*)\\s*Ar", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val match = p.find(text)
            if (match != null) {
                val parsed = parseNullableAmount(match.groupValues[1])
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun extractBonusOrCommission(text: String): Long {
        val patterns = listOf(
            Regex("Commis+ion\\s*:?\\s*(?:Ar\\s*)?([\\d\\s.,]+?)\\s*(?:Ar)?(?=\\.|\\s|$)", RegexOption.IGNORE_CASE),
            Regex("Bonus\\s*:?\\s*([\\d\\s.,]+?)\\s*Ar", RegexOption.IGNORE_CASE),
            Regex("avec\\s+commis+ion\\s*([\\d\\s.,]+?)\\s*Ar", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val match = p.find(text)
            if (match != null) {
                val value = parseAmount(match.groupValues[1])
                if (value >= 0L) return value
            }
        }
        return 0L
    }

    private fun extractFrais(text: String): Long {
        val p = Regex("Frais\\s*:?\\s*(?:Ar\\s*)?([\\d\\s.,]+?)\\s*(?:Ar)?(?=\\.|\\s|$)", RegexOption.IGNORE_CASE)
        val match = p.find(text) ?: return 0L
        return parseAmount(match.groupValues[1]).coerceAtLeast(0L)
    }

    private fun extractRef(text: String): String {
        val patterns = listOf(
            Regex("Trans\\s*ID\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("TransId\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("Ref\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
            Regex("\\bID\\s*:?\\s*([A-Za-z0-9._-]+)", RegexOption.IGNORE_CASE),
        )
        for (p in patterns) {
            val match = p.find(text)
            if (match != null) {
                val candidate = cleanRef(match.groupValues[1])
                if (candidate.length >= 4) return candidate
            }
        }
        return ""
    }

    private fun buildUniqueKey(op: CashOperator, amount: Long, ref: String, tsMillis: Long): String {
        return if (ref.isNotBlank()) "${op.name}_$ref" else "${op.name}_${amount}_$tsMillis"
    }

    fun parse(
        sender: String,
        body: String,
        timestampMillis: Long = System.currentTimeMillis(),
    ): ParsedSmsTransaction? {
        val cleanBody = body.replace('\n', ' ').replace(whitespaceRegex, " ").trim()
        if (cleanBody.length < 15) return null
        val norm = stripAccents(cleanBody)
        val lower = norm.lowercase(Locale.ROOT)
        val senderLower = sender.lowercase(Locale.ROOT)

        // 1. Try MVola / YAS formats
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

        // 2. Try Orange Money formats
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

        // 3. Try Airtel Money formats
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

        // MVola Dépôt: "Vous avez credite JEAN HONORE (0340328503) de 31 300 Ar le 01/06/26 a 08:29. ..."
        Regex(
            "Vous avez credite\\s+(.+?)\\s*\\((\\d{8,12})\\)\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
            val name = m.groupValues[1].trim()
            val phone = m.groupValues[2].trim()
            val amount = parseAmount(m.groupValues[3])
            if (amount <= 0L) return null
            val dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis)
            val time = m.groupValues[5]
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.DEPOT,
                dateKey = dateKey,
                smsTime = time,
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
            )
        }

        // MVola Crédit YAS: "Achat de credit YAS reussi: 3 600 Ar pour 0384628906. ..."
        Regex(
            "Achat de credit\\s+(?:YAS|Telma|MVola)?\\s*reussi\\s*:?\\s*([\\d\\s.,]+?)\\s*Ar\\s+pour\\s+(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // MVola JIRAMA: "9 434 Ar envoye a JIRAMA le 21/12/26 a 17:04. Raison: Achat credit JIRAMA EA. ..."
        Regex(
            "([\\d\\s.,]+?)\\s*Ar\\s+envoye\\s+a\\s+JIRAMA\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val dateKey = parseSmsDateToKey(m.groupValues[2], tsMillis)
            val time = m.groupValues[3]
            val bonusFinal = if (bonus > 0L) bonus else (TariffTables.findJiramaTier(amount)?.bonus ?: 0L)
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.JIRAMA,
                dateKey = dateKey,
                smsTime = time,
                customerName = "JIRAMA",
                customerPhone = "",
                customerRef = "JIRAMA (MVola)",
                amount = amount,
                commission = bonusFinal,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Vidinjiro MVola",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
            )
        }

        // MVola Transfert sortant: "2 000 Ar envoye a TSIORY 0387661205 le 21/12/26 a 15:44. Frais: 25 Ar. Raison: 2. ..."
        Regex(
            "([\\d\\s.,]+?)\\s*Ar\\s+envoye\\s+a\\s+(.+?)\\s+(\\d{8,12})\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            val dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis)
            val time = m.groupValues[5]
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = TxType.TRANSFERT,
                dateKey = dateKey,
                smsTime = time,
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = "Transfert nalefa",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
            )
        }

        // MVola Retrait OR Transfert entrant: "50 000 Ar recu de Andriniaina 0382281392 le 04/08/26 a 17:28. ..."
        Regex(
            "([\\d\\s.,]+?)\\s*Ar\\s+recu\\s+de\\s+(.+?)\\s+(\\d{8,12})\\s+le\\s+(\\d{2}/\\d{2}/\\d{2,4})\\s+a\\s+(\\d{2}:\\d{2})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
            val amount = parseAmount(m.groupValues[1])
            if (amount <= 0L) return null
            val name = m.groupValues[2].trim()
            val phone = m.groupValues[3].trim()
            val dateKey = parseSmsDateToKey(m.groupValues[4], tsMillis)
            val time = m.groupValues[5]
            val hasRaison = norm.contains("Raison:", ignoreCase = true)
            val isTransferIn = hasRaison && bonus == 0L
            val type = if (isTransferIn) TxType.TRANSFERT else TxType.RETRAIT
            return ParsedSmsTransaction(
                uniqueKey = buildUniqueKey(CashOperator.MVOLA, amount, ref, tsMillis),
                operator = CashOperator.MVOLA,
                txType = type,
                dateKey = dateKey,
                smsTime = time,
                customerName = name,
                customerPhone = phone,
                customerRef = buildCustomerRef(name, phone),
                amount = amount,
                commission = bonus,
                frais = frais,
                balanceAfter = balance,
                smsRef = ref,
                directionLabel = if (isTransferIn) "Transfert azo" else "Retrait MVola",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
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

        // Orange JIRAMA: "Paiement JIRAMA reussi , Numero : 257261126336042 Nov 2026 de 5991.0 Ar Nom: HANITRI . Commision : 153.0Ar. ..."
        Regex(
            "Paiement\\s+JIRAMA\\s+reussi.*?Numero\\s*:?\\s*(\\d+).*?de\\s+([\\d\\s.,]+?)\\s*Ar(?:\\s*Nom\\s*:?\\s*([^.\\n]+))?",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
                directionLabel = "Vidinjiro Orange",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
            )
        }

        // Orange Dépôt (with name): "Depot de 1000 Ar pour FANO (0325930748) reussi. ..."
        Regex(
            "Depot\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+pour\\s+(.+?)\\s*\\((\\d{8,12})\\)\\s*reussi",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // Orange Dépôt (vers numéro): "Depot de 130000 Ar vers le 0328627671 reussi. ..."
        Regex(
            "Depot\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+vers\\s+(?:le\\s+)?(\\d{8,12})\\s*reussi",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // Orange Retrait: "Retrait de 0377605082 reussi. Montant: 20000 Ar. Commission: 254 Ar. ..."
        Regex(
            "Retrait\\s+de\\s+(\\d{8,12})\\s+reussi\\.\\s*Montant\\s*:?\\s*([\\d\\s.,]+?)\\s*Ar",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // Orange Transfert sortant: "Votre transfert de 1890000 Ar vers 0328686976 est reussi. ..."
        Regex(
            "Votre\\s+transfert\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+vers\\s+(\\d{8,12})\\s+est\\s+reussi",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
                directionLabel = "Transfert nalefa",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
            )
        }

        // Orange Transfert entrant: "Vous avez recu un transfert de 5000Ar venant du 0327759018 ..."
        Regex(
            "Vous\\s+avez\\s+recu\\s+un\\s+transfert\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+venant\\s+du\\s+(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
                directionLabel = "Transfert azo",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
            )
        }

        // Orange Crédit: "Votre achat de credit Orange de 500Ar est reussi. ..."
        Regex(
            "Votre\\s+achat\\s+de\\s+credit\\s+Orange\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+est\\s+reussi",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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

        // Airtel Dépôt: "Depot de Ar10000 pour Tolotriniaina FANOMEZANTSOA *32910698.Commission 170 Ar.Solde Ar981337 ID:CI261204.0825.E10392"
        Regex(
            "Depot\\s+de\\s+Ar\\s*([\\d\\s.,]+?)\\s+pour\\s+(.+?)\\s*\\*?(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // Airtel Retrait: "Vous avez recu 10000 Ar de *37868727 avec commission 100Ar. Solde est 744347 Ar. ID: CO261203.1650.C36251"
        Regex(
            "Vous\\s+avez\\s+recu\\s+([\\d\\s.,]+?)\\s*Ar\\s+de\\s+\\*?(\\d{8,12})\\s+avec\\s+commis+ion",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        // Airtel Transfert sortant: "Vous avez transfere Ar 15000 au 333795386 pour y. ..."
        Regex(
            "Vous\\s+avez\\s+transfere\\s+Ar\\s*([\\d\\s.,]+?)\\s+au\\s+\\*?(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
                directionLabel = "Transfert nalefa",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = true,
            )
        }

        // Airtel Transfert entrant: "Vous avez recu Ar 5000 du 333795386 pour 1. ..."
        Regex(
            "Vous\\s+avez\\s+recu\\s+Ar\\s*([\\d\\s.,]+?)\\s+du\\s+\\*?(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
                directionLabel = "Transfert azo",
                sender = sender,
                rawBody = rawBody,
                timestampMillis = tsMillis,
                isCashIn = false,
            )
        }

        // Airtel Crédit: "Recharge de 1000 Ar envoyee au 331602733. Commission 50 Ar. Solde 794187 Ar. ID MO261204.1005.E07010"
        Regex(
            "Recharge\\s+de\\s+([\\d\\s.,]+?)\\s*Ar\\s+envoyee\\s+au\\s+\\*?(\\d{8,12})",
            RegexOption.IGNORE_CASE
        ).find(norm)?.let { m ->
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
            )
        }

        return null
    }
}
