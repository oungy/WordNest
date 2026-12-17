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

internal fun selectNewWords(books: List<List<String>>, limit: Int): List<String> {
    val queues = books.map { it.iterator() }
    val selected = linkedSetOf<String>()
    while (selected.size < limit) {
        val beforeRound = selected.size
        for (queue in queues) {
            while (queue.hasNext()) {
                if (selected.add(queue.next())) break
            }
            if (selected.size == limit) break
        }
        if (selected.size == beforeRound) break
    }
    return selected.toList()
}
