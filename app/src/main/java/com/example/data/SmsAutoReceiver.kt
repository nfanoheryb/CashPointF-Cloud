package com.example.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Lightweight in-process signal notifying CashPointViewModel whenever a new
 * MVola / Orange / Airtel transaction SMS arrives while the app is open.
 */
object SmsAutoEvents {
    private val _incomingSmsSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val incomingSmsSignal: SharedFlow<Unit> = _incomingSmsSignal.asSharedFlow()

    fun notifyIncomingSms() {
        _incomingSmsSignal.tryEmit(Unit)
    }
}

/**
 * Captures incoming transaction SMS automatically (even offline or when the app is closed),
 * parses them with SmsParser, and places them into OfflineCacheStore's persistent queue.
 * CashPointViewModel drains this queue into Firestore's offline cache automatically.
 */
class SmsAutoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }
            .getOrNull()
            ?: return
        if (messages.isEmpty()) return

        val grouped = LinkedHashMap<String, Pair<StringBuilder, Long>>()
        for (msg in messages) {
            val sender = msg.displayOriginatingAddress ?: msg.originatingAddress.orEmpty()
            val body = msg.messageBody ?: continue
            val ts = msg.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val existing = grouped[sender]
            if (existing == null) {
                grouped[sender] = StringBuilder(body) to ts
            } else {
                existing.first.append(body)
            }
        }

        val cache = OfflineCacheStore(context.applicationContext)
        var queuedAny = false
        for ((sender, pair) in grouped) {
            val parsed = SmsParser.parse(sender, pair.first.toString(), pair.second) ?: continue
            cache.enqueuePendingSms(parsed)
            queuedAny = true
        }
        if (queuedAny) {
            SmsAutoEvents.notifyIncomingSms()
        }
    }
}
