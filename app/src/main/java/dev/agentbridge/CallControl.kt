package dev.agentbridge

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.TelecomManager

/**
 * Optional call module: answer or end a ringing / active call.
 * Requires the ANSWER_PHONE_CALLS runtime permission and "@calls" in the allowlist.
 * UNVERIFIED on Samsung One UI: endCall() is deprecated since Android 10 and
 * may be ignored by some builds; the UI fallback is tapping "End call" via recipe.
 */
object CallControl {
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun answer(context: Context): Boolean {
        val tm = context.getSystemService(TelecomManager::class.java) ?: return false
        return try { tm.acceptRingingCall(); true } catch (e: SecurityException) { false }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun end(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val tm = context.getSystemService(TelecomManager::class.java) ?: return false
        return try { tm.endCall() } catch (e: SecurityException) { false }
    }
}
