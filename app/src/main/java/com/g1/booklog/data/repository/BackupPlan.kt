package com.g1.booklog.data.repository

import com.g1.booklog.data.model.Book

/** 지난번에 클라우드에 올린 것. [archived]는 지난해 책의 문서 이름과 그때의 수정 시각 */
internal data class BackupIndex(val active: Set<String>, val archived: Map<String, Long>)

/** 이번에 쓸 문서와 지울 문서, 그리고 다음에 볼 목록 */
internal data class BackupPlan(val write: Map<String, Book>, val delete: Set<String>, val index: BackupIndex)

/**
 * 올해 책은 모두 올리고, 지난해 책장으로 옮긴 책은 처음이거나 그 뒤에 고쳤을 때만 올린다.
 * [before]가 null이면 무엇이 올라가 있는지 모르므로 전부 올리고, [stored]에 있던 나머지를 지운다.
 */
internal fun planBackup(books: List<Book>, before: BackupIndex?, stored: Set<String> = emptySet()): BackupPlan {
    val (old, current) = books.partition { it.archivedYear != null }
    val active = current.associateBy { it.id.toString() }
    // 되살리면 id가 바뀌므로 그대로 남는 등록한 때로 이름을 짓는다. 때가 같은 책은 번호를 붙여 가른다
    val archived = old.groupBy { it.createdAt }.flatMap { (time, same) ->
        same.sortedBy { it.id }.mapIndexed { i, book -> (if (i == 0) "archived_$time" else "archived_${time}_$i") to book }
    }.toMap()
    val changed = archived.filter { (name, book) -> before?.archived?.get(name) != book.updatedAt }
    val known = if (before == null) stored else before.active + before.archived.keys
    return BackupPlan(
        write = active + changed,
        delete = known - active.keys - archived.keys,
        index = BackupIndex(active.keys, archived.mapValues { it.value.updatedAt })
    )
}
