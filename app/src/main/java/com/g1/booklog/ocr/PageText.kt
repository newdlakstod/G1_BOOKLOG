package com.g1.booklog.ocr

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 사진 좌표계(px)의 점. 안드로이드 클래스에 기대지 않아 JVM 테스트로 검증할 수 있다. */
data class Pt(val x: Float, val y: Float)

/** 인식된 단어 하나. 기울어진 사진도 다루도록 네 꼭짓점을 그대로 가진다. */
data class OcrWord(
    val text: String,
    val topLeft: Pt,
    val topRight: Pt,
    val bottomRight: Pt,
    val bottomLeft: Pt
)

/**
 * 인식된 한 쪽(또는 펼친 두 쪽)의 글을 읽는 순서로 정리하고,
 * 손가락으로 그은 선을 단어 범위로 바꾼다.
 *
 * 범위는 모두 [words]의 인덱스이고, 읽는 순서로 이어져 있다.
 */
class PageText(lines: List<List<OcrWord>>) {

    /** 기울기를 편 좌표계에서의 단어 상자 */
    private class Box(val word: OcrWord, val l: Float, val t: Float, val r: Float, val b: Float) {
        val h get() = b - t
    }

    private class Row(val boxes: List<Box>, val first: Int, val column: Int) {
        val l = boxes.first().l
        val r = boxes.last().r
        val h = median(boxes.map { it.h })
        val last get() = first + boxes.size - 1

        /** 휘어진 줄을 따라가도록 x에 가장 가까운 단어의 밑변을 쓴다. */
        fun bottomAt(x: Float): Float =
            boxes.minByOrNull { if (x < it.l) it.l - x else if (x > it.r) x - it.r else 0f }!!.b
    }

    private val cosA: Float
    private val sinA: Float
    private val rows: List<Row>
    private val rowOf: IntArray
    private val rowPitch: Float

    /** 읽는 순서로 놓인 단어들 */
    val words: List<OcrWord>

    init {
        val source = lines.map { line -> line.filter { it.text.isNotBlank() } }.filter { it.isNotEmpty() }
        val angle = median(source.map { line ->
            atan2(line.last().bottomRight.y - line.first().bottomLeft.y,
                line.last().bottomRight.x - line.first().bottomLeft.x)
        })
        cosA = cos(angle)
        sinA = sin(angle)

        val fragments = source.map { line -> line.map(::toBox).sortedBy { it.l } }
        var next = 0
        rows = splitColumns(fragments).flatMapIndexed { column, part ->
            mergeFragments(part).map { boxes -> Row(boxes, next, column).also { next += boxes.size } }
        }
        words = rows.flatMap { row -> row.boxes.map { it.word } }
        rowOf = IntArray(words.size).also { arr ->
            rows.forEachIndexed { i, row -> for (w in row.first..row.last) arr[w] = i }
        }
        rowPitch = median(
            rows.zipWithNext { a, b -> b.bottomAt(b.l) - a.bottomAt(a.l) }.filter { it > 0f }
        ).takeIf { it > 0f } ?: (median(rows.map { it.h }) * 1.6f)
    }

    val isEmpty get() = words.isEmpty()

    /**
     * 그은 선이 가리키는 단어 범위. 글과 떨어진 선이면 null.
     * 거의 수평이면 한 줄의 밑줄로, 여러 줄에 걸치면 시작 단어부터 끝 단어까지로 본다.
     */
    fun wordsUnder(stroke: List<Pt>): IntRange? {
        if (rows.isEmpty() || stroke.size < 2) return null
        val pts = stroke.map(::deskew)
        val left = pts.minOf { it.x }
        val right = pts.maxOf { it.x }
        val height = pts.maxOf { it.y } - pts.minOf { it.y }
        val drop = abs(pts.last().y - pts.first().y)
        // 톡 건드린 것은 밑줄이 아니다
        if (max(right - left, height) < median(rows.map { it.h }) * 0.6f) return null

        // 손이 흔들려 위아래로 넓어진 선은 한 줄로 보고, 다른 줄에서 끝난 선만 여러 줄로 본다
        if (drop > rowPitch * 1.3f) return wordsBetween(pts.first(), pts.last())

        val row = rows
            .filter { min(right, it.r) - max(left, it.l) > 0f }
            // 밑줄은 글자보다 조금 처지게 긋기 마련이라, 줄 사이에 그은 선은 윗줄 것으로 본다
            .map { row -> row to pts.map { abs(it.y - row.bottomAt(it.x) - rowPitch * 0.15f) }.average().toFloat() }
            .minByOrNull { it.second }
            ?.takeIf { (row, distance) -> distance <= max(row.h, rowPitch * 0.6f) }
            ?.first ?: return null

        val hit = row.boxes.indices.filter { i ->
            val box = row.boxes[i]
            min(right, box.r) - max(left, box.l) >= (box.r - box.l) * 0.35f
        }
        if (hit.isEmpty()) {
            // 긴 단어의 일부만 그은 경우: 가장 많이 겹친 단어 하나
            val best = row.boxes.indices.maxByOrNull { i ->
                min(right, row.boxes[i].r) - max(left, row.boxes[i].l)
            }!!
            return (row.first + best).let { it..it }
        }
        return (row.first + hit.first())..(row.first + hit.last())
    }

