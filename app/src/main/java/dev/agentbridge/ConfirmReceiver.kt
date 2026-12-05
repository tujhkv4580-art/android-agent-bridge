package dev.agentbridge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the Approve / Deny taps from the confirmation notification. */
class ConfirmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val approve = intent.getBooleanExtra(EXTRA_APPROVE, false)
        ActionLog(context).write("approval", mapOf("request" to id, "approved" to approve))
        SafetyGate.resolve(id, approve)
    }

    companion object {
        const val EXTRA_ID = "request_id"
        const val EXTRA_APPROVE = "approve"
    }
}
