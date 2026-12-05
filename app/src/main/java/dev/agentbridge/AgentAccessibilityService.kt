package dev.agentbridge

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.HandlerThread
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * The action API. While this service is enabled (Settings > Accessibility),
 * it polls the commands URL on a background thread and runs verified commands
 * through SafetyGate. It never acts on its own initiative.
 */
class AgentAccessibilityService : AccessibilityService() {
    private lateinit var worker: HandlerThread
    private lateinit var handler: Handler
    private lateinit var runner: CommandRunner

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        worker = HandlerThread("agent-bridge-commands").also { it.start() }
        handler = Handler(worker.looper)
        runner = CommandRunner(this)
        ActionLog(this).write("service", mapOf("state" to "connected"))
        handler.post(pollLoop)
    }

    private val pollLoop = object : Runnable {
        override fun run() {
            val config = BridgeConfig(this@AgentAccessibilityService)
            try {
                if (!config.killSwitch && config.commandsUrl.isNotEmpty()) runner.pollOnce()
            } catch (t: Throwable) {
                ActionLog(this@AgentAccessibilityService).write("error", mapOf("where" to "poll", "msg" to t.toString()))
            }
            handler.postDelayed(this, config.pollSeconds * 1000L)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally passive: no event-driven actions. Recipes poll the screen when they need it.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        if (::worker.isInitialized) worker.quitSafely()
        super.onDestroy()
    }

    fun foregroundRoot(): AccessibilityNodeInfo? = rootInActiveWindow

    companion object {
        @Volatile var instance: AgentAccessibilityService? = null
    }
}
