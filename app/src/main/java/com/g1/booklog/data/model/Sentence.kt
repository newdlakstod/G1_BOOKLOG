package com.g1.booklog.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 책 없이 모은 문장을 담는 자리. 책을 고르는 곳에서 책 번호 대신 쓴다 */
const val OWN_SENTENCES = -2L

/** 책에 딸리지 않은 나만의 문장 */
@Entity(tableName = "sentences")
data class Sentence(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val text: String,
    val page: Int? = null,
    val createdAt: Long = System.currentTimeMillis()
)
