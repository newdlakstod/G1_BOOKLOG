package com.g1.booklog.data

import com.g1.booklog.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Test

class HighlightTest {
    @Test fun `쪽수가 있는 필사와 없는 필사를 그대로 되돌린다`() {
        val list = listOf(Highlight("첫 문장", 12), Highlight("둘째\n문장"), Highlight("셋 3", 1024))
        assertEquals(list, parseHighlights(encodeHighlights(list)))
    }

    @Test fun `쪽수가 없던 예전 필사를 읽고 같은 값으로 쓴다`() {
        val old = "예전 문장${ENTRY_SEP}또 하나 45"
        assertEquals(listOf(Highlight("예전 문장"), Highlight("또 하나 45")), parseHighlights(old))
        assertEquals(old, encodeHighlights(parseHighlights(old)))
    }

    @Test fun `빈 항목은 버린다`() {
        assertEquals(emptyList<Highlight>(), parseHighlights(""))
        assertEquals("", encodeHighlights(listOf(Highlight(" ", 3))))
    }
}
