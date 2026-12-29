package com.g1.booklog.data

import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingStatus
import com.g1.booklog.data.model.withStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookStatusTest {
    private val book = Book(title = "책", author = "지은이")

    @Test
    fun `완료로 바꾸면 완료일과 시작일이 채워진다`() {
        val done = book.withStatus(ReadingStatus.COMPLETED, now = 100)
        assertEquals(100L, done.endDate)
        assertEquals(100L, done.startDate)
    }

    @Test
    fun `이미 있는 날짜는 덮어쓰지 않는다`() {
        val done = book.copy(startDate = 10, endDate = 20).withStatus(ReadingStatus.COMPLETED, now = 100)
        assertEquals(10L, done.startDate)
        assertEquals(20L, done.endDate)
    }

    @Test
    fun `다시 읽으면 완료일을 비운다`() {
        assertNull(book.copy(endDate = 20).withStatus(ReadingStatus.READING, now = 100).endDate)
    }
}
