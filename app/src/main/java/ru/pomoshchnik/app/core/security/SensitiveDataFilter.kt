package ru.pomoshchnik.app.core.security

object SensitiveDataFilter {
    private val cardPattern = Regex("""\b(?:\d[ -]*?){13,19}\b""")
    private val smsCodePattern = Regex("""(?iu)(код|code|otp|подтверждения)[^\d]{0,12}\d{4,8}""")
    private val passwordPattern = Regex("""(?iu)(пароль|password|пин-код|пин|pin|cvv|cvc)\s*[:=\-]?\s*\S+""")

    fun containsSensitiveData(text: String): Boolean {
        return cardPattern.containsMatchIn(text) ||
            smsCodePattern.containsMatchIn(text) ||
            passwordPattern.containsMatchIn(text)
    }
}
