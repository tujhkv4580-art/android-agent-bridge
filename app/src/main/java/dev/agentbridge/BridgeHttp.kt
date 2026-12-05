package dev.agentbridge

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal HTTPS client. Never call from the main thread. */
class BridgeHttp(private val config: BridgeConfig) {

    data class Response(val code: Int, val body: String, val timestamp: Long?, val signature: String?)

    /** POST a signed JSON event to the webhook. Returns the HTTP code, or -1 on error. */
    fun postEvent(json: String): Int {
        val url = config.webhookUrl
        if (!url.startsWith("https://")) return -1
        return try {
            val conn = open(url, "POST", json)
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            conn.disconnect()
            code
        } catch (e: IOException) {
            -1
        }
    }

    /** GET pending commands. The caller must verify the response signature. */
    fun fetchCommands(): Response? {
        val url = config.commandsUrl
        if (!url.startsWith("https://")) return null
        return try {
            val conn = open(url, "GET", "")
            val code = conn.responseCode
            val text = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            val ts = conn.getHeaderField("X-Bridge-Timestamp")?.toLongOrNull()
            val sig = conn.getHeaderField("X-Bridge-Signature")
            conn.disconnect()
            Response(code, text, ts, sig)
        } catch (e: IOException) {
            null
        }
    }

    private fun open(url: String, method: String, signedBody: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = false
        val ts = System.currentTimeMillis() / 1000
        conn.setRequestProperty("X-Bridge-Timestamp", ts.toString())
        conn.setRequestProperty("X-Bridge-Signature", Signer.sign(config.hmacSecret, ts, signedBody))
        val auth = config.authHeader
        val idx = auth.indexOf(':')
        if (idx > 0) conn.setRequestProperty(auth.substring(0, idx).trim(), auth.substring(idx + 1).trim())
        return conn
    }
}
