package com.g1.booklog.data.repository

import com.g1.booklog.data.model.Book
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPlanTest {
    private fun book(id: Long, created: Long, year: Int? = null, updated: Long = 1) =
        Book(id = id, title = "책$id", author = "", createdAt = created, updatedAt = updated, archivedYear = year)

    private val now = book(1, 100)
    private val old = book(2, 200, 2025)

    @Test fun `처음에는 모두 올리고 예전 문서를 치운다`() {
        val plan = planBackup(listOf(now, old), before = null, stored = setOf("1", "2", "9"))
        assertEquals(mapOf("1" to now, "archived_200" to old), plan.write)
        assertEquals(setOf("2", "9"), plan.delete)
    }

    @Test fun `그 뒤로는 올해 책만 올린다`() {
        val index = planBackup(listOf(now, old), null).index
        val plan = planBackup(listOf(now, old), index)
        assertEquals(setOf("1"), plan.write.keys)
        assertEquals(emptySet<String>(), plan.delete)
        assertEquals(index, plan.index)
    }

    @Test fun `지난해 책을 고치면 그 책만 다시 올리고 지우면 지운다`() {
        val other = book(3, 300, 2025)
        val index = planBackup(listOf(now, old, other), null).index
        val plan = planBackup(listOf(now, old.copy(updatedAt = 2)), index)
        assertEquals(setOf("1", "archived_200"), plan.write.keys)
        assertEquals(setOf("archived_300"), plan.delete)
    }

    @Test fun `해가 바뀌면 지난해 자리로 옮겨 한 번 올린다`() {
        val index = planBackup(listOf(now, old), null).index
        val plan = planBackup(listOf(now.copy(archivedYear = 2026), old), index)
        assertEquals(setOf("archived_100"), plan.write.keys)
        assertEquals(setOf("1"), plan.delete)
    }

    @Test fun `되살려서 id가 바뀌어도 지난해 책은 다시 올리지 않는다`() {
        val index = planBackup(listOf(now, old), null).index
        val plan = planBackup(listOf(now.copy(id = 11), old.copy(id = 12)), index)
        assertEquals(setOf("11"), plan.write.keys)
        assertEquals(setOf("1"), plan.delete)
    }

    @Test fun `등록한 때가 같은 책도 잃지 않는다`() {
        val plan = planBackup(listOf(old, old.copy(id = 5)), null)
        assertEquals(setOf("archived_200", "archived_200_1"), plan.write.keys)
    }
}
