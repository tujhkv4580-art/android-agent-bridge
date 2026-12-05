package dev.agentbridge

import android.content.Context
import android.content.SharedPreferences

/**
 * All settings live in one private SharedPreferences file.
 * TODO: move secrets to EncryptedSharedPreferences / Android Keystore
 * (kept dependency-free for this first version).
 */
class BridgeConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("bridge", Context.MODE_PRIVATE)

    /** Global kill switch. When true, nothing is forwarded and no action runs. */
    var killSwitch: Boolean
        get() = prefs.getBoolean(K_KILL, true) // OFF by default until configured
        set(v) = prefs.edit().putBoolean(K_KILL, v).apply()

    /** HTTPS URL that receives events (for example a Grok Bot routine webhook). */
    var webhookUrl: String
        get() = prefs.getString(K_WEBHOOK, "") ?: ""
        set(v) = prefs.edit().putString(K_WEBHOOK, v.trim()).apply()

    /** Optional extra header for the receiver's own key, e.g. "Authorization: Bearer ...". */
    var authHeader: String
        get() = prefs.getString(K_AUTH, "") ?: ""
        set(v) = prefs.edit().putString(K_AUTH, v.trim()).apply()

    /** Shared secret used to sign every request and verify every command (HMAC-SHA256). */
    var hmacSecret: String
        get() = prefs.getString(K_SECRET, "") ?: ""
        set(v) = prefs.edit().putString(K_SECRET, v).apply()

    /** HTTPS URL the phone polls for commands. Empty = action API disabled. */
    var commandsUrl: String
        get() = prefs.getString(K_COMMANDS, "") ?: ""
        set(v) = prefs.edit().putString(K_COMMANDS, v.trim()).apply()

    var pollSeconds: Int
        get() = prefs.getInt(K_POLL, 30).coerceIn(10, 3600)
        set(v) = prefs.edit().putInt(K_POLL, v).apply()

    /** Package names the accessibility service may read or act on. Empty = none. */
    var allowedPackages: Set<String>
        get() = splitList(prefs.getString(K_PACKAGES, "") ?: "")
        set(v) = prefs.edit().putString(K_PACKAGES, v.joinToString(",")).apply()

    /** SMS senders to forward. Empty = forward every sender. */
    var smsSenderAllowlist: Set<String>
        get() = splitList(prefs.getString(K_SENDERS, "") ?: "")
        set(v) = prefs.edit().putString(K_SENDERS, v.joinToString(",")).apply()

    var maskOtp: Boolean
        get() = prefs.getBoolean(K_MASK, true)
        set(v) = prefs.edit().putBoolean(K_MASK, v).apply()

    var forwardSms: Boolean
        get() = prefs.getBoolean(K_FWD_SMS, false)
        set(v) = prefs.edit().putBoolean(K_FWD_SMS, v).apply()

    fun isReady(): Boolean =
        !killSwitch && webhookUrl.startsWith("https://") && hmacSecret.length >= 16

    companion object {
        private const val K_KILL = "kill_switch"
        private const val K_WEBHOOK = "webhook_url"
        private const val K_AUTH = "auth_header"
        private const val K_SECRET = "hmac_secret"
        private const val K_COMMANDS = "commands_url"
        private const val K_POLL = "poll_seconds"
        private const val K_PACKAGES = "allowed_packages"
        private const val K_SENDERS = "sms_senders"
        private const val K_MASK = "mask_otp"
        private const val K_FWD_SMS = "forward_sms"

        fun splitList(s: String): Set<String> =
            s.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
}