    private fun wordsBetween(a: Pt, b: Pt): IntRange? {
        val from = nearestWord(a) ?: return null
        val to = nearestWord(b) ?: return null
        return min(from, to)..max(from, to)
    }

    /** 사진 위의 점에서 가장 가까운 단어. 선택의 양 끝을 끌어 옮길 때 쓴다. */
    fun wordNear(point: Pt): Int? = if (rows.isEmpty()) null else nearestWord(deskew(point))

    /** 점이 놓인 단어. 줄 사이의 빈 곳이면 null */
    fun wordAt(point: Pt): Int? {
        val p = deskew(point)
        for (row in rows) row.boxes.forEachIndexed { i, box ->
            val m = box.h * 0.3f
            if (p.x in box.l - m..box.r + m && p.y in box.t - m..box.b + m) return row.first + i
        }
        return null
    }

    private fun nearestWord(p: Pt): Int? {
        val row = rows
            .filter { p.x >= it.l - rowPitch && p.x <= it.r + rowPitch }
            .minByOrNull { abs(p.y - it.bottomAt(p.x)) } ?: return null
        if (abs(p.y - row.bottomAt(p.x)) > rowPitch * 1.5f) return null
        val i = row.boxes.indices.minByOrNull { i ->
            val box = row.boxes[i]
            if (p.x < box.l) box.l - p.x else if (p.x > box.r) p.x - box.r else 0f
        }!!
        return row.first + i
    }

    /** 범위를 문장의 처음과 끝까지 넓힌다. */
    fun expandToSentence(range: IntRange): IntRange {
        var from = range.first
        while (from > 0 && !breaksAfter(from - 1)) from--
        var to = range.last
        while (to < words.lastIndex && !breaksAfter(to)) to++
        return from..to
    }

    private fun breaksAfter(i: Int): Boolean = endsSentence(words[i].text) || paragraphBreakAfter(i)

    /** 제목과 본문 사이처럼 눈에 띄게 벌어진 줄 간격. 다음 단으로 넘어가는 곳은 이어진 글로 본다. */
    private fun paragraphBreakAfter(i: Int): Boolean {
        if (!isLineEnd(i)) return false
        val a = rows[rowOf[i]]
        val b = rows[rowOf[i + 1]]
        val gap = b.bottomAt(b.l) - a.bottomAt(a.l)
        return gap > rowPitch * 1.7f
    }

    private fun isLineEnd(i: Int) = i < words.lastIndex && rowOf[i] != rowOf[i + 1]

    /** 범위 안에서 줄이 바뀌는 자리. 값은 줄의 마지막 단어 인덱스 */
    fun lineEnds(range: IntRange): List<Int> = (range.first until range.last).filter(::isLineEnd)

    /**
     * 줄 끝에서 다음 줄로 이어 붙일지(true) 띄울지(false)의 추정.
     * 한국어 책은 단어 중간에서도 줄이 바뀌므로, 홀로 설 수 없는 조사나 어미로
     * 다음 줄이 시작할 때만 붙인다. 나머지는 화면에서 사용자가 바꾼다.
     */
    fun guessGlued(lineEnd: Int): Boolean {
        val a = words[lineEnd].text
        val b = words[lineEnd + 1].text
        if (endsSentence(a) || a.last() in ",:;") return false
        if (a.length > 1 && a.last() == '-' && b.first() in 'a'..'z') return true
        if (a.last() !in '가'..'힣') return false
        return b.trimEnd { !it.isLetterOrDigit() } in DEPENDENT
    }

    /** 범위의 글. [glued]에 든 줄 끝은 띄어쓰기 없이 잇는다. */
    fun textOf(range: IntRange, glued: Set<Int>): String = buildString {
        for (i in range) {
            val text = words[i].text
            if (i < range.last && i in glued && text.length > 1 && text.last() == '-') {
                append(text.dropLast(1))
            } else {
                append(text)
                if (i < range.last && i !in glued) append(' ')
            }
        }
    }

    /** 범위를 줄마다 나눈다. 화면에 밑줄을 그릴 때 쓴다. */
    fun perRow(range: IntRange): List<IntRange> = rows.mapNotNull { row ->
        val from = max(range.first, row.first)
        val to = min(range.last, row.last)
        if (from <= to) from..to else null
    }

    /**
     * [word]가 놓인 쪽의 쪽 번호. 맨 아랫줄이나 맨 윗줄에 본문과 떨어져 있는 숫자를 찾는다.
     * 펼친 두 쪽에서 한쪽 번호만 읽혔으면 나머지는 그 옆 번호로 본다.
     */
    fun pageNumber(word: Int): Int? {
        if (word !in words.indices) return null
        val column = rows[rowOf[word]].column
        numberOf(column)?.let { return it }
        return if (column == 0) numberOf(1)?.minus(1)?.takeIf { it > 0 } else numberOf(0)?.plus(1)
    }

