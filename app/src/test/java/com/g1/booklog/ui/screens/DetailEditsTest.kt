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

    @Test fun `다른 곳에서 담은 필사를 편집 중인 값에 더한다`() {
        fun h(vararg t: String) = t.map { com.g1.booklog.data.model.Highlight(it) }
        fun s(vararg t: String) = com.g1.booklog.data.model.encodeHighlights(h(*t))
        val edits = DetailEdits(Book(title = "책", author = "", highlights = s("가"))).copy(highlights = h("가", "편집"))
        // 새로 담긴 것만 더하고 편집하던 것은 그대로 둔다
        assertEquals(h("가", "편집", "나"), edits.withCollected(s("가"), s("가", "나")).highlights)
        // 이미 있는 것, 바뀐 것이 없는 것, 앞부분이 달라진 것은 건드리지 않는다
        assertEquals(edits, edits.withCollected(s("가"), s("가", "편집")))
        assertEquals(edits, edits.withCollected(s("가"), s("가")))
        assertEquals(edits, edits.withCollected(s("가"), s("다", "라")))
        assertEquals(h("가", "편집", "첫"), edits.withCollected("", s("첫")).highlights)
    }
}
