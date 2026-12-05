package dev.agentbridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The safety layer. Every command passes through here before it touches the screen.
 *
 * 1. Kill switch: if on, everything is refused.
 * 2. Per-app allowlist: the foreground app (or the app to open) must be allowed.
 * 3. Human confirmation: state-changing steps (marked confirm=true by the recipe,
 *    OR whose target text matches a sensitive word list, OR call control) block until
 *    the user taps Approve in a notification. No answer within the timeout = Deny.
 */
object SafetyGate {
    const val CALLS_PSEUDO_PACKAGE = "@calls"
    private const val CHANNEL = "agent_bridge_confirm"
    private const val TIMEOUT_MINUTES = 5L

    /**
     * Words that make a tap need approval no matter what the bot says.
     * English + Hebrew. Matching is case-insensitive substring.
     */
    val SENSITIVE_WORDS = listOf(
        "buy", "pay", "place order", "checkout", "purchase", "confirm", "submit",
        "book", "reserve", "cancel", "delete", "remove", "send", "transfer", "subscribe",
        "אישור", "אשר", "תשלום", "לתשלום", "שלם", "רכישה", "לרכישה", "קנה", "הזמן", "הזמנה",
        "קבע", "לקבוע", "קביעת", "החלף", "החלפת", "ביטול", "בטל", "מחק", "מחיקה",
        "שלח", "שליחה", "העבר", "העברה", "הרשמה",
    )

    fun isSensitive(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val t = text.lowercase()
        return SENSITIVE_WORDS.any { t.contains(it) }
    }

    sealed class Decision {
        object Allow : Decision()
        data class Deny(val reason: String) : Decision()
    }

    fun checkPackage(config: BridgeConfig, pkg: String?): Decision {
        if (config.killSwitch) return Decision.Deny("kill_switch_on")
        if (pkg == null) return Decision.Deny("no_foreground_app")
        return if (pkg in config.allowedPackages) Decision.Allow
        else Decision.Deny("app_not_allowed:$pkg")
    }

    // ---- confirmation notifications ----

    private class Pending(val latch: CountDownLatch = CountDownLatch(1), val approved: AtomicBoolean = AtomicBoolean(false))
    private val pending = ConcurrentHashMap<String, Pending>()

    /** Blocks the calling (background) thread until approve / deny / timeout. */
    fun requestApproval(context: Context, requestId: String, summary: String): Boolean {
        val p = Pending()
        pending[requestId] = p
        notify(context, requestId, summary)
        val answered = p.latch.await(TIMEOUT_MINUTES, TimeUnit.MINUTES)
        pending.remove(requestId)
        context.getSystemService(NotificationManager::class.java).cancel(requestId.hashCode())
        return answered && p.approved.get()
    }

    /** Called by ConfirmReceiver. */
    fun resolve(requestId: String, approved: Boolean) {
        val p = pending[requestId] ?: return
        p.approved.set(approved)
        p.latch.countDown()
    }

    private fun notify(context: Context, requestId: String, summary: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Approvals", NotificationManager.IMPORTANCE_HIGH)
        )
        fun action(approve: Boolean): Notification.Action {
            val i = Intent(context, ConfirmReceiver::class.java)
                .putExtra(ConfirmReceiver.EXTRA_ID, requestId)
                .putExtra(ConfirmReceiver.EXTRA_APPROVE, approve)
            val pi = PendingIntent.getBroadcast(
                context,
                (requestId + approve).hashCode(),
                i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val label = if (approve) "Approve / אשר" else "Deny / דחה"
            val icon = Icon.createWithResource(
                context,
                if (approve) android.R.drawable.ic_menu_send else android.R.drawable.ic_menu_close_clear_cancel,
            )
            return Notification.Action.Builder(icon, label, pi).build()
        }
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("The agent wants to act / הסוכן מבקש לבצע פעולה")
            .setContentText(summary)
            .setStyle(Notification.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .addAction(action(true))
            .addAction(action(false))
            .build()
        nm.notify(requestId.hashCode(), n)
    }
}
