package com.g1.booklog.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearShelfTest {
    @Test
    fun `어떤 권수든 칸을 벗어나지 않는다`() {
        for (room in listOf(36f, 40f, 50f, 90f)) for (count in 0..40) for (seed in 0..30) {
            val spines = shelve(count, room, seed)
            assertEquals(minOf(count, (room / 3f).toInt()), spines.size)
            spines.forEach { assertTrue("$count $room $seed $it", it.x >= -0.01f && it.x + it.width <= room + 0.01f) }
            spines.zipWithNext().forEach { (a, b) -> assertTrue(b.x >= a.x + a.width - 0.01f && a.color != b.color) }
        }
    }

    @Test
    fun `다시 열어도 같은 모양이다`() = assertEquals(shelve(5, 40f, 7), shelve(5, 40f, 7))
}
