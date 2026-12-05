package dev.agentbridge

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/** Serializes the accessibility tree to compact JSON. Password fields are hidden, OTPs masked. */
object ScreenReader {
    private const val MAX_NODES = 400
    private const val MAX_DEPTH = 30

    fun toJson(root: AccessibilityNodeInfo?): JSONObject {
        val out = JSONObject()
        if (root == null) return out.put("error", "no_window")
        out.put("package", root.packageName?.toString())
        val counter = intArrayOf(0)
        out.put("root", node(root, 0, counter))
        out.put("truncated", counter[0] >= MAX_NODES)
        return out
    }

    private fun node(n: AccessibilityNodeInfo, depth: Int, counter: IntArray): JSONObject {
        counter[0]++
        val o = JSONObject()
        o.put("cls", n.className?.toString()?.substringAfterLast('.'))
        val text = n.text?.toString()
        if (n.isPassword) o.put("text", "[hidden]")
        else if (!text.isNullOrEmpty()) o.put("text", OtpMasker.mask(text).text)
        n.contentDescription?.toString()?.takeIf { it.isNotEmpty() }?.let { o.put("desc", it) }
        n.viewIdResourceName?.let { o.put("id", it) }
        if (n.isClickable) o.put("click", true)
        if (n.isEditable) o.put("edit", true)
        if (n.isScrollable) o.put("scroll", true)
        val r = Rect()
        n.getBoundsInScreen(r)
        o.put("b", JSONArray(listOf(r.left, r.top, r.right, r.bottom)))
        if (depth < MAX_DEPTH && n.childCount > 0) {
            val kids = JSONArray()
            for (i in 0 until n.childCount) {
                if (counter[0] >= MAX_NODES) break
                val c = n.getChild(i) ?: continue
                kids.put(node(c, depth + 1, counter))
            }
            if (kids.length() > 0) o.put("kids", kids)
        }
        return o
    }

    /** All visible texts, top to bottom. Useful for transcript bubbles. */
    fun texts(root: AccessibilityNodeInfo?): List<String> {
        val out = ArrayList<String>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            if (out.size > MAX_NODES || depth > MAX_DEPTH) return
            if (!n.isPassword) n.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(OtpMasker.mask(it).text) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, depth + 1) }
        }
        root?.let { walk(it, 0) }
        return out
    }
}
