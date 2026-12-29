package com.g1.booklog.data

import com.g1.booklog.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class BookStatusDateTest {
    private val now = 5_000L
    private fun book(status: ReadingStatus, start: Long? = null, end: Long? = null) =
        Book(title = "책", author = "지은이", status = status, startDate = start, endDate = end)

    @Test fun `독서완료로 바꾸면 완료일이 오늘로 채워진다`() {
        val done = book(ReadingStatus.READING, start = 1_000L).withStatus(ReadingStatus.COMPLETED, now)
        assertEquals(book(ReadingStatus.COMPLETED, 1_000L, now).copy(createdAt = done.createdAt, updatedAt = done.updatedAt), done)
    }

    @Test fun `이미 있는 완료일은 바꾸지 않는다`() {
        assertEquals(2_000L, book(ReadingStatus.WANT_TO_READ, end = 2_000L).withStatus(ReadingStatus.COMPLETED, now).endDate)
    }

    @Test fun `독서중으로 바꾸면 완료일을 비우고 시작일을 채운다`() {
        val reading = book(ReadingStatus.COMPLETED, end = 2_000L).withStatus(ReadingStatus.READING, now)
        assertEquals(now, reading.startDate)
        assertEquals(null, reading.endDate)
    }

    @Test fun `이미 있는 시작일은 바꾸지 않는다`() {
        assertEquals(1_000L, book(ReadingStatus.COMPLETED, start = 1_000L).withStatus(ReadingStatus.READING, now).startDate)
    }

    @Test fun `독서예정으로 바꾸면 날짜를 그대로 둔다`() {
        val want = book(ReadingStatus.COMPLETED, 1_000L, 2_000L).withStatus(ReadingStatus.WANT_TO_READ, now)
        assertEquals(ReadingStatus.WANT_TO_READ, want.status)
        assertEquals(1_000L, want.startDate)
        assertEquals(2_000L, want.endDate)
    }

    @Test fun `이미 독서완료인 책의 빈 완료일은 채우지 않는다`() {
        val old = book(ReadingStatus.COMPLETED)
        assertEquals(old, old.withStatus(ReadingStatus.COMPLETED, now))
    }
}
