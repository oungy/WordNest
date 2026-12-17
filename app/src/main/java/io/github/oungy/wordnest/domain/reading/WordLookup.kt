package io.github.oungy.wordnest.domain.reading

import java.util.Locale

// Keep contractions and hyphenated words together. Do not cross quotation marks,
// paragraph boundaries or punctuation when locating a touched character.
private val token = Regex("""[A-Za-z]+(?:['’-][A-Za-z]+)*""")

internal fun wordAt(text: String, offset: Int): String? {
    if (offset !in text.indices) return null
    return token.findAll(text).takeWhile { it.range.first <= offset }
        .firstOrNull { offset in it.range }?.value?.takeIf { it.length <= 96 }
}

private val irregular = mapOf(
    "am" to "be", "is" to "be", "are" to "be", "was" to "be", "were" to "be", "been" to "be",
    "has" to "have", "had" to "have", "did" to "do", "done" to "do", "does" to "do",
    "went" to "go", "gone" to "go", "made" to "make", "came" to "come", "took" to "take",
    "taken" to "take", "given" to "give", "gave" to "give", "found" to "find", "ran" to "run",
    "saw" to "see", "seen" to "see", "thought" to "think", "felt" to "feel", "said" to "say",
    "told" to "tell", "heard" to "hear", "wrote" to "write", "written" to "write", "built" to "build",
    "kept" to "keep", "sat" to "sit", "stood" to "stand", "knew" to "know", "known" to "know",
    "bought" to "buy", "brought" to "bring", "began" to "begin", "begun" to "begin",
    "left" to "leave", "chose" to "choose", "chosen" to "choose", "caught" to "catch",
    "children" to "child", "men" to "man", "women" to "woman", "feet" to "foot", "teeth" to "tooth",
    "mice" to "mouse", "better" to "good", "best" to "good", "worse" to "bad", "worst" to "bad",
    "can't" to "can", "won't" to "will", "don't" to "do", "couldn't" to "could",
)

// Suggestions only. Keep the original spelling first and never treat a suggested
// form as an exact hit for article coverage or as a replacement for a stable ID.
internal fun lookupForms(raw: String): List<String> = buildSet {
    val word = raw.trim().lowercase(Locale.ROOT).replace('’', '\'')
    if (word.length !in 1..96) return@buildSet
    add(word)
    irregular[word]?.let { add(it) }
    if (word.endsWith("'s")) add(word.dropLast(2))
    if (word.length <= 3) return@buildSet
    if (word.endsWith("ies") || word.endsWith("ied")) add(word.dropLast(3) + "y")
    if (word.endsWith("es")) add(word.dropLast(2))
    if (word.endsWith('s') && !word.endsWith("ss")) add(word.dropLast(1))
    for (suffix in listOf("ing", "ed", "er", "est")) {
        if (word.endsWith(suffix) && word.length >= suffix.length + 2) {
            val root = word.dropLast(suffix.length)
            if (root.endsWith('i')) add(root.dropLast(1) + "y")
            if (root.last() == root[root.lastIndex - 1]) add(root.dropLast(1))
            add(root)
            add(root + "e")
        }
    }
}.toList()
