package com.example.data

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsReader {

    /**
     * Reads recent inbox SMS from the device and returns all recognized CashPoint transactions.
     * Caller must hold android.permission.READ_SMS before calling this function.
     */
    suspend fun readInboxTransactions(
        context: Context,
        sinceDays: Int? = 30,
        maxMessages: Int = 600,
    ): Result<List<ParsedSmsTransaction>> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val projection = arrayOf(
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
            )
            val selection = if (sinceDays != null && sinceDays > 0) {
                "${Telephony.Sms.DATE} >= ?"
            } else {
                null
            }
            val selectionArgs = if (sinceDays != null && sinceDays > 0) {
                val cutoff = System.currentTimeMillis() - sinceDays * 86_400_000L
                arrayOf(cutoff.toString())
            } else {
                null
            }

            val parsed = mutableListOf<ParsedSmsTransaction>()
            val seenKeys = mutableSetOf<String>()

            resolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                var scanned = 0

                while (cursor.moveToNext() && scanned < maxMessages) {
                    scanned++
                    val address = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    val dateMillis = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    if (body.isBlank()) continue

                    val tx = SmsParser.parse(address, body, dateMillis)
                    if (tx != null && seenKeys.add(tx.uniqueKey)) {
                        parsed.add(tx)
                    }
                }
            }

            Result.success(parsed)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Tsy mbola nomena alalana hamaky SMS ny app."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
