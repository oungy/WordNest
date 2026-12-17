package io.github.oungy.wordnest.ui.learning

/** Respect the local engine's per-utterance limit. Prefer paragraph and word boundaries. */
internal fun speechChunks(text: String, maxLength: Int): List<String> {
    require(maxLength >= 2)
    val parts = mutableListOf<String>()
    var start = 0
    while (text.length - start > maxLength) {
        val end = start + maxLength
        val paragraph = text.lastIndexOf('\n', end - 1)
        val space = text.lastIndexOf(' ', end - 1)
        val stop = when {
            paragraph >= start + maxLength / 2 -> paragraph + 1
            space >= start -> space + 1
            text[end - 1].isHighSurrogate() -> end - 1
            else -> end
        }
        val part = text.substring(start, stop)
        if (part.isNotBlank()) parts += part
        start = stop
    }
    val part = text.substring(start)
    if (part.isNotBlank()) parts += part
    return parts
}
