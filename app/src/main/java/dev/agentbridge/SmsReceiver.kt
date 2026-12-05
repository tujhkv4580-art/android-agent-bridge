package dev.agentbridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import org.json.JSONObject

/**
 * Forwards incoming SMS to the configured webhook (signed, HTTPS only).
 * Optional sender allowlist and OTP masking (on by default).
 * Read-only: it never replies, deletes or marks anything.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val config = BridgeConfig(context)
        if (!config.forwardSms || !config.isReady()) return

        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        // Multi-part messages arrive as several PDUs from the same sender.
        val bySender = LinkedHashMap<String, StringBuilder>()
        var timestamp = System.currentTimeMillis()
        for (p in parts) {
            val from = p.displayOriginatingAddress ?: p.originatingAddress ?: "unknown"
            bySender.getOrPut(from) { StringBuilder() }.append(p.displayMessageBody ?: "")
            timestamp = p.timestampMillis
        }

        val allow = config.smsSenderAllowlist
        val log = ActionLog(context)
        val pending = goAsync()
        Thread {
            try {
                for ((from, sb) in bySender) {
                    if (allow.isNotEmpty() && allow.none { it.equals(from, ignoreCase = true) }) {
                        log.write("sms_skipped", mapOf("reason" to "sender_not_allowed"))
                        continue
                    }
                    val masked = if (config.maskOtp) OtpMasker.mask(sb.toString())
                    else OtpMasker.Result(sb.toString(), false)
                    val event = JSONObject()
                        .put("type", "sms.received")
                        .put("from", from)
                        .put("date_ms", timestamp)
                        .put("body", masked.text)
                        .put("otp_masked", masked.masked)
                    val code = BridgeHttp(config).postEvent(event.toString())
                    log.write("sms_forwarded", mapOf("http" to code, "otp_masked" to masked.masked))
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
