package com.g1.booklog.ocr

import kotlin.math.max
import kotlin.math.min

/** 밑줄로 모은 문장 하나. [edited]가 있으면 사용자가 손으로 고친 글이다. */
data class Collected(
    val range: IntRange,
    val glued: Set<Int>,
    val edited: String? = null
) {
    fun text(page: PageText): String = edited ?: page.textOf(range, glued)
}

/**
 * 새로 그은 범위를 목록에 더한다. 겹치거나 바로 이어지는 밑줄은 한 문장으로 합쳐,
 * 여러 줄짜리 문장을 줄마다 나눠 그어도 하나로 모인다.
 * 손으로 고친 문장은 덮어쓰지 않는다.
 */
fun List<Collected>.plusRange(page: PageText, picked: IntRange, joinAdjacent: Boolean): List<Collected> {
    if (any { it.edited != null && picked.first >= it.range.first && picked.last <= it.range.last }) return this
    val reach = if (joinAdjacent) 1 else 0
    var range = picked
    val merged = mutableListOf<Collected>()
    // 합쳐서 넓어진 범위가 다른 항목에 닿을 수 있어 더 닿는 것이 없을 때까지 반복한다
    while (true) {
        val touching = filter {
            it.edited == null && it !in merged &&
                it.range.first <= range.last + reach && range.first <= it.range.last + reach
        }
        if (touching.isEmpty()) break
        merged += touching
        range = min(range.first, touching.minOf { it.range.first })..
            max(range.last, touching.maxOf { it.range.last })
    }
    // 사용자가 이미 정한 붙이기/띄우기는 지키고, 새로 들어온 줄 끝만 추정한다
    val decided = merged.flatMap { page.lineEnds(it.range) }.toSet()
    val glued = merged.flatMap { it.glued }.toSet() +
        page.lineEnds(range).filter { it !in decided && page.guessGlued(it) }
    return (filter { it !in merged } + Collected(range, glued)).sortedBy { it.range.first }
}
