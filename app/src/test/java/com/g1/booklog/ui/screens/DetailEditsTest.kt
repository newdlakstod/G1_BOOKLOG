package com.g1.booklog.ui.screens

import com.g1.booklog.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.*

class DetailEditsTest {
    private val book = Book(
        id = 7, title = "책", author = "지은이", status = ReadingStatus.READING, startDate = 1_000L, rating = 3f,
        review = "평", memo = "2026.01.01\u0002예전 메모${ENTRY_SEP}새 메모",
        highlights = encodeHighlights(listOf(Highlight("문장", 12), Highlight("쪽수 없음")))
    )

    private fun DetailEdits.savedAndRestored(): DetailEdits {
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(this) }.toByteArray()
        return ObjectInputStream(ByteArrayInputStream(bytes)).readObject() as DetailEdits
    }

    @Test fun `편집 중인 값은 저장했다 되살려도 그대로다`() {
        val edits = DetailEdits(book).let {
            it.copy(
                book = it.book.withStatus(ReadingStatus.COMPLETED, 5_000L), review = "고친 평",
                memos = it.memos + "" + "더 쓴 메모", highlights = it.highlights + Highlight("새 문장", 99)
            )
        }
        assertEquals(edits, edits.savedAndRestored())
    }

    @Test fun `빈 목록과 한 줄짜리 목록도 되살린다`() {
        val empty = DetailEdits(Book(title = "책", author = "지은이"))
        assertEquals(empty, empty.savedAndRestored())
        val one = empty.copy(memos = listOf(""), highlights = listOf(Highlight("")))
        assertEquals(one, one.savedAndRestored())
    }

    @Test fun `고치지 않았으면 예전 형식의 메모도 바뀐 것으로 보지 않는다`() {
        assertEquals(book.editableValues(), DetailEdits(book).toBook().editableValues())
    }
}
