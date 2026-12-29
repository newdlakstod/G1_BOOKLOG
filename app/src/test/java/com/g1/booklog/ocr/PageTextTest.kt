package com.g1.booklog.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PageTextTest {

    private val charW = 30f
    private val lineH = 40f
    private val pitch = 70f

    private fun rot(x: Float, y: Float, deg: Double): Pt {
        val a = Math.toRadians(deg)
        return Pt((x * cos(a) - y * sin(a)).toFloat(), (x * sin(a) + y * cos(a)).toFloat())
    }

    /** 글자 폭이 일정한 줄. curve는 x에 따라 줄이 처지는 정도 */
    private fun line(text: String, row: Float, left: Float = 100f, deg: Double = 0.0, curve: Float = 0f): List<OcrWord> {
        var x = left
        return text.split(" ").map { w ->
            val r = x + w.length * charW
            val t = 100f + row * pitch + curve * (x - left) * (x - left) / 1_000_000f
            val word = OcrWord(w, rot(x, t, deg), rot(r, t, deg), rot(r, t + lineH, deg), rot(x, t + lineH, deg))
            x = r + charW / 2
            word
        }
    }

    private fun stroke(x1: Float, x2: Float, row: Float, below: Float = 8f, deg: Double = 0.0): List<Pt> =
        (0..20).map { i ->
            val wobble = if (i % 2 == 0) 5f else -5f
            rot(x1 + (x2 - x1) * i / 20f, 100f + row * pitch + lineH + below + wobble, deg)
        }

    private val body = listOf(
        "책을 덮으면 잊는다. 그래서 나는",
        "좋은 문장에 밑줄을 긋고 기억",
        "을 남긴다. 다음 문장이다."
    )

    private fun page(deg: Double = 0.0, curve: Float = 0f) =
        PageText(body.mapIndexed { i, t -> line(t, i.toFloat(), deg = deg, curve = curve) })

    private fun PageText.pick(s: List<Pt>) = wordsUnder(s)?.let { textOf(it, emptySet()) }

    @Test fun `밑줄 위의 단어만 고른다`() {
        assertEquals("좋은 문장에", page().pick(stroke(100f, 260f, 1f)))
    }

    @Test fun `오른쪽에서 왼쪽으로 그어도 같다`() {
        assertEquals("좋은 문장에", page().pick(stroke(260f, 100f, 1f)))
    }

    @Test fun `글자 위로 그은 선도 그 줄로 본다`() {
        assertEquals("좋은 문장에", page().pick(stroke(100f, 260f, 1f, below = -18f)))
    }

    @Test fun `기울어진 사진과 휘어진 줄`() {
        for (deg in listOf(-12.0, -4.0, 5.0, 15.0))
            assertEquals("좋은 문장에", page(deg).pick(stroke(100f, 260f, 1f, deg = deg)))
        assertEquals("긋고 기억", page(curve = 60f).pick(stroke(385f, 520f, 1f, below = 16f)))
    }

    @Test fun `빈 곳과 톡 건드린 것은 무시한다`() {
        assertNull(page().wordsUnder(stroke(100f, 300f, 8f)))
        assertNull(page().wordsUnder(listOf(Pt(110f, 215f), Pt(114f, 216f))))
        assertNull(PageText(emptyList()).wordsUnder(stroke(0f, 100f, 0f)))
    }

    @Test fun `여러 줄에 걸친 선은 시작부터 끝까지`() {
        val from = Pt(300f, 145f)
        val to = Pt(200f, 285f)
        val s = (0..10).map { Pt(from.x + (to.x - from.x) * it / 10, from.y + (to.y - from.y) * it / 10) }
        assertEquals("잊는다. 그래서 나는 좋은 문장에 밑줄을 긋고 기억 을 남긴다.", page().pick(s))
    }

    @Test fun `문장 전체로 넓히고 줄 끝의 조사를 붙인다`() {
        val p = page()
        val list = emptyList<Collected>().plusRange(p, p.expandToSentence(p.wordsUnder(stroke(100f, 260f, 1f))!!), false)
        assertEquals("그래서 나는 좋은 문장에 밑줄을 긋고 기억을 남긴다.", list.single().text(p))
    }

    @Test fun `번호는 문장 끝이 아니고 따옴표 뒤는 문장 끝이다`() {
        val p = PageText(listOf(line("1. 첫 \"말이다.\" 그는 웃었다.", 0f)))
        assertEquals("1. 첫 \"말이다.\"", p.textOf(p.expandToSentence(1..1), emptySet()))
    }

    @Test fun `제목은 본문 문장에 섞이지 않는다`() {
        val p = PageText(listOf(line("첫째 장", 0f), line("본문이 여기서", 2f), line("이어지고 또", 3f), line("끝난다.", 4f)))
        assertEquals("본문이 여기서 이어지고 또 끝난다.", p.textOf(p.expandToSentence(3..3), emptySet()))
    }

    @Test fun `펼친 두 쪽은 왼쪽을 다 읽고 오른쪽으로 간다`() {
        val left = listOf("왼쪽 하나", "왼쪽 둘", "왼쪽 셋", "왼쪽 넷은")
        val right = listOf("오른쪽 하나.", "오른쪽 둘", "오른쪽 셋", "오른쪽 넷")
        val lines = left.indices.flatMap { listOf(line(right[it], it.toFloat(), left = 700f), line(left[it], it.toFloat())) }
        val p = PageText(lines)
        assertEquals((left + right).joinToString(" "), p.textOf(p.words.indices, emptySet()))
        assertEquals("왼쪽 넷은 오른쪽 하나.", p.textOf(6..9, emptySet()))
    }

    @Test fun `조각난 한 줄을 다시 잇는다`() {
        val whole = line("하나 둘 셋 넷", 1f)
        val p = PageText(listOf(whole.drop(2), line("윗줄", 0f), whole.take(2)))
        assertEquals("윗줄 하나 둘 셋 넷", p.textOf(p.words.indices, emptySet()))
    }

    @Test fun `줄마다 나눠 그은 밑줄은 하나로 합친다`() {
        val p = page()
        var list = emptyList<Collected>()
        list = list.plusRange(p, p.wordsUnder(stroke(100f, 580f, 1f))!!, true)
        list = list.plusRange(p, p.wordsUnder(stroke(100f, 250f, 2f))!!, true)
        assertEquals("좋은 문장에 밑줄을 긋고 기억을 남긴다.", list.single().text(p))
        list = list.plusRange(p, 0..0, true)
        assertEquals(2, list.size)
        assertEquals(0..0, list.first().range)
    }

    @Test fun `손으로 고친 문장은 다시 그어도 그대로다`() {
        val p = page()
        val edited = listOf(Collected(5..7, emptySet(), "고친 글"))
        assertEquals(edited, edited.plusRange(p, 6..6, true))
        assertTrue(edited.plusRange(p, 6..9, true).any { it.edited == "고친 글" })
    }

    @Test fun `붙이기 추정은 조사와 어미에만 쓴다`() {
        val p = PageText(listOf(line("나는 기억", 0f), line("을 좋은", 1f), line("책이 좋", 2f), line("다. 끝", 3f)))
        assertTrue(p.guessGlued(1))
        assertFalse(p.guessGlued(3))
        assertTrue(p.guessGlued(5))
    }

    @Test fun `크게 흔들려도 같은 줄에서 끝나면 한 줄이다`() {
        val s = stroke(100f, 260f, 1f).mapIndexed { i, p -> if (i == 10) Pt(p.x, p.y + pitch * 1.6f) else p }
        assertEquals("좋은 문장에", page().pick(s))
    }

    @Test fun `점이 놓인 단어를 찾는다`() {
        val p = page(5.0)
        assertEquals("문장에", p.words[p.wordAt(rot(200f, 190f, 5.0))!!].text)
        assertNull(p.wordAt(rot(900f, 900f, 5.0)))
        assertEquals("문장에", p.words[p.wordNear(rot(200f, 215f, 5.0))!!].text)
    }

    @Test fun `줄 사이로 처지게 그어도 윗줄을 고른다`() {
        assertEquals("좋은 문장에", page().pick(stroke(100f, 260f, 1f, below = 40f)))
    }

    /** 본문 다섯 줄 아래나 위에 [extra]줄을 둔다. */
    private fun numbered(vararg extra: Pair<String, Float>, left: Float = 0f) =
        (listOf("나는 기억을 믿지", "않는다. 그래도 책은", "나를 믿는다. 좋은", "문장에 밑줄을 긋고", "기억을 1998 남긴다.")
            .mapIndexed { i, t -> t to i.toFloat() } + extra).map { (t, row) ->
            line(t, row).map { w ->
                fun m(p: Pt) = Pt(p.x + left, p.y)
                OcrWord(w.text, m(w.topLeft), m(w.topRight), m(w.bottomRight), m(w.bottomLeft))
            }
        }

    @Test fun `아래나 위에 떨어진 쪽 번호를 읽는다`() {
        assertEquals(123, PageText(numbered("123" to 6f)).pageNumber(0))
        assertEquals(45, PageText(numbered("- 45 -".replace(" ", "") to 6f)).pageNumber(0))
        assertEquals(87, PageText(numbered("첫째 장 87" to -2f)).pageNumber(0))
    }

    @Test fun `본문 속 숫자는 쪽 번호가 아니다`() {
        assertNull(PageText(numbered()).pageNumber(0))
        assertNull(PageText(numbered("모두 1998" to 5f)).pageNumber(0))
    }

    @Test fun `펼친 두 쪽은 쪽마다 번호가 다르다`() {
        val both = PageText(numbered("12" to 6f) + numbered("13" to 6f, left = 1200f))
        assertEquals(12, both.pageNumber(0))
        assertEquals(13, both.pageNumber(both.words.lastIndex))
        val right = PageText(numbered("" to 6f) + numbered("13" to 6f, left = 1200f))
        assertEquals(12, right.pageNumber(0))
    }
}
