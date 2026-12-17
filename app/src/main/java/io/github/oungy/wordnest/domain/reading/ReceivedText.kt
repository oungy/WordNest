package io.github.oungy.wordnest.domain.reading

import io.github.oungy.wordnest.domain.chat.looksLikeKey

internal sealed interface ReceivedText {
    data class Word(val value: String) : ReceivedText
    data class Passage(val value: String) : ReceivedText
    data object Sensitive : ReceivedText
    data object TooLong : ReceivedText
    data object Unsupported : ReceivedText
}

internal fun classifyReceived(text: CharSequence?): ReceivedText {
    if (text == null) return ReceivedText.Unsupported
    if (text.length > 6000) return ReceivedText.TooLong
    val value = text.toString().trim()
    if (looksLikeKey(value)) return ReceivedText.Sensitive
    if (value.none { it in 'a'..'z' || it in 'A'..'Z' } ||
        value.any { it.isISOControl() && it !in "\t\n\r" } ||
        value.matches(Regex("""(?i)https?://\S+"""))) return ReceivedText.Unsupported
    if (value.length <= 96 && value.matches(Regex("""[A-Za-z]+(?:['’-][A-Za-z]+)*"""))) {
        return ReceivedText.Word(value)
    }
    return ReceivedText.Passage(value)
}
