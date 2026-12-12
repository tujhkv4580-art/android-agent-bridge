package dev.agentbridge

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** One plain settings screen, built in code (no layout XML, no libraries). */
class MainActivity : Activity() {
    private lateinit var config: BridgeConfig

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        config = BridgeConfig(this)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        fun label(t: String) = TextView(this).apply { text = t; setPadding(0, 24, 0, 4) }.also { col.addView(it) }
        fun field(hint: String, value: String, secret: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setText(value)
            if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }.also { col.addView(it) }
        fun check(t: String, v: Boolean) = CheckBox(this).apply { text = t; isChecked = v }.also { col.addView(it) }
        fun button(t: String, onClick: (View) -> Unit) = Button(this).apply { text = t; setOnClickListener(onClick) }.also { col.addView(it) }

        val kill = check("KILL SWITCH: stop everything / עצור הכל", config.killSwitch)
        label("Webhook URL (https)")
        val webhook = field("https://...", config.webhookUrl)
        label("Extra auth header (optional), e.g. Authorization: Bearer ...")
        val auth = field("Header: value", config.authHeader, secret = true)
        label("Shared HMAC secret (16+ chars)")
        val secret = field("secret", config.hmacSecret, secret = true)
        label("Commands URL (https, optional; empty = action API off)")
        val commands = field("https://...", config.commandsUrl)
        label("Poll every N seconds (10-3600)")
        val poll = field("30", config.pollSeconds.toString())
        label("Allowed apps (package names, comma separated; @calls is unused: call control disabled in no-SMS build)")
        val pkgs = field("com.example.app", config.allowedPackages.joinToString(","))
        label("One-time codes on screen are always masked")

        button("Save") {
            config.killSwitch = kill.isChecked
            config.webhookUrl = webhook.text.toString()
            config.authHeader = auth.text.toString()
            config.hmacSecret = secret.text.toString()
            config.commandsUrl = commands.text.toString()
            config.pollSeconds = poll.text.toString().toIntOrNull() ?: 30
            config.allowedPackages = BridgeConfig.splitList(pkgs.text.toString())
            ActionLog(this).write("settings_saved", mapOf("kill" to config.killSwitch))
            val msg = if (config.isReady() || config.killSwitch) "Saved" else "Saved, but webhook must be https and secret 16+ chars"
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
        button("Grant notification permission") {
            val perms = mutableListOf<String>()
            if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
            if (perms.isNotEmpty()) requestPermissions(perms.toTypedArray(), 1)
        }
        button("Open Accessibility settings") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        label("Local action log (last 50)")
        val logView = TextView(this).apply { textSize = 11f }
        col.addView(logView)
        button("Refresh log") { logView.text = ActionLog(this).tail().joinToString("\n") }
        logView.text = ActionLog(this).tail().joinToString("\n")

        setContentView(ScrollView(this).apply { addView(col) })
    }
}
