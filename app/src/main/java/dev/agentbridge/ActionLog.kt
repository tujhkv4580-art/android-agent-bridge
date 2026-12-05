package dev.agentbridge

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Append-only local log (JSON lines) of every event, command and decision. */
class ActionLog(context: Context) {
    private val file = File(context.applicationContext.filesDir, "action-log.jsonl")

    @Synchronized
    fun write(kind: String, fields: Map<String, Any?>) {
        val o = JSONObject()
        o.put("t", System.currentTimeMillis())
        o.put("kind", kind)
        for ((k, v) in fields) o.put(k, v ?: JSONObject.NULL)
        file.appendText(o.toString() + "\n")
        if (file.length() > MAX_BYTES) trim()
    }

    fun tail(lines: Int = 50): List<String> =
        if (!file.exists()) emptyList() else file.readLines().takeLast(lines)

    private fun trim() {
        val keep = file.readLines().takeLast(2000)
        file.writeText(keep.joinToString("\n", postfix = "\n"))
    }

    companion object { private const val MAX_BYTES = 1_000_000L }
}
