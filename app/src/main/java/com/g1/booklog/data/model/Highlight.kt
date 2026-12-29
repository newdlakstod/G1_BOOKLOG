package com.g1.booklog.data.model

import java.io.Serializable

/** 메모와 필사 항목을 한 문자열에 담을 때의 구분자 (비인쇄 문자, 사용자 입력 불가) */
const val ENTRY_SEP = "\u0001"

/** 필사 글과 쪽수 사이의 구분자. 쪽수 없는 예전 필사는 이 문자가 없어 그대로 읽힌다. */
private const val PAGE_SEP = "\u0002"

/** 필사 한 항목 */
data class Highlight(val text: String, val page: Int? = null) : Serializable

fun parseHighlights(stored: String): List<Highlight> = stored.split(ENTRY_SEP).map { entry ->
    Highlight(entry.substringBefore(PAGE_SEP), entry.substringAfter(PAGE_SEP, "").toIntOrNull())
}.filter { it.text.isNotBlank() }

fun encodeHighlights(entries: List<Highlight>): String = entries.filter { it.text.isNotBlank() }
    .joinToString(ENTRY_SEP) { if (it.page == null) it.text else "${it.text}$PAGE_SEP${it.page}" }
