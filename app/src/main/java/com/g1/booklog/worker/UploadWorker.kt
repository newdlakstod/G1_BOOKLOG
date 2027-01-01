package com.g1.booklog.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.g1.booklog.data.database.BookDatabase
import com.g1.booklog.data.repository.BookRepository
import com.g1.booklog.data.repository.FirebaseRepository
import kotlinx.coroutines.flow.first

class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val db = BookDatabase.getDatabase(applicationContext)
            val repo = BookRepository(db.bookDao(), db.readingRecordDao(), db.sentenceDao())
            val firebaseRepo = FirebaseRepository()
            val books = repo.allBooksIncludingArchived.first()
            val sentences = repo.sentences.first()
            // 아직 되살리지 않은 빈 기기가 클라우드를 지우지 않게 한다
            if (books.isNotEmpty() || sentences.isNotEmpty()) firebaseRepo.uploadBooks(books, sentences)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
