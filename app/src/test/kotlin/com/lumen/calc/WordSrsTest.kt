package com.lumen.calc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordSrsTest {
    @Test
    fun goodRatingSchedulesNextReview() {
        val word = VocabWord(id = 1, word = "apple", meaning = "苹果")
        val first = WordSrs.rate(word, 4, 0L)
        assertEquals(1, first.reps)
        assertTrue(first.intervalDays in 1..10)
        assertTrue(first.dueAt > 0L)
        val second = WordSrs.rate(first, 4, 0L)
        assertTrue(second.intervalDays >= first.intervalDays)
        assertTrue(second.reps == 2)
    }

    @Test
    fun forgotRatingResetsIntervalAndCountsLapse() {
        val word = VocabWord(id = 2, word = "book", meaning = "书", reps = 3, intervalDays = 30, lapses = 0)
        val again = WordSrs.rate(word, 0, 1000L)
        assertEquals(0, again.intervalDays)
        assertEquals(1, again.lapses)
        assertEquals(1000L + 10 * 60_000L, again.dueAt)
    }
}
