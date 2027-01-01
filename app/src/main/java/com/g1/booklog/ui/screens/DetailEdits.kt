package com.g1.booklog.ui.screens

import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ENTRY_SEP
import com.g1.booklog.data.model.Highlight
import com.g1.booklog.data.model.encodeHighlights
import com.g1.booklog.data.model.parseHighlights
import java.io.Serializable

// 예전 메모에 붙은 날짜의 구분자 (비인쇄 문자 — 사용자 입력 불가)
private const val DATE_SEP = "\u0002"

/** 책 상세에서 편집 중인 값. 화면이 새로 만들어질 때 남길 수 있도록 Serializable로 둔다. */
internal data class DetailEdits(
    val book: Book,
    val review: String,
    val memos: List<String>,
    val highlights: List<Highlight>
) : Serializable {
    constructor(book: Book) : this(book, book.review, parseMemos(book.memo), parseHighlights(book.highlights))

    fun toBook(): Book =
        book.copy(review = review, memo = encodeMemos(memos), highlights = encodeHighlights(highlights))
}

/**
 * 이 화면을 열어 둔 사이 다른 곳에서 담은 필사를 더한다. 그대로 두면 저장할 때 새 필사를 덮어쓴다.
 * 필사는 늘 끝에 붙으므로 [before]에서 [stored]로 늘어난 뒷부분만 가져온다.
 */
internal fun DetailEdits.withCollected(before: String, stored: String): DetailEdits {
    val old = parseHighlights(before)
    val now = parseHighlights(stored)
    if (now.size <= old.size || now.take(old.size) != old) return this
    val added = now.drop(old.size).filter { it !in highlights }
    return if (added.isEmpty()) this else copy(highlights = highlights.filter { it.text.isNotBlank() } + added)
}

private fun parseMemos(raw: String): List<String> =
    raw.split(ENTRY_SEP).map { it.substringAfter(DATE_SEP) }.filter { it.isNotBlank() }

private fun encodeMemos(entries: List<String>): String =
    entries.filter { it.isNotBlank() }.joinToString(ENTRY_SEP)

/** 상세 화면에서 고칠 수 있는 값만 모은다. 예전 형식으로 저장된 메모와 필사도 같은 모양으로 맞춰 비교한다. */
internal fun Book.editableValues(): List<Any?> = listOf(
    status, startDate, endDate, rating, coverImageUrl, review,
    encodeMemos(parseMemos(memo)),
    encodeHighlights(parseHighlights(highlights))
)
