package com.example.data

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SmsReader {

    private data class RawSms(
        val address: String,
        val body: String,
        val dateMillis: Long,
    )

    /**
     * Reads recent inbox SMS from the device with pre-filtering on Dispatchers.IO
     * and regex parsing on Dispatchers.Default for maximum speed on 1000-2500+ SMS inboxes.
     */
    suspend fun readInboxTransactions(
        context: Context,
        sinceDays: Int? = 30,
        maxMessages: Int = 2500,
        onProgress: ((scanned: Int, found: Int) -> Unit)? = null,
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

            // Phase 1: Fast cursor scan with cheap keyword filter
            val candidates = ArrayList<RawSms>(256)
            var totalScanned = 0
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

                while (cursor.moveToNext() && totalScanned < maxMessages) {
                    totalScanned++
                    val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                    if (body.length < 18) continue
                    val address = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
                    if (!SmsParser.mightBeTransactionSms(address, body)) continue
                    val dateMillis = if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
                    candidates.add(RawSms(address, body, dateMillis))
                }
            }

            // Phase 2: Parse filtered candidates off the IO thread
            val parsed = withContext(Dispatchers.Default) {
                val out = ArrayList<ParsedSmsTransaction>(candidates.size)
                val seenKeys = HashSet<String>(candidates.size * 2)
                for (i in candidates.indices) {
                    val raw = candidates[i]
                    val tx = SmsParser.parse(raw.address, raw.body, raw.dateMillis)
                    if (tx != null && seenKeys.add(tx.uniqueKey)) {
                        out.add(tx)
                    }
                    if (onProgress != null && (i % 40 == 0 || i == candidates.lastIndex)) {
                        onProgress(i + 1, out.size)
                    }
                }
                out
            }

            Result.success(parsed)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Tsy mbola nomena alalana hamaky SMS ny app."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
