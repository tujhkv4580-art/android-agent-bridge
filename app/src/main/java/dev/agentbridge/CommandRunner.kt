package dev.agentbridge

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Executes commands from the bot. Wire format (signed GET response body):
 *
 *   {"commands":[{"id":"c1","action":"read_screen"},
 *                {"id":"c2","action":"run_recipe","recipe":{...}}]}
 *
 * Actions: open_app, read_screen, read_texts, tap, type, scroll, back, home,
 *          wait, wait_for, answer_call, end_call, run_recipe.
 * Every step goes through SafetyGate. Results are POSTed back to the webhook.
 */
class CommandRunner(private val service: AgentAccessibilityService) {
    private val config = BridgeConfig(service)
    private val log = ActionLog(service)
    private val http = BridgeHttp(config)
    private val seen = LinkedHashSet<String>()

    fun pollOnce() {
        val r = http.fetchCommands() ?: return
        if (r.code !in 200..299 || r.body.isBlank()) return
        val ok = r.timestamp != null && r.signature != null &&
            Signer.verify(config.hmacSecret, r.timestamp, r.body, r.signature, System.currentTimeMillis() / 1000)
        if (!ok) {
            log.write("rejected", mapOf("reason" to "bad_signature"))
            return
        }
        val cmds = JSONObject(r.body).optJSONArray("commands") ?: return
        for (i in 0 until cmds.length()) {
            val c = cmds.getJSONObject(i)
            val id = c.optString("id")
            if (id.isEmpty() || !seen.add(id)) continue // replay protection
            if (seen.size > 500) seen.remove(seen.first())
            val result = runCommand(id, c)
            http.postEvent(result.toString())
        }
    }

    private fun runCommand(id: String, c: JSONObject): JSONObject {
        val res = JSONObject().put("type", "command.result").put("id", id)
        val done = try {
            if (c.optString("action") == "run_recipe") {
                val recipe = c.getJSONObject("recipe")
                val steps = recipe.getJSONArray("steps")
                val outputs = JSONArray()
                for (s in 0 until steps.length()) {
                    val step = steps.getJSONObject(s)
                    val out = runStep("$id.$s", step, recipe.optString("name"))
                    outputs.put(out)
                    if (!out.optBoolean("ok") && !step.optBoolean("optional")) break
                }
                res.put("recipe", recipe.optString("name")).put("steps", outputs)
                    .put("ok", (0 until outputs.length()).all {
                        outputs.getJSONObject(it).optBoolean("ok") || steps.getJSONObject(it).optBoolean("optional")
                    })
            } else {
                val out = runStep(id, c, null)
                res.put("ok", out.optBoolean("ok")).put("result", out)
            }
        } catch (t: Throwable) {
            res.put("ok", false).put("error", t.toString())
        }
        log.write("command", mapOf("id" to id, "ok" to done.optBoolean("ok")))
        return done
    }

    private fun runStep(stepId: String, step: JSONObject, recipeName: String?): JSONObject {
        val action = step.optString("action")
        val out = JSONObject().put("action", action)
        if (config.killSwitch) return out.put("ok", false).put("error", "kill_switch_on")

        // App allowlist: open_app checks its target; call actions need "@calls"; others check the foreground app.
        val pkgToCheck = when (action) {
            "open_app" -> step.optString("package")
            "answer_call", "end_call" -> SafetyGate.CALLS_PSEUDO_PACKAGE
            "back", "home", "wait" -> null
            else -> service.foregroundRoot()?.packageName?.toString()
        }
        if (action !in setOf("back", "home", "wait")) {
            val d = SafetyGate.checkPackage(config, pkgToCheck)
            if (d is SafetyGate.Decision.Deny) return out.put("ok", false).put("error", d.reason)
        }

        // Human confirmation for anything that can change state.
        val target = step.optString("text").ifEmpty { step.optString("id") }
        val needsConfirm = step.optBoolean("confirm") ||
            action in setOf("answer_call", "end_call") ||
            (action == "tap" && SafetyGate.isSensitive(target)) ||
            (action == "type" && step.optBoolean("submit"))
        if (needsConfirm) {
            val summary = step.optString("reason").ifEmpty {
                "${recipeName ?: "command"}: $action \"$target\""
            }
            val approved = SafetyGate.requestApproval(service, stepId, summary)
            log.write("confirm", mapOf("step" to stepId, "approved" to approved, "summary" to summary))
            if (!approved) return out.put("ok", false).put("error", "not_approved")
        }

        return when (action) {
            "open_app" -> {
                val intent = service.packageManager.getLaunchIntentForPackage(step.getString("package"))
                    ?: return out.put("ok", false).put("error", "app_not_installed")
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                service.startActivity(intent)
                sleep(step.optLong("settle_ms", 2500))
                out.put("ok", true)
            }
            "read_screen" -> out.put("ok", true).put("screen", ScreenReader.toJson(service.foregroundRoot()))
            "read_texts" -> out.put("ok", true).put("texts", JSONArray(ScreenReader.texts(service.foregroundRoot())))
            "tap" -> {
                val node = find(step) ?: return out.put("ok", false).put("error", "not_found")
                out.put("ok", clickNodeOrAncestor(node))
            }
            "type" -> {
                val node = (if (step.has("into_id") || step.has("into_text")) find(step, "into_") else null)
                    ?: service.foregroundRoot()?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: return out.put("ok", false).put("error", "no_input")
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, step.optString("value"))
                }
                out.put("ok", node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
            }
            "scroll" -> {
                val node = findScrollable(service.foregroundRoot()) ?: return out.put("ok", false).put("error", "no_scrollable")
                val a = if (step.optString("direction") == "backward") AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                out.put("ok", node.performAction(a))
            }
            "back" -> out.put("ok", service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            "home" -> out.put("ok", service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME))
            "wait" -> { sleep(step.optLong("ms", 1000).coerceIn(0, 10_000)); out.put("ok", true) }
            "wait_for" -> {
                val deadline = System.currentTimeMillis() + step.optLong("timeout_ms", 8000).coerceIn(0, 30_000)
                while (System.currentTimeMillis() < deadline) {
                    if (find(step) != null) return out.put("ok", true)
                    sleep(500)
                }
                out.put("ok", false).put("error", "timeout")
            }
            "answer_call" -> out.put("ok", false).put("error", "call_control_disabled")
            "end_call" -> out.put("ok", false).put("error", "call_control_disabled")
            else -> out.put("ok", false).put("error", "unknown_action")
        }
    }

    /** Find by exact text, then substring text, then view id. Optional "index". */
    private fun find(step: JSONObject, prefix: String = ""): AccessibilityNodeInfo? {
        val root = service.foregroundRoot() ?: return null
        val text = step.optString("${prefix}text")
        val id = step.optString("${prefix}id")
        val index = step.optInt("index", 0)
        val matches: List<AccessibilityNodeInfo> = when {
            text.isNotEmpty() -> {
                val all = root.findAccessibilityNodeInfosByText(text)
                val exact = all.filter {
                    it.text?.toString()?.trim().equals(text, true) ||
                        it.contentDescription?.toString()?.trim().equals(text, true)
                }
                exact.ifEmpty { all }
            }
            id.isNotEmpty() -> root.findAccessibilityNodeInfosByViewId(id)
            else -> emptyList()
        }
        return matches.getOrNull(index)
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        var hops = 0
        while (n != null && hops < 6) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
            hops++
        }
        return false
    }

    private fun findScrollable(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        if (root.isScrollable) return root
        for (i in 0 until root.childCount) {
            val found = findScrollable(root.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun sleep(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) {}
}
