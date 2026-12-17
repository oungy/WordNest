package io.github.oungy.wordnest.domain

internal enum class Rating { Forgot, Unsure, Remembered }

internal const val ReviewRuleVersion = 1

internal fun reviewInterval(rating: Rating, previousDays: Int?): Int = when (rating) {
    Rating.Forgot -> 1
    Rating.Unsure -> 2
    Rating.Remembered -> ((previousDays ?: 0) * 2).coerceIn(3, 30)
}

// The first non-empty book takes one turn as the lead per persisted plan.
// Reopening a day, skipping days and selecting more books than the daily goal
// must not keep giving the same books all the first slots.
internal fun planBookOrder(selected: List<String>, previous: List<String>, active: Set<String>): List<String> {
    if (selected.size < 2 || active.isEmpty()) return selected
    val sameBooks = previous.size == selected.size && previous.toSet() == selected.toSet()
    val order = if (sameBooks) previous.drop(1) + previous.first() else selected
    val lead = order.indexOfFirst { it in active }
    return if (lead <= 0) order else order.drop(lead) + order.take(lead)
}

internal data class WordChoice(val wordId: String, val bookIndex: Int)

internal fun selectNewWords(books: List<List<String>>, limit: Int): List<WordChoice> {
    val queues = books.map { it.iterator() }
    val seen = mutableSetOf<String>()
    val selected = mutableListOf<WordChoice>()
    while (selected.size < limit) {
        val beforeRound = selected.size
        for ((index, queue) in queues.withIndex()) {
            while (queue.hasNext()) {
                val id = queue.next()
                if (seen.add(id)) {
                    selected.add(WordChoice(id, index))
                    break
                }
            }
            if (selected.size == limit) break
        }
        if (selected.size == beforeRound) break
    }
    return selected
}

internal fun afterBook(order: List<String>, last: String?): List<String> {
    val next = order.indexOf(last) + 1
    return if (next == 0 || next == order.size) order else order.drop(next) + order.take(next)
}
