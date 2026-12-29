package com.g1.booklog.data.repository

import com.g1.booklog.data.database.dao.BookDao
import com.g1.booklog.data.database.dao.ReadingRecordDao
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.ReadingRecord
import com.g1.booklog.data.model.ReadingStatus
import kotlinx.coroutines.flow.Flow
import java.util.Calendar

class BookRepository(
    private val bookDao: BookDao,
    private val recordDao: ReadingRecordDao
) {
    val allBooks: Flow<List<Book>> = bookDao.getAllBooks()
    val allBooksIncludingArchived: Flow<List<Book>> = bookDao.getAllBooksIncludingArchived()

    fun getBooksByStatus(status: ReadingStatus) = bookDao.getBooksByStatus(status)
    fun getBookById(id: Long) = bookDao.getBookById(id)
    fun searchBooks(query: String) = bookDao.searchBooks(query)
    fun countByStatus(status: ReadingStatus) = bookDao.countByStatus(status)
    fun countAll() = bookDao.countAll()
    fun getBooksCompletedInMonth(startOfMonth: Long, endOfMonth: Long) =
        bookDao.getBooksCompletedInMonth(startOfMonth, endOfMonth)
    fun getArchivedYears(): Flow<List<Int>> = bookDao.getArchivedYears()
    fun getArchivedBooks(year: Int): Flow<List<Book>> = bookDao.getArchivedBooks(year)

    fun getRecordsByBook(bookId: Long) = recordDao.getRecordsByBook(bookId)
    fun getTotalPagesRead(bookId: Long) = recordDao.getTotalPagesRead(bookId)

    suspend fun insertBook(book: Book): Long = bookDao.insertBook(book)
    suspend fun updateBook(book: Book) =
        bookDao.updateBook(book.withArchiveYear().copy(updatedAt = System.currentTimeMillis()))

    /** 지난해 책을 다시 읽거나 완료일을 올해로 고치면 올해 책장으로 되돌린다. */
    private fun Book.withArchiveYear(): Book {
        if (archivedYear == null) return this
        val year = endDate?.let { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.YEAR) } ?: archivedYear
        val stays = status == ReadingStatus.COMPLETED && year < Calendar.getInstance().get(Calendar.YEAR)
        return copy(archivedYear = if (stays) year else null)
    }

    suspend fun updateBooksOrder(books: List<Book>) {
        books.forEachIndexed { index, book ->
            bookDao.updateOrderIndex(book.id, index)
        }
    }
    suspend fun deleteBook(book: Book) = bookDao.deleteBook(book)

    suspend fun replaceAllBooks(books: List<Book>) {
        bookDao.deleteAllBooks()
        books.forEach { bookDao.insertBook(it) }
    }

    suspend fun archiveOldCompletedBooks() {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val startOfCurrentYear = Calendar.getInstance().apply {
            set(currentYear, Calendar.JANUARY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val toArchive = bookDao.getCompletedBooksBeforeYear(startOfCurrentYear)
        toArchive.forEach { book ->
            val yearOfCompletion = Calendar.getInstance().apply {
                timeInMillis = book.endDate ?: book.createdAt
            }.get(Calendar.YEAR)
            bookDao.updateBook(book.copy(archivedYear = yearOfCompletion))
        }
    }

    suspend fun insertRecord(record: ReadingRecord): Long = recordDao.insertRecord(record)
    suspend fun deleteRecord(record: ReadingRecord) = recordDao.deleteRecord(record)
}