    private fun numberOf(column: Int): Int? {
        val part = rows.filter { it.column == column }
        if (part.size < 2) return null
        fun gap(a: Row, b: Row) = b.bottomAt(b.l) - a.bottomAt(a.l)
        fun read(row: Row, gap: Float): Int? {
            // 본문 속 숫자와 헷갈리지 않게, 숫자만 있는 줄이거나 본문과 벌어진 짧은 줄만 본다
            if (row.boxes.size > 1 && (row.boxes.size > 8 || gap < rowPitch * 1.3f)) return null
            return listOf(row.boxes.last(), row.boxes.first())
                .firstNotNullOfOrNull { PAGE_NUMBER.matchEntire(it.word.text)?.groupValues?.get(1)?.toInt() }
                ?.takeIf { it > 0 }
        }
        return read(part.last(), gap(part[part.size - 2], part.last())) ?: read(part[0], gap(part[0], part[1]))
    }

    private fun deskew(p: Pt) = Pt(p.x * cosA + p.y * sinA, -p.x * sinA + p.y * cosA)

    private fun toBox(word: OcrWord): Box {
        val tl = deskew(word.topLeft)
        val tr = deskew(word.topRight)
        val br = deskew(word.bottomRight)
        val bl = deskew(word.bottomLeft)
        return Box(word, min(tl.x, bl.x), (tl.y + tr.y) / 2, max(tr.x, br.x), (bl.y + br.y) / 2)
    }

    private companion object {
        val SENTENCE_END = Regex("""[.?!…。？！]["'”’)\]」』》〉]*$""")
        /** "1." "3.14" "A." 같은 번호와 머리글자는 문장 끝이 아니다. */
        val NUMBERING = Regex("""^[("'“‘]*(\d+|[A-Za-z])\.$""")

        /** "123" "- 123 -" "123쪽" "p.123" */
        val PAGE_NUMBER = Regex("""^(?:[pP]\.?)?[-–—|·•<\[(]*(\d{1,4})[-–—|·•>\])]*(?:쪽)?$""")

        val DEPENDENT = setOf(
            "은", "는", "을", "를", "의", "에", "가", "로", "와", "과", "도", "고", "며", "면", "서",
            "에서", "에게", "에는", "에도", "으로", "으로는", "로는", "까지", "부터", "처럼", "만큼",
            "이다", "다", "니다", "습니다", "입니다", "었다", "았다", "였다", "했다", "한다", "된다",
            "는다", "지만", "는데", "하여", "하고", "하며", "하는", "하게", "하지", "되어", "되는",
            "들은", "들을", "들이", "들의", "들에게", "라고", "라는", "이라고", "이라는", "면서", "어서", "아서"
        )

        fun endsSentence(text: String) =
            SENTENCE_END.containsMatchIn(text) && !NUMBERING.matches(text)

        fun median(values: List<Float>): Float =
            if (values.isEmpty()) 0f else values.sorted()[values.size / 2]

        /** 펼친 두 쪽이면 왼쪽 줄들, 오른쪽 줄들로 나눈다. */
        fun splitColumns(lines: List<List<Box>>): List<List<List<Box>>> {
            if (lines.size < 6) return listOf(lines)
            val left = lines.minOf { it.first().l }
            val width = lines.maxOf { it.last().r } - left
            val gutter = (30..70 step 2).map { left + width * it / 100f }
                .map { x -> x to lines.count { it.first().l < x && it.last().r > x } }
                .minByOrNull { (x, crossing) -> crossing * 1000f + abs(x - left - width / 2) / width }!!
            val (x, crossing) = gutter
            val (a, b) = lines.partition { (it.first().l + it.last().r) / 2 < x }
            val spread = a.size >= 3 && b.size >= 3 && crossing <= lines.size / 10 &&
                overlapsVertically(a, b)
            return if (spread) listOf(a, b) else listOf(lines)
        }

        /** 위아래로 놓인 글이 아니라 나란히 놓인 두 단인지 */
        fun overlapsVertically(a: List<List<Box>>, b: List<List<Box>>): Boolean {
            val top = max(a.minOf { it.first().t }, b.minOf { it.first().t })
            val bottom = min(a.maxOf { it.first().b }, b.maxOf { it.first().b })
            val shorter = min(
                a.maxOf { it.first().b } - a.minOf { it.first().t },
                b.maxOf { it.first().b } - b.minOf { it.first().t }
            )
            return bottom - top > shorter * 0.5f
        }

        /** 인식기가 한 줄을 여러 조각으로 나눴으면 다시 잇고, 위에서 아래로 놓는다. */
        fun mergeFragments(lines: List<List<Box>>): List<List<Box>> {
            val merged = mutableListOf<List<Box>>()
            for (line in lines.sortedBy { it.first().l }) {
                val i = merged.indexOfFirst { prev ->
                    val a = prev.last()
                    val b = line.first()
                    val h = min(a.h, b.h)
                    b.l >= a.r - h * 0.5f && abs((a.t + a.b) - (b.t + b.b)) / 2 < h * 0.5f
                }
                if (i >= 0) merged[i] = merged[i] + line else merged += line
            }
            return merged.sortedBy { line -> median(line.map { it.b }) }
        }
    }
}
