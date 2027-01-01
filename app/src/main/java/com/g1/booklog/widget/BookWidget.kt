package com.g1.booklog.widget

import kotlinx.coroutines.coroutineScope
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.g1.booklog.MainActivity
import com.g1.booklog.R
import com.g1.booklog.data.database.BookDatabase
import com.g1.booklog.data.model.Book
import com.g1.booklog.data.model.OWN_SENTENCES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 책 표지 위젯. 누르면 그 책의 문장을 찍는 화면을 연다. 위젯마다 다른 책을 놓을 수 있다 */
class BookWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        scope.launch {
            // 표지를 받는 시간이 겹치도록 함께 그린다
            try { coroutineScope { ids.forEach { launch { show(context, it) } } } } finally { pending.finish() }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        prefs(context).edit().apply { ids.forEach { remove(it.toString()) } }.apply()
    }

    override fun onDisabled(context: Context) = WidgetCover.clear(context)

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

        /** 위젯에 놓은 것. 책이면 등록한 때, 나만의 문장이면 [OWN_SENTENCES], 아직 없으면 null */
        fun keyOf(context: Context, id: Int): Long? = prefs(context).getLong(id.toString(), 0).takeIf { it != 0L }

        suspend fun place(context: Context, id: Int, key: Long) {
            prefs(context).edit().putLong(id.toString(), key).commit()
            show(context, id)
        }

        /** 앱에서 제목이나 표지를 바꾸거나 책을 지웠을 수 있으니 놓인 위젯을 모두 다시 그린다 */
        fun refresh(context: Context) {
            val app = context.applicationContext
            val ids = AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, BookWidget::class.java))
            if (ids.isNotEmpty()) scope.launch { ids.forEach { show(app, it) } }
        }

        private suspend fun show(context: Context, id: Int) {
            val key = keyOf(context, id)
            val book: Book? = key?.takeIf { it > 0 }?.let { BookDatabase.getDatabase(context).bookDao().findByCreatedAt(it) }
            val (cover, label) = when {
                key == OWN_SENTENCES -> WidgetCover.own(context) to context.getString(R.string.widget_own_label)
                book != null -> WidgetCover.of(context, book) to context.getString(R.string.widget_book_label, book.title)
                else -> WidgetCover.empty() to context.getString(R.string.widget_empty_label)
            }
            // 책을 아직 고르지 않았거나 지웠으면 고르는 화면을 연다
            val open = if (key != null && (key == OWN_SENTENCES || book != null)) {
                Intent(context, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_CAPTURE)
                    .putExtra(MainActivity.EXTRA_BOOK, key)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            } else {
                Intent(context, PickWidgetBookActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            val views = RemoteViews(context.packageName, R.layout.widget_book).apply {
                setImageViewBitmap(R.id.widget_cover, cover)
                setContentDescription(R.id.widget_cover, label)
                setOnClickPendingIntent(
                    R.id.widget_cover,
                    PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                )
            }
            AppWidgetManager.getInstance(context).updateAppWidget(id, views)
        }
    }
}
