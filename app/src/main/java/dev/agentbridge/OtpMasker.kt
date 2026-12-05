package dev.agentbridge

/**
 * Masks one-time codes before anything leaves the phone.
 * Same rules as sms-digest/parse_sms.py in grok-personal-automations,
 * and as hebrew-agent-toolkit's mask_otp(): keyword, up to 30 non-digit
 * characters of filler, then a 4-8 digit code (or 3-4 + dash/space + 3-4).
 * Privacy over recall: a false positive only hides a number.
 */
object OtpMasker {
    private val KEYWORDS =
        "\\b(?:verification|auth(?:entication)?|security|confirmation|login)\\s+code\\b|" +
            "\\bone[-\\s]?time\\s+(?:code|password|pin)\\b|" +
            "\\b(?:otp|passcode|pin|code)\\b|" +
            "קוד|סיסמ[הת]|קודך"

    private val OTP = Regex(
        "((?:$KEYWORDS)[^\\d\\n]{0,30}?)(\\d{3,4}[- ]\\d{3,4}|\\d{4,8})",
        RegexOption.IGNORE_CASE,
    )

    data class Result(val text: String, val masked: Boolean)

    fun mask(body: String): Result {
        if (body.isEmpty()) return Result(body, false)
        val out = OTP.replace(body) { m -> m.groupValues[1] + "[CODE]" }
        return Result(out, out != body)
    }
}
